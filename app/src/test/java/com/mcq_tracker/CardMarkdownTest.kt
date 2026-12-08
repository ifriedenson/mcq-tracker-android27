package com.mcq_tracker

import com.mcq_tracker.domain.CardMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardMarkdownTest {
    private fun kinds(text: String) = CardMarkdown.parse(text).map { it::class.simpleName }

    @Test
    fun rendersHeadingsParagraphsAndDividers() {
        val blocks = CardMarkdown.parse("# Title\n\nBody line\n\n---\n\n## Sub")
        assertEquals(4, blocks.size)
        val heading = blocks[0] as CardMarkdown.Block.Heading
        assertEquals(1, heading.level)
        assertEquals("Title", CardMarkdown.inlineText(heading.spans))
        assertTrue(blocks[1] is CardMarkdown.Block.Paragraph)
        assertTrue(blocks[2] is CardMarkdown.Block.Divider)
        assertEquals(2, (blocks[3] as CardMarkdown.Block.Heading).level)
    }

    @Test
    fun keepsHardLineBreaksInsideOneParagraph() {
        val blocks = CardMarkdown.parse("first line\nsecond line")
        assertEquals(1, blocks.size)
        assertEquals("first line\nsecond line", CardMarkdown.inlineText((blocks[0] as CardMarkdown.Block.Paragraph).spans))
    }

    @Test
    fun readsBulletAndNumberedLists() {
        val blocks = CardMarkdown.parse("- one\n- two\n1. first\n2. second")
        val bullet = blocks[0] as CardMarkdown.Block.Bullet
        assertEquals(2, bullet.items.size)
        assertEquals("one", CardMarkdown.inlineText(bullet.items[0]))
        val numbered = blocks[1] as CardMarkdown.Block.Numbered
        assertEquals(1, numbered.start)
        assertEquals(2, numbered.items.size)
        assertEquals("second", CardMarkdown.inlineText(numbered.items[1]))
    }

    @Test
    fun aDashNumberedLineStaysABullet() {
        val blocks = CardMarkdown.parse("- 1. not a number list")
        assertTrue(blocks.first() is CardMarkdown.Block.Bullet)
    }

    @Test
    fun quotesGroupConsecutiveLines() {
        val quote = CardMarkdown.parse("> first\n> second").first() as CardMarkdown.Block.Quote
        assertEquals(2, quote.lines.size)
        assertEquals("second", CardMarkdown.inlineText(quote.lines[1]))
    }

    @Test
    fun fencedCodeIsKeptVerbatimAndNotParsed() {
        val blocks = CardMarkdown.parse("```kotlin\nval x = **not bold**\n```")
        val code = blocks.first() as CardMarkdown.Block.Code
        assertEquals("kotlin", code.language)
        assertEquals("val x = **not bold**", code.text)
    }

    @Test
    fun inlineBoldItalicCodeAndStrike() {
        val spans = CardMarkdown.inlineOf("a **b** *c* `d` ~~e~~")
        val types = spans.joinToString(",") { it::class.simpleName ?: "" }
        assertTrue(types.contains("Bold"))
        assertTrue(types.contains("Italic"))
        assertTrue(types.contains("Code"))
        assertTrue(types.contains("Strike"))
        assertEquals("a b c d e", CardMarkdown.inlineText(spans))
    }

    @Test
    fun tripleAsterisksNestBoldAndItalic() {
        val spans = CardMarkdown.inlineOf("***both***")
        val bold = spans.filterIsInstance<CardMarkdown.Inline.Bold>().first()
        assertTrue(bold.spans.any { it is CardMarkdown.Inline.Italic })
    }

    @Test
    fun linksAndInlineImagesBecomeSpans() {
        val spans = CardMarkdown.inlineOf("see [the guide](https://example.com) and ![alt](pic.png)")
        assertTrue(spans.any { it is CardMarkdown.Inline.Link && it.url == "https://example.com" })
        assertTrue(spans.any { it is CardMarkdown.Inline.Image && it.src == "pic.png" })
    }

    @Test
    fun aStandaloneImageIsItsOwnBlock() {
        val block = CardMarkdown.parse("![diagram](figure.png)").first()
        assertTrue(block is CardMarkdown.Block.Image)
        assertEquals("figure.png", (block as CardMarkdown.Block.Image).src)
    }

    @Test
    fun unsupportedSyntaxStaysLiteral() {
        val text = "[[wikilink]] and ${'$'}x^2${'$'} and <b>html</b>"
        val spans = CardMarkdown.inlineOf(text)
        assertEquals(text, CardMarkdown.inlineText(spans))
    }

    @Test
    fun clozePlaceholderIsNotReinterpreted() {
        val spans = CardMarkdown.inlineOf("The […] is the powerhouse")
        assertEquals("The […] is the powerhouse", CardMarkdown.inlineText(spans))
    }

    @Test
    fun plainStripsMarkersAndCollapsesWhitespace() {
        val plain = CardMarkdown.plain("# Head\n\n- **bold** item\n- second")
        assertEquals("Head bold item · second", plain)
    }

    @Test
    fun emptyTextParsesToNothing() {
        assertTrue(CardMarkdown.parse("").isEmpty())
        assertEquals("", CardMarkdown.plain("   "))
    }
}
