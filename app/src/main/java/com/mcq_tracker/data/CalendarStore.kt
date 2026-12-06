package com.mcq_tracker.data

import android.content.Context
import com.mcq_tracker.domain.ReviewCalendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The review calendar's own settings: estimates, week start and its toggles. */
class CalendarStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mcq-calendar", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: StateFlow<ReviewCalendar.Settings> = state.asStateFlow()

    fun save(next: ReviewCalendar.Settings) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, next.enabled)
            .putFloat(KEY_NOTE_MINUTES, next.noteMinutes.toFloat())
            .putFloat(KEY_CARD_MINUTES, next.cardMinutes.toFloat())
            .putBoolean(KEY_SHOW_CARDS, next.showCards)
            .putBoolean(KEY_DETECT, next.detectMainNote)
            .putString(KEY_WEEK_START, next.weekStartsOn)
            .apply()
        state.value = next
    }

    private fun read(): ReviewCalendar.Settings = ReviewCalendar.settings(
        enabled = prefs.getBoolean(KEY_ENABLED, true),
        noteMinutes = prefs.getFloat(KEY_NOTE_MINUTES, 2f).toDouble(),
        cardMinutes = prefs.getFloat(KEY_CARD_MINUTES, 1f).toDouble(),
        showCards = prefs.getBoolean(KEY_SHOW_CARDS, true),
        detectMainNote = prefs.getBoolean(KEY_DETECT, true),
        weekStartsOn = prefs.getString(KEY_WEEK_START, null)
    )

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_NOTE_MINUTES = "noteMinutes"
        const val KEY_CARD_MINUTES = "cardMinutes"
        const val KEY_SHOW_CARDS = "showCards"
        const val KEY_DETECT = "detectMainNote"
        const val KEY_WEEK_START = "weekStartsOn"
    }
}
