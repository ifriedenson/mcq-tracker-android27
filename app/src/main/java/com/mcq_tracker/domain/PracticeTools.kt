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

    val TOOLS: List<Tool> = listOf(
        Tool("timer", "Hide timer", "Timer", "Hide the timer while you work. It comes back with a five-minute warning.", "timer"),
        Tool("eliminator", "Option eliminator", "Cross out", "Cross out choices you think are wrong, and undo them if you change your mind.", "strikethrough"),
        Tool("highlights", "Highlights & notes", "Highlight", "Highlight a selection, keep a note and see every highlight for this question.", "highlighter"),
        Tool("lineReader", "Line reader", "Line reader", "Shadow everything except the band under the pointer while you read.", "scan-line"),
        Tool("calculator", "Calculator", "Calculator", "A local basic or scientific calculator. It works offline and sends nothing.", "calculator"),
        Tool("reference", "Reference sheet", "Reference", "The standard SAT math reference formulas.", "book-open"),
        Tool("review", "Mark for review", "Flag", "Flag this question so the question menu can bring you back.", "bookmark"),
        Tool("navigator", "Question menu", "Questions", "See answered, skipped and flagged questions, then jump to any of them.", "list"),
        Tool("zoom", "Zoom", "Zoom", "Zoom the question in or out, or reset it to 100%.", "zoom-in"),
        Tool("contrast", "Color contrast", "Contrast", "Switch the question to a high-contrast black-on-white surface.", "contrast"),
        Tool("expand", "Expand passage", "Expand", "Give the passage the whole pane while you read.", "maximize-2"),
        Tool("help", "Directions & help", "Help", "How the tools work, with the keyboard shortcuts.", "help-circle"),
    )

    /** Drawer IDs plus the entries that live outside the grid in the plugin. */
    val TOOL_IDS: List<String> = TOOLS.map { it.id } + listOf("shortcuts", "assistive", "break")

    data class Shortcut(val keys: String, val action: String, val label: String)

    val SHORTCUTS: List<Shortcut> = listOf(
        Shortcut("F1", "help", "Open or close directions and help"),
        Shortcut("Ctrl/⌘ + Alt + C", "calculator", "Open or close the calculator"),
        Shortcut("Ctrl/⌘ + Alt + R", "reference", "Open or close the reference sheet"),
        Shortcut("Ctrl/⌘ + Alt + G", "navigator", "Open or close the question menu"),
        Shortcut("Ctrl/⌘ + Alt + Shift + D", "help", "Open or close directions"),
        Shortcut("Ctrl/⌘ + Alt + T", "timer", "Hide or show the timer"),
        Shortcut("Ctrl/⌘ + Alt + V", "review", "Mark this question for review"),
        Shortcut("Ctrl/⌘ + Alt + O", "eliminator", "Turn the option eliminator on or off"),
        Shortcut("Ctrl/⌘ + L", "line-reader", "Turn the line reader on or off"),
        Shortcut("Ctrl/⌘ + H", "highlights", "Open or close highlights and notes"),
        Shortcut("Ctrl/⌘ + Plus", "zoom-in", "Zoom in"),
        Shortcut("Ctrl/⌘ + Minus", "zoom-out", "Zoom out"),
        Shortcut("Ctrl/⌘ + 0", "zoom-reset", "Zoom back to 100%"),
    )

    val DIRECTIONS: List<String> = listOf(
        "Mark a question with the bookmark when you want to come back to it. The question menu lists every flagged and skipped question in this session.",
        "The option eliminator crosses out wrong choices. Click a crossed-out choice again to bring it back, and clear them all from the tool panel.",
        "Highlights & notes keeps the text you select, a colour and your note for this question. It is stored in this practice session only.",
        "The line reader shadows the passage except for the band under your pointer. The timer can be hidden, and it returns five minutes before a Quick Practice session ends.",
        "The calculator and reference sheet are local: no network request, no account and no College Board code.",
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
}
