package com.mcq_tracker.reminder

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mcq_tracker.MainActivity
import com.mcq_tracker.domain.Reminder

/**
 * The Android equivalent of `src/os-notifications.js`: one channel, the plugin's
 * `MCQ Tracker` title and body, and a tag so a second delivery replaces the
 * first instead of stacking. Permission is checked, never requested here.
 */
object ReminderNotifications {
    private const val NOTIFICATION_ID = 1107

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            Reminder.CHANNEL_ID,
            Reminder.CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "The once-a-day MCQ Tracker study reminder."
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun statusText(context: Context): String = when {
        !NotificationManagerCompat.from(context).areNotificationsEnabled() ->
            "Android notifications are blocked; the in-app reminder still works."
        NotificationManagerCompat.from(context).getNotificationChannel(Reminder.CHANNEL_ID)?.importance ==
            NotificationManager.IMPORTANCE_NONE ->
            "Android notifications are blocked; the in-app reminder still works."
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED ->
            "Android notifications need permission before the first one is shown."
        else -> "Android notifications are allowed."
    }

    /** Returns false when the platform refused the notification or nothing was due. */
    @SuppressLint("MissingPermission")
    fun show(context: Context, text: String): Boolean {
        val body = Reminder.clampBody(text)
        if (body.isEmpty() || !canPost(context)) return false
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, Reminder.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(Reminder.NOTIFICATION_TITLE)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(Reminder.NOTIFICATION_TAG, NOTIFICATION_ID, notification)
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
