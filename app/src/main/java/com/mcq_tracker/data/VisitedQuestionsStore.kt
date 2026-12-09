package com.mcq_tracker.data

import android.content.Context

/**
 * The questions the user has opened in this app, so the practice question menu
 * can list the visited paths only, like `practice-tools.js` does. Preferences,
 * not a table: it is a small id set, caps at [MAX], and needs no schema change.
 *
 * The ids are stored as one newline-separated string, because a preferences
 * string set does not keep the order and the cap has to drop the oldest id.
 */
class VisitedQuestionsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mcq-visited-questions", Context.MODE_PRIVATE)

    fun load(): Set<String> = ids().toSet()

    /** Newest last, so the cap drops the oldest id first. */
    fun add(id: String) {
        if (id.isBlank()) return
        val current = ids().toMutableList()
        if (current.contains(id)) return
        current.add(id)
        val trimmed = if (current.size > MAX) current.subList(current.size - MAX, current.size).toList() else current
        prefs.edit().putString(KEY, trimmed.joinToString(SEPARATOR)).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY).apply()
    }

    private fun ids(): List<String> =
        prefs.getString(KEY, null)?.split(SEPARATOR)?.filter { it.isNotBlank() }.orEmpty()

    companion object {
        const val MAX = 300
        private const val KEY = "ids"
        private const val SEPARATOR = "\n"
    }
}
