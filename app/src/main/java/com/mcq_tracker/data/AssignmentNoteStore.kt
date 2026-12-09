package com.mcq_tracker.data

import android.content.Context

/**
 * Row #35: the note an assignment was imported from, kept as `id<TAB>uri` lines.
 * A URI lives beside the row instead of inside it, so the Room schema does not
 * change and an assignment without a note keeps its local-only behaviour.
 */
class AssignmentNoteStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mcq-assignment-notes", Context.MODE_PRIVATE)

    fun all(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (line in prefs.getString(KEY, "").orEmpty().split("\n")) {
            val id = line.substringBefore(TAB, "")
            val uri = line.substringAfter(TAB, "")
            if (id.isNotBlank() && uri.isNotBlank()) out[id] = uri
        }
        return out
    }

    fun uriFor(id: String): String = all()[id].orEmpty()

    fun put(id: String, uri: String) {
        if (id.isBlank() || uri.isBlank()) return
        val rows = all().toMutableMap()
        rows[id] = uri
        save(rows)
    }

    fun remove(id: String) {
        val rows = all().toMutableMap()
        if (rows.remove(id) != null) save(rows)
    }

    private fun save(rows: Map<String, String>) {
        val text = rows.entries.joinToString("\n") { "${it.key}$TAB${it.value}" }
        prefs.edit().putString(KEY, text).apply()
    }

    private companion object {
        const val KEY = "notes"
        const val TAB = "\t"
    }
}
