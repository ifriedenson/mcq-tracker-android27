package com.mcq_tracker.domain

/**
 * A small, dependency-free Markdown subset for flashcard fields.
 *
 * The plugin renders card fields with Obsidian's own `MarkdownRenderer`
 * (`cards-view.js:133` → `view-helpers.js:67`), so it accepts the whole
 * Obsidian dialect. Android has no Markdown host and must not gain a network or
 * library dependency for this, so [CardMarkdown] parses the subset that card
 * text actually uses and leaves everything else as literal text:
 *
 * * rendered — ATX headings, paragraphs and hard line breaks, bullet and
 *   numbered lists, blockquotes, fenced code, `---` dividers, bold, italic,
 *   strikethrough, inline code, `[label](url)` links and `![alt](src)` images;
 * * left literal — `[[wikilinks]]`, `$math$`, raw HTML and tables (table rows
 *   render as ordinary text lines). Cloze markers never reach the renderer:
 *   `Flashcards.parseCloze` already turned `==x==` and `{{c1::x}}` into `[…]`
 *   when the card was stored, exactly as the plugin does.
 */
object CardMarkdown {
    sealed class Inline {
        data class Text(val text: String) : Inline()
        data class Bold(val spans: List<Inline>) : Inline()
        data class Italic(val spans: List<Inline>) : Inline()
        data class Strike(val spans: List<Inline>) : Inline()
        data class Code(val text: String) : Inline()
        data class Link(val label: String, val url: String) : Inline()
        data class Image(val alt: String, val src: String) : Inline()
    }

    sealed class Block {
        data class Paragraph(val spans: List<Inline>) : Block()
        data class Heading(val level: Int, val spans: List<Inline>) : Block()
        data class Bullet(val items: List<List<Inline>>) : Block()
        data class Numbered(val start: Int, val items: List<List<Inline>>) : Block()
        data class Quote(val lines: List<List<Inline>>) : Block()
        data class Code(val language: String, val text: String) : Block()
        data class Image(val alt: String, val src: String) : Block()
        object Divider : Block()
    }

    private val HEADING = Regex("^(#{1,6})\\s+(.*)$")
    private val DIVIDER = Regex("^(?:-{3,}|\\*{3,}|_{3,})$")
    private val STANDALONE_IMAGE = Regex("^!\\[([^\\]]*)]\\(([^)]+)\\)$")
    private val BULLET = Regex("^\\s*[-*+]\\s+(.*)$")
    private val NUMBERED = Regex("^\\s*(\\d{1,3})[.)]\\s+(.*)$")
    private val QUOTE = Regex("^\\s*>\\s?(.*)$")
    private const val FENCE = "```"

