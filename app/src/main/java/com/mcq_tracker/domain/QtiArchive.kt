package com.mcq_tracker.domain

import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document
import org.w3c.dom.Element

/**
 * Read half of `qti-archive.js`. A QTI 1.2 or 2.1 package is turned into the
 * Quick add text the app already imports, so a QTI file takes the same preview,
 * preflight and confirm path as a pasted batch instead of a second writer.
 */
object QtiArchive {
    const val MAX_ITEMS = 500
    const val MAX_TEXT = 200000

    data class Item(val question: String, val choices: List<String>, val answer: String)

    data class Result(
        val items: List<Item> = emptyList(),
        val code: String = "",
        val text: String = ""
    ) {
        val ok: Boolean get() = code.isEmpty() && items.isNotEmpty()

        /** Quick add blocks: `Q:`, one `A) ` line per choice, then the answer. */
        fun quickAdd(): String = items.joinToString("\n\n") { item ->
            buildString {
                append("Q: ").append(oneLine(item.question))
                item.choices.take(8).forEachIndexed { index, choice ->
                    append("\n").append(('A' + index)).append(") ").append(oneLine(choice))
                }
                if (item.answer.isNotBlank()) append("\nAnswer: ").append(oneLine(item.answer))
            }
        }
    }

    /**
     * [base64] is the picked file. A ZIP is read entry by entry, otherwise the
     * bytes are read as one XML document.
     */
    fun parse(base64: String, zipped: Boolean): Result {
        val bytes = runCatching { java.util.Base64.getDecoder().decode(base64.trim()) }.getOrNull()
            ?: return Result(code = "not_base64")
        return parse(bytes, zipped)
    }

    fun parse(bytes: ByteArray, zipped: Boolean): Result {
        if (bytes.isEmpty()) return Result(code = "empty")
        if (bytes.size > 8 * 1024 * 1024) return Result(code = "too_large")
        val documents = ArrayList<String>()
        if (zipped) {
            val read = runCatching {
                java.util.zip.ZipInputStream(bytes.inputStream()).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        val name = entry.name.lowercase()
                        if (entry.isDirectory || !name.endsWith(".xml")) continue
                        documents.add(zip.readBytes().toString(Charsets.UTF_8))
                        if (documents.size >= 200) break
                    }
                }
            }
            if (read.isFailure) return Result(code = "bad_zip")
        } else {
            documents.add(bytes.toString(Charsets.UTF_8))
        }
        val items = ArrayList<Item>()
        var parsedAny = false
        var sawDocument = false
        for (text in documents) {
            if (!text.contains("<", false)) continue
            val document = runCatching { document(text) }.getOrNull() ?: continue
            sawDocument = true
            val found = readDocument(document)
            if (found.isNotEmpty()) parsedAny = true
            items.addAll(found)
            if (items.size >= MAX_ITEMS) break
        }
        if (!sawDocument) return Result(code = "not_xml")
        if (!parsedAny) return Result(code = "no_items")
        val trimmed = items.take(MAX_ITEMS)
        val text = trimmed.joinToString("\n\n") { it.question }
        if (text.length > MAX_TEXT) return Result(code = "too_large")
        return Result(items = trimmed)
    }

    private fun readDocument(document: Document): List<Item> {
        val out = ArrayList<Item>()
        // QTI 2.1: assessmentItem with a choiceInteraction.
        val qti21 = document.getElementsByTagName("assessmentItem")
        for (index in 0 until qti21.length) {
            val node = qti21.item(index) as? Element ?: continue
            val question = textOf(node, "prompt") ?: textOf(node, "p") ?: node.getAttribute("title")
            val choices = elements(node, "simpleChoice").mapNotNull { it.textContent?.trim()?.ifBlank { null } }
            val answer = correctValues(node)
            item(question, choices, answer)?.let { out.add(it) }
        }
        // QTI 1.2: item with material and resprocessing.
        val items = document.getElementsByTagName("item")
        for (index in 0 until items.length) {
            val node = items.item(index) as? Element ?: continue
            val question = textOf(node, "mattext") ?: node.getAttribute("title")
            val choices = elements(node, "response_label")
                .mapNotNull { textOf(it, "mattext") ?: it.textContent?.trim()?.ifBlank { null } }
            val answer = correctValues(node)
            item(question, choices, answer)?.let { out.add(it) }
        }
        // A plain list of `question` elements, which a hand-written export uses.
        if (out.isEmpty()) {
            val questions = document.getElementsByTagName("question")
            for (index in 0 until questions.length) {
                val node = questions.item(index) as? Element ?: continue
                val question = textOf(node, "text") ?: node.textContent
                val choices = elements(node, "choice").mapNotNull { it.textContent?.trim()?.ifBlank { null } }
                val answer = correctValues(node)
                item(question, choices, answer)?.let { out.add(it) }
            }
        }
        return out
    }

    /** The value of a `correctResponse`, `varequal`, `correct` or `answer` element. */
    private fun correctValues(node: Element): String {
        for (tag in listOf("correctResponse", "varequal", "correct", "answer")) {
            val found = node.getElementsByTagName(tag)
            for (index in 0 until found.length) {
                val element = found.item(index) as? Element ?: continue
                val value = element.getAttribute("value").ifBlank { element.textContent.orEmpty() }.trim()
                if (value.isNotEmpty()) return value
            }
        }
        return ""
    }

    private fun item(question: String?, choices: List<String>, answer: String): Item? {
        val clean = question?.let { oneLine(it) }.orEmpty()
        if (clean.isEmpty()) return null
        return Item(clean, choices.map { oneLine(it) }.filter { it.isNotEmpty() }.distinct().take(8), answer)
    }

    private fun textOf(node: Element, tag: String): String? {
        val found = node.getElementsByTagName(tag)
        for (index in 0 until found.length) {
            val text = found.item(index)?.textContent?.trim().orEmpty()
            if (text.isNotEmpty()) return text
        }
        return null
    }

    private fun elements(node: Element, tag: String): List<Element> {
        val found = node.getElementsByTagName(tag)
        return (0 until found.length).mapNotNull { found.item(it) as? Element }
    }

    private fun document(text: String): Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        factory.isExpandEntityReferences = false
        return factory.newDocumentBuilder().parse(text.byteInputStream())
    }

    fun oneLine(value: String): String =
        value.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
}
