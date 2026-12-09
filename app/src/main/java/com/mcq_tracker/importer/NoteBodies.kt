package com.mcq_tracker.importer

import com.mcq_tracker.data.QuestionEntity

/**
 * Gives each imported question the text of the note it came from.
 *
 * `NoteImporter` builds the rows and is not changed here: the entry texts are
 * already in hand at the call site, so this pure step copies the matching one
 * onto the row by id. A question keeps an empty body when its entry has none,
 * which is the old behaviour for pasted text and the bundled samples.
 */
object NoteBodies {
    fun attach(questions: List<QuestionEntity>, entries: List<NoteImporter.Entry>): List<QuestionEntity> {
        if (questions.isEmpty() || entries.isEmpty()) return questions
        val bodies = HashMap<String, String>(entries.size)
        for (entry in entries) {
            val id = NoteImporter.idForPath(entry.path)
            if (id.isBlank() || entry.text.isBlank()) continue
            if (!bodies.containsKey(id)) bodies[id] = entry.text
        }
        if (bodies.isEmpty()) return questions
        return questions.map { question ->
            val body = bodies[question.id]
            if (body == null || question.noteBody == body) question else question.copy(noteBody = body)
        }
    }
}
