package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity
import java.time.LocalDateTime

/**
 * Port of `src/reminder.js`: a local once-a-day study nudge.
 *
 * The plugin has no scheduler of its own; it checks this state from Today and
 * its status bar every minute. Android keeps the same decision function and
 * adds the platform delivery the user asked for: an AlarmManager alarm at the
 * configured hour, a notification channel and a boot receiver. The in-app card
 * still appears whenever the plugin's rule says it should, even after the
 * notification has been sent for the day.
 */
object Reminder {
    const val DEFAULT_HOUR = 9
    const val MAX_BODY = 180
    const val NOTIFICATION_TITLE = "MCQ Tracker"
    const val NOTIFICATION_TAG = "mcq-reminder"
    const val CHANNEL_ID = "mcq-reminder"
    const val CHANNEL_NAME = "Study reminder"

    data class Model(
        val enabled: Boolean = false,
        val osNotifications: Boolean = false,
        val hour: Int = DEFAULT_HOUR,
        val lastShown: String = "",
        val dismissed: String = ""
    )

    data class Counts(
        val due: Int = 0,
        val fresh: Int = 0,
        val daily: Boolean = false
    )

    data class Info(
        val enabled: Boolean,
        val osNotifications: Boolean,
        val visible: Boolean,
        val freshNudge: Boolean,
        val text: String,
        val today: String,
        val counts: Counts,
        val hour: Int,
        val dismissed: Boolean
    )

    fun normalize(model: Model): Model = Model(
        enabled = model.enabled,
        osNotifications = model.osNotifications,
        hour = model.hour.coerceIn(0, 23),
        lastShown = dayKey(model.lastShown),
        dismissed = dayKey(model.dismissed)
    )

    /** `reminderText`: due first, then new, then the daily quiz, exactly one line. */
    fun text(counts: Counts): String {
        val due = counts.due.coerceAtLeast(0)
        val fresh = counts.fresh.coerceAtLeast(0)
        if (due > 0) return "$due question${if (due == 1) "" else "s"} due today"
        if (fresh > 0) return "$fresh new question${if (fresh == 1) "" else "s"} ready"
        if (counts.daily) return "Today's daily quiz is ready"
        return ""
    }

    /**
     * `reminderState`: visible after the configured hour until the day is
     * dismissed. `lastShown` only controls [Info.freshNudge], the one-time OS
     * delivery, not the card.
     */
    fun info(model: Model, counts: Counts, now: LocalDateTime): Info {
        val cfg = normalize(model)
        val today = now.toLocalDate().toString()
        val text = text(counts)
        val visible = cfg.enabled && text.isNotEmpty() && now.hour >= cfg.hour && cfg.dismissed != today
        return Info(
            enabled = cfg.enabled,
            osNotifications = cfg.osNotifications,
            visible = visible,
            freshNudge = visible && cfg.lastShown != today,
            text = text,
            today = today,
            counts = counts,
            hour = cfg.hour,
            dismissed = cfg.dismissed == today
        )
    }

    fun markShown(model: Model, now: LocalDateTime = LocalDateTime.now()): Model =
        normalize(model).copy(lastShown = now.toLocalDate().toString())

    fun dismiss(model: Model, now: LocalDateTime = LocalDateTime.now()): Model {
        val today = now.toLocalDate().toString()
        return normalize(model).copy(lastShown = today, dismissed = today)
    }

    /** Today's question counts, filtered to the same studyable rows the plugin uses. */
    fun counts(
        questions: List<QuestionEntity>,
        daily: DailyQuiz.Model,
        today: String
    ): Counts {
        val day = dayKey(today)
        return Counts(
            due = QuestionQueue.dueCount(questions, day),
            fresh = QuestionQueue.newCount(questions, day),
            daily = daily.enabled && !DailyQuiz.done(daily, day)
        )
    }

    /**
     * The next local `HH:00` strictly after now. Android cannot run a
     * plugin-style render interval while the app is closed, so this is the alarm
     * time the scheduler uses. The alarm is inexact (`setAndAllowWhileIdle`) so it
     * needs no exact-alarm permission and may arrive after the hour.
     */
    fun nextTrigger(hour: Int, now: LocalDateTime = LocalDateTime.now()): LocalDateTime {
        val at = now.toLocalDate().atTime(hour.coerceIn(0, 23), 0)
        return if (at.isAfter(now)) at else at.plusDays(1)
    }

    /** The notification body cap in `os-notifications.js:clampBody`. */
    fun clampBody(value: String): String {
        val body = value.trim()
        if (body.length <= MAX_BODY) return body
        return body.take(MAX_BODY - 1).trimEnd() + "…"
    }

    private fun dayKey(value: String): String {
        val text = value.trim().take(10)
        return if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(text)) text else ""
    }
}
