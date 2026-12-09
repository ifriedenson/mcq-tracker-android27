package com.mcq_tracker

import com.mcq_tracker.domain.ClassCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassCalendarTest {
    private fun settings(
        start: String = "2026-01-05",
        end: String = "2026-01-30",
        days: List<String> = listOf("MONDAY", "WEDNESDAY"),
        holidays: List<String> = emptyList(),
        minutes: Int = 60,
        course: String = "Biology"
    ) = ClassCalendar.Settings(
        enabled = true,
        course = course,
        termStart = start,
        termEnd = end,
        days = days,
        minutes = minutes,
        holidays = holidays
    )

    @Test
    fun `a two-day term over four weeks gives eight sessions`() {
        val sessions = ClassCalendar.sessions(settings())
        assertEquals(8, sessions.size)
        assertEquals(listOf("2026-01-05", "2026-01-07", "2026-01-12"), sessions.take(3).map { it.date })
        assertTrue(sessions.all { it.minutes == 60 && it.course == "Biology" })
    }

    @Test
    fun `a holiday removes exactly one session`() {
        val withHoliday = ClassCalendar.sessions(settings(holidays = listOf("2026-01-07")))
        assertEquals(7, withHoliday.size)
        assertTrue(withHoliday.none { it.date == "2026-01-07" })
    }

    @Test
    fun `a term that ends before it starts gives none`() {
        assertEquals(0, ClassCalendar.sessions(settings(start = "2026-02-01", end = "2026-01-05")).size)
        assertNull(ClassCalendar.next(settings(start = "2026-02-01", end = "2026-01-05"), "2026-01-01"))
    }

    @Test
    fun `the session cap holds for a long term`() {
        val long = settings(start = "2026-01-05", end = "2026-12-31", days = listOf("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY"))
        assertEquals(ClassCalendar.MAX_SESSIONS, ClassCalendar.sessions(long).size)
    }

    @Test
    fun `the next session is the first one on or after today`() {
        assertEquals("2026-01-12", ClassCalendar.next(settings(), "2026-01-08")?.date)
        assertEquals("2026-01-05", ClassCalendar.next(settings(), "2026-01-01")?.date)
        assertNull(ClassCalendar.next(settings(), "2026-02-02"))
    }

    @Test
    fun `the overview counts the term and the weeks left`() {
        val overview = ClassCalendar.overview(settings(), "2026-01-12")
        assertEquals(8, overview.total)
        assertEquals(6, overview.remaining)
        assertEquals("2026-01-12", overview.next?.date)
        assertEquals(2, overview.weeksLeft)
        assertEquals("Biology", overview.course)
    }

    @Test
    fun `days and holidays round-trip through text`() {
        assertEquals(listOf("MONDAY", "FRIDAY"), ClassCalendar.parseDays("mon, friday"))
        assertEquals(listOf("2026-01-07"), ClassCalendar.parseHolidays("2026-01-07\n\nnot a date"))
        assertEquals("MONDAY,FRIDAY", ClassCalendar.encodeDays(listOf("MONDAY", "FRIDAY")))
    }

    @Test
    fun `an empty calendar gives no sessions`() {
        assertEquals(0, ClassCalendar.sessions(ClassCalendar.Settings()).size)
        assertEquals(0, ClassCalendar.sessions(settings(days = emptyList())).size)
    }
}
