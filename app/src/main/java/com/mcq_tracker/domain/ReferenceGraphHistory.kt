package com.mcq_tracker.domain

import com.mcq_tracker.domain.ReferenceGraphFolders.Entry

/**
 * Port of `src/graph-history.js`: bounded whole-list snapshots for undo/redo.
 * A new edit always drops the redo tail and the past is capped. The plugin keeps
 * this history for the session only; Android keeps one graph (the app has no
 * per-note graph), so the same bounded history is stored with that graph instead
 * of being recreated every time the Reference tab opens.
 */
object ReferenceGraphHistory {
    const val HISTORY_LIMIT = 50
    const val MAX_LIMIT = 200

    data class History(
        val past: List<List<Entry>> = emptyList(),
        val future: List<List<Entry>> = emptyList(),
        val limit: Int = HISTORY_LIMIT,
    )

    data class Step(
        val ok: Boolean,
        val history: History,
        val snapshot: List<Entry>? = null,
        val reason: String = "",
        val message: String = "",
    )

    data class Duplicate(
        val ok: Boolean,
        val entries: List<Entry> = emptyList(),
        val index: Int = -1,
        val reason: String = "",
        val message: String = "",
    )

    fun normalizeLimit(value: Int?): Int =
        ((value ?: HISTORY_LIMIT).coerceAtLeast(1)).coerceAtMost(MAX_LIMIT)

    fun normalize(history: History): History = History(
        past = history.past.map { it.toList() },
        future = history.future.map { it.toList() },
        limit = normalizeLimit(history.limit),
    )

    fun create(limit: Int = HISTORY_LIMIT): History = History(limit = normalizeLimit(limit))

    fun canUndo(history: History): Boolean = normalize(history).past.isNotEmpty()

    fun canRedo(history: History): Boolean = normalize(history).future.isNotEmpty()

    fun snapshot(entries: List<Entry>): List<Entry> = entries.toList()

    /** Record the state before a mutation; duplicate snapshots are not stacked twice. */
    fun record(history: History, snapshot: List<Entry>): History {
        val value = normalize(history)
        val rows = snapshot(snapshot)
        val past = if (value.past.lastOrNull() == rows) {
            value.past
        } else {
            (value.past + listOf(rows)).takeLast(value.limit)
        }
        return History(past, emptyList(), value.limit)
    }

    fun undo(history: History, current: List<Entry>): Step {
        val value = normalize(history)
        if (value.past.isEmpty()) {
            return Step(false, value, reason = "empty", message = "Nothing to undo.")
        }
        val taken = value.past.last()
        return Step(
            ok = true,
            snapshot = taken,
            history = History(
                past = value.past.dropLast(1),
                future = (value.future + listOf(snapshot(current))).takeLast(value.limit),
                limit = value.limit,
            ),
        )
    }

    fun redo(history: History, current: List<Entry>): Step {
        val value = normalize(history)
        if (value.future.isEmpty()) {
            return Step(false, value, reason = "empty", message = "Nothing to redo.")
        }
        val taken = value.future.last()
        return Step(
            ok = true,
            snapshot = taken,
            history = History(
                past = (value.past + listOf(snapshot(current))).takeLast(value.limit),
                future = value.future.dropLast(1),
                limit = value.limit,
            ),
        )
    }

    /** Copy one expression row and insert the copy directly below it. */
    fun duplicate(entries: List<Entry>, index: Int): Duplicate {
        if (index !in entries.indices) {
            return Duplicate(false, reason = "index", message = "There is no expression at that position.")
        }
        if (entries[index].isFolder) {
            return Duplicate(false, reason = "folder", message = "Folders cannot be duplicated.")
        }
        val next = entries.toMutableList()
        next.add(index + 1, entries[index].copy())
        return Duplicate(true, next, index + 1)
    }

    fun listSummary(entries: List<Entry>): String {
        val count = entries.count { !it.isFolder }
        return if (count == 1) "The list has 1 expression." else "The list has $count expressions."
    }

    fun message(action: String, entries: List<Entry>, index: Int? = null): String {
        val summary = listSummary(entries)
        return when (action) {
            "undo" -> "Undid the last expression change. $summary"
            "redo" -> "Redid the expression change. $summary"
            "duplicate" -> "Duplicated expression ${(index ?: 0) + 1}. $summary"
            "add" -> "Added an expression. $summary"
            "remove" -> "Removed expression ${(index ?: 0) + 1}. $summary"
            "folder" -> "Changed the folders. $summary"
            else -> "Expression list changed. $summary"
        }
    }
}
