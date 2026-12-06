package com.mcq_tracker

import com.mcq_tracker.data.NoteReviewEntity
import com.mcq_tracker.domain.NoteReview
import com.mcq_tracker.importer.NoteReviewParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteReviewTest {
    private fun note(
        path: String,
        title: String = path,
        due: String? = "2026-12-06",
        attempts: Int = 0,
        priority: String = "normal",
        minutes: Double = 2.0,
        studyStatus: String = "active",
        knownUntil: String? = null,
        excluded: Boolean = false
    ) = NoteReviewEntity(
        path = path,
        title = title,
        due = due,
        attempts = attempts,
        priority = priority,
        minutes = minutes,
        studyStatus = studyStatus,
        knownUntil = knownUntil,
        excluded = excluded
    )

    @Test
    fun `parses a marked note and ignores question and card notes`() {
        val text = """
            ---
            title: Cell membrane
            note_review: true
            next_review: 2026-12-04
            note_review_priority: high
            attempts: 2
            time_spent_total: 360
            ---
            The membrane is a bilayer.
        """.trimIndent()
        val parsed = NoteReviewParser.parse("Biology/membrane.md", text)!!
        assertEquals("Cell membrane", parsed.title)
        assertEquals("2026-12-04", parsed.due)
        assertEquals("high", parsed.priority)
        assertEquals(3.0, parsed.minutes, 0.001)

        val question = "---\nquestion_id: Q1\nnote_review: true\n---\nbody"
        assertNull(NoteReviewParser.parse("Q1.md", question))
        val unmarked = "---\ntitle: Loose\n---\nbody"
        assertNull(NoteReviewParser.parse("Loose.md", unmarked))
        val flashcard = "---\ntype: flashcard\nnote_review: true\n---\nbody"
        assertNull(NoteReviewParser.parse("Card.md", flashcard))
    }

    @Test
    fun `estimate minutes uses the note's average with a floor and the fallback without attempts`() {
        assertEquals(2.0, NoteReview.estimateMinutes(0, 600), 0.001)
        assertEquals(3.0, NoteReview.estimateMinutes(2, 360), 0.001)
        assertEquals(0.25, NoteReview.estimateMinutes(10, 6), 0.001)
        assertEquals(30.0, NoteReview.estimateMinutes(1, 3600), 0.001)
    }

    @Test
    fun `a new note is due today, an old due date is overdue and a later one upcoming`() {
        val newNote = NoteReview.rowFromNote(note("new.md", due = null), "2026-12-06")
        assertEquals("2026-12-06", newNote.due)
        assertEquals("due", newNote.status)
        assertTrue(newNote.isNew)

        val overdue = NoteReview.rowFromNote(note("old.md", due = "2026-12-03", attempts = 1), "2026-12-06")
        assertEquals("overdue", overdue.status)
        assertEquals(3L, overdue.days)

        val upcoming = NoteReview.rowFromNote(note("later.md", due = "2026-12-09", attempts = 1), "2026-12-06")
        assertEquals("upcoming", upcoming.status)
    }

    @Test
    fun `filters split due, overdue and the upcoming window`() {
        val notes = listOf(
            note("overdue.md", due = "2026-12-01", attempts = 1),
            note("today.md", due = "2026-12-06"),
            note("soon.md", due = "2026-12-10", attempts = 1),
            note("later.md", due = "2026-12-30", attempts = 1)
        )
        val settings = NoteReview.settings(upcomingDays = 14)
        val all = NoteReview.build(notes, settings, "2026-12-06")
        assertEquals(listOf("overdue.md", "today.md", "soon.md"), all.rows.map { it.path })
        assertEquals(1, all.counts.overdue)
        assertEquals(1, all.counts.due)
        assertEquals(1, all.counts.upcoming)

        assertEquals(
            listOf("today.md"),
            NoteReview.build(notes, settings.copy(filter = "due"), "2026-12-06").rows.map { it.path }
        )
        assertEquals(
            listOf("overdue.md"),
            NoteReview.build(notes, settings.copy(filter = "overdue"), "2026-12-06").rows.map { it.path }
        )
        assertEquals(
            listOf("soon.md"),
            NoteReview.build(notes, settings.copy(filter = "upcoming"), "2026-12-06").rows.map { it.path }
        )
    }

    @Test
    fun `the default order is due date, then priority, then title`() {
        val rows = NoteReview.build(
            listOf(
                note("c.md", title = "C", due = "2026-12-02", attempts = 1, priority = "low"),
                note("b.md", title = "B", due = "2026-12-02", attempts = 1, priority = "high"),
                note("a.md", title = "A", due = "2026-12-01", attempts = 1)
            ),
            NoteReview.settings(),
            "2026-12-06"
        ).rows.map { it.path }
        assertEquals(listOf("a.md", "b.md", "c.md"), rows)
    }

    @Test
    fun `sort time is longest first and priority is high first`() {
        val notes = listOf(
            note("short.md", due = "2026-12-06", minutes = 1.0),
            note("long.md", due = "2026-12-08", minutes = 9.0),
            note("high.md", due = "2026-12-09", priority = "high", attempts = 1)
        )
        assertEquals(
            listOf("long.md", "high.md", "short.md"),
            NoteReview.build(notes, NoteReview.settings(sort = "time"), "2026-12-06").rows.map { it.path }
        )
        assertEquals(
            listOf("high.md", "short.md", "long.md"),
            NoteReview.build(notes, NoteReview.settings(sort = "priority"), "2026-12-06").rows.map { it.path }
        )
    }

    @Test
    fun `groups are labelled Overdue, Today and the due date with their minutes`() {
        val board = NoteReview.build(
            listOf(
                note("late.md", due = "2026-12-05", attempts = 1, minutes = 3.0),
                note("today.md", due = "2026-12-06", minutes = 2.0),
                note("later.md", due = "2026-12-09", attempts = 1, minutes = 4.0)
            ),
            NoteReview.settings(),
            "2026-12-06"
        )
        assertEquals(listOf("Overdue", "Today", "2026-12-09"), board.groups.map { it.label })
        assertEquals(3.0, board.groups[0].minutes, 0.001)
        assertEquals(9.0, board.minutes, 0.001)
    }

    @Test
    fun `the target adds the override, replaces it, and is clamped`() {
        val add = NoteReview.settings(overrideHours = 1, overrideMinutes = 30)
        assertEquals(100.0, NoteReview.timeTarget(10.0, add), 0.001)
        val replace = NoteReview.settings(overrideHours = 1, overrideMinutes = 30, overrideMode = "replace")
        assertEquals(90.0, NoteReview.timeTarget(10.0, replace), 0.001)
        val clamped = NoteReview.settings(overrideHours = 99, overrideMinutes = 99, upcomingDays = 200)
        assertEquals(24, clamped.overrideHours)
        assertEquals(59, clamped.overrideMinutes)
        assertEquals(90, clamped.upcomingDays)
        assertEquals("1 h 40 min", NoteReview.workloadLabel(100.0))
        assertEquals("2 h", NoteReview.workloadLabel(120.0))
        assertEquals("no work", NoteReview.workloadLabel(0.0))
        assertEquals("45 min", NoteReview.workloadLabel(45.0))
    }

    @Test
    fun `Known notes leave the list until they expire and removed notes never return`() {
        val today = "2026-12-06"
        assertFalse(NoteReview.isStudyable(note("known.md", studyStatus = "known", knownUntil = "2026-12-20"), today))
        assertTrue(NoteReview.isStudyable(note("known.md", studyStatus = "known", knownUntil = "2026-12-01"), today))
        assertFalse(NoteReview.isStudyable(note("gone.md", excluded = true), today))
        assertTrue(NoteReview.isStudyable(note("suspended.md", studyStatus = "suspended"), today).not())
    }

    @Test
    fun `grading reschedules with the ladder and keeps the history`() {
        val base = note("n.md", attempts = 0, due = "2026-12-06")
        val good = NoteReview.grade(base, "good", 30, "2026-12-06", listOf(1, 3, 7, 14))
        assertEquals(1, good.attempts)
        assertEquals(1, good.correctCount)
        assertEquals(1, good.streak)
        assertEquals(1, good.intervalDays)
        assertEquals("2026-12-07", good.due)
        assertEquals(30, good.timeSpentTotal)
        assertTrue(good.historyJson.contains("|correct|30|good|2|"))

        val again = NoteReview.grade(base, "again", 20, "2026-12-06", listOf(1, 3, 7))
        assertEquals(0, again.correctCount)
        assertEquals("2026-12-07", again.due)

        val easy = NoteReview.grade(
            base.copy(streak = 2, attempts = 2),
            "easy",
            0,
            "2026-12-06",
            listOf(1, 3, 7, 14)
        )
        assertEquals(3, easy.streak)
        assertEquals(7, easy.intervalDays)
        assertEquals("2026-12-13", easy.due)
    }

    @Test
    fun `postpone moves one day and clears the streak, remove hides but keeps the schedule`() {
        val note = note("n.md", attempts = 4, due = "2026-12-04").copy(streak = 3, historyJson = "row")
        val postponed = NoteReview.postpone(note, "2026-12-06")
        assertEquals("2026-12-07", postponed.due)
        assertEquals(0, postponed.streak)
        assertEquals(4, postponed.attempts)

        val removed = NoteReview.remove(note)
        assertTrue(removed.excluded)
        assertEquals("2026-12-04", removed.due)
        assertEquals("row", removed.historyJson)
    }

    @Test
    fun `adjacent path wraps in both directions`() {
        val rows = NoteReview.build(
            listOf(note("a.md"), note("b.md"), note("c.md")),
            NoteReview.settings(),
            "2026-12-06"
        ).rows
        assertEquals("b.md", NoteReview.adjacentPath(rows, "a.md", "next"))
        assertEquals("c.md", NoteReview.adjacentPath(rows, "a.md", "previous"))
        assertEquals("", NoteReview.adjacentPath(emptyList(), "a.md", "next"))
    }
}
