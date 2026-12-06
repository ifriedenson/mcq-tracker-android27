package com.mcq_tracker.domain

/**
 * Record encoding for the list-shaped properties Room stores in a single column
 * (choices, matching pairs, history rows).
 *
 * A note's text may contain anything, so the separators are control characters
 * and are stripped from the values before they are written.
 */
object Codec {
    private const val FIELD = '\u0001'
    private const val RECORD = '\u0002'

    fun pack(rows: List<List<String>>): String =
        rows.joinToString(RECORD.toString()) { row ->
            row.joinToString(FIELD.toString()) { clean(it) }
        }

    fun unpack(value: String): List<List<String>> {
        if (value.isBlank()) return emptyList()
        return value.split(RECORD).map { record -> record.split(FIELD) }
    }

    private fun clean(value: String): String =
        value.replace(FIELD.toString(), " ").replace(RECORD.toString(), " ")
}
