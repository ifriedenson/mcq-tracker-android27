package com.mcq_tracker.domain

/**
 * Port of `src/graph-folders.js`: folders are positional header rows in the
 * expression list. Every expression after a header belongs to it until the next
 * header, so old row lists stay valid and the parser never sees a folder.
 */
object ReferenceGraphFolders {
    const val MAX_FOLDER_NAME = 60

    /** One list row: either an expression, or a folder header when [folder] is set. */
    data class Entry(
        val text: String = "",
        val hidden: Boolean = false,
        val folder: String? = null,
        val collapsed: Boolean = false,
    ) {
        val isFolder: Boolean get() = folder != null
    }

    data class Group(
        val index: Int,
        val end: Int,
        val name: String,
        val collapsed: Boolean,
        val count: Int,
    )

    fun normalizeFolderName(value: String?): String =
        (value ?: "").replace(Regex("\\s+"), " ").trim().take(MAX_FOLDER_NAME)

    fun folderName(entry: Entry): String =
        if (entry.isFolder) normalizeFolderName(entry.folder).ifEmpty { "Untitled folder" } else ""

    fun normalize(entries: List<Entry>): List<Entry> = entries.map { entry ->
        if (entry.isFolder) entry.copy(folder = normalizeFolderName(entry.folder)) else entry
    }

    fun folderGroups(entries: List<Entry>): List<Group> {
        val groups = mutableListOf<Group>()
        for (index in entries.indices) {
            if (!entries[index].isFolder) continue
            var end = index + 1
            while (end < entries.size && !entries[end].isFolder) end += 1
            var count = 0
            for (i in index + 1 until end) if (!entries[i].isFolder) count += 1
            groups += Group(index, end, folderName(entries[index]), entries[index].collapsed, count)
        }
        return groups
    }

    /** Which rows can reach the drawing; a collapsed folder hides its expressions. */
    fun rowVisibility(entries: List<Entry>): List<Boolean> {
        val visible = entries.map { !it.isFolder }.toMutableList()
        for (group in folderGroups(entries)) {
            if (!group.collapsed) continue
            for (i in group.index + 1 until group.end) visible[i] = false
        }
        return visible
    }

    /**
     * The parser's row list. Folder headers, hidden rows and collapsed folder
     * members become empty rows, preserving the colour index of every visible row.
     */
    fun drawableRows(entries: List<Entry>): List<String> {
        val visible = rowVisibility(entries)
        return entries.mapIndexed { index, entry ->
            if (entry.isFolder || entry.hidden || !visible[index]) "" else entry.text
        }
    }

    fun visibleExpressions(entries: List<Entry>): List<String> {
        val visible = rowVisibility(entries)
        return entries.indices
            .filter { i -> !entries[i].isFolder && visible[i] && !entries[i].hidden && entries[i].text.isNotBlank() }
            .map { i -> entries[i].text }
    }

    /** Adds a folder header plus the blank expression the plugin inserts beneath it. */
    fun addFolder(entries: List<Entry>, name: String = "Folder"): List<Entry> =
        entries + Entry(folder = normalizeFolderName(name)) + Entry()

    /** Removes only the header; the expressions it grouped are kept. */
    fun removeFolder(entries: List<Entry>, index: Int): List<Entry> {
        if (index !in entries.indices || !entries[index].isFolder) return entries
        val next = entries.filterIndexed { i, _ -> i != index }
        return if (next.isEmpty()) listOf(Entry()) else next
    }

    fun toggleFolder(entries: List<Entry>, index: Int): List<Entry> {
        if (index !in entries.indices || !entries[index].isFolder) return entries
        return entries.toMutableList().also { it[index] = it[index].copy(collapsed = !it[index].collapsed) }
    }

    fun renameFolder(entries: List<Entry>, index: Int, name: String): List<Entry> {
        if (index !in entries.indices || !entries[index].isFolder) return entries
        return entries.toMutableList().also { it[index] = it[index].copy(folder = normalizeFolderName(name)) }
    }

    fun folderSummary(entries: List<Entry>): String {
        val groups = folderGroups(entries)
        if (groups.isEmpty()) return ""
        val parts = groups.map { group ->
            val count = "${group.count} expression${if (group.count == 1) "" else "s"}"
            "${group.name} ($count, ${if (group.collapsed) "collapsed" else "expanded"})"
        }
        val hidden = groups.any { it.collapsed }
        return "Folders: ${parts.joinToString(", ")}.${if (hidden) " Collapsed folders are not drawn." else ""}"
    }
}
