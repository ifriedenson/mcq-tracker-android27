package com.mcq_tracker

import com.mcq_tracker.data.ReadingPlanDao
import com.mcq_tracker.data.ReadingPlanEntity
import com.mcq_tracker.data.ReadingPlanStore
import com.mcq_tracker.domain.ReadingPlan
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class ReadingPlanFakeDao : ReadingPlanDao {
    val rows = linkedMapOf<String, ReadingPlanEntity>()

    override fun observeAll(): Flow<List<ReadingPlanEntity>> = flowOf(rows.values.toList())

    override suspend fun load(id: String): ReadingPlanEntity? = rows[id]

    override suspend fun upsert(row: ReadingPlanEntity) {
        rows[row.id] = row
    }

    override suspend fun delete(id: String) {
        rows.remove(id)
    }
}

class ReadingPlanTest {
    private val source = """
        title: Biology chapter 4
        author: Campbell
        course: AP Biology
        pages: 40
        start: 2026-12-01
        target: 2026-12-11
        days: mon-fri
        off: 2026-12-04
        read: 8
    """.trimIndent()

    @Test
    fun `parser reads the plugin fields and weekdays`() {
        val parsed = ReadingPlan.parse(source)
        assertTrue(parsed.valid)
        assertEquals("Biology chapter 4", parsed.title)
        assertEquals("Campbell", parsed.author)
        assertEquals("AP Biology", parsed.course)
        assertEquals(40, parsed.pages)
        assertEquals(listOf(0, 1, 2, 3, 4), parsed.days)
        assertEquals(listOf("2026-12-04"), parsed.off)
        assertEquals(8, parsed.read)
        assertEquals("2026-12-11", parsed.due)
        assertTrue(parsed.id.startsWith("reading-"))
    }

    @Test
    fun `parser reports the plugin wording for invalid fields`() {
        val parsed = ReadingPlan.parse(
            "title:\npages: 0\nstart: 12/01/2026\ntarget: 2026-12-11\ndays: funday\nread: 4\nunknown line"
        )
        assertFalse(parsed.valid)
        assertTrue(parsed.issues.contains("Add a title: line with the book name."))
        assertTrue(parsed.issues.contains("Add pages: with a whole number greater than zero."))
        assertTrue(parsed.issues.contains("Add start: as a date in YYYY-MM-DD form."))
        assertTrue(parsed.issues.contains("Read day \"funday\" is not a weekday."))
        assertTrue(parsed.issues.contains("Could not read \"unknown line\". Use key: value."))
    }

    @Test
    fun `reading day ranges and weekends match the plugin`() {
        assertEquals(listOf(0, 1, 2, 3, 4), ReadingPlan.parseReadingDays("mon-fri").first)
        assertEquals(listOf(5, 6), ReadingPlan.parseReadingDays("weekends").first)
        assertEquals((0..6).toList(), ReadingPlan.parseReadingDays("everyday").first)
        assertEquals(listOf(0, 2, 4), ReadingPlan.parseReadingDays("mon, wed; fri").first)
    }

    @Test
    fun `pages distribute evenly with the remainder first`() {
        assertEquals(listOf(3, 3, 2, 2), ReadingPlan.distributePages(10, 4))
        assertEquals(emptyList<Int>(), ReadingPlan.distributePages(10, 0))
    }

    @Test
    fun `plan rebuilds today chunk and behind count from pages read`() {
        val parsed = ReadingPlan.parse(source)
        val row = ReadingPlan.plan(parsed, "2026-12-03", readOverride = 8).row!!
        assertEquals(6, row.todayChunk) // 40 pages over 8 reading days, five pages a day
        assertEquals(2, row.behindPages) // planned through 2 Dec: 10, read 8
        assertEquals(32, row.pagesRemaining)
        assertEquals("behind", row.status)
        assertEquals(20, row.percent)
    }

    @Test
    fun `a finished plan is complete and has no chunk`() {
        val parsed = ReadingPlan.parse(source)
        val result = ReadingPlan.plan(parsed, "2026-12-08", readOverride = 40)
        assertTrue(result.ok)
        assertEquals("complete", result.row!!.status)
        assertEquals(0, result.row.todayChunk)
        assertEquals(0, result.row.pagesRemaining)
    }

    @Test
    fun `an invalid plan returns the joined issue and no row`() {
        val parsed = ReadingPlan.parse("title: Broken")
        val result = ReadingPlan.plan(parsed, "2026-12-06")
        assertFalse(result.ok)
        assertNull(result.row)
        assertTrue(result.issue.contains("Add pages:"))
    }

    @Test
    fun `store saves valid plans and clamps progress`() = runBlocking {
        val dao = ReadingPlanFakeDao()
        val store = ReadingPlanStore(dao)
        val saved = store.save(source)
        assertTrue(saved.ok)
        assertEquals(1, dao.rows.size)
        assertEquals(8, dao.rows.values.first().read)

        val tooMany = store.updateRead(saved.id, 999)
        assertTrue(tooMany.ok)
        assertEquals(40, dao.rows.values.first().read)

        val bad = store.save("title: Missing pages")
        assertFalse(bad.ok)
        assertEquals(1, dao.rows.size)
    }

    @Test
    fun `stored rows use the supplied day and hide invalid plans`() = runBlocking {
        val dao = ReadingPlanFakeDao()
        val store = ReadingPlanStore(dao)
        store.save(source)
        dao.upsert(ReadingPlanEntity("bad", "title: Broken", 0, 0))
        val rows = store.rows(dao.rows.values.toList(), "2026-12-03")
        assertEquals(1, rows.size)
        assertEquals(6, rows.first().todayChunk)
        assertEquals(2, rows.first().behindPages)
    }
}
