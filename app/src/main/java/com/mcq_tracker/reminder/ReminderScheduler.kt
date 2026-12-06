package com.mcq_tracker.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.mcq_tracker.data.AppContainer
import com.mcq_tracker.domain.Reminder
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Schedules the once-a-day reminder with AlarmManager, and cancels it when the
 * reminder is off. `setAndAllowWhileIdle` is deliberately inexact: Android 12
 * exact alarms need a separate permission, and the plugin's own rule is only
 * "from HH:00", not at an exact second. Doze may defer the alarm; the boot
 * receiver re-arms it after a restart, the time-set receiver after a clock
 * change, and the app re-arms it whenever the reminder settings change.
 */
object ReminderScheduler {
    private const val REQUEST_CODE = 4107
    const val ACTION_REMIND = "com.mcq_tracker.reminder.REMIND"

    fun schedule(
        context: Context,
        reminder: Reminder.Model = AppContainer.settings(context).settings.value.reminder,
        now: LocalDateTime = LocalDateTime.now()
    ) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(context)
        manager.cancel(pending)
        if (!reminder.enabled || !reminder.osNotifications) return
        ReminderNotifications.ensureChannel(context)
        val at = Reminder.nextTrigger(reminder.hour, now)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    fun cancel(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.cancel(pendingIntent(context))
    }

    private fun pendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
