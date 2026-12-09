package com.mcq_tracker.domain

/**
 * Port of `src/practice-tools.js`: the Bluebook tool catalogue, the physical
 * keyboard map, zoom levels, timer visibility and the help copy. Pure data so
 * the drawer and shortcuts can be tested without a Compose host.
 */
object PracticeTools {
    data class Tool(
        val id: String,
        val label: String,
        val short: String,
        val description: String,
        val icon: String,
    )

    /**
     * The catalogue holds string keys, not finished sentences: the drawer turns
     * them into words in the user's language.
     */
    val TOOLS: List<Tool> = listOf(
        Tool("timer", "practice_tool_timer_label", "practice_tool_timer_short", "practice_tool_timer_description", "timer"),
        Tool("eliminator", "practice_tool_eliminator_label", "practice_tool_eliminator_short", "practice_tool_eliminator_description", "strikethrough"),
        Tool("highlights", "practice_tool_highlights_label", "practice_tool_highlights_short", "practice_tool_highlights_description", "highlighter"),
        Tool("lineReader", "practice_tool_line_reader_label", "practice_tool_line_reader_short", "practice_tool_line_reader_description", "scan-line"),
        Tool("calculator", "practice_tool_calculator_label", "practice_tool_calculator_short", "practice_tool_calculator_description", "calculator"),
        Tool("reference", "practice_tool_reference_label", "practice_tool_reference_short", "practice_tool_reference_description", "book-open"),
        Tool("review", "practice_tool_review_label", "practice_tool_review_short", "practice_tool_review_description", "bookmark"),
        Tool("navigator", "practice_tool_navigator_label", "practice_tool_navigator_short", "practice_tool_navigator_description", "list"),
        Tool("zoom", "practice_tool_zoom_label", "practice_tool_zoom_short", "practice_tool_zoom_description", "zoom-in"),
        Tool("contrast", "practice_tool_contrast_label", "practice_tool_contrast_short", "practice_tool_contrast_description", "contrast"),
        Tool("expand", "practice_tool_expand_label", "practice_tool_expand_short", "practice_tool_expand_description", "maximize-2"),
        Tool("help", "practice_tool_help_label", "practice_tool_help_short", "practice_tool_help_description", "help-circle"),
    )

    /** Drawer IDs plus the entries that live outside the grid in the plugin. */
    val TOOL_IDS: List<String> = TOOLS.map { it.id } + listOf("shortcuts", "assistive", "break")

    data class Shortcut(val keys: String, val action: String, val label: String)

    val SHORTCUTS: List<Shortcut> = listOf(
        Shortcut("F1", "help", "practice_shortcut_help"),
        Shortcut("Ctrl/⌘ + Alt + C", "calculator", "practice_shortcut_calculator"),
        Shortcut("Ctrl/⌘ + Alt + R", "reference", "practice_shortcut_reference"),
        Shortcut("Ctrl/⌘ + Alt + G", "navigator", "practice_shortcut_navigator"),
        Shortcut("Ctrl/⌘ + Alt + Shift + D", "help", "practice_shortcut_help_directions"),
        Shortcut("Ctrl/⌘ + Alt + T", "timer", "practice_shortcut_timer"),
        Shortcut("Ctrl/⌘ + Alt + V", "review", "practice_shortcut_review"),
        Shortcut("Ctrl/⌘ + Alt + O", "eliminator", "practice_shortcut_eliminator"),
        Shortcut("Ctrl/⌘ + L", "line-reader", "practice_shortcut_line_reader"),
        Shortcut("Ctrl/⌘ + H", "highlights", "practice_shortcut_highlights"),
        Shortcut("Ctrl/⌘ + Plus", "zoom-in", "practice_shortcut_zoom_in"),
        Shortcut("Ctrl/⌘ + Minus", "zoom-out", "practice_shortcut_zoom_out"),
        Shortcut("Ctrl/⌘ + 0", "zoom-reset", "practice_shortcut_zoom_reset"),
    )

