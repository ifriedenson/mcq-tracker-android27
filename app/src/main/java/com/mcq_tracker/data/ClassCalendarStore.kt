package com.mcq_tracker.data

import android.content.Context
import com.mcq_tracker.domain.ClassCalendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The class calendar the user owns: the term, the class days, the period length
 * and the holidays. Preferences, so there is no schema change and no school feed.
 */
class ClassCalendarStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mcq-class-calendar", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: StateFlow<ClassCalendar.Settings> = state.asStateFlow()

    fun save(next: ClassCalendar.Settings) {
        val value = next.copy(
            days = ClassCalendar.parseDays(ClassCalendar.encodeDays(next.days)),
            holidays = ClassCalendar.parseHolidays(ClassCalendar.encodeHolidays(next.holidays)),
            minutes = next.minutes.coerceIn(5, 600)
        )
        prefs.edit()
            .putBoolean(KEY_ENABLED, value.enabled)
            .putString(KEY_COURSE, value.course)
            .putString(KEY_TERM_START, value.termStart)
            .putString(KEY_TERM_END, value.termEnd)
            .putString(KEY_DAYS, ClassCalendar.encodeDays(value.days))
            .putInt(KEY_MINUTES, value.minutes)
            .putString(KEY_HOLIDAYS, ClassCalendar.encodeHolidays(value.holidays))
            .apply()
        state.value = value
    }

    private fun read(): ClassCalendar.Settings = ClassCalendar.Settings(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        course = prefs.getString(KEY_COURSE, "").orEmpty(),
        termStart = prefs.getString(KEY_TERM_START, "").orEmpty(),
        termEnd = prefs.getString(KEY_TERM_END, "").orEmpty(),
        days = ClassCalendar.parseDays(prefs.getString(KEY_DAYS, "").orEmpty()),
        minutes = prefs.getInt(KEY_MINUTES, 60).coerceIn(5, 600),
        holidays = ClassCalendar.parseHolidays(prefs.getString(KEY_HOLIDAYS, "").orEmpty())
    )

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_COURSE = "course"
        const val KEY_TERM_START = "termStart"
        const val KEY_TERM_END = "termEnd"
        const val KEY_DAYS = "days"
        const val KEY_MINUTES = "minutes"
        const val KEY_HOLIDAYS = "holidays"
    }
}
