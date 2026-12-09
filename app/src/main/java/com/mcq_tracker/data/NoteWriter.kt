package com.mcq_tracker.data

import android.content.ContentResolver
import android.net.Uri

/**
 * Reads and writes the source note whose URI the app kept at import.
 *
 * The write replaces the whole document (mode `wt`), which is why the caller
 * passes note text that keeps the user's body and only rewrites the tracked
 * properties. A missing or revoked permission is reported, never retried
 * blindly.
 */
class NoteWriter(private val resolver: ContentResolver) {
    data class Outcome(val ok: Boolean, val message: String = "", val bytes: Int = 0)

    fun read(uri: String): String? {
        if (uri.isBlank()) return null
        return runCatching {
            resolver.openInputStream(Uri.parse(uri))?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
    }

    fun write(uri: String, text: String): Outcome {
        if (uri.isBlank()) return Outcome(false, "This note has no source file to update.")
        val bytes = text.toByteArray(Charsets.UTF_8)
        return try {
            val stream = resolver.openOutputStream(Uri.parse(uri), "wt")
                ?: return Outcome(false, "The source note could not be opened for writing.")
            stream.use { it.write(bytes) }
            Outcome(true, bytes = bytes.size)
        } catch (e: SecurityException) {
            Outcome(false, "The app cannot write that note any more. Import it again to renew access.")
        } catch (e: Exception) {
            Outcome(false, e.message?.takeIf { it.isNotBlank() } ?: "The source note could not be written.")
        }
    }
}
