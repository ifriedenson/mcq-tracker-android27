package com.mcq_tracker

import com.mcq_tracker.data.ImportedNoteDao
import com.mcq_tracker.data.ImportedNoteEntity
import com.mcq_tracker.data.ImportedNoteStore
import com.mcq_tracker.domain.ServiceImport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class ServiceImportFakeDao : ImportedNoteDao {
    val rows = linkedMapOf<String, ImportedNoteEntity>()

    override fun observeNotes(): Flow<List<ImportedNoteEntity>> = flowOf(rows.values.toList())

    override suspend fun paths(): List<String> = rows.keys.toList()

    override suspend fun insert(note: ImportedNoteEntity): Long {
        if (rows.containsKey(note.path)) return -1L
        rows[note.id] = note
        return 1L
    }

    override suspend fun delete(id: String) {
        rows.remove(id)
    }
}

class ImportedNoteStoreTest {
    private fun parsed(): ServiceImport.Parsed = ServiceImport.Parsed(
        ok = true,
        kind = "evernote",
        service = "Evernote",
        records = listOf(
            ServiceImport.Record("Same title", "Body", listOf("Bio"), "", "Evernote", ""),
            ServiceImport.Record("Same title", "Other body", emptyList(), "", "Evernote", "")
        ),
        total = 3,
        skipped = 1
    )

    @Test
    fun importWritesOneLocalNotePerRecordAndNumbersDuplicateTitles() = runBlocking {
        val dao = ServiceImportFakeDao()
        val store = ImportedNoteStore(dao)
        val result = store.import(parsed(), "Imports/Evernote", now = 42L)
        assertEquals(
            "Evernote import: 2 note(s) written to Imports/Evernote, 1 empty or trashed skipped.",
            result.notice
        )
        assertEquals(listOf("Imports/Evernote/Same title.md", "Imports/Evernote/Same title (2).md"), result.written)
        assertEquals(2, dao.rows.size)
        assertTrue(dao.rows.values.all { it.importedAt == 42L && it.service == "Evernote" })
    }

    @Test
    fun repeatedImportSkipsExistingNotesInsteadOfDuplicatingThem() = runBlocking {
        val dao = ServiceImportFakeDao()
        val store = ImportedNoteStore(dao)
        store.import(parsed(), "Imports/Evernote", now = 1L)
        val again = store.import(parsed(), "Imports/Evernote", now = 2L)
        assertEquals(0, again.written.size)
        assertEquals(2, again.skipped)
        assertEquals(2, dao.rows.size)
        assertTrue(again.notice.contains(", 2 already there"))
    }

    @Test
    fun defaultFolderAndTagsRoundTrip() = runBlocking {
        val dao = ServiceImportFakeDao()
        val store = ImportedNoteStore(dao)
        val result = store.import(parsed(), "", now = 1L)
        assertEquals("Imports/Evernote", result.folder)
        val notes = mutableListOf<ImportedNoteStore.Note>()
        store.observeNotes().collect { notes += it }
        assertEquals(listOf("bio"), notes.first().tags)
        assertEquals("Imports/Evernote/Same title.md", notes.first().path)
    }
}
