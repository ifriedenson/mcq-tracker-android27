package com.mcq_tracker

import com.mcq_tracker.domain.CardFormats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rows #41 and #62: GIFT, Moodle XML, JSON, ZIP and QTI, all from bytes in the test. */
class CardFormatSourcesTest {

    private fun gift(text: String) = CardFormats.parse("gift", text, "Pasted", "Gift")

    @Test
    fun `gift reads a question with a correct and wrong answers`() {
        val parsed = gift("::Capitals::Capital of France? {=Paris ~Lyon ~Nice}")
        assertEquals(1, parsed.cards.size)
        assertEquals("Capitals · Capital of France?", parsed.cards.first().front)
        assertEquals("Paris", parsed.cards.first().back)
        assertTrue(parsed.errors.isEmpty())
    }

    @Test
    fun `gift reads true false and refuses a question with no correct answer`() {
        val parsed = gift("Water boils at 100 C. {T}\n\nNo answer here {~a ~b}")
        assertEquals(1, parsed.cards.size)
        assertEquals("True", parsed.cards.first().back)
        assertTrue(parsed.errors.any { it.contains("no correct answer") })
    }

    @Test
    fun `gift keeps an escaped tilde and equals sign`() {
        val parsed = gift("A ratio {=3 \\~ 4 \\= fine}")
        assertEquals("3 ~ 4 = fine", parsed.cards.first().back)
    }

    @Test
    fun `gift export escapes the answer markers and round trips`() {
        val card = gift("Q {=A ~B}").cards.first()
        val text = CardFormats.export("gift", listOf(card), "2026-12-09")
        assertTrue(text.startsWith("Q {=A}"))
        val back = gift(text)
        assertEquals(1, back.cards.size)
        assertEquals("A", back.cards.first().back)
    }

    @Test
    fun `moodle reads a multichoice question with the correct answer`() {
        val xml = """
            <?xml version="1.0"?>
            <quiz>
              <question type="multichoice">
                <questiontext format="html"><text>Which gas do plants take in?</text></questiontext>
                <answer fraction="100"><text>Carbon dioxide</text></answer>
                <answer fraction="0"><text>Oxygen</text></answer>
              </question>
            </quiz>
        """.trimIndent()
        val parsed = CardFormats.parse("moodle", xml, "Moodle", "Biology")
        assertEquals(1, parsed.cards.size)
        assertEquals("Which gas do plants take in?", parsed.cards.first().front)
        assertEquals("Carbon dioxide", parsed.cards.first().back)
    }

    @Test
    fun `moodle refuses a file that is not xml`() {
        val parsed = CardFormats.parse("moodle", "not xml at all", "Moodle", "d")
        assertTrue(parsed.cards.isEmpty())
        assertTrue(parsed.errors.first().contains("not Moodle XML"))
    }

    @Test
    fun `moodle export writes one question per card and escapes markup`() {
        val cards = gift("A < B? {=Yes & true}").cards
        val xml = CardFormats.export("moodle", cards, "2026-12-09")
        assertTrue(xml.contains("<question type=\"shortanswer\">"))
        assertTrue(xml.contains("A &lt; B?"))
        val back = CardFormats.parse("moodle", xml, "Moodle", "d")
        assertEquals(1, back.cards.size)
        assertEquals("Yes & true", back.cards.first().back)
    }

    @Test
    fun `json reads front and back or question and answer`() {
        val text = """[{"front":"One","back":"Two"},{"question":"Three","answer":"Four"},{"front":"","back":"x"}]"""
        val parsed = CardFormats.parse("json", text, "Pasted", "Deck")
        assertEquals(2, parsed.cards.size)
        assertEquals(1, parsed.skipped)
    }

    @Test
    fun `json refuses something that is not an array`() {
        val parsed = CardFormats.parse("json", "{\"cards\":[]}", "Pasted", "Deck")
        assertTrue(parsed.cards.isEmpty())
        assertTrue(parsed.errors.first().contains("not a JSON card array"))
    }

