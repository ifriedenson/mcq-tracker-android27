package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Codec
import com.mcq_tracker.domain.ImportHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportHealthTest {
    private fun question(
        id: String,
        answer: String = "B",
        type: String = "mcq",
        choices: String = Codec.pack(listOf(listOf("A", "One"), listOf("B", "Two"))),
        path: String = "Questions/$id.md"
    ) = QuestionEntity(
        id = id,
        questionType = type,
        choicesJson = choices,
        answer = answer,
        path = path
    )

    @Test
    fun `passing questions are counted and broken ones are listed by path`() {
        val report = ImportHealth.scan(
            listOf(
                question("q1"),
                question("q2", answer = ""),
                question("q3", answer = "C", choices = "")
            )
        )
        assertEquals(1, report.valid)
        assertEquals(2, report.broken.size)
        assertEquals("Questions/q2.md", report.broken[0].path)
        assertEquals(listOf("No answer"), report.broken[0].problems)
        assertEquals("Questions/q3.md", report.broken[1].path)
        assertEquals(listOf("No answer choices"), report.broken[1].problems)
        assertTrue(report.summary.contains("2 need a look"))
    }

    @Test
    fun `a model response counts as answered like the plugin's note check`() {
        val response = QuestionEntity(
            id = "frq",
            questionType = "self",
            answer = "",
            explanation = "A complete model response.",
            path = "Questions/frq.md"
        )
        val report = ImportHealth.scan(listOf(response))
        assertEquals(1, report.valid)
        assertTrue(report.broken.isEmpty())
    }

    @Test
    fun `matching questions use their pairs instead of an answer key`() {
        val report = ImportHealth.scan(
            listOf(
                question(
                    "match",
                    answer = "",
                    type = "match",
                    choices = "",
                    path = "Questions/match.md"
                ).copy(pairsJson = Codec.pack(listOf(listOf("A", "B"))))
            )
        )
        assertEquals(1, report.valid)
        assertTrue(report.broken.isEmpty())
    }

    @Test
    fun `a blank id is reported without touching the row`() {
        val report = ImportHealth.scan(listOf(question("", path = "")))
        assertEquals(1, report.broken.size)
        assertEquals(listOf("No question ID"), report.broken.single().problems)
    }

    @Test
    fun `an empty store has no broken notes`() {
        val report = ImportHealth.scan(emptyList())
        assertEquals(0, report.total)
        assertTrue(report.broken.isEmpty())
        assertTrue(report.summary.startsWith("No question notes"))
    }

    @Test
    fun `a kept file that is gone makes the row broken`() {
        val row = question("q1").copy(sourceUri = "content://docs/q1.md")
        val report = ImportHealth.scan(listOf(row)) { ImportHealth.UriState.MISSING }
        assertEquals(0, report.valid)
        val broken = report.broken.single()
        assertEquals(ImportHealth.UriState.MISSING, broken.uriState)
        assertTrue(broken.problems.isEmpty())
        assertEquals("The file for Questions/q1.md is missing.", broken.fileProblem)
        assertEquals(1, report.missingFiles)
    }

    @Test
    fun `a readable kept file stays valid and an unchecked row is not reported`() {
        val row = question("q1").copy(sourceUri = "content://docs/q1.md")
        val ok = ImportHealth.scan(listOf(row)) { ImportHealth.UriState.OK }
        assertEquals(1, ok.valid)
        assertTrue(ok.broken.isEmpty())
        assertEquals(0, ok.missingFiles)
        val unchecked = ImportHealth.scan(listOf(row))
        assertEquals(1, unchecked.valid)
        assertEquals(0, unchecked.missingFiles)
    }

    @Test
    fun `an unreadable file is reported next to the field problems`() {
        val row = question("q1", answer = "").copy(sourceUri = "content://docs/q1.md")
        val report = ImportHealth.scan(listOf(row)) { ImportHealth.UriState.UNREADABLE }
        val broken = report.broken.single()
        assertEquals(listOf("No answer"), broken.problems)
        assertEquals("The file for Questions/q1.md cannot be opened.", broken.fileProblem)
        assertEquals(1, report.missingFiles)
    }
}
