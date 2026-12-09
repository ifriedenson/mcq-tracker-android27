package com.mcq_tracker.domain

import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/**
 * Port of `src/settings-backup.js`: the practice settings as one JSON file that
 * can be saved, moved and restored on this phone.
 *
 * The keys are stable and readable, and every value goes back through
 * [AppSettings.fromStored], so a hand-edited or older file is clamped and a
 * missing value keeps its default instead of resetting everything. The daily
 * quiz ledger lives in the database and is not part of this file.
 */
object SettingsBackup {
    const val APP = "mcq-tracker-android"
    const val SCHEMA = 1
    const val FILE_PREFIX = "mcq-settings"

    data class Payload(val app: String, val schema: Int, val exportedAt: String, val settings: AppSettings)

    data class Result(val ok: Boolean, val payload: Payload? = null, val message: String = "") {
        val settings: AppSettings? get() = payload?.settings
    }

    fun fileName(date: String = LocalDate.now().toString()): String {
        val day = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(date.trim())) date.trim() else LocalDate.now().toString()
        return "$FILE_PREFIX-$day.json"
    }

    fun export(settings: AppSettings, date: String = LocalDate.now().toString()): String {
        val root = JSONObject()
        root.put("app", APP)
        root.put("schema", SCHEMA)
        root.put("exportedAt", date)
        root.put("intervals", JSONArray(settings.ladder))
        root.put("confidenceLabels", JSONArray(settings.labels))
        root.put("dailyCap", settings.dailyCap)
        root.put("targetSeconds", settings.targetSeconds)
        root.put("dailyGoalMinutes", settings.dailyGoalMinutes)
        root.put("lastCourse", settings.lastCourse)
        // The six module switches travel with the practice settings.
        val modules = JSONObject()
        for ((id, on) in ModulePresets.storedValues(settings.modules)) modules.put(id, on)
        // The two adaptive switches are part of the same state, so they travel too.
        modules.put("quickAdaptive", settings.modules.quickAdaptive)
        modules.put("cardsAdaptiveFrequency", settings.modules.cardsAdaptiveFrequency)
        root.put("modules", modules)
        val reminder = settings.reminder
        root.put(
            "reminder",
            JSONObject()
                .put("enabled", reminder.enabled)
                .put("osNotifications", reminder.osNotifications)
                .put("hour", reminder.hour)
                .put("lastShown", reminder.lastShown)
                .put("dismissed", reminder.dismissed)
        )
        return root.toString(2)
    }

    /** A backup from another app, a newer schema or junk text is refused with a reason. */
    fun parse(text: String): Result {
        if (text.isBlank()) return Result(false, message = "That file is empty.")
        val root = runCatching { JSONObject(text) }.getOrElse {
            return Result(false, message = "That file is not a settings backup. Choose a JSON file written by this app.")
        }
        val app = root.optString("app", "")
        if (app != APP) return Result(false, message = "That file was not written by MCQ Tracker.")
        val schema = root.optInt("schema", 0)
        if (schema < 1) return Result(false, message = "That settings backup has no schema number.")
        if (schema > SCHEMA) return Result(false, message = "That backup was written by a newer app version. Update the app first.")
        val reminder = root.optJSONObject("reminder")
        // An older file has no modules object, and then the registry's defaults apply.
        val modules = root.optJSONObject("modules")?.let { saved ->
            ModulePresets.fromStored(
                ModulePresets.IDS.associateWith { id ->
                    if (saved.has(id)) saved.optBoolean(id, false)
                    else ModulePresets.on(ModulePresets.Flags(), id)
                }
            ).copy(
                quickAdaptive = saved.optBoolean("quickAdaptive", false),
                cardsAdaptiveFrequency = saved.optBoolean("cardsAdaptiveFrequency", false)
            )
        } ?: ModulePresets.Flags()
        val settings = AppSettings.fromStored(
            intervals = root.optJSONArray("intervals")?.toCommaList(),
            labels = root.optJSONArray("confidenceLabels")?.toCommaList(),
            cap = root.optInt("dailyCap", 0),
            target = root.optInt("targetSeconds", 0),
            goal = root.optInt("dailyGoalMinutes", StudyLog.DEFAULT_GOAL_MINUTES),
            lastCourse = root.optString("lastCourse", ""),
            reminder = Reminder.Model(
                enabled = reminder?.optBoolean("enabled", false) ?: false,
                osNotifications = reminder?.optBoolean("osNotifications", false) ?: false,
                hour = reminder?.optInt("hour", Reminder.DEFAULT_HOUR) ?: Reminder.DEFAULT_HOUR,
                lastShown = reminder?.optString("lastShown", "").orEmpty(),
                dismissed = reminder?.optString("dismissed", "").orEmpty()
            ),
            modules = modules
        )
        return Result(
            ok = true,
            payload = Payload(app, schema, root.optString("exportedAt", ""), settings),
            message = "Settings restored."
        )
    }

    private fun JSONArray.toCommaList(): String =
        (0 until length()).joinToString(",") { index -> optString(index, "").trim() }
}
