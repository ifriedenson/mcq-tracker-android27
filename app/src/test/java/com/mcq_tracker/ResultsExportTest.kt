package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Codec
import com.mcq_tracker.domain.ResultsExport
import com.mcq_tracker.parser.ObsidianParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResultsExportTest {
    private val today = "2026-12-06"

    private fun question(id: String = "q1") = QuestionEntity(
        id = id,
        officialId = "Q-$id",
        path = "bio/$id.md",
        course = "AP Biology",
        skill = "Photosynthesis",
        difficulty = "medium",
        questionType = "mcq",
        stem = "Which carrier is affected?",
        choicesJson = Codec.pack(listOf(listOf("A", "alpha"), listOf("B", "beta"))),
        answer = "B",
        explanation = "Because the stroma pH rises.",
        attempts = 3,
        correctCount = 2,
        timeSpentTotal = 100,
        streak = 2,
        result = "incorrect",
        nextReview = "2026-12-06",
        lastConfidence = 2,
        lastErrorType = "misread",
        flagged = true,
        historyJson = "2026-12-04T09:00:00|correct|20|B|3||\n2026-12-05T09:00:00|incorrect|40|C|2||",
        sourceLabel = "campbell.pdf",
        sourceLink = "[[sources/campbell.pdf#page=12]]"
    )

    @Test
    fun columnsMatchThePluginExactly() {
        assertEquals(
            listOf(
                "kind", "id", "path", "deck", "course", "test", "section", "domain", "skill", "unit",
                "difficulty", "attempts", "correct_count", "accuracy", "accuracy_percent",
                "time_spent_seconds", "average_seconds", "streak", "last_result", "last_date",
                "next_review", "last_confidence", "last_error_type", "flagged", "study_status", "due",
                "source", "source_link"
            ),
            ResultsExport.SUMMARY_COLUMNS
        )
        assertEquals(
            listOf(
                "kind", "id", "path", "deck", "course", "attempt", "when", "result", "seconds",
                "answer", "confidence", "error_type"
            ),
            ResultsExport.ATTEMPT_COLUMNS
        )
    }

    @Test
    fun cellsAreEscapedAndFormulaMarkersNeutralised() {
        assertEquals("plain", ResultsExport.csvCell("plain"))
        assertEquals("'=SUM(A1)", ResultsExport.csvCell("=SUM(A1)"))
        assertEquals("'+1", ResultsExport.csvCell("+1"))
        assertEquals("'@cmd", ResultsExport.csvCell("@cmd"))
        assertEquals("\"a,b\"", ResultsExport.csvCell("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", ResultsExport.csvCell("say \"hi\""))
        assertEquals("\"line\nbreak\"", ResultsExport.csvCell("line\nbreak"))
        assertTrue(ResultsExport.csvText(listOf("a"), listOf(listOf("1"))).endsWith("\n"))
    }

    @Test
    fun summaryRowCarriesThePluginsNumbers() {
        val row = ResultsExport.resultsCsv(listOf(question()), today).rows.single()
        val cell = ResultsExport.SUMMARY_COLUMNS.zip(row).toMap()
        assertEquals("question", cell["kind"])
        assertEquals("Q-q1", cell["id"])
        assertEquals("bio/q1.md", cell["path"])
        assertEquals("", cell["deck"])
        assertEquals("3", cell["attempts"])
        assertEquals("2", cell["correct_count"])
        assertEquals("0.6667", cell["accuracy"])
        assertEquals("66.7", cell["accuracy_percent"])
        assertEquals("100", cell["time_spent_seconds"])
        assertEquals("33.3", cell["average_seconds"])
        assertEquals("2026-12-05", cell["last_date"])
        assertEquals("2026-12-06", cell["next_review"])
        assertEquals("2", cell["last_confidence"])
        assertEquals("misread", cell["last_error_type"])
        assertEquals("true", cell["flagged"])
        assertEquals("active", cell["study_status"])
        assertEquals("true", cell["due"])
        assertEquals("campbell.pdf", cell["source"])
        assertEquals("[[sources/campbell.pdf#page=12]]", cell["source_link"])
    }

    @Test
    fun rowsSortNaturallyByPath() {
        val rows = ResultsExport.resultsCsv(
            listOf(question("q10"), question("q2")),
            today
        ).rows
        assertEquals(listOf("bio/q2.md", "bio/q10.md"), rows.map { it[2] })
    }

    @Test
    fun attemptRowsAreNumberedPerNoteAndKeepErrorTags() {
        val csv = ResultsExport.attemptsCsv(
            listOf(
                question("q10").copy(officialId = "Q10", historyJson = "2026-12-05T09:00:00|incorrect|40|C|2|unit error|"),
                question("q2").copy(
                    officialId = "Q2",
                    historyJson = "2026-12-04T09:00:00|correct|20|B|3||\n2026-12-05T09:00:00|skipped|0||||"
                )
            )
        )
        assertEquals(3, csv.rows.size)
        val first = csv.columns.zip(csv.rows[0]).toMap()
        assertEquals("Q2", first["id"])
        assertEquals("1", first["attempt"])
        assertEquals("correct", first["result"])
        assertEquals("3", first["confidence"])
        val second = csv.columns.zip(csv.rows[1]).toMap()
        assertEquals("2", second["attempt"])
        assertEquals("skipped", second["result"])
        assertEquals("", second["confidence"])
        val third = csv.columns.zip(csv.rows[2]).toMap()
        assertEquals("Q10", third["id"])
        assertEquals("unit error", third["error_type"])
    }

    @Test
    fun practiceSheetOmitsAnswersRationaleAndNotes() {
        val sheet = ResultsExport.practiceSheet(listOf(question()), today)
        assertTrue(sheet.text.startsWith("# Answer-free practice sheet"))
        assertTrue(sheet.text.contains("Generated 2026-12-06 from 1 question in the current filter."))
        assertTrue(sheet.text.contains("## 1. Q-q1"))
        assertTrue(sheet.text.contains("_AP Biology · Photosynthesis · medium_"))
        assertTrue(sheet.text.contains("**Question**\n\nWhich carrier is affected?"))
        assertTrue(sheet.text.contains("- **A.** alpha"))
        assertTrue(sheet.text.contains("**Your answer:** ______________________________"))
        assertTrue(sheet.text.contains("## Answer sheet"))
        assertTrue(sheet.text.contains("- **1. Q-q1:** ______________________________"))
        assertFalse(sheet.text.contains("Because the stroma"))
        assertFalse(sheet.text.contains("**Correct"))
        assertEquals(1, sheet.count)
    }

    @Test
    fun reviewSheetKeepsTheLatestMistake() {
        val question = question().copy(
            result = "correct",
            historyJson = "2026-12-01T09:00:00|incorrect|40|C|2|wrong formula||\n2026-12-02T09:00:00|correct|20|B|3||"
        )
        val sheet = ResultsExport.practiceSheet(listOf(question), today, review = true)
        assertTrue(sheet.text.startsWith("# Error-log review sheet"))
        assertTrue(sheet.text.contains("**Original mistake:** chose C · reason: wrong formula · on 2026-12-01"))
        assertFalse(sheet.text.contains("wrong formula\n\n**Stimulus**"))
    }

    @Test
    fun emptySheetsSayWhy() {
        val practice = ResultsExport.practiceSheet(emptyList(), today)
        assertTrue(practice.text.contains("_No questions matched the current filter._"))
        val review = ResultsExport.practiceSheet(emptyList(), today, review = true)
        assertTrue(review.text.contains("_No questions are due for review._"))
    }

    @Test
    fun fileNamesFollowThePlugin() {
        assertEquals("mcq-results-2026-12-06.csv", ResultsExport.resultFileNames(today).first)
        assertEquals("mcq-attempts-2026-12-06.csv", ResultsExport.resultFileNames(today).second)
        assertEquals("mcq-practice-sheet-2026-12-06.md", ResultsExport.practiceSheetFileName(today))
        assertEquals("mcq-review-sheet-2026-12-06.md", ResultsExport.reviewSheetFileName(today))
        assertEquals("mcq-results-export.csv", ResultsExport.resultFileNames("yesterday").first)
    }

    @Test
    fun sourcePropertiesBecomeTheCsvLabelAndLink() {
        val parsed = ObsidianParser.parse(
            "q",
            """
            ---
            source_pdf: sources/campbell.pdf
            source_page: 12
            ---
            ## Question
            What is X?
            """.trimIndent()
        )
        assertEquals("campbell.pdf", parsed.sourceLabel)
        assertEquals("[[sources/campbell.pdf#page=12]]", parsed.sourceLink)

        val explicit = ObsidianParser.parse(
            "q2",
            """
            ---
            source_pdf: sources/campbell.pdf
            source_link: "[[notes/campbell#Chapter 4]]"
            ---
            ## Question
            What is X?
            """.trimIndent()
        )
        assertEquals("[[notes/campbell#Chapter 4]]", explicit.sourceLink)
    }
}
