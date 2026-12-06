package com.mcq_tracker.data

import android.content.Context
import com.mcq_tracker.domain.NoteReview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The review sidebar's sort, filter, upcoming window, estimates and target. */
class ReviewStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mcq-review", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: StateFlow<NoteReview.Settings> = state.asStateFlow()

    fun save(next: NoteReview.Settings) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, next.enabled)
            .putString(KEY_SORT, next.sort)
            .putString(KEY_FILTER, next.filter)
            .putInt(KEY_UPCOMING, next.upcomingDays)
            .putBoolean(KEY_ESTIMATES, next.showEstimates)
            .putInt(KEY_HOURS, next.overrideHours)
            .putInt(KEY_MINUTES, next.overrideMinutes)
            .putString(KEY_MODE, next.overrideMode)
            .putFloat(KEY_NOTE_MINUTES, next.noteMinutes.toFloat())
            .apply()
        state.value = next
    }

    private fun read(): NoteReview.Settings = NoteReview.settings(
        enabled = prefs.getBoolean(KEY_ENABLED, true),
        sort = prefs.getString(KEY_SORT, null),
        filter = prefs.getString(KEY_FILTER, null),
        upcomingDays = prefs.getInt(KEY_UPCOMING, 14),
        showEstimates = prefs.getBoolean(KEY_ESTIMATES, true),
        overrideHours = prefs.getInt(KEY_HOURS, 0),
        overrideMinutes = prefs.getInt(KEY_MINUTES, 0),
        overrideMode = prefs.getString(KEY_MODE, null),
        noteMinutes = prefs.getFloat(KEY_NOTE_MINUTES, 2f).toDouble()
    )

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_SORT = "sort"
        const val KEY_FILTER = "filter"
        const val KEY_UPCOMING = "upcomingDays"
        const val KEY_ESTIMATES = "estimates"
        const val KEY_HOURS = "overrideHours"
        const val KEY_MINUTES = "overrideMinutes"
        const val KEY_MODE = "overrideMode"
        const val KEY_NOTE_MINUTES = "noteMinutes"
    }
}
