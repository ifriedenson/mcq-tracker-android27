package com.mcq_tracker.data

import android.content.Context

/**
 * Keeps the graded attempts whose Room write threw, so the next app start or the
 * next successful write can insert them. Preferences, not a table: the queue
 * holds at most [com.mcq_tracker.domain.PendingAttempts.MAX] rows and needs no
 * schema change.
 */
class PendingAttemptStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mcq-pending-attempts", Context.MODE_PRIVATE)

    fun load(): String? = prefs.getString(KEY, null)

    /** Written right after a failed write, so commit synchronously. */
    fun save(encoded: String) {
        prefs.edit().putString(KEY, encoded).commit()
    }

    fun clear() {
        prefs.edit().remove(KEY).commit()
    }

    private companion object {
        const val KEY = "rows"
    }
}
