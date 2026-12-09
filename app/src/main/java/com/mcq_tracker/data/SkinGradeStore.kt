package com.mcq_tracker.data

import android.content.Context

/**
 * The last skin grade recorded for an item, so a skin session leaves a trace the
 * next session can show. Preferences, not a table: it is a small id-to-grade map
 * and it needs no schema change.
 *
 * The card scheduler owns real scheduling; a skin started from the practice queue
 * has no card to schedule, so the grade is kept here instead of pretending the
 * scheduler ran.
 */
class SkinGradeStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mcq-skin-grades", Context.MODE_PRIVATE)

    fun grades(): Map<String, String> =
        prefs.all.mapNotNull { (key, value) -> (value as? String)?.let { key to it } }.toMap()

    fun record(itemId: String, grade: String) {
        if (itemId.isBlank() || grade.isBlank()) return
        prefs.edit().putString(itemId, grade).apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }
}
