package com.mcq_tracker.data

import android.content.Context
import com.mcq_tracker.domain.CardSync
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The three addresses the two syncs need. Preferences only: no schema change. */
class SyncStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mcq-sync", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val addresses: StateFlow<Addresses> = state.asStateFlow()

    data class Addresses(
        val ankiUrl: String = CardSync.DEFAULT_URL,
        val couchUrl: String = "http://127.0.0.1:5984",
        val couchDb: String = "mcq-tracker"
    )

    fun save(next: Addresses) {
        val clean = clean(next)
        prefs.edit()
            .putString(KEY_ANKI, clean.ankiUrl)
            .putString(KEY_COUCH, clean.couchUrl)
            .putString(KEY_DB, clean.couchDb)
            .apply()
        state.value = clean
    }

    private fun read(): Addresses = clean(
        Addresses(
            ankiUrl = prefs.getString(KEY_ANKI, null).orEmpty(),
            couchUrl = prefs.getString(KEY_COUCH, null).orEmpty(),
            couchDb = prefs.getString(KEY_DB, null).orEmpty()
        )
    )

    companion object {
        private const val KEY_ANKI = "ankiUrl"
        private const val KEY_COUCH = "couchUrl"
        private const val KEY_DB = "couchDb"

        /**
         * A blank address falls back to the default, a trailing slash is dropped so
         * one path cannot become `//`, and the database name is cut to a plain name.
         */
        fun clean(next: Addresses): Addresses = Addresses(
            ankiUrl = next.ankiUrl.trim().ifEmpty { CardSync.DEFAULT_URL }.trimEnd('/'),
            couchUrl = next.couchUrl.trim().ifEmpty { "http://127.0.0.1:5984" }.trimEnd('/'),
            couchDb = next.couchDb.trim()
                .replace(Regex("[^A-Za-z0-9_.\\-]"), "-")
                .ifEmpty { "mcq-tracker" }
                .take(60)
        )
    }
}
