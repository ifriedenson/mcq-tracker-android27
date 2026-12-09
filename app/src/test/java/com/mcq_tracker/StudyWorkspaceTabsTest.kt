package com.mcq_tracker

import com.mcq_tracker.data.StudyWorkspaceDao
import com.mcq_tracker.data.StudyWorkspaceEntity
import com.mcq_tracker.data.StudyWorkspaceStore
import com.mcq_tracker.domain.StudyWorkspace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The shapes behind the six new local Study tabs (bookmarks, reading, citations,
 * recall totals, the vocabulary forecast) and their round trip through the
 * workspace store, so a restart keeps what the user typed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StudyWorkspaceTabsTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a bookmark needs a path or a label`() {
        assertNull(StudyWorkspace.createBookmark("", "", 1L))
        val labelled = StudyWorkspace.createBookmark("", "  Exam 2 margin note  ", 1L)!!
        assertEquals("", labelled.path)
        assertEquals("Exam 2 margin note", labelled.note)
        val pathed = StudyWorkspace.createBookmark(" Biology/Photosynthesis.md ", "", 2L)!!
        assertEquals("Biology/Photosynthesis.md", pathed.path)
        assertEquals("", pathed.note)
    }

    @Test
    fun `bookmarks and citations survive a store round trip`() = runTest(dispatcher) {
        val store = StudyWorkspaceStore(FakeDao())
        val bookmark = StudyWorkspace.createBookmark("Notes/A.md", "Margin", 10L)!!
        val citation = StudyWorkspace.createCitation("Notes/A.md", "42", "Light reactions", 11L)!!
        store.save(StudyWorkspace.State(bookmarks = listOf(bookmark), citations = listOf(citation)))
        val loaded = store.load()
        assertEquals(listOf(bookmark), loaded.bookmarks)
        assertEquals(listOf(citation), loaded.citations)
    }

    @Test
    fun `a citation keeps its line and shows the plugin's link shape`() {
        val citation = StudyWorkspace.createCitation("Notes/A.md", "42", "quote", 1L)!!
        assertEquals(42, citation.line)
        assertEquals("[[Notes/A.md#L42]]", StudyWorkspace.citationText(citation))
        val noLine = StudyWorkspace.createCitation("Notes/A.md", "abc", "", 2L)!!
        assertEquals(0, noLine.line)
        assertEquals("[[Notes/A.md]]", StudyWorkspace.citationText(noLine))
        assertNull(StudyWorkspace.createCitation("  ", "1", "", 3L))
    }

    @Test
    fun `the reading list keeps unread items first and finishes one item`() {
        val old = StudyWorkspace.createReadingItem("Chapter 1", "Book", "p. 1", 1L)!!
        val new = StudyWorkspace.createReadingItem("Chapter 2", "Book", "p. 40", 2L)!!
        val order = StudyWorkspace.orderedReading(listOf(old, new))
        assertEquals(listOf("Chapter 2", "Chapter 1"), order.map { it.title })
        val done = StudyWorkspace.finishReading(listOf(old, new), old.id)
        assertTrue(done.first { it.id == old.id }.done)
        assertEquals(
            listOf("Chapter 2", "Chapter 1"),
            StudyWorkspace.orderedReading(done).map { it.title }
        )
        assertNull(StudyWorkspace.createReadingItem("   ", "", "", 3L))
    }

    @Test
    fun `the recall totals count notes, items and both grades`() {
        val state = StudyWorkspace.State(
            recallResults = listOf(
                StudyWorkspace.RecallResult("n1", 0, "good", 1L),
                StudyWorkspace.RecallResult("n1", 1, "again", 2L),
                StudyWorkspace.RecallResult("n2", 0, "good", 3L)
            )
        )
        val overview = StudyWorkspace.recallOverview(state)
        assertEquals(2, overview.notes)
        assertEquals(3, overview.items)
        assertEquals(2, overview.good)
        assertEquals(1, overview.again)
        assertEquals(StudyWorkspace.RecallOverview(0, 0, 0, 0), StudyWorkspace.recallOverview(StudyWorkspace.State()))
    }

    @Test
    fun `the vocabulary forecast is empty with no words and counts due words`() {
        val empty = StudyWorkspace.vocabRetention(emptyList(), "2026-12-09")
        assertEquals(0, empty.total)
        assertEquals(0, empty.due)
        val words = listOf(
            StudyWorkspace.VocabWord(id = "v1", term = "Mitosis", due = "2026-12-01", reviews = 2),
            StudyWorkspace.VocabWord(id = "v2", term = "Meiosis", due = "2026-12-20", reviews = 2),
            StudyWorkspace.VocabWord(id = "v3", term = "Enzyme")
        )
        val forecast = StudyWorkspace.vocabRetention(words, "2026-12-09")
        assertEquals(3, forecast.total)
        assertEquals(2, forecast.due)
        assertEquals(1, forecast.scheduled)
        assertEquals(1, forecast.fresh)
    }

    @Test
    fun `normalize drops an empty row and caps the lists`() {
        val blank = StudyWorkspace.Bookmark(id = "", path = "", note = "")
        val rows = (1..(StudyWorkspace.MAX_BOOKMARKS + 20)).map { index ->
            StudyWorkspace.Bookmark(id = "b$index", path = "Notes/$index.md", createdAt = index.toLong())
        }
        val clean = StudyWorkspace.normalize(
            StudyWorkspace.State(
                bookmarks = rows + blank,
                reading = listOf(StudyWorkspace.ReadingItem(id = "", title = "  ")),
                citations = listOf(StudyWorkspace.Citation(id = "c1", path = "  "))
            )
        )
        assertEquals(StudyWorkspace.MAX_BOOKMARKS, clean.bookmarks.size)
        assertTrue(clean.bookmarks.none { it.id.isBlank() })
        assertTrue(clean.reading.isEmpty())
        assertTrue(clean.citations.isEmpty())
    }
}

private class FakeDao : StudyWorkspaceDao {
    private val row = MutableStateFlow<StudyWorkspaceEntity?>(null)

    override fun observe(): Flow<StudyWorkspaceEntity?> = row

    override suspend fun load(): StudyWorkspaceEntity? = row.value

    override suspend fun save(row: StudyWorkspaceEntity) {
        this.row.value = row
    }
}
