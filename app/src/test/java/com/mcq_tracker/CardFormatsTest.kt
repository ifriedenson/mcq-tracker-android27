package com.mcq_tracker

import com.mcq_tracker.domain.CardFormats
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.NoteMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardFormatsTest {
    private val today = "2026-12-06"

    private fun card(
        id: String = "c1",
        front: String = "Capital of France",
        back: String = "Paris",
        deck: String = "General",
        type: String = "basic"
    ): Flashcards.Card = Flashcards.normalizeCard(
        Flashcards.Card(
            id = id,
            title = front,
            deck = deck,
            front = front,
            back = back,
            cardType = type
        )
    )!!

    @Test
    fun `archive keeps image, mask, label, history and source path through export and import`() {
        val image = Flashcards.normalizeCard(
            Flashcards.Card(
                id = "occlusion-1",
                title = "Heart diagram",
                deck = "Biology",
                course = "Anatomy",
                front = "Label the aorta",
                back = "Aorta",
                cardType = "image-occlusion",
                image = "attachments/heart.png",
                maskX = 12.5,
                maskY = 20.0,
                maskW = 30.0,
                maskH = 8.5,
                maskLabel = "Aorta",
                sourceNote = "Heart note",
                sourcePath = "Biology/Heart.md",
                historyJson = "[{\"grade\":\"good\"}]",
                attempts = 4
            )
        )!!
        val archive = CardFormats.buildArchive(listOf(image), today)
        val json = CardFormats.archiveJson(archive)
        val parsed = CardFormats.parseArchive(json)
        assertTrue(parsed.error, parsed.error.isEmpty())
        assertEquals(1, parsed.archive!!.cards.size)
        assertEquals("Biology/Heart.md", parsed.archive.cards.first().path)
        val back = CardFormats.cardsFromArchive(parsed.archive.cards).single()
        assertEquals("attachments/heart.png", back.image)
        assertEquals(12.5, back.maskX, 0.001)
        assertEquals(20.0, back.maskY, 0.001)
        assertEquals(30.0, back.maskW, 0.001)
        assertEquals(8.5, back.maskH, 0.001)
        assertEquals("Aorta", back.maskLabel)
        assertEquals("image-occlusion", back.cardType)
        assertEquals(4, back.attempts)
        assertTrue(back.historyJson.contains("good"))
        assertTrue(json.contains("\"schema\": 1"))
    }

    @Test
    fun `archive plan creates new cards and only overwrites when asked`() {
        val original = card(id = "kept")
        val archive = CardFormats.buildArchive(listOf(original.copy(back = "Lyon")), today)
        val existing = listOf(original)
        val skip = CardFormats.planArchive(archive, existing, overwrite = false)
        assertEquals(0, skip.create.size)
        assertEquals(0, skip.update.size)
        assertEquals(1, skip.skip.size)
        val overwrite = CardFormats.planArchive(archive, existing, overwrite = true)
        assertEquals(1, overwrite.update.size)
        assertEquals("Lyon", CardFormats.cardsFromArchive(overwrite.cardsToSave).single().back)
    }

    @Test
    fun `archive rejects unsafe paths and wrong schemas`() {
        val bad = """{"schema":2,"cards":[]}"""
        assertNotNull(CardFormats.parseArchive(bad).error)
        assertNull(CardFormats.safeArchivePath("../escape.md"))
        assertNull(CardFormats.safeArchivePath("Cards/no-extension"))
        assertEquals("Cards/ok.md", CardFormats.safeArchivePath("/Cards/ok.md"))
    }

    @Test
    fun `spaced repetition inline tags separator and reversed markers import`() {
        val text = """
            #flashcards/Pharmacology
            What is the antidote for warfarin?
            ?
            Vitamin K

            Vitamin K reverses warfarin.
            ??
            Is vitamin K fat soluble?

            Which vitamin is fat soluble? ::: Vitamin A
        """.trimIndent()
        val result = CardFormats.parse("spaced", text, "Pharmacology.md", "Fallback", today)
        assertEquals(3, result.cards.size)
        assertEquals("Pharmacology", result.cards[0].deck)
        assertEquals("Vitamin K", result.cards[0].back)
        assertEquals("Is vitamin K fat soluble?", result.cards[1].back)
        assertEquals("Vitamin K reverses warfarin.", result.cards[1].front)
        assertEquals("Vitamin A", result.cards[2].back)
        assertEquals("Pharmacology.md", result.cards[0].sourcePath)
    }

    @Test
    fun `anki headers html and cloze note type import`() {
        val text = """
            #separator:tab
            #html:true
            #notetype column:1
            #deck column:2
            #tags column:5
            Basic	Biology	<b>ATP</b> is made in the<br>mitochondrion.	Ignored	tag-one tag-two
            Cloze	Biology	The {{c1::sky}} is {{c2::blue}}.	Ignored${'\t'}
        """.trimIndent()
        val result = CardFormats.parse("anki", text, "anki.txt", "Fallback", today)
        assertEquals(2, result.cards.size)
        assertEquals("Biology", result.cards[0].deck)
        assertEquals("**ATP** is made in the\nmitochondrion.", result.cards[0].front)
        assertEquals(listOf("tag-one", "tag-two"), result.cards[0].tags)
        assertEquals("cloze", result.cards[1].cardType)
        assertEquals("sky · blue", result.cards[1].back)
    }

    @Test
    fun `quizlet lines and blank-line blocks import`() {
        val tabs = CardFormats.parse("quizlet", "bonjour\thello\nmerci\tthank you", "quizlet", "French", today)
        assertEquals(2, tabs.cards.size)
        assertEquals("bonjour", tabs.cards[0].front)
        assertEquals("French", tabs.cards[0].deck)
        val blocks = CardFormats.parse("quizlet", "Term one\nDefinition one\n\nTerm two\nDefinition two", "quizlet", "Sets", today)
        assertEquals(2, blocks.cards.size)
        assertEquals("Definition two", blocks.cards[1].back)
    }

    @Test
    fun `csv and markdown table aliases import with metadata`() {
        val csv = "term,definition,deck,course,tags,type\nATP,Energy currency,Biology,Cell,energy;exam,Basic\n"
        val parsedCsv = CardFormats.parse("csv", csv, "cells.csv", "Fallback", today)
        assertEquals(1, parsedCsv.cards.size)
        assertEquals("ATP", parsedCsv.cards[0].front)
        assertEquals("Biology", parsedCsv.cards[0].deck)
        assertEquals("Cell", parsedCsv.cards[0].course)
        assertEquals(listOf("energy", "exam"), parsedCsv.cards[0].tags)
        val table = """
            | Question | Answer | Deck |
            | --- | --- | --- |
            | 2 + 2 | 4 | Maths |
            | 3 + 3 | 6 | Maths |
        """.trimIndent()
        val parsedTable = CardFormats.parse("mdtable", table, "maths.md", "Fallback", today)
        assertEquals(2, parsedTable.cards.size)
        assertEquals("4", parsedTable.cards[0].back)
        assertEquals("Maths", parsedTable.cards[0].deck)
    }

    @Test
    fun `plain markdown separator and cloze import`() {
        val basic = CardFormats.parse("plain", "What is 2 + 2?\n---\n4", "plain.md", "Maths", today)
        assertEquals(1, basic.cards.size)
        assertEquals("4", basic.cards[0].back)
        val cloze = CardFormats.parse("plain", "The capital of France is ~~Paris~~.", "plain.md", "Geography", today)
        assertEquals(1, cloze.cards.size)
        assertEquals("cloze", cloze.cards[0].cardType)
        assertEquals("Paris", cloze.cards[0].back)
    }

    @Test
    fun `sfc blocks import every local card type`() {
        val text = """
            ```sfc-cards
            Deck: Biology
            ---
            Type: basic
            Front: What is ATP?
            Back: Energy currency
            ---
            Type: reversed
            Front: Mitochondrion
            Back: Makes ATP
            ---
            Type: cloze
            Text: The {{cortex}} is outer and the {{medulla}} is inner.
            ---
            Type: essay
            Prompt: Explain osmosis.
            Criterion: Defines water potential
            Criterion: Mentions semi-permeable membrane
            Model: Water moves down its potential gradient.
            ---
            Type: worked
            Problem: Solve 2x = 8.
            Step: Divide both sides by 2.
            Answer: x = 4
            ---
            Type: sprint
            Question: Which organelle makes ATP?
            A. Nucleus
            B. Mitochondrion
            Answer: B
            Why: Oxidative phosphorylation happens there.
            ---
            Type: source
            Prompt: Who wrote Pride and Prejudice?
            Answer: Jane Austen
            Source: Title page
            ```
        """.trimIndent()
        val result = CardFormats.parse("sfc", text, "sfc.md", "Fallback", today)
        assertEquals(result.errors.joinToString("; "), 7, result.cards.size)
        assertTrue(result.cards.all { it.deck == "Biology" })
        assertEquals("reversed", result.cards[1].cardType)
        assertEquals("cortex · medulla", result.cards[2].back)
        assertTrue(result.cards[3].back.contains("potential gradient"))
        assertEquals("x = 4", result.cards[4].back)
        assertEquals("B", result.cards[5].back)
        assertTrue(result.cards[5].notes.contains("Oxidative"))
        assertEquals("Jane Austen", result.cards[6].back)
    }

    @Test
    fun `quizlet anki csv and markdown exports survive their own importers`() {
        val cards = listOf(card(id = "a"), card(id = "b", front = "2 + 2", back = "4", deck = "Maths"))
        val quizlet = CardFormats.export("quizlet", cards, today)
        val quizletBack = CardFormats.parse("quizlet", quizlet, "quizlet", "Imported", today)
        assertEquals(2, quizletBack.cards.size)
        assertEquals("Paris", quizletBack.cards[0].back)

        val anki = CardFormats.export("anki", cards, today)
        val ankiBack = CardFormats.parse("anki", anki, "anki", "Imported", today)
        assertEquals(2, ankiBack.cards.size)
        assertEquals("General", ankiBack.cards[0].deck)

        val csv = CardFormats.export("csv", cards, today)
        val csvBack = CardFormats.parse("csv", csv, "cards.csv", "Imported", today)
        assertEquals(2, csvBack.cards.size)
        assertEquals("Maths", csvBack.cards[1].deck)

        val table = CardFormats.export("mdtable", cards, today)
        val tableBack = CardFormats.parse("mdtable", table, "cards.md", "Imported", today)
        assertEquals(2, tableBack.cards.size)
        assertEquals("4", tableBack.cards[1].back)

        val mochi = CardFormats.export("mochi", cards, today)
        assertTrue(mochi.startsWith("{:version 2"))
        assertTrue(mochi.contains("Capital of France"))
    }

    @Test
    fun `reversed export and cloze export keep their type`() {
        val reversed = card(id = "r", front = "front", back = "back", type = "reversed")
        val cloze = Flashcards.createCard("", "The {{c1::sky}} is {{c2::blue}}.", "sky", "Deck", "", cardType = "cloze")!!.copy(id = "z")
        val anki = CardFormats.export("anki", listOf(reversed, cloze), today)
        assertTrue(anki.contains("Basic (and reversed card)"))
        assertTrue(anki.contains("Cloze"))
        val back = CardFormats.parse("anki", anki, "anki", "Imported", today)
        assertEquals("reversed", back.cards[0].cardType)
        assertEquals("cloze", back.cards[1].cardType)
    }

    @Test
    fun `detect picks the adapter from the pasted text`() {
        assertEquals("sfc", CardFormats.detect("```sfc-cards\nType: basic\nFront: a\nBack: b\n```"))
        assertEquals("archive", CardFormats.detect("""{"schema":1,"cards":[]}"""))
        assertEquals("anki", CardFormats.detect("#separator:tab\na\tb"))
        assertEquals("spaced", CardFormats.detect("#flashcards\nQuestion\n?\nAnswer"))
        assertEquals("mdtable", CardFormats.detect("| Front | Back |\n| --- | --- |\n| a | b |"))
        assertEquals("plain", CardFormats.detect("Front\n---\nBack"))
    }

    @Test
    fun `invalid plain and sfc text report a concrete error`() {
        val plain = CardFormats.parse("plain", "just one line", "plain.md", "Deck", today)
        assertTrue(plain.cards.isEmpty())
        assertFalse(plain.errors.isEmpty())
        val sfc = CardFormats.parse("sfc", "```sfc-cards\nType: basic\nFront: only\n```", "sfc.md", "Deck", today)
        assertTrue(sfc.cards.isEmpty())
        assertTrue(sfc.errors.first().contains("Back"))
    }

    @Test
    fun `note markdown itself still round-trips an occlusion card`() {
        val note = card(id = "n1").copy(
            cardType = "image-occlusion",
            image = "images/a.png",
            maskX = 1.0,
            maskY = 2.0,
            maskW = 3.0,
            maskH = 4.0,
            maskLabel = "Label"
        )
        val parsed = NoteMarkdown.parseCard("Cards/n1.md", NoteMarkdown.card(note))
        assertNotNull(parsed)
        assertEquals("images/a.png", parsed!!.image)
        assertEquals("Label", parsed.maskLabel)
    }
}