    val DIRECTIONS: List<String> = listOf(
        "practice_directions_1",
        "practice_directions_2",
        "practice_directions_3",
        "practice_directions_4",
        "practice_directions_5",
    )

    val ZOOM_LEVELS: List<Int> = listOf(50, 75, 90, 100, 110, 125, 150, 200)
    const val ZOOM_MIN = 50
    const val ZOOM_MAX = 200
    const val TIMER_WARNING_SECONDS = 300L

    /**
     * The plugin's keyboard map (`practiceToolShortcut`). Plain Space, Enter
     * and Escape deliberately return null so the question keeps them.
     */
    fun shortcut(key: String, ctrl: Boolean, meta: Boolean, alt: Boolean, shift: Boolean): String? {
        val name = key.lowercase()
        val mod = ctrl || meta
        if (name == "f1") return "help"
        if (mod && !alt && (name == "+" || name == "=")) return "zoom-in"
        if (mod && !alt && name == "-") return "zoom-out"
        if (mod && !alt && name == "0") return "zoom-reset"
        if (mod && alt) {
            if (shift && name == "d") return "help"
            if (shift) return null
            return when (name) {
                "c" -> "calculator"
                "r" -> "reference"
                "g" -> "navigator"
                "t" -> "timer"
                "v" -> "review"
                "o" -> "eliminator"
                else -> null
            }
        }
        if (mod && !shift && name == "h") return "highlights"
        if (mod && !shift && name == "l") return "line-reader"
        return null
    }

    /**
     * Port of `practice-keys.js`: Space/Enter submit or advance, Escape ends,
     * and modifiers, text entry and non-question states keep their own keys.
     */
    fun practiceAction(
        key: String,
        ctrl: Boolean,
        meta: Boolean,
        alt: Boolean,
        shift: Boolean,
        question: Boolean,
        result: Boolean,
        submitReady: Boolean,
        textEntry: Boolean,
    ): String? {
        if (ctrl || meta || alt || shift) return null
        if (textEntry) return null
        val name = key.lowercase()
        if (name == "escape") return "end"
        if (name != " " && name != "spacebar" && name != "enter") return null
        if (question) return if (submitReady) "submit" else null
        if (result) return "next"
        return null
    }

    fun normalizeZoom(value: Int): Int {
        val clamped = value.coerceIn(ZOOM_MIN, ZOOM_MAX)
        return ZOOM_LEVELS.minByOrNull { kotlin.math.abs(it - clamped) } ?: 100
    }

    fun zoomIn(value: Int): Int {
        val current = normalizeZoom(value)
        return ZOOM_LEVELS.firstOrNull { it > current } ?: current
    }

    fun zoomOut(value: Int): Int {
        val current = normalizeZoom(value)
        return ZOOM_LEVELS.lastOrNull { it < current } ?: current
    }

    /** A hidden timer returns at the five-minute mark; a counted-up timer stays hidden. */
    fun timerVisible(hidden: Boolean, secondsLeft: Long?): Boolean {
        if (!hidden) return true
        return secondsLeft != null && secondsLeft <= TIMER_WARNING_SECONDS
    }

    /**
     * The plugin hides Obsidian's mobile chrome while a question or its result
     * is active. Android derives the same state from the restored session so a
     * rotation or process death cannot strand the chrome hidden on another screen.
     */
    fun fullscreen(hasQuestion: Boolean, finished: Boolean): Boolean = hasQuestion && !finished

    /**
     * The plugin's unscheduled break is its own row (`break-<time>`), never a
     * scheduled question, so taking one cannot spend a question from the queue.
     */
    const val BREAK_TOOL = "break"

    fun breakId(now: Long): String = "break-$now"

    fun isBreak(id: String): Boolean = id.startsWith("break-")

    /**
     * The question menu lists the questions the user opened, like
     * `practice-tools.js` does; asking for the whole queue shows every row.
     */
    fun visibleIndexes(ids: List<String>, visited: Set<String>, showAll: Boolean): List<Int> =
        if (showAll) ids.indices.toList() else ids.indices.filter { ids[it] in visited }
}
