package com.mcq_tracker.domain

/**
 * The practice settings the engine reads. Defaults are the plugin's
 * (`src/constants.js:64-69`): a 1, 3, 7, 21, 60 ladder, three confidence
 * labels and no due-queue cap.
 *
 * `targetSeconds` is the app's default for a question whose note has no
 * `target_seconds` property; the plugin only reads the per-note property.
 * It is documented as a small extension in docs/parity-gaps.md.
 */
data class AppSettings(
    val intervals: List<Int> = DEFAULT_INTERVALS,
    val confidenceLabels: List<String> = DEFAULT_LABELS,
    val dailyCap: Int = 0,
    val targetSeconds: Int = 0,
    val dailyGoalMinutes: Int = StudyLog.DEFAULT_GOAL_MINUTES,
    val lastCourse: String = "",
    val reminder: Reminder.Model = Reminder.Model(),
    /** The six module switches; a preset writes all six, a switch writes one. */
    val modules: ModulePresets.Flags = ModulePresets.Flags()
) {
    /** Exactly three labels are valid; anything else falls back to the defaults. */
    val labels: List<String> get() = if (confidenceLabels.size == 3) confidenceLabels else DEFAULT_LABELS

    /** A miss or an empty ladder still schedules from the shipped ladder. */
    val ladder: List<Int> get() = if (intervals.isEmpty()) DEFAULT_INTERVALS else intervals

    companion object {
        val DEFAULT_INTERVALS = listOf(1, 3, 7, 21, 60)
        val DEFAULT_LABELS = listOf("Guessing", "Probably Right", "Confident")

        /**
         * Values as they come back from storage. A missing or unreadable value
         * keeps its default rather than resetting the others.
         */
        fun fromStored(
            intervals: String?,
            labels: String?,
            cap: Int,
            target: Int,
            goal: Int = StudyLog.DEFAULT_GOAL_MINUTES,
            lastCourse: String? = null,
            reminder: Reminder.Model = Reminder.Model(),
            modules: ModulePresets.Flags = ModulePresets.Flags()
        ): AppSettings {
            val parsedIntervals = SettingsRules.parseIntervals(intervals.orEmpty()) ?: DEFAULT_INTERVALS
            val parsedLabels = SettingsRules.parseLabels(labels.orEmpty()) ?: DEFAULT_LABELS
            return AppSettings(
                intervals = parsedIntervals,
                confidenceLabels = parsedLabels,
                dailyCap = SettingsRules.clampCap(cap),
                targetSeconds = SettingsRules.clampTarget(target),
                dailyGoalMinutes = SettingsRules.clampGoal(goal),
                lastCourse = lastCourse.orEmpty().trim(),
                reminder = Reminder.normalize(reminder),
                modules = modules
            )
        }
    }
}

/**
 * Port of the settings field parsing in `src/settings-tab.js:285-293`
 * (intervals), `:500-511` (confidence labels) and `:325-334` (daily cap).
 */
object SettingsRules {
    /**
     * `v.split(",").map(parseInt).filter(n => n > 0)`; an empty result keeps the
     * old ladder, so a half-typed field never wipes it. Null means "keep".
     */
    fun parseIntervals(raw: String): List<Int>? {
        val nums = raw.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it > 0 }
        return if (nums.isEmpty()) null else nums
    }

    /** Three comma-separated labels, lowest to highest; anything else is rejected. */
    fun parseLabels(raw: String): List<String>? {
        val list = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        return if (list.size == 3) list else null
    }

    /** 0 means no cap; anything else is clamped to 0..500 like the plugin. */
    fun clampCap(value: Int): Int = value.coerceIn(0, 500)

    fun parseCap(raw: String): Int = clampCap(raw.trim().toIntOrNull() ?: 0)

    /** The app default target is a whole number of seconds, 0 meaning "none". */
    fun clampTarget(value: Int): Int = value.coerceIn(0, 3600)

    fun parseTarget(raw: String): Int = clampTarget(raw.trim().toIntOrNull() ?: 0)

    /** Minutes of focus and manual study per day; the plugin clamps to 5..480. */
    fun clampGoal(value: Int): Int = StudyLog.clampGoal(value)

    fun parseGoal(raw: String): Int = clampGoal(raw.trim().toIntOrNull() ?: StudyLog.DEFAULT_GOAL_MINUTES)
}
