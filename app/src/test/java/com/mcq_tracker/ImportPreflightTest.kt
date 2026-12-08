package com.mcq_tracker

import com.mcq_tracker.importer.ImportPreflight
import com.mcq_tracker.importer.NoteImporter
import com.mcq_tracker.importer.QuickAdd
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportPreflightTest {
    private val good = """
        ---
        question_id: q1
        question_type: mcq
        choices: 2
        answer: B
        ---

        ## Question
        Which organelle makes ATP?

        ## Answer Choices
        - A. Nucleus
        - B. Mitochondrion
    """.trimIndent()

    private fun entry(path: String, text: String) = NoteImporter.Entry(path, text)

    @Test
    fun `a clean source is ready and the gate writes it`() {
        var writes = 0
        val gate = ImportPreflight.writeIfClean(listOf(entry("q1.md", good)), "Folder") {
            writes++
            1
        }
        assertTrue(gate.report.ok)
        assertEquals(1, writes)
        assertEquals(1, gate.result)
        assertEquals(1, gate.report.questions)
    }

    @Test
    fun `a failed preflight writes nothing at all`() {
        val broken = good.replace("answer: B\n", "")
        var writes = 0
        val gate = ImportPreflight.writeIfClean(
            listOf(entry("q1.md", good), entry("q2.md", broken)),
            "Folder"
        ) {
            writes++
            it.size
        }
        assertFalse(gate.report.ok)
        assertNull(gate.result)
        assertEquals(0, writes)
        assertEquals(1, gate.report.questions)
        assertEquals(1, gate.report.problems.size)
        assertEquals(listOf("No answer"), gate.report.problems.map { it.problem })
    }

    @Test
    fun `duplicate ids block the batch before a write`() {
        var writes = 0
        val gate = ImportPreflight.writeIfClean(
            listOf(entry("Questions/q1.md", good), entry("Other/q1.md", good)),
            "Folder"
        ) {
            writes++
            it.size
        }
        assertEquals(0, writes)
        assertTrue(gate.report.problems.any { it.problem == "Duplicate id q1" })
        assertEquals(1, gate.report.duplicates)
    }

    @Test
    fun `a declared choice count that does not match is reported`() {
        val wrong = good.replace("choices: 2", "choices: 4")
        val report = ImportPreflight.check(listOf(entry("q1.md", wrong)))
        assertFalse(report.ok)
        assertEquals(listOf("Expected 4 answer choices, found 2"), report.problems.map { it.problem })
    }

    @Test
    fun `bad JSON and valid JSON are both reported before a write`() {
        var writes = 0
        val bad = ImportPreflight.writeIfClean(listOf(entry("source.json", "{\"questions\": [")), "Pasted note") {
            writes++
        }
        assertFalse(bad.report.ok)
        assertEquals("This source is not valid JSON.", bad.report.problems.single().problem)
        assertEquals(0, writes)

        val valid = ImportPreflight.check(listOf(entry("source.json", "{\"questions\": []}")), "Pasted note")
        assertFalse(valid.ok)
        assertTrue(valid.problems.single().problem.contains("This source is JSON"))
    }

    @Test
    fun `a source with only non-question notes reports the plugin's empty wording`() {
        val report = ImportPreflight.check(
            listOf(entry("README.md", "# Notes\n\nThis is not a question.")),
            "Folder"
        )
        assertFalse(report.ok)
        assertEquals(1, report.skipped)
        assertTrue(report.message.startsWith("No question notes were found."))
    }

    @Test
    fun `quick add reports the parser's own messages and writes nothing`() {
        val result = QuickAdd.parse("Q: Which one?\nA. Only one\nAnswer: B")
        assertEquals(0, result.items.size)
        var writes = 0
        val gate = ImportPreflight.writeQuickAddIfClean(result, "Pasted questions") {
            writes++
            it.size
        }
        assertFalse(gate.report.ok)
        assertEquals(0, writes)
        assertTrue(gate.report.problems.any { it.problem.contains("at least two answer choices") })
        assertTrue(gate.report.problems.any { it.problem.contains("not one of the choices") })
        assertNull(gate.result)
    }

    @Test
    fun `a clean multi-block paste becomes one entry per question`() {
        val text = """
            Q: Which gas do plants take in?
            A. Oxygen
            B. Carbon dioxide
            Answer: B

            Q: What is 3/4 written as a decimal?
            Answer: 0.75
        """.trimIndent()
        val result = QuickAdd.parse(text)
        val entries = QuickAdd.entries(result.items)
        assertEquals(2, entries.size)
        assertEquals(listOf("Questions/Which gas do plants take in.md", "Questions/What is 3 4 written as a decimal.md"), entries.map { it.path })
        assertEquals(2, entries.map { NoteImporter.idForPath(it.path) }.toSet().size)
        assertTrue(ImportPreflight.check(entries, "Pasted questions").ok)
    }

    @Test
    fun `repeated quick add titles get numbered files instead of duplicate ids`() {
        val result = QuickAdd.parse(
            """
            Q: What is 2 + 2?
            Answer: 4

            Q: What is 2 + 2?
            Answer: 4
            """.trimIndent()
        )
        val entries = QuickAdd.entries(result.items)
        assertEquals(2, entries.size)
        assertEquals(listOf("Questions/What is 2 + 2.md", "Questions/What is 2 + 2 2.md"), entries.map { it.path })
        val report = ImportPreflight.check(entries, "Pasted questions")
        assertTrue(report.ok)
        assertNotNull(report.questions)
    }
}
