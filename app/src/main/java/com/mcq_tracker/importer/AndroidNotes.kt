package com.mcq_tracker.importer

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.IOException

/** Reads notes out of a folder, out of picked files, or out of the bundled samples. */
object AndroidNotes {
    private val MARKDOWN = setOf("md", "markdown", "txt")

    fun fromTree(context: Context, uri: Uri): List<NoteImporter.Entry> {
        val root = DocumentFile.fromTreeUri(context, uri) ?: return emptyList()
        val out = ArrayList<NoteImporter.Entry>()
        walk(context, root, "", out)
        return out
    }

    fun fromDocuments(context: Context, uris: List<Uri>): List<NoteImporter.Entry> =
        uris.mapNotNull { uri ->
            val name = DocumentFile.fromSingleUri(context, uri)?.name ?: uri.lastPathSegment ?: "note.md"
            read(context, uri)?.let { NoteImporter.Entry(name, it, uri.toString()) }
        }

    fun samples(context: Context): List<NoteImporter.Entry> {
        val assets = context.assets
        val files = assets.list("samples").orEmpty()
        return files.filter { extensionOf(it) in MARKDOWN }.mapNotNull { name ->
            try {
                val text = assets.open("samples/$name").bufferedReader().use { it.readText() }
                NoteImporter.Entry(name, text)
            } catch (e: IOException) {
                null
            }
        }
    }

    private fun walk(context: Context, dir: DocumentFile, prefix: String, out: MutableList<NoteImporter.Entry>) {
        for (child in dir.listFiles()) {
            val name = child.name ?: continue
            val path = if (prefix.isEmpty()) name else "$prefix/$name"
            if (child.isDirectory) {
                walk(context, child, path, out)
            } else if (extensionOf(name) in MARKDOWN) {
                read(context, child.uri)?.let { out.add(NoteImporter.Entry(path, it, child.uri.toString())) }
            }
        }
    }

    private fun read(context: Context, uri: Uri): String? = try {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
    } catch (e: IOException) {
        null
    } catch (e: SecurityException) {
        null
    }

    private fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()
}
