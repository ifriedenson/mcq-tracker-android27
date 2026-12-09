package com.mcq_tracker

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * The language rule: every key in `values/strings.xml` must exist in
 * `values-es/strings.xml` with the same name and the same format arguments, and
 * every plural must keep the same quantities. This runs in the normal unit-test
 * task, so a missing translation fails the build instead of shipping.
 */
class StringResourceParityTest {
    private val english = parse("values")
    private val spanish = parse("values-es")

    @Test
    fun everyEnglishStringHasASpanishString() {
        val missing = english.text.keys - spanish.text.keys
        assertEquals("Missing Spanish strings: ${missing.sorted()}", emptySet<String>(), missing)
    }

    @Test
    fun everySpanishStringHasAnEnglishString() {
        val extra = spanish.text.keys - english.text.keys
        assertEquals("Spanish strings with no English key: ${extra.sorted()}", emptySet<String>(), extra)
    }

    @Test
    fun everyStringKeepsTheSameFormatArguments() {
        val mismatched = english.args.keys.intersect(spanish.args.keys)
            .filter { english.args[it] != spanish.args[it] }
            .map { key -> "$key: en=${english.args[key]} es=${spanish.args[key]}" }
        assertEquals("Format arguments differ: $mismatched", emptyList<String>(), mismatched)
    }

    @Test
    fun everyPluralHasTheSameQuantitiesAndArguments() {
        assertEquals(
            "Plural names differ",
            english.plurals.keys.sorted(),
            spanish.plurals.keys.sorted()
        )
        val mismatched = english.plurals.keys.intersect(spanish.plurals.keys)
            .filter { english.plurals[it] != spanish.plurals[it] }
            .map { key -> "$key: en=${english.plurals[key]} es=${spanish.plurals[key]}" }
        assertEquals("Plural quantities or arguments differ: $mismatched", emptyList<String>(), mismatched)
    }

    @Test
    fun noStringIsEmpty() {
        val empty = (english.text + spanish.text).filterValues { it.isBlank() }.keys
        assertEquals("Empty strings: ${empty.sorted()}", emptySet<String>(), empty)
    }

    @Test
    fun theTableIsNotEmpty() {
        assertTrue("No strings were read", english.text.size > 20)
    }

    private data class Table(
        val text: Map<String, String>,
        val args: Map<String, List<String>>,
        val plurals: Map<String, Map<String, List<String>>>
    )

    private fun parse(folder: String): Table {
        val file = listOf(
            File("src/main/res/$folder/strings.xml"),
            File("app/src/main/res/$folder/strings.xml")
        ).firstOrNull { it.isFile } ?: error("Cannot find $folder/strings.xml from ${File(".").absolutePath}")
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val text = LinkedHashMap<String, String>()
        val args = LinkedHashMap<String, List<String>>()
        val plurals = LinkedHashMap<String, Map<String, List<String>>>()
        val nodes = document.getElementsByTagName("string")
        for (index in 0 until nodes.length) {
            val element = nodes.item(index) as Element
            val key = element.getAttribute("name")
            text[key] = element.textContent
            args[key] = arguments(element.textContent)
        }
        val pluralNodes = document.getElementsByTagName("plural")
        for (index in 0 until pluralNodes.length) {
            val plural = pluralNodes.item(index) as Element
            val items = LinkedHashMap<String, List<String>>()
            val children = plural.getElementsByTagName("item")
            for (child in 0 until children.length) {
                val item = children.item(child) as Element
                items[item.getAttribute("quantity")] = arguments(item.textContent)
            }
            plurals[plural.getAttribute("name")] = items
        }
        return Table(text, args, plurals)
    }

    /** The format tokens in order, so `%1$s` and `%2$d` must match across languages. */
    private fun arguments(text: String): List<String> =
        Regex("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z%]")
            .findAll(text)
            .map { it.value }
            .filter { it != "%%" }
            .toList()
}