    @Test
    fun `zip reads every text entry and skips a binary one`() {
        val bytes = zip(
            mapOf(
                "cards/a.gift" to "First {=One}",
                "cards/b.json" to """[{"front":"Second","back":"Two"}]""",
                "image.png" to null
            )
        )
        val parsed = CardFormats.parseZipBytes(bytes, "Cards.zip", "Deck", "2026-12-09")
        assertEquals(2, parsed.cards.size)
        assertEquals(1, parsed.skipped)
        assertTrue(parsed.cards.map { it.front }.containsAll(listOf("First", "Second")))
    }

    @Test
    fun `an apkg answers with the boundary sentence and no cards`() {
        val bytes = zip(mapOf("collection.anki2" to "\u0000binary"))
        val parsed = CardFormats.parseZipBytes(bytes, "Deck.apkg", "Deck", "2026-12-09")
        assertTrue(parsed.cards.isEmpty())
        assertEquals(CardFormats.APKG_BOUNDARY, parsed.errors.first())
    }

    @Test
    fun `qti 12 reads an item with choices and the correct answer`() {
        val xml = """
            <?xml version="1.0"?>
            <questestinterop>
              <assessment>
                <section>
                  <item title="Q1">
                    <presentation><material><mattext>Which organelle makes ATP?</mattext></material>
                      <response_lid><render_choice>
                        <response_label ident="A"><material><mattext>Nucleus</mattext></material></response_label>
                        <response_label ident="B"><material><mattext>Mitochondrion</mattext></material></response_label>
                      </render_choice></response_lid>
                    </presentation>
                    <resprocessing><outcomes><decvar/></outcomes>
                      <respcondition><conditionvar><varequal respident="A">B</varequal></conditionvar></respcondition>
                    </resprocessing>
                  </item>
                </section>
              </assessment>
            </questestinterop>
        """.trimIndent()
        val result = com.mcq_tracker.domain.QtiArchive.parse(xml.toByteArray(), zipped = false)
        assertTrue(result.ok)
        assertEquals(1, result.items.size)
        assertEquals("Which organelle makes ATP?", result.items.first().question)
        assertEquals(listOf("Nucleus", "Mitochondrion"), result.items.first().choices)
        assertEquals("B", result.items.first().answer)
        assertTrue(result.quickAdd().contains("B) Mitochondrion"))
        assertTrue(result.quickAdd().contains("Answer: B"))
    }

    @Test
    fun `qti 21 reads simple choices from a zip`() {
        val xml = """
            <?xml version="1.0"?>
            <assessmentItem identifier="i1" title="Cell">
              <interaction>
                <choiceInteraction>
                  <prompt>Water moves by which process?</prompt>
                  <simpleChoice identifier="A">Osmosis</simpleChoice>
                  <simpleChoice identifier="B">Filtration</simpleChoice>
                </choiceInteraction>
              </interaction>
              <responseDeclaration><correctResponse><value>A</value></correctResponse></responseDeclaration>
            </assessmentItem>
        """.trimIndent()
        val result = com.mcq_tracker.domain.QtiArchive.parse(zip(mapOf("items/q1.xml" to xml)), zipped = true)
        assertTrue(result.ok)
        assertEquals(1, result.items.size)
        assertEquals("Water moves by which process?", result.items.first().question)
        assertEquals("A", result.items.first().answer)
    }

    @Test
    fun `qti refuses an xml file with no question in it`() {
        val result = com.mcq_tracker.domain.QtiArchive.parse("<quiz><title>Empty</title></quiz>".toByteArray(), zipped = false)
        assertEquals("no_items", result.code)
        assertTrue(result.items.isEmpty())
    }

    @Test
    fun `qti refuses a file that is not xml and an empty file`() {
        assertEquals("not_xml", com.mcq_tracker.domain.QtiArchive.parse("plain text".toByteArray(), zipped = false).code)
        assertEquals("empty", com.mcq_tracker.domain.QtiArchive.parse(ByteArray(0), zipped = false).code)
    }

    /** A tiny ZIP; a null body writes a few bytes that are not text. */
    private fun zip(entries: Map<String, String?>): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            for ((name, body) in entries) {
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(if (body == null) byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47) else body.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
