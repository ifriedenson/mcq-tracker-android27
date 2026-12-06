package com.mcq_tracker.reminder

import android.content.Context
import com.mcq_tracker.data.AppContainer
import com.mcq_tracker.domain.Reminder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

/**
 * One delivery path for both the alarm receiver and an open app. It re-reads
 * the settings under a process lock, so the alarm and a visible Today screen
 * cannot both post the same day's notification.
 */
object ReminderNotifier {
    private val lock = Mutex()

    suspend fun deliver(context: Context, now: LocalDateTime = LocalDateTime.now()): Boolean =
        withContext(Dispatchers.IO) {
            lock.withLock {
                val appContext = context.applicationContext
                val store = AppContainer.settings(appContext)
                val settings = store.settings.value
                if (!settings.reminder.enabled || !settings.reminder.osNotifications) return@withLock false
                val repo = AppContainer.repository(appContext)
                val questions = repo.all()
                val daily = repo.dailyQuiz()
                val today = now.toLocalDate().toString()
                val counts = Reminder.counts(questions, daily, today)
                val info = Reminder.info(settings.reminder, counts, now)
                if (!info.visible || !info.freshNudge) return@withLock false
                if (!ReminderNotifications.show(appContext, info.text)) return@withLock false
                store.save(settings.copy(reminder = Reminder.markShown(settings.reminder, now)))
                true
            }
        }
}
