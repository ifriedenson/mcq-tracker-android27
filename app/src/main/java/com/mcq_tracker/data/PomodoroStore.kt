package com.mcq_tracker.data

import android.content.Context
import com.mcq_tracker.domain.Pomodoro
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Pomodoro lengths and auto-start rules, stored beside the other local settings. */
class PomodoroStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mcq-pomodoro", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: StateFlow<Pomodoro.Settings> = state.asStateFlow()

    fun save(next: Pomodoro.Settings) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, next.enabled)
            .putInt(KEY_WORK, next.workMinutes)
            .putInt(KEY_SHORT, next.shortBreakMinutes)
            .putInt(KEY_LONG, next.longBreakMinutes)
            .putInt(KEY_EVERY, next.longBreakEvery)
            .putBoolean(KEY_AUTO_BREAKS, next.autoStartBreaks)
            .putBoolean(KEY_AUTO_WORK, next.autoStartWork)
            .putBoolean(KEY_SOUND, next.soundEnabled)
            .apply()
        state.value = next
    }

    private fun read(): Pomodoro.Settings = Pomodoro.settings(
        enabled = prefs.getBoolean(KEY_ENABLED, true),
        workMinutes = prefs.getInt(KEY_WORK, 25),
        shortBreakMinutes = prefs.getInt(KEY_SHORT, 5),
        longBreakMinutes = prefs.getInt(KEY_LONG, 15),
        longBreakEvery = prefs.getInt(KEY_EVERY, 4),
        autoStartBreaks = prefs.getBoolean(KEY_AUTO_BREAKS, false),
        autoStartWork = prefs.getBoolean(KEY_AUTO_WORK, false),
        soundEnabled = prefs.getBoolean(KEY_SOUND, true)
    )

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_WORK = "workMinutes"
        const val KEY_SHORT = "shortBreakMinutes"
        const val KEY_LONG = "longBreakMinutes"
        const val KEY_EVERY = "longBreakEvery"
        const val KEY_AUTO_BREAKS = "autoStartBreaks"
        const val KEY_AUTO_WORK = "autoStartWork"
        const val KEY_SOUND = "soundEnabled"
    }
}