    /** Parses [text] into renderable blocks. Never throws and never loses text. */
    fun parse(text: String): List<Block> {
        val normalised = text.replace("\r\n", "\n").replace('\r', '\n')
        val lines = normalised.split("\n")
        val blocks = ArrayList<Block>()
        val paragraph = ArrayList<String>()

        fun flushParagraph() {
            if (paragraph.isEmpty()) return
            blocks += Block.Paragraph(inline(paragraph.joinToString("\n")))
            paragraph.clear()
        }

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            if (trimmed.startsWith(FENCE)) {
                flushParagraph()
                val language = trimmed.removePrefix(FENCE).trim()
                val body = ArrayList<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith(FENCE)) {
                    body += lines[i]
                    i++
                }
                if (i < lines.size) i++
                blocks += Block.Code(language, body.joinToString("\n"))
                continue
            }
            if (trimmed.isEmpty()) {
                flushParagraph()
                i++
                continue
            }
            val heading = HEADING.find(line)
            if (heading != null) {
                flushParagraph()
                blocks += Block.Heading(heading.groupValues[1].length, inline(heading.groupValues[2]))
                i++
                continue
            }
            if (DIVIDER.matches(trimmed)) {
                flushParagraph()
                blocks += Block.Divider
                i++
                continue
            }
            val image = STANDALONE_IMAGE.find(trimmed)
            if (image != null) {
                flushParagraph()
                blocks += Block.Image(image.groupValues[1], image.groupValues[2])
                i++
                continue
            }
            if (BULLET.containsMatchIn(line)) {
                flushParagraph()
                val items = ArrayList<List<Inline>>()
                while (i < lines.size) {
                    val match = BULLET.find(lines[i]) ?: break
                    items += inline(match.groupValues[1].trim())
                    i++
                }
                blocks += Block.Bullet(items)
                continue
            }
            val first = NUMBERED.find(line)
            if (first != null) {
                flushParagraph()
                val start = first.groupValues[1].toIntOrNull() ?: 1
                val items = ArrayList<List<Inline>>()
                items += inline(first.groupValues[2].trim())
                i++
                while (i < lines.size) {
                    val match = NUMBERED.find(lines[i]) ?: break
                    items += inline(match.groupValues[2].trim())
                    i++
                }
                blocks += Block.Numbered(start, items)
                continue
            }
            if (QUOTE.containsMatchIn(line)) {
                flushParagraph()
                val quoted = ArrayList<List<Inline>>()
                while (i < lines.size) {
                    val match = QUOTE.find(lines[i]) ?: break
                    quoted += inline(match.groupValues[1].trim())
                    i++
                }
                blocks += Block.Quote(quoted)
                continue
            }
            paragraph += trimmed
            i++
        }
        flushParagraph()
        return blocks
    }

    /** The card text without Markdown markers, whitespace collapsed. Used for previews. */
    fun plain(text: String): String =
        parse(text).joinToString(" ") { blockText(it) }.replace(Regex("\\s+"), " ").trim()

    /** Inline spans only; handy for a one-line label such as a browse row. */
    fun inlineOf(text: String): List<Inline> = inline(text.replace("\n", " "))

    fun inlineText(spans: List<Inline>): String = buildString {
        for (span in spans) {
            when (span) {
                is Inline.Text -> append(span.text)
                is Inline.Bold -> append(inlineText(span.spans))
                is Inline.Italic -> append(inlineText(span.spans))
                is Inline.Strike -> append(inlineText(span.spans))
                is Inline.Code -> append(span.text)
                is Inline.Link -> append(span.label.ifBlank { span.url })
                is Inline.Image -> append(if (span.alt.isBlank()) "[image]" else "[image: ${span.alt}]")
            }
        }
    }

    private fun blockText(block: Block): String = when (block) {
        is Block.Paragraph -> inlineText(block.spans)
        is Block.Heading -> inlineText(block.spans)
        is Block.Bullet -> block.items.joinToString(" · ") { inlineText(it) }
        is Block.Numbered -> block.items.joinToString(" · ") { inlineText(it) }
        is Block.Quote -> block.lines.joinToString(" ") { inlineText(it) }
        is Block.Code -> block.text
        is Block.Image -> if (block.alt.isBlank()) "[image]" else "[image: ${block.alt}]"
        Block.Divider -> ""
    }

    private fun inline(source: String): List<Inline> {
        val out = ArrayList<Inline>()
        val text = StringBuilder()
        fun flush() {
            if (text.isNotEmpty()) {
                out += Inline.Text(text.toString())
                text.clear()
            }
        }
        var i = 0
        while (i < source.length) {
            val c = source[i]
            if (c == '`') {
                val end = source.indexOf('`', i + 1)
                if (end > i + 1) {
                    flush()
                    out += Inline.Code(source.substring(i + 1, end))
                    i = end + 1
                    continue
                }
            }
            if (c == '!' && i + 1 < source.length && source[i + 1] == '[') {
                val close = source.indexOf(']', i + 2)
                if (close > 0 && close + 1 < source.length && source[close + 1] == '(') {
                    val paren = source.indexOf(')', close + 2)
                    if (paren > 0) {
                        flush()
                        out += Inline.Image(source.substring(i + 2, close), source.substring(close + 2, paren))
                        i = paren + 1
                        continue
                    }
                }
            }
            if (c == '[') {
                val close = source.indexOf(']', i + 1)
                if (close > 0 && close + 1 < source.length && source[close + 1] == '(') {
                    val paren = source.indexOf(')', close + 2)
                    if (paren > 0) {
                        val label = source.substring(i + 1, close)
                        val url = source.substring(close + 2, paren)
                        if (label.isNotBlank() && url.isNotBlank()) {
                            flush()
                            out += Inline.Link(label, url)
                            i = paren + 1
                            continue
                        }
                    }
                }
            }
            if (c == '~' && i + 1 < source.length && source[i + 1] == '~') {
                val end = source.indexOf("~~", i + 2)
                if (end > i + 2) {
                    flush()
                    out += Inline.Strike(inline(source.substring(i + 2, end)))
                    i = end + 2
                    continue
                }
            }
            if (c == '*' && i + 2 < source.length && source[i + 1] == '*' && source[i + 2] == '*') {
                val end = source.indexOf("***", i + 3)
                if (end > i + 3) {
                    flush()
                    out += Inline.Bold(listOf(Inline.Italic(inline(source.substring(i + 3, end)))))
                    i = end + 3
                    continue
                }
            }
            if ((c == '*' || c == '_') && i + 1 < source.length && source[i + 1] == c) {
                val marker = "$c$c"
                val end = source.indexOf(marker, i + 2)
                if (end > i + 2) {
                    flush()
                    out += Inline.Bold(inline(source.substring(i + 2, end)))
                    i = end + 2
                    continue
                }
            }
            if (c == '*' || c == '_') {
                val end = source.indexOf(c, i + 1)
                if (end > i + 1) {
                    val inside = source.substring(i + 1, end)
                    if (inside.isNotBlank() && !inside.startsWith(" ") && !inside.endsWith(" ")) {
                        flush()
                        out += Inline.Italic(inline(inside))
                        i = end + 1
                        continue
                    }
                }
            }
            text.append(c)
            i++
        }
        flush()
        return out
    }
}
