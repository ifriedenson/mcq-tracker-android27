package com.mcq_tracker

import com.mcq_tracker.importer.NoteImporter
import com.mcq_tracker.importer.QuickAdd
import com.mcq_tracker.parser.ObsidianParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAddTest {
    private fun pack(name: String): String =
        QuickAddTest::class.java.classLoader!!.getResource("starter-packs/$name")!!.readText()

    @Test
    fun `a pasted block becomes a question with choices and a key`() {
        val text = """
            Notes before the first block are ignored.
            Q: Which gas do plants take in?
            A. Oxygen
            B. Carbon dioxide
            Answer: B
            Why: Photosynthesis consumes carbon dioxide.
            Course: Biology
            Skill: photosynthesis
            Difficulty: Easy
            Unit: 2
        """.trimIndent()
        val result = QuickAdd.parse(text)
        assertEquals(emptyList<QuickAdd.Issue>(), result.issues)
        assertEquals(1, result.items.size)
        val item = result.items[0]
        assertEquals("Which gas do plants take in?", item.question)
        assertEquals(listOf("Oxygen", "Carbon dioxide"), item.choices)
        assertEquals("B", item.answer)
        assertEquals("mcq", item.questionType)
        assertEquals("Biology", item.course)
        assertEquals("photosynthesis", item.skill)
        assertEquals("easy", item.difficulty)
        assertEquals("2", item.unit)
    }

    @Test
    fun `no choices makes a short answer and keeps accepted variants`() {
        val text = """
            Q: Solve for x: 2x = 25
            Answer: 12.5
            Accepted answers: 12.5 | 12.50 | 25/2
            Why: Divide both sides by two.
        """.trimIndent()
        val item = QuickAdd.parse(text).items.single()
        assertEquals("spr", item.questionType)
        assertEquals("12.5", item.answer)
        assertEquals(listOf("12.50", "25/2"), item.accepted)
    }

    @Test
    fun `a set key becomes select-all and choice text resolves to its letter`() {
        val set = QuickAdd.parse("Q: Pick both\nA. One\nB. Two\nC. Three\nAnswer: A, C").items.single()
        assertEquals("multi", set.questionType)
        assertEquals("A, C", set.answer)

        val byText = QuickAdd.parse("Q: Pick one\nA. One\nB. Two\nAnswer: Two").items.single()
        assertEquals("B", byText.answer)
        assertEquals("A", QuickAdd.resolveKey("(A)", listOf("x", "y")))
    }

    @Test
    fun `bad keys and too few choices are reported and nothing is imported`() {
        val result = QuickAdd.parse(
            """
            Q: Which one?
            A. Only one
            Answer: B
            """.trimIndent()
        )
        assertEquals(0, result.items.size)
        assertTrue(result.issues.any { it.message.contains("at least two answer choices") })
        assertTrue(result.issues.any { it.message.contains("not one of the choices") })
    }

    @Test
    fun `continuation lines join the field they follow`() {
        val result = QuickAdd.parse(
            """
            Q: Read the passage.
            Stimulus: First line
            second line
            A. Choice one
            B. Choice two
            Answer: A
            Why: Because
            the passage says so.
            """.trimIndent()
        )
        val item = result.items.single()
        assertEquals("First line\nsecond line", item.stimulus)
        assertEquals("Because\nthe passage says so.", item.explanation)
    }

    @Test
    fun `a written note parses back into the same question`() {
        val item = QuickAdd.Item(
            question = "What is the capital of Peru?",
            choices = listOf("Lima", "Quito", "Bogotá"),
            answer = "A",
            explanation = "Lima is the capital; Quito and Bogotá are capitals of other countries.",
            course = "Geography",
            skill = "Capitals",
            difficulty = "easy"
        )
        val note = QuickAdd.toNote(item, "STARTER-001")
        assertTrue(note.startsWith("---\nquestion_id: STARTER-001"))
        val parsed = ObsidianParser.parse("STARTER-001", note)
        assertEquals("What is the capital of Peru?", parsed.stem)
        assertEquals("A", parsed.answer)
        assertEquals(3, com.mcq_tracker.domain.Codec.unpack(parsed.choicesJson).size)
        assertEquals("Geography", parsed.course)
        assertEquals("easy", parsed.difficulty)
        assertTrue(parsed.explanation.contains("Lima is the capital"))
        val imported = NoteImporter.import(listOf(NoteImporter.Entry("STARTER-001.md", note)))
        assertEquals(1, imported.imported)
        assertEquals(0, imported.issues.size)
    }

    @Test
    fun `the AP World pack parses and imports as twelve questions`() {
        val result = QuickAdd.parse(pack("ap-world-history.txt"))
        assertEquals(emptyList<QuickAdd.Issue>(), result.issues)
        assertEquals(12, result.items.size)
        assertEquals(listOf("B", "A", "B", "B", "B", "B", "A", "B", "B", "A", "B", "A, C"), result.items.map { it.answer })
        assertEquals(11, result.items.count { it.questionType == "mcq" })
        assertEquals(1, result.items.count { it.questionType == "multi" })
        assertTrue(result.items.all { it.course == "AP World History: Modern" })
        assertTrue(result.items.all { it.explanation.length > 60 })

        val entries = result.items.mapIndexed { index, item ->
            val id = "STARTER-APW-%03d".format(index + 1)
            NoteImporter.Entry("starter-packs/ap-world/$id.md", QuickAdd.toNote(item, id))
        }
        val imported = NoteImporter.import(entries)
        assertEquals(12, imported.imported)
        assertEquals(0, imported.issues.size)
        assertEquals(12, imported.questions.map { it.id }.toSet().size)
    }

    @Test
    fun `the SAT Math pack keeps six multiple choice and four short answers`() {
        val result = QuickAdd.parse(pack("sat-math.txt"))
        assertEquals(emptyList<QuickAdd.Issue>(), result.issues)
        assertEquals(10, result.items.size)
        assertEquals(listOf("B", "B", "30", "46", "A", "7.5", "B", "45", "D", "B"), result.items.map { it.answer })
        assertEquals(6, result.items.count { it.questionType == "mcq" })
        assertEquals(4, result.items.count { it.questionType == "spr" })
        assertTrue(result.items.all { it.course == "SAT" })

        val imported = NoteImporter.import(
            result.items.mapIndexed { index, item ->
                val id = "STARTER-SAT-%03d".format(index + 1)
                NoteImporter.Entry("starter-packs/sat-math/$id.md", QuickAdd.toNote(item, id))
            }
        )
        assertEquals(10, imported.imported)
        assertEquals(0, imported.issues.size)
        assertNotNull(imported.questions.firstOrNull { it.questionType == "spr" })
    }
}
