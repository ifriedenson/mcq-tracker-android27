package com.mcq_tracker.domain

import com.mcq_tracker.data.ImportedNoteStore
import com.mcq_tracker.data.QuestionEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The local replacement for the plugin's Recent Files view. The plugin reads
 * Obsidian's last-open list and opens a vault note; Android has no vault, so
 * this model orders the notes the app actually owns (questions, cards and
 * imported Markdown records) and the screen previews the selected row.
 */
object DataBrowser {
    data class Row(
        val kind: String,
        val id: String,
        val title: String,
        val path: String,
        val meta: String,
        val updatedAt: Long,
        val detail: String,
        /** The document URI kept at import (#57); only a question can have one. */
        val sourceUri: String = ""
    )

    /**
     * #58: what an "Open note" action can do for a row. Decided here, without
     * Android, so the screen only starts an intent for a row that has a note.
     */
    sealed class Open {
        data class Kept(val uri: String) : Open()
        object Missing : Open()
    }

    fun openFor(row: Row): Open {
        val uri = row.sourceUri.trim()
        return if (uri.isEmpty()) Open.Missing else Open.Kept(uri)
    }

    fun rows(
        questions: List<QuestionEntity>,
        cards: List<Flashcards.Card>,
        imported: List<ImportedNoteStore.Note>,
        pinned: List<String> = emptyList()
    ): List<Row> {
        val out = ArrayList<Row>()
        questions.forEach { q ->
            out += Row(
                kind = "Question",
                id = q.id,
                title = q.officialId.ifBlank { q.id },
                path = q.path.ifBlank { q.id },
                meta = listOf(q.course, q.skill).filter { it.isNotBlank() }.joinToString(" · "),
                updatedAt = q.updatedAt,
                detail = questionDetail(q),
                sourceUri = q.sourceUri
            )
        }
        cards.forEach { card ->
            out += Row(
                kind = if (card.isVocab) "Vocabulary" else "Flashcard",
                id = card.id,
                title = card.title.ifBlank { card.front },
                path = card.sourcePath.ifBlank { card.id },
                meta = listOf(card.deck, card.course).filter { it.isNotBlank() }.joinToString(" · "),
                updatedAt = card.updatedAt,
                detail = cardDetail(card)
            )
        }
        imported.forEach { note ->
            out += Row(
                kind = "Imported note",
                id = note.id,
                title = note.title,
                path = note.path,
                meta = listOf(note.service, note.folder).filter { it.isNotBlank() }.joinToString(" · "),
                updatedAt = note.importedAt,
                detail = note.body
            )
        }
        val pinOrder = pinned.withIndex().associate { it.value.lowercase() to it.index }
        return out.sortedWith(
            compareBy<Row> { if (pinOrder.containsKey(it.path.lowercase())) 0 else 1 }
                .thenBy { pinOrder[it.path.lowercase()] ?: Int.MAX_VALUE }
                .thenByDescending { it.updatedAt }
                .thenBy { it.title.lowercase(Locale.ROOT) }
        )
    }

    fun filter(rows: List<Row>, query: String, pinnedOnly: Boolean = false, pinned: List<String> = emptyList()): List<Row> {
        val needle = query.trim().lowercase(Locale.ROOT)
        val pins = pinned.map { it.lowercase(Locale.ROOT) }.toSet()
        return rows.filter { row ->
            if (pinnedOnly && row.path.lowercase(Locale.ROOT) !in pins) return@filter false
            needle.isEmpty() ||
                row.title.lowercase(Locale.ROOT).contains(needle) ||
                row.path.lowercase(Locale.ROOT).contains(needle) ||
                row.meta.lowercase(Locale.ROOT).contains(needle)
        }
    }

    /**
     * The plugin's relative buckets, with a plain date once the gap reaches two
     * weeks. The words belong to the screen, so this returns the bucket and its
     * value instead of a finished English sentence.
     */
    sealed class Relative {
        object Now : Relative()
        data class Minutes(val value: Long) : Relative()
        data class Hours(val value: Long) : Relative()
        data class Days(val value: Long) : Relative()
        data class Date(val text: String) : Relative()
    }

    fun relative(then: Long, now: Long): Relative? {
        if (then <= 0L || now < then) return null
        val seconds = (now - then) / 1000
        return when {
            seconds < 60 -> Relative.Now
            seconds < 3600 -> Relative.Minutes(seconds / 60)
            seconds < 86400 -> Relative.Hours(seconds / 3600)
            seconds < 14 * 86400 -> Relative.Days(seconds / 86400)
            else -> Relative.Date(
                DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ROOT)
                    .format(Instant.ofEpochMilli(then).atZone(ZoneId.systemDefault()))
            )
        }
    }

    private fun questionDetail(q: QuestionEntity): String {
        val lines = ArrayList<String>()
        if (q.stimulus.isNotBlank()) lines += q.stimulus
        if (q.stem.isNotBlank()) lines += q.stem
        if (q.choices.isNotEmpty()) {
            lines += ""
            q.choices.forEach { lines += "${it.letter}. ${it.text}" }
        }
        if (q.answer.isNotBlank()) {
            lines += ""
            lines += "Answer: ${q.answer}"
        }
        if (q.explanation.isNotBlank()) {
            lines += ""
            lines += q.explanation
        }
        return lines.joinToString("\n")
    }

    private fun cardDetail(card: Flashcards.Card): String = listOf(
        card.displayFront,
        "",
        card.displayBack,
        if (card.notes.isNotBlank()) "\n${card.notes}" else ""
    ).filter { it.isNotBlank() }.joinToString("\n")
}
