package com.mcq_tracker

import com.mcq_tracker.domain.CardFormats
import com.mcq_tracker.importer.NoteImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parity row #44: the fenced card blocks of an imported note. */
class NoteCardBlocksTest {

    private val threeFences = """
        # Cell biology

        ```flashcard
        Mitochondrion
        ---
        Releases ATP.

        ```

        ```simple-flashcards
        Ribosome
        ---
        Builds proteins.

        ```

        ```sfc-cards
        Type: basic
        Front: Nucleus
        Back: Holds the DNA.
        ```
    """.trimIndent()

    @Test
    fun `all three fence names give one card each`() {
        val found = CardFormats.noteCards(threeFences, "vault/Cell.md", "Cell")

        assertEquals(3, found.blocks)
        assertEquals(3, found.cards.size)
        assertTrue(found.issues.isEmpty())
        assertEquals("Mitochondrion", found.cards[0].front)
        assertEquals("Releases ATP.", found.cards[0].back)
        assertEquals("Ribosome", found.cards[1].front)
        assertEquals("Nucleus", found.cards[2].front)
        assertEquals("Holds the DNA.", found.cards[2].back)
        assertEquals("Cell", found.cards[0].deck)
    }

    @Test
    fun `a broken block is reported once and does not stop the next block`() {
        val note = """
            ```flashcard
            A lone line with no separator
            ```

            ```sfc-cards
            Type: basic
            Front: ATP
            Back: Energy currency.
            ```
        """.trimIndent()

        val found = CardFormats.noteCards(note, "vault/Mixed.md", "Mixed")

        assertEquals(2, found.blocks)
        assertEquals(1, found.cards.size)
        assertEquals("ATP", found.cards[0].front)
        assertEquals(1, found.issues.size)
        assertEquals(1, found.issues[0].block)
        assertEquals("flashcard", found.issues[0].tag)
        assertEquals("separator", found.issues[0].code)
    }

    @Test
    fun `a note with no fence gives no card and no issue`() {
        val found = CardFormats.noteCards("# Prose\n\nJust a paragraph.", "vault/Prose.md", "Prose")

        assertEquals(0, found.blocks)
        assertEquals(0, found.cards.size)
        assertTrue(found.issues.isEmpty())
    }

    @Test
    fun `a card-only note imports its cards and is not reported as a question`() {
        val result = NoteImporter.import(listOf(NoteImporter.Entry("vault/Cards.md", threeFences)))

        assertEquals(3, result.cards.size)
        assertTrue(result.questions.isEmpty())
        assertTrue(result.cardIssues.isEmpty())
        assertEquals(listOf("vault/Cards.md"), result.skipped)
    }
}
