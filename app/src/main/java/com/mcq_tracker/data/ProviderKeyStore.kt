package com.mcq_tracker.data

import android.content.Context

/**
 * One API key per provider preset, kept on the device.
 *
 * The build is offline and the project has no encrypted-preferences dependency,
 * so this is a plain `SharedPreferences` file in the app's private storage. It is
 * not encrypted at rest: the settings card says so, a key is never logged, never
 * put in an export file and never shown again after it is saved.
 */
class ProviderKeyStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mcq-provider-keys", Context.MODE_PRIVATE)

    /** Trims the value, drops control characters, and caps the length. Returns what was stored. */
    fun save(presetId: String, key: String): String {
        val clean = normalize(key)
        if (presetId.isBlank()) return ""
        if (clean.isEmpty()) {
            prefs.edit().remove(presetId).apply()
            return ""
        }
        prefs.edit().putString(presetId, clean).apply()
        return clean
    }

    fun key(presetId: String): String =
        if (presetId.isBlank()) "" else prefs.getString(presetId, null).orEmpty().trim()

    fun has(presetId: String): Boolean = key(presetId).isNotEmpty()

    fun savedIds(): Set<String> = prefs.all.keys.toSet()

    fun clear(presetId: String) {
        if (presetId.isNotBlank()) prefs.edit().remove(presetId).apply()
    }

    fun normalize(value: String): String = clean(value)

    companion object {
        const val MAX_KEY = 400

        /** Same cleaning the store applies, so a test can check it without a Context. */
        fun clean(value: String): String =
            value.replace(Regex("[\\u0000-\\u001f]"), "").replace(Regex("\\s+"), "").trim().take(MAX_KEY)
    }
}
