package com.mcq_tracker.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * AlarmManager forgets pending alarms across a reboot. Re-arm from the saved
 * settings on boot, after an update, and when the system clock or time zone
 * changes, so the next `HH:00` is always present.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> ReminderScheduler.schedule(context.applicationContext)
        }
    }
}
