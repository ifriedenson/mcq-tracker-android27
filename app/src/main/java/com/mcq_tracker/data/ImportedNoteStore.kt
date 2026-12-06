package com.mcq_tracker.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.mcq_tracker.domain.ServiceImport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray

@Entity(
    tableName = "imported_notes",
    indices = [Index(value = ["path"], unique = true)]
)
data class ImportedNoteEntity(
    @PrimaryKey val id: String,
    val path: String,
    val title: String,
    val body: String,
    val tagsJson: String,
    val created: String,
    val service: String,
    val url: String,
    val folder: String,
    val importedAt: Long
)

@Dao
interface ImportedNoteDao {
    @Query("SELECT * FROM imported_notes ORDER BY importedAt DESC, title COLLATE NOCASE ASC")
    fun observeNotes(): Flow<List<ImportedNoteEntity>>

    @Query("SELECT path FROM imported_notes")
    suspend fun paths(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(note: ImportedNoteEntity): Long

    @Query("DELETE FROM imported_notes WHERE id = :id")
    suspend fun delete(id: String)
}

/** Local store for service exports: one Markdown-shaped note per record, never a vault write. */
class ImportedNoteStore(private val dao: ImportedNoteDao) {
    data class Note(
        val id: String,
        val path: String,
        val title: String,
        val body: String,
        val tags: List<String>,
        val created: String,
        val service: String,
        val url: String,
        val folder: String,
        val importedAt: Long
    )

    data class ImportResult(
        val service: String,
        val kind: String,
        val folder: String,
        val written: List<String>,
        val skipped: Int,
        val emptyOrTrashed: Int,
        val total: Int
    ) {
        /** The plugin's post-import Notice, with its singular/plural wording. */
        val notice: String
            get() = "$service import: ${written.size} note(s) written to $folder" +
                (if (skipped > 0) ", $skipped already there" else "") +
                (if (emptyOrTrashed > 0) ", $emptyOrTrashed empty or trashed skipped" else "") + "."
    }

    fun observeNotes(): Flow<List<Note>> = dao.observeNotes().map { rows -> rows.map(::decode) }

    suspend fun delete(id: String) = dao.delete(id)

    /** Writes only new paths; a repeated import skips existing notes instead of duplicating them. */
    suspend fun import(
        parsed: ServiceImport.Parsed,
        folder: String,
        now: Long = System.currentTimeMillis()
    ): ImportResult {
        val safeFolder = folder.trim('/').ifEmpty {
            "Imports/" + (parsed.service.ifEmpty { "Export" })
        }
        val existing = dao.paths().toSet()
        val taken = mutableSetOf<String>()
        val written = mutableListOf<String>()
        var skipped = 0
        for (record in parsed.records) {
            val path = ServiceImport.uniqueNotePath(safeFolder, record.title, taken)
            if (path in existing) {
                skipped += 1
                continue
            }
            val row = ImportedNoteEntity(
                id = path,
                path = path,
                title = record.title,
                body = record.body,
                tagsJson = JSONArray(ServiceImport.normalizeTags(record.tags)).toString(),
                created = record.created,
                service = record.service,
                url = record.url,
                folder = safeFolder,
                importedAt = now
            )
            if (dao.insert(row) == -1L) {
                skipped += 1
                continue
            }
            taken += path
            written += path
        }
        return ImportResult(
            service = parsed.service,
            kind = parsed.kind,
            folder = safeFolder,
            written = written,
            skipped = skipped,
            emptyOrTrashed = parsed.skipped,
            total = parsed.total
        )
    }

    private fun decode(row: ImportedNoteEntity): Note = Note(
        id = row.id,
        path = row.path,
        title = row.title,
        body = row.body,
        tags = runCatching {
            val array = JSONArray(row.tagsJson)
            (0 until array.length()).map { array.optString(it) }.filter { it.isNotEmpty() }
        }.getOrDefault(emptyList()),
        created = row.created,
        service = row.service,
        url = row.url,
        folder = row.folder,
        importedAt = row.importedAt
    )
}
