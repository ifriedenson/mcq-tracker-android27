package com.mcq_tracker.data

import android.content.Context
import com.mcq_tracker.domain.AppSettings
import com.mcq_tracker.domain.ModulePresets
import com.mcq_tracker.domain.Reminder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Settings survive restarts and are read by the engine on every session. */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mcq-settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: StateFlow<AppSettings> = state.asStateFlow()

    fun save(next: AppSettings) {
        val editor = prefs.edit()
        // One stable key per module, so a preset and a single switch write the same places.
        for ((id, value) in ModulePresets.storedValues(next.modules)) {
            editor.putBoolean(ModulePresets.storedKey(id), value)
        }
        editor
            .putString(KEY_INTERVALS, next.intervals.joinToString(","))
            .putString(KEY_LABELS, next.confidenceLabels.joinToString(","))
            .putInt(KEY_CAP, next.dailyCap)
            .putInt(KEY_TARGET, next.targetSeconds)
            .putInt(KEY_GOAL, next.dailyGoalMinutes)
            .putString(KEY_COURSE, next.lastCourse)
            .putBoolean(KEY_REMINDER_ENABLED, next.reminder.enabled)
            .putBoolean(KEY_REMINDER_OS, next.reminder.osNotifications)
            .putInt(KEY_REMINDER_HOUR, next.reminder.hour)
            .putString(KEY_REMINDER_LAST, next.reminder.lastShown)
            .putString(KEY_REMINDER_DISMISSED, next.reminder.dismissed)
            .apply()
        state.value = next
    }

    /** One module switch, saved without touching the rest of the settings. */
    fun saveModule(id: String, enabled: Boolean) {
        prefs.edit().putBoolean(ModulePresets.storedKey(id), enabled).apply()
        state.value = state.value.copy(modules = ModulePresets.with(state.value.modules, id, enabled))
    }

    fun reset(): AppSettings {
        val defaults = AppSettings()
        prefs.edit().clear().apply()
        state.value = defaults
        return defaults
    }

    private fun read(): AppSettings = AppSettings.fromStored(
        intervals = prefs.getString(KEY_INTERVALS, null),
        labels = prefs.getString(KEY_LABELS, null),
        cap = prefs.getInt(KEY_CAP, 0),
        target = prefs.getInt(KEY_TARGET, 0),
        goal = prefs.getInt(KEY_GOAL, com.mcq_tracker.domain.StudyLog.DEFAULT_GOAL_MINUTES),
        lastCourse = prefs.getString(KEY_COURSE, null),
        reminder = Reminder.Model(
            enabled = prefs.getBoolean(KEY_REMINDER_ENABLED, false),
            osNotifications = prefs.getBoolean(KEY_REMINDER_OS, false),
            hour = prefs.getInt(KEY_REMINDER_HOUR, Reminder.DEFAULT_HOUR),
            lastShown = prefs.getString(KEY_REMINDER_LAST, "").orEmpty(),
            dismissed = prefs.getString(KEY_REMINDER_DISMISSED, "").orEmpty()
        ),
        modules = ModulePresets.fromStored(
            ModulePresets.IDS.associateWith { id ->
                val key = ModulePresets.storedKey(id)
                // A switch never written keeps the registry's default.
                if (prefs.contains(key)) prefs.getBoolean(key, false)
                else ModulePresets.on(ModulePresets.Flags(), id)
            }
        )
    )

    private companion object {
        const val KEY_INTERVALS = "intervals"
        const val KEY_LABELS = "confidenceLabels"
        const val KEY_CAP = "dailyCap"
        const val KEY_TARGET = "targetSeconds"
        const val KEY_GOAL = "dailyGoalMinutes"
        const val KEY_COURSE = "lastCourse"
        const val KEY_REMINDER_ENABLED = "reminderEnabled"
        const val KEY_REMINDER_OS = "reminderOsNotifications"
        const val KEY_REMINDER_HOUR = "reminderHour"
        const val KEY_REMINDER_LAST = "reminderLastShown"
        const val KEY_REMINDER_DISMISSED = "reminderDismissed"
    }
}

/** The one in-flight practice session, so a restart can pick it back up. */
class SessionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mcq-session", Context.MODE_PRIVATE)

    fun load(): String? = prefs.getString(KEY, null)

    /** Written from the UI thread and from `onCleared`, so commit synchronously. */
    fun save(packed: String) {
        prefs.edit().putString(KEY, packed).commit()
    }

    fun clear() {
        prefs.edit().remove(KEY).commit()
    }

    private companion object {
        const val KEY = "saved"
    }
}
