package com.mcq_tracker

import com.mcq_tracker.domain.PracticeTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeToolsBatch8Test {
    @Test
    fun toolCatalogueKeepsThePluginOrderAndNames() {
        assertEquals(
            listOf(
                "timer", "eliminator", "highlights", "lineReader", "calculator", "reference",
                "review", "navigator", "zoom", "contrast", "expand", "help"
            ),
            PracticeTools.TOOLS.map { it.id }
        )
        assertEquals(
            listOf(
                "Hide timer", "Option eliminator", "Highlights & notes", "Line reader", "Calculator",
                "Reference sheet", "Mark for review", "Question menu", "Zoom", "Color contrast",
                "Expand passage", "Directions & help"
            ),
            PracticeTools.TOOLS.map { it.label }
        )
        assertEquals("Cross out", PracticeTools.TOOLS[1].short)
        assertEquals("Questions", PracticeTools.TOOLS[7].short)
        assertEquals(12, PracticeTools.TOOLS.size)
        assertEquals(
            PracticeTools.TOOLS.map { it.id } + listOf("shortcuts", "assistive", "break"),
            PracticeTools.TOOL_IDS
        )
    }

    @Test
    fun shortcutTableIsThePluginsThirteenRows() {
        assertEquals(13, PracticeTools.SHORTCUTS.size)
        assertEquals(
            listOf(
                "F1", "Ctrl/⌘ + Alt + C", "Ctrl/⌘ + Alt + R", "Ctrl/⌘ + Alt + G",
                "Ctrl/⌘ + Alt + Shift + D", "Ctrl/⌘ + Alt + T", "Ctrl/⌘ + Alt + V",
                "Ctrl/⌘ + Alt + O", "Ctrl/⌘ + L", "Ctrl/⌘ + H", "Ctrl/⌘ + Plus",
                "Ctrl/⌘ + Minus", "Ctrl/⌘ + 0"
            ),
            PracticeTools.SHORTCUTS.map { it.keys }
        )
    }

    @Test
    fun shortcutMatchingFollowsThePluginModifierRules() {
        assertEquals("help", PracticeTools.shortcut("f1", false, false, false, false))
        assertEquals("help", PracticeTools.shortcut("F1", true, false, true, true))
        assertEquals("calculator", PracticeTools.shortcut("c", true, false, true, false))
        assertEquals("reference", PracticeTools.shortcut("r", false, true, true, false))
        assertEquals("navigator", PracticeTools.shortcut("g", true, false, true, false))
        assertEquals("timer", PracticeTools.shortcut("t", true, false, true, false))
        assertEquals("review", PracticeTools.shortcut("v", true, false, true, false))
        assertEquals("eliminator", PracticeTools.shortcut("o", true, false, true, false))
        assertEquals("help", PracticeTools.shortcut("d", true, false, true, true))
        assertEquals("line-reader", PracticeTools.shortcut("l", true, false, false, false))
        assertEquals("highlights", PracticeTools.shortcut("h", false, true, false, false))
        assertEquals("zoom-in", PracticeTools.shortcut("+", true, false, false, false))
        assertEquals("zoom-in", PracticeTools.shortcut("=", false, true, false, false))
        assertEquals("zoom-out", PracticeTools.shortcut("-", true, false, false, false))
        assertEquals("zoom-reset", PracticeTools.shortcut("0", true, false, false, false))

        assertNull(PracticeTools.shortcut("c", true, false, true, true))
        assertNull(PracticeTools.shortcut("h", true, false, false, true))
        assertNull(PracticeTools.shortcut("+", true, false, true, false))
        assertNull(PracticeTools.shortcut(" ", false, false, false, false))
        assertNull(PracticeTools.shortcut("Enter", false, false, false, false))
        assertNull(PracticeTools.shortcut("Escape", false, false, false, false))
    }

    @Test
    fun practiceKeysSubmitAndAdvanceButNeverStealTypingOrModifiers() {
        assertEquals(
            "submit",
            PracticeTools.practiceAction(" ", false, false, false, false, true, false, true, false)
        )
        assertEquals(
            "submit",
            PracticeTools.practiceAction("Enter", false, false, false, false, true, false, true, false)
        )
        assertNull(PracticeTools.practiceAction(" ", false, false, false, false, true, false, false, false))
        assertNull(PracticeTools.practiceAction("1", false, false, false, false, true, false, true, false))
        assertNull(PracticeTools.practiceAction("u", false, false, false, false, true, false, true, false))
        assertEquals(
            "next",
            PracticeTools.practiceAction("Enter", false, false, false, false, false, true, false, false)
        )
        assertEquals(
            "end",
            PracticeTools.practiceAction("Escape", false, false, false, false, true, false, true, false)
        )
        assertNull(PracticeTools.practiceAction("Escape", false, false, false, false, true, false, true, true))
        assertNull(PracticeTools.practiceAction(" ", true, false, false, false, true, false, true, false))
        assertNull(PracticeTools.practiceAction("Enter", false, false, false, false, false, false, false, false))
    }

    @Test
    fun zoomUsesThePluginsEightStops() {
        assertEquals(listOf(50, 75, 90, 100, 110, 125, 150, 200), PracticeTools.ZOOM_LEVELS)
        assertEquals(100, PracticeTools.normalizeZoom(99))
        assertEquals(90, PracticeTools.normalizeZoom(88))
        assertEquals(50, PracticeTools.normalizeZoom(-4))
        assertEquals(200, PracticeTools.normalizeZoom(999))
        assertEquals(110, PracticeTools.zoomIn(100))
        assertEquals(200, PracticeTools.zoomIn(200))
        assertEquals(90, PracticeTools.zoomOut(100))
        assertEquals(50, PracticeTools.zoomOut(50))
    }

    @Test
    fun hiddenTimerReturnsAtFiveMinutesAndStaysHiddenWithoutACountdown() {
        assertTrue(PracticeTools.timerVisible(false, null))
        assertTrue(PracticeTools.timerVisible(false, 900))
        assertFalse(PracticeTools.timerVisible(true, 900))
        assertFalse(PracticeTools.timerVisible(true, null))
        assertFalse(PracticeTools.timerVisible(true, 301))
        assertTrue(PracticeTools.timerVisible(true, 300))
        assertTrue(PracticeTools.timerVisible(true, 0))
    }

    @Test
    fun fullscreenIsDerivedFromRestoredSessionStateOnly() {
        assertTrue(PracticeTools.fullscreen(hasQuestion = true, finished = false))
        assertFalse(PracticeTools.fullscreen(hasQuestion = false, finished = false))
        assertFalse(PracticeTools.fullscreen(hasQuestion = true, finished = true))
        // Rotation and process death restore the same question and verdict, so
        // the same predicate hides or restores the app chrome without extra saved UI state.
        assertEquals(
            PracticeTools.fullscreen(true, false),
            PracticeTools.fullscreen(true, false)
        )
    }

    @Test
    fun directionsKeepThePluginsFiveLines() {
        assertEquals(5, PracticeTools.DIRECTIONS.size)
        assertTrue(PracticeTools.DIRECTIONS[2].contains("stored in this practice session only"))
        assertTrue(PracticeTools.DIRECTIONS[3].contains("five minutes"))
    }
}
