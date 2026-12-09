package com.mcq_tracker

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * The accessibility rules that can be checked without a device.
 *
 * 1. Every `a11y_` label exists in both languages with the same format arguments.
 * 2. The touch target token is still 48 dp, the size both the Compose components
 *    and the plugin's `ui-conventions.md` ask for.
 * 3. Any screen that animates must read the system motion flag rather than
 *    running an animation the user asked to remove. The project draws no
 *    `AnimatedVisibility`, `animate*` or `Transition` today, so this test is a
 *    guard: the first screen that adds one has to name the flag.
 */
class A11yRulesTest {
    private val english = parse("values")
    private val spanish = parse("values-es")

    @Test
    fun everyAccessibilityLabelHasBothLanguages() {
        val keys = english.keys.filter { it.startsWith("a11y_") }
        assertTrue("No a11y_ labels were found", keys.size >= 1)
        val missing = keys.toSet() - spanish.keys
        assertEquals("Missing Spanish a11y labels: ${missing.sorted()}", emptySet<String>(), missing)
        val mismatched = keys.filter { english.args[it] != spanish.args[it] }
            .map { key -> "$key: en=${english.args[key]} es=${spanish.args[key]}" }
        assertEquals("a11y format arguments differ: $mismatched", emptyList<String>(), mismatched)
    }

    @Test
    fun theTouchTargetTokenIsStill48Dp() {
        val source = read("ui/tokens/Spacing.kt")
        assertTrue(
            "touchMin is no longer 48.dp, so the target-size rule in docs/a11y-audit.md is stale",
            source.contains("val touchMin = 48.dp")
        )
    }

    @Test
    fun everyAnimatedScreenNamesTheSystemMotionFlag() {
        val screens = File(sourceRoot(), "ui").walkTopDown()
            .filter { it.isFile && it.name.endsWith(".kt") }
            .filter { file ->
                val text = file.readText()
                Regex("\\bAnimatedVisibility\\b|\\banimate[A-Z]\\w*\\(").containsMatchIn(text)
            }
            .toList()
        val unnamed = screens.filterNot { file ->
            val text = file.readText()
            text.contains("ANIMATOR_DURATION_SCALE") ||
                text.contains("MotionDurationScale") ||
                text.contains("A11y.motionEnabled")
        }
        assertEquals(
            "These files animate without checking the system motion flag: ${unnamed.map { it.name }}",
            emptyList<File>(),
            unnamed
        )
    }

    private fun sourceRoot(): File = listOf(
        File("src/main/java/com/mcq_tracker"),
        File("app/src/main/java/com/mcq_tracker")
    ).firstOrNull { it.isDirectory } ?: error("Cannot find the source folder")

    private fun read(relative: String): String {
        val file = listOf(
            File("src/main/java/com/mcq_tracker/$relative"),
            File("app/src/main/java/com/mcq_tracker/$relative")
        ).firstOrNull { it.isFile } ?: error("Cannot find $relative")
        return file.readText()
    }

    private data class Table(val keys: Set<String>, val args: Map<String, List<String>>)

    private fun parse(folder: String): Table {
        val file = listOf(
            File("src/main/res/$folder/strings.xml"),
            File("app/src/main/res/$folder/strings.xml")
        ).firstOrNull { it.isFile } ?: error("Cannot find $folder/strings.xml")
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val keys = LinkedHashSet<String>()
        val args = LinkedHashMap<String, List<String>>()
        val nodes = document.getElementsByTagName("string")
        for (index in 0 until nodes.length) {
            val element = nodes.item(index) as Element
            val key = element.getAttribute("name")
            keys.add(key)
            args[key] = arguments(element.textContent)
        }
        return Table(keys, args)
    }

    private fun arguments(text: String): List<String> =
        Regex("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z%]")
            .findAll(text)
            .map { it.value }
            .filter { it != "%%" }
            .toList()
}
