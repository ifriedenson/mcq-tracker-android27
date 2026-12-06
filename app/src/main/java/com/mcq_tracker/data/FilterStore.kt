package com.mcq_tracker.data

import android.content.Context
import com.mcq_tracker.domain.FilterSet
import com.mcq_tracker.domain.Filters
import com.mcq_tracker.domain.SessionMode

/**
 * The working picker state, as the plugin keeps it in `settings.filters`,
 * `settings.moreSets`, `settings.mode` and `settings.activePreset`. Presets
 * themselves live in Room; this is the unsaved selection.
 */
class FilterStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mcq-filters", Context.MODE_PRIVATE)

    fun sets(): List<FilterSet> = Filters.decodeSets(prefs.getString(KEY_SETS, null))

    fun mode(): SessionMode =
        runCatching { SessionMode.parseOr(prefs.getString(KEY_MODE, SessionMode.SMART.name).orEmpty()) }
            .getOrDefault(SessionMode.SMART)

    fun activePreset(): String = prefs.getString(KEY_ACTIVE, "").orEmpty()

    fun save(sets: List<FilterSet>, mode: SessionMode, activePreset: String) {
        prefs.edit()
            .putString(KEY_SETS, Filters.encodeSets(sets))
            .putString(KEY_MODE, mode.name)
            .putString(KEY_ACTIVE, activePreset)
            .apply()
    }

    private companion object {
        const val KEY_SETS = "sets"
        const val KEY_MODE = "mode"
        const val KEY_ACTIVE = "activePreset"
    }
}
