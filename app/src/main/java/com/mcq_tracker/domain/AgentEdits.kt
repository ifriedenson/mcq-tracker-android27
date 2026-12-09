package com.mcq_tracker.domain

import org.json.JSONArray
import org.json.JSONObject

/**
 * Local port of `agent-edit-review.js`, `agent-edit-journal.js` and
 * `agent-write-guard.js`'s review rules.
 *
 * Android has no file snapshot to compare, so a change is the before/after text
 * of one local target. The same safe-heading rule and bounded journal apply.
 * `update_section` on a vault Markdown note remains unavailable.
 */
object AgentEdits {
    const val MAX_JOURNAL_RECORDS = 10
    const val MAX_CHANGES_PER_RECORD = 12
    const val MAX_CHANGE_CHARS = 65536
    const val MAX_DIFF_LINES = 80

    data class Change(
        val path: String,
        val before: String?,
        val after: String?
    ) {
        val status: String
            get() = when {
                before == null && after == null -> "unchanged"
                before == null -> "added"
                after == null -> "deleted"
                else -> "modified"
            }
    }

    data class DiffLine(val kind: String, val text: String, val oldNo: Int?, val newNo: Int?)

    data class Diff(val lines: List<DiffLine>, val added: Int, val removed: Int, val truncated: Boolean)

    data class Record(
        val id: String,
        val at: Long,
        val changes: List<Change>,
        val undone: Boolean = false
    )

    fun normalizeText(value: String?): String? = value?.replace("\r\n", "\n")?.replace("\r", "\n")

    fun diffPreview(before: String?, after: String?, maxLines: Int = MAX_DIFF_LINES): Diff {
        val oldText = normalizeText(before)
        val newText = normalizeText(after)
        if (oldText == newText) return Diff(emptyList(), 0, 0, false)
        val a = oldText?.split("\n") ?: emptyList()
        val b = newText?.split("\n") ?: emptyList()
        var start = 0
        while (start < a.size && start < b.size && a[start] == b[start]) start += 1
        var endA = a.size
        var endB = b.size
        while (endA > start && endB > start && a[endA - 1] == b[endB - 1]) {
            endA -= 1
            endB -= 1
        }
        val removed = a.subList(start, endA)
        val added = b.subList(start, endB)
        val raw = mutableListOf<DiffLine>()
        if (start > 0) raw += DiffLine("context", a[start - 1], start, start)
        removed.forEachIndexed { index, line -> raw += DiffLine("del", line, start + index + 1, null) }
        added.forEachIndexed { index, line -> raw += DiffLine("add", line, null, start + index + 1) }
        if (endA < a.size) raw += DiffLine("context", a[endA], endA + 1, endB + 1)
        val limit = maxLines.coerceAtLeast(4)
        val truncated = raw.size > limit
        val lines = if (!truncated) raw else {
            val half = limit / 2
            raw.take(half) + DiffLine("meta", "... ${raw.size - limit} more changed lines ...", null, null) + raw.takeLast(half)
        }
        return Diff(lines, added.size, removed.size, truncated)
    }

    fun changeFor(path: String, before: String?, after: String?): Change =
        Change(path, normalizeText(before)?.take(MAX_CHANGE_CHARS), normalizeText(after)?.take(MAX_CHANGE_CHARS))

    fun compareSnapshots(before: Map<String, String?>, after: Map<String, String?>): List<Change> =
        (before.keys + after.keys).sorted().mapNotNull { path ->
            val change = changeFor(path, before[path], after[path])
            if (change.before == change.after) null else change
        }

    fun summarize(changes: List<Change>): Map<String, Int> = mapOf(
        "added" to changes.count { it.status == "added" },
        "modified" to changes.count { it.status == "modified" },
        "deleted" to changes.count { it.status == "deleted" },
        "total" to changes.size
    )

    fun addRecord(records: List<Record>, record: Record): List<Record> {
        val bounded = record.copy(changes = record.changes.take(MAX_CHANGES_PER_RECORD))
        return (listOf(bounded) + records).take(MAX_JOURNAL_RECORDS)
    }

    fun undoRecord(records: List<Record>, id: String): Pair<Record?, List<Record>> {
        val record = records.firstOrNull { it.id == id && !it.undone } ?: return null to records
        return record to records.map { if (it.id == id) it.copy(undone = true) else it }
    }

    fun encode(records: List<Record>): String = JSONArray().apply {
        records.take(MAX_JOURNAL_RECORDS).forEach { record ->
            put(
                JSONObject()
                    .put("id", record.id)
                    .put("at", record.at)
                    .put("undone", record.undone)
                    .put("changes", JSONArray().apply {
                        record.changes.take(MAX_CHANGES_PER_RECORD).forEach { change ->
                            put(
                                JSONObject()
                                    .put("path", change.path)
                                    .put("before", change.before ?: JSONObject.NULL)
                                    .put("after", change.after ?: JSONObject.NULL)
                            )
                        }
                    })
            )
        }
    }.toString()

    fun decode(source: String): List<Record> {        if (source.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(source)
            (0 until array.length()).mapNotNull { index ->
                val row = array.optJSONObject(index) ?: return@mapNotNull null
                val changes = mutableListOf<Change>()
                row.optJSONArray("changes")?.let { list ->
                    for (item in 0 until list.length()) {
                        val change = list.optJSONObject(item) ?: continue
                        changes += Change(
                            change.optString("path"),
                            change.opt("before")?.takeUnless { it == JSONObject.NULL }?.toString(),
                            change.opt("after")?.takeUnless { it == JSONObject.NULL }?.toString()
                        )
                    }
                }
                Record(row.optString("id"), row.optLong("at"), changes, row.optBoolean("undone"))
            }
        }.getOrDefault(emptyList()).take(MAX_JOURNAL_RECORDS)
    }

    /**
     * A note target resolved through the document URIs the app already keeps,
     * the same no-vault route rows #57, #35 and #58 use. There is no vault, so an
     * `update_section` proposal can only land on a note the app can open.
     */
    data class NoteTarget(val path: String, val uri: String)

    /** The kept URI for [path], or null when no imported question kept one. */
    fun noteTarget(path: String, kept: Map<String, String>): NoteTarget? {
        val clean = path.trim()
        if (clean.isEmpty()) return null
        val uri = kept[clean]?.trim().orEmpty()
        return if (uri.isEmpty()) null else NoteTarget(clean, uri)
    }

    /**
     * The note text after the named section is replaced, or null when the heading
     * is not allowed or the note has no such section, so the caller can say why
     * instead of throwing at a tap.
     */
    fun sectionAfter(before: String, heading: String, content: String): String? =
        runCatching { Agent.replaceSection(before, heading, content) }.getOrNull()

    /** Journal key for a note the app wrote back through its kept URI. */
    fun noteKey(path: String): String = "note:${path.trim()}"

    fun notePathFromKey(key: String): String? =
        if (key.startsWith("note:")) key.removePrefix("note:").trim().ifEmpty { null } else null
}
