package com.mcq_tracker.domain

/**
 * Port of `src/welcome.js:5-77`: the module descriptions and the seven
 * first-run presets, with the plugin's exact names, order, copy, module flags
 * and adaptive switches.
 *
 * This is the data model the app was missing. It is not wired to a module
 * registry yet: Android has no Cards, Calendar, Assignments or AI surface, and
 * no setting that receives `quickAdaptive` or `cards.adaptiveFrequency`.
 * Shipping switches that toggle nothing would be a shell, so the presets stay
 * data-only until those modules exist.
 */
object ModulePresets {
    data class ModuleInfo(
        val id: String,
        val label: String,
        val description: String
    )

    data class Flags(
        val mcq: Boolean = true,
        val cards: Boolean = true,
        val calendar: Boolean = true,
        val assignments: Boolean = false,
        val ai: Boolean = false,
        val reference: Boolean = true,
        val quickAdaptive: Boolean = false,
        val cardsAdaptiveFrequency: Boolean = false
    )

    data class Preset(
        val id: String,
        val label: String,
        val description: String,
        val modules: Flags,
        val adaptive: Boolean = false,
        val adaptiveFrequency: Boolean = false
    )

    val MODULES = listOf(
        ModuleInfo(
            "mcq",
            "MCQ Tracker",
            "Practice questions from your notes, weak spots, timed tests and file import."
        ),
        ModuleInfo(
            "cards",
            "Flashcards",
            "Flashcards, vocabulary, cloze and image-occlusion flashcards with spaced review. On by default."
        ),
        ModuleInfo(
            "calendar",
            "Calendar",
            "Classes and exams from an .ics schedule, countdowns and class notes. On by default."
        ),
        ModuleInfo(
            "assignments",
            "Assignments",
            "A local gradebook and task list: weighted course grades, final-score planning and a credit-weighted GPA."
        ),
        ModuleInfo(
            "ai",
            "AI features",
            "Optional tutor chat, AI grading and document import. Importing a PDF or document into questions needs AI; practice, flashcards and review do not. Nothing is sent until you turn it on and add a key."
        ),
        ModuleInfo(
            "reference",
            "Reference",
            "A local formula sheet, constants, unit converter, graph plotter, periodic table, AP resources and an unofficial AP score estimator. On by default."
        )
    )

    val PRESETS = listOf(
        Preset(
            id = "ap",
            label = "AP courses",
            description = "Questions, cards, the exam calendar, assignments and AP resources/score tools. AI stays off.",
            modules = Flags(mcq = true, cards = true, calendar = true, assignments = true, ai = false, reference = true),
            adaptive = true,
            adaptiveFrequency = true
        ),
        Preset(
            id = "sat",
            label = "SAT prep",
            description = "Practice questions and adaptive review. Cards, calendar and AI stay off until you want them.",
            modules = Flags(mcq = true, cards = false, calendar = false, assignments = true, ai = false, reference = false),
            adaptive = true
        ),
        Preset(
            id = "university",
            label = "University courses",
            description = "Questions, cards and the calendar, with adaptive session sizing on. AI and Reference stay off.",
            modules = Flags(mcq = true, cards = true, calendar = true, assignments = true, ai = false, reference = false),
            adaptive = true,
            adaptiveFrequency = true
        ),
        Preset(
            id = "language",
            label = "Language learning",
            description = "Questions and vocabulary flashcards. Calendar, AI and Reference stay off.",
            modules = Flags(mcq = true, cards = true, calendar = false, assignments = false, ai = false, reference = false),
            adaptiveFrequency = true
        ),
        Preset(
            id = "stem",
            label = "STEM problem sets",
            description = "Questions and the local Reference panel, with adaptive session sizing on. Flashcards, calendar and AI stay off.",
            modules = Flags(mcq = true, cards = false, calendar = false, assignments = true, ai = false, reference = true),
            adaptive = true
        ),
        Preset(
            id = "flashcards",
            label = "Just flashcards",
            description = "Flashcards only. Questions, calendar, AI and Reference stay off.",
            modules = Flags(mcq = false, cards = true, calendar = false, assignments = false, ai = false, reference = false),
            adaptiveFrequency = true
        ),
        Preset(
            id = "off",
            label = "Everything off",
            description = "Start quiet; turn modules on later under Settings, Global, Modules.",
            modules = Flags(mcq = false, cards = false, calendar = false, assignments = false, ai = false, reference = false)
        )
    )

    fun byId(id: String): Preset? = PRESETS.firstOrNull { it.id == id }

    /** `applyWelcomePreset`: the preset's module flags plus its adaptive switches. */
    fun apply(preset: Preset): Flags = preset.modules.copy(
        quickAdaptive = preset.modules.quickAdaptive || preset.adaptive,
        cardsAdaptiveFrequency = preset.modules.cardsAdaptiveFrequency || preset.adaptiveFrequency
    )

    /** The module ids in the plugin's order; they are the registry's keys. */
    val IDS: List<String> = MODULES.map { it.id }

    /**
     * The stored key of one module switch. The id is stable, so the key is too:
     * a later rename of a label never loses the value.
     */
    fun storedKey(id: String): String = "module.$id"

    fun byModule(id: String): ModuleInfo? = MODULES.firstOrNull { it.id == id }

    /** The switch of one module; an unknown id is off, never on by accident. */
    fun on(flags: Flags, id: String): Boolean = when (id) {
        "mcq" -> flags.mcq
        "cards" -> flags.cards
        "calendar" -> flags.calendar
        "assignments" -> flags.assignments
        "ai" -> flags.ai
        "reference" -> flags.reference
        else -> false
    }

    /** One switch flipped, the other five left exactly as they were. */
    fun with(flags: Flags, id: String, enabled: Boolean): Flags = when (id) {
        "mcq" -> flags.copy(mcq = enabled)
        "cards" -> flags.copy(cards = enabled)
        "calendar" -> flags.copy(calendar = enabled)
        "assignments" -> flags.copy(assignments = enabled)
        "ai" -> flags.copy(ai = enabled)
        "reference" -> flags.copy(reference = enabled)
        else -> flags
    }

    /** The module ids whose switch differs, in the plugin's order. */
    fun changed(before: Flags, after: Flags): List<String> = IDS.filter { on(before, it) != on(after, it) }

    /** A preset as a full switch state; an unknown id changes nothing (`null`). */
    fun presetFlags(id: String): Flags? = byId(id)?.let { apply(it) }

    /** The registry state from the seven stored booleans; a missing value keeps its default. */
    fun fromStored(values: Map<String, Boolean>): Flags {
        var flags = Flags()
        for (id in IDS) values[id]?.let { flags = with(flags, id, it) }
        return flags
    }

    /** The six values as stored; `null` means the switch was never written. */
    fun storedValues(flags: Flags): Map<String, Boolean> = IDS.associateWith { on(flags, it) }
}
