package com.mcq_tracker

import com.mcq_tracker.domain.Attendance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class AttendanceTest {
    private val now = LocalDateTime.of(2026, 12, 6, 12, 0)
    private val today = "2026-12-06"

    private fun event(
        uid: String,
        summary: String,
        end: LocalDateTime = LocalDateTime.of(2026, 12, 6, 11, 0),
        date: String = today,
        course: String = "",
        readingWeek: Boolean = false,
        exam: Boolean = false
    ) = Attendance.ClassEvent(
        uid = uid,
        summary = summary,
        course = course,
        dateKey = date,
        end = end,
        termReadingWeek = readingWeek,
        isExam = exam
    )

    private fun prompt(
        events: List<Attendance.ClassEvent>,
        lectures: List<Attendance.Lecture> = emptyList(),
        absences: List<Attendance.Absence> = emptyList(),
        calendar: Boolean = true,
        setting: Boolean = true
    ) = Attendance.prompt(now, events, lectures, absences, calendar, setting)

    @Test
    fun `the prompt is off without the calendar or the after-class setting`() {
        val events = listOf(event("CAL-1", "Biology"))
        assertTrue(prompt(events).isNotEmpty())
        assertTrue(prompt(events, calendar = false).isEmpty())
        assertTrue(prompt(events, setting = false).isEmpty())
    }

    @Test
    fun `only today's ended ordinary classes are listed`() {
        val events = listOf(
            event("CAL-1", "Biology"),
            event("CAL-2", "Chemistry", end = LocalDateTime.of(2026, 12, 6, 12, 1)),
            event("CAL-3", "History", date = "2026-12-05"),
            event("CAL-4", "Math", readingWeek = true),
            event("CAL-5", "Physics", exam = true),
            event("CAL-6", "English", end = LocalDateTime.of(2026, 12, 6, 10, 0))
        )
        val rows = prompt(events)
        assertEquals(listOf("CAL-1", "CAL-6"), rows.map { it.event.uid })
        assertEquals(listOf("Biology", "English"), rows.map { it.title })
    }

    @Test
    fun `rows already logged as a lecture or absence are skipped`() {
        val events = listOf(event("CAL-1", "Biology"), event("CAL-2", "Chemistry"))
        val id1 = Attendance.rowId(events[0], today)
        val id2 = Attendance.rowId(events[1], today)
        val rows = prompt(
            events,
            lectures = listOf(Attendance.Lecture(id1)),
            absences = listOf(Attendance.Absence(id = Attendance.absenceId(id2)))
        )
        assertTrue(rows.isEmpty())
    }

    @Test
    fun `at most five rows are shown`() {
        val events = (1..8).map { event("CAL-$it", "Class $it") }
        assertEquals(5, prompt(events).size)
    }

    @Test
    fun `the id is the plugin hash of uid and date`() {
        val row = event("CAL-1", "Biology")
        assertEquals("calendar-dpaimg", Attendance.rowId(row, today))
        assertEquals("6zezu3", Attendance.hashString("Class 1|2026-12-06"))
        val noUid = event("", "Class 1")
        assertEquals("calendar-6zezu3", Attendance.rowId(noUid, today))
        assertEquals("calendar-dpaimg-absence", Attendance.absenceId("calendar-dpaimg"))
    }

    @Test
    fun `course falls back to the cleaned class title then the summary`() {
        assertEquals("CHEM 101", Attendance.courseFor(event("CAL-1", "Chemistry", course = "CHEM 101")))
        assertEquals("Matematyka", Attendance.courseFor(event("CAL-2", "Matematyka (WYK)")))
        assertEquals("Biology", Attendance.courseFor(event("CAL-3", "  Biology  ")))
        assertEquals("", Attendance.courseFor(event("CAL-4", "   ")))
        assertEquals("Biology", Attendance.cleanSubjectTitle("Exam: Biology"))
        assertEquals("Biology", Attendance.cleanSubjectTitle("Biology"))
    }

    @Test
    fun `attended replaces the lecture and clears an old absence`() {
        val row = event("CAL-1", "Biology")
        val id = Attendance.rowId(row, today)
        val (lectures, absences) = Attendance.apply(
            row,
            today,
            attended = true,
            existingLectures = listOf(
                Attendance.Lecture(id, "Old", today),
                Attendance.Lecture("other", "Chemistry", today)
            ),
            existingAbsences = listOf(Attendance.Absence(Attendance.absenceId(id), "Biology", today))
        )
        assertEquals(listOf("other", id), lectures.map { it.id })
        assertEquals("Biology", lectures.last().course)
        assertEquals("Biology", lectures.last().title)
        assertTrue(absences.isEmpty())
    }

    @Test
    fun `absent replaces the absence and clears an old lecture`() {
        val row = event("CAL-1", "Biology", course = "BIO 1")
        val id = Attendance.rowId(row, today)
        val (lectures, absences) = Attendance.apply(
            row,
            today,
            attended = false,
            existingLectures = listOf(Attendance.Lecture(id, "BIO 1", today)),
            existingAbsences = listOf(Attendance.Absence(Attendance.absenceId(id), "BIO 1", today))
        )
        assertTrue(lectures.isEmpty())
        assertEquals(listOf(Attendance.absenceId(id)), absences.map { it.id })
        assertEquals("BIO 1", absences.single().subject)
        assertEquals("Calendar class", absences.single().reason)
        assertFalse(absences.single().id == id)
    }
}
