package com.mcq_tracker

import com.mcq_tracker.data.ImportedNoteStore
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Codec
import com.mcq_tracker.domain.DataBrowser
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.NoteMarkdown
import com.mcq_tracker.domain.StudyBundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyBundleTest {
    private fun question() = QuestionEntity(
        id = "bio-001",
        officialId = "BIO-1",
        course = "Biology",
        test = "Unit 3",
        skill = "Cell structure",
        topic = "Membranes",
        tagsJson = Codec.pack(listOf(listOf("exam"), listOf("high-yield"))),
        difficulty = "medium",
        questionType = "mcq",
        declaredType = "mcq",
        stem = "Which organelle makes ATP?",
        hint = "Think membranes.",
        choicesJson = Codec.pack(listOf(listOf("A", "Nucleus"), listOf("B", "Mitochondrion"))),
        answer = "B",
        explanation = "Mitochondria make ATP by oxidative phosphorylation.",
        notes = "Remember the inner membrane.",
        attempts = 3,
        correctCount = 2,
        streak = 1,
        nextReview = "2026-12-10",
        intervalDays = 4,
        timeSpentTotal = 88,
        lastAnswer = "B",
        lastConfidence = 3,
        lastErrorType = "",
        skipCount = 1,
        dateAttempted = "2026-12-06",
        result = "correct",
        needsFixing = true,
        historyJson = "2026-12-01T10:00:00|incorrect|22|A|2||a1\n2026-12-06T10:00:00|correct|18|B|3||a2",
        firstAttempted = "2026-12-01T10:00:00",
        path = "Questions/bio-001.md"
    )

    private fun card() = Flashcards.Card(
        id = "cell-card",
        title = "Mitochondrion",
        deck = "Biology",
        course = "Biology",
        front = "Powerhouse of the cell",
        back = "Mitochondrion",
        example = "Muscle cells have many mitochondria.",
        notes = "Inner membrane folds are cristae.",
        sourcePath = "Cards/cell-card.md",
        attempts = 2,
        correctCount = 2,
        streak = 2,
        nextReview = "2026-12-12",
        historyJson = "2026-12-05T10:00:00|good"
    )

    @Test
    fun questionNoteRoundTripsStoredFieldsAndHistory() {
        val text = NoteMarkdown.question(question(), "Questions/bio-001.md")
        val parsed = NoteMarkdown.parseQuestion("Questions/bio-001.md", text)
        assertNotNull(parsed)
        parsed!!
        assertEquals("bio-001", parsed.id)
        assertEquals("BIO-1", parsed.officialId)
        assertEquals("Biology", parsed.course)
        assertEquals("Cell structure", parsed.skill)
        assertEquals(listOf("exam", "high-yield"), parsed.tags)
        assertEquals("B", parsed.answer)
        assertEquals(3, parsed.attempts)
        assertEquals(2, parsed.correctCount)
        assertEquals(4, parsed.intervalDays)
        assertEquals(88, parsed.timeSpentTotal)
        assertEquals(2, parsed.historyJson.lines().size)
        assertTrue(parsed.needsFixing)
        assertTrue(text.contains("## Answer Choices"))
        assertTrue(text.contains("## My Notes"))
    }

    @Test
    fun cardNoteRoundTripsFrontAndBack() {
        val text = NoteMarkdown.card(card())
        val parsed = NoteMarkdown.parseCard("Cards/cell-card.md", text)
        assertNotNull(parsed)
        parsed!!
        assertEquals("cell-card", parsed.id)
        assertEquals("Biology", parsed.deck)
        assertEquals("Powerhouse of the cell", parsed.front)
        assertEquals("Mitochondrion", parsed.back)
        assertEquals("Muscle cells have many mitochondria.", parsed.example)
        assertEquals(2, parsed.attempts)
        assertTrue(parsed.historyJson.contains("2026-12-05"))
    }

    @Test
    fun bundleHasPluginLayoutAndReadme() {
        val built = StudyBundle.build(listOf(question()), listOf(card()), "2026-12-06", "0.39.0")
        assertEquals(
            listOf("README.md", "manifest.json", "questions/Questions/bio-001.md", "cards/Cards/cell-card.md"),
            built.entries
        )
        val parsed = StudyBundle.parse(built.bytes)
        assertEquals(1, parsed.manifest.questions.size)
        assertEquals(1, parsed.manifest.cards.size)
        assertEquals("0.39.0", parsed.manifest.pluginVersion)
        assertEquals("2026-12-06", parsed.manifest.exported)
        assertTrue(parsed.questions.single().text.contains("question_id"))
        assertTrue(parsed.cards.single().text.contains("card_id"))
        assertTrue(StudyBundle.bundleReadme(parsed.manifest).contains("1 question note"))
        assertTrue(StudyBundle.bundleReadme(parsed.manifest).contains("1 card note"))
        assertEquals(
            """
            {
              "schema": 1,
              "plugin": "mcq-tracker",
              "plugin_version": "0.39.0",
              "exported": "2026-12-06",
              "folder": "",
              "counts": {
                "questions": 1,
                "cards": 1
              },
              "notes": {
                "questions": [
                  {
                    "path": "questions/Questions/bio-001.md",
                    "source": "Questions/bio-001.md"
                  }
                ],
                "cards": [
                  {
                    "path": "cards/Cards/cell-card.md",
                    "source": "Cards/cell-card.md"
                  }
                ]
              }
            }

            """.trimIndent().trimEnd() + "\n",
            StudyBundle.manifestJson(built.manifest)
        )
    }

    @Test
    fun restorePlanCreatesThenTreatsTheSameRowsAsIdentical() {
        val built = StudyBundle.build(listOf(question()), listOf(card()), "2026-12-06", "0.39.0")
        val parsed = StudyBundle.parse(built.bytes)
        val empty = StudyBundle.planRestore(parsed, emptyList(), emptyList())
        assertEquals(2, empty.creates.size)
        assertEquals(0, empty.conflicts.size)

        val existing = StudyBundle.planRestore(parsed, listOf(question()), listOf(card()))
        assertEquals(0, existing.creates.size)
        assertEquals(2, existing.identical.size)
        assertEquals(0, existing.conflicts.size)
    }

    @Test
    fun restorePlanNeverOverwritesADifferentLocalNote() {
        val built = StudyBundle.build(listOf(question()), emptyList(), "2026-12-06", "0.39.0")
        val parsed = StudyBundle.parse(built.bytes)
        val changed = question().copy(stem = "A different local question")
        val plan = StudyBundle.planRestore(parsed, listOf(changed), emptyList())
        assertEquals(0, plan.creates.size)
        assertEquals(1, plan.conflicts.size)
        assertEquals("a different note already exists", plan.conflicts.single().reason)
    }

    @Test
    fun cardsAreSkippedWhenTheCardModuleIsOff() {
        val built = StudyBundle.build(emptyList(), listOf(card()), "2026-12-06", "0.39.0")
        val plan = StudyBundle.planRestore(StudyBundle.parse(built.bytes), emptyList(), emptyList(), cardsEnabled = false)
        assertEquals(0, plan.creates.size)
        assertEquals(1, plan.cardsSkipped)
    }

    @Test
    fun unsafePathsAreRejectedAndBundleNamesAreStable() {
        assertEquals("", StudyBundle.cleanRestorePath("../escape.md"))
        assertEquals("", StudyBundle.cleanRestorePath("/absolute.md"))
        assertEquals("Questions/one.md", StudyBundle.cleanRestorePath("Questions/one"))
        assertEquals("mcq-study-bundle-2026-12-06.zip", StudyBundle.bundleFileName("2026-12-06"))
        assertEquals("mcq-folder-bio-unit-3-2026-12-06.zip", StudyBundle.folderBundleFileName("Questions/Bio Unit 3", "2026-12-06"))
        assertEquals("questions/Folder/Note.md", StudyBundle.bundleNotePath("questions", "Folder/Note.md"))
    }

    @Test
    fun dataBrowserOrdersPinnedRowsAndFiltersByTitleOrPath() {
        val rows = DataBrowser.rows(
            listOf(question()),
            listOf(card()),
            listOf(
                ImportedNoteStore.Note(
                    id = "Imports/Evernote/Note.md",
                    path = "Imports/Evernote/Note.md",
                    title = "Lecture note",
                    body = "Body",
                    tags = emptyList(),
                    created = "",
                    service = "Evernote",
                    url = "",
                    folder = "Imports/Evernote",
                    importedAt = 5L
                )
            ),
            pinned = listOf("Cards/cell-card.md")
        )
        assertEquals("Flashcard", rows.first().kind)
        assertEquals(3, DataBrowser.filter(rows, "").size)
        assertEquals(1, DataBrowser.filter(rows, "lecture").size)
        assertEquals(1, DataBrowser.filter(rows, "", pinnedOnly = true, pinned = listOf("Cards/cell-card.md")).size)
        assertFalse(DataBrowser.filter(rows, "missing").isNotEmpty())
        // The domain returns a bucket; the screen turns it into words.
        assertEquals(DataBrowser.Relative.Now, DataBrowser.relative(1000L, 1500L))
        assertEquals(DataBrowser.Relative.Minutes(5), DataBrowser.relative(1000L, 301_000L))
        assertEquals(DataBrowser.Relative.Hours(2), DataBrowser.relative(1000L, 7_201_000L))
        assertEquals(DataBrowser.Relative.Days(3), DataBrowser.relative(1000L, 259_201_000L))
        assertEquals(null, DataBrowser.relative(0L, 1500L))
    }
}
