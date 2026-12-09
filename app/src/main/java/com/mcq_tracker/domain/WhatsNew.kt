package com.mcq_tracker.domain

/**
 * Port of `src/whats-new.js`: bundled release notes and the per-install seen
 * version. The plugin's mechanism is reused; the entries are Android releases,
 * because this app has its own history.
 */
object WhatsNew {
    data class Release(val version: String, val date: String, val title: String, val bullets: List<String>)

    data class State(val seenVersion: String = "", val seenAt: String = "")

    val RELEASES = listOf(
        Release(
            version = "0.43.0",
            date = "December 9, 2026",
            title = "Spanish: the whole app in two languages",
            bullets = listOf(
                "Every screen now reads its text from a string table in English and in Spanish. Android picks the language from the phone: a Spanish phone shows Spanish and an English phone shows English, with no restart.",
                "English is unchanged: the same words, in the same places, on every screen.",
                "Counts use the right plural form in both languages, and dates and week names follow the phone's language.",
                "Question text, prompt and rubric content, the bundled release notes and official College Board course, section and exam names stay in English on purpose.",
                "The two languages hold the same 2273 keys, and a test fails the build when a key or a format argument is missing from one of them."
            )
        ),
        Release(
            version = "0.41.0",
            date = "December 6, 2026",
            title = "Flashcards: archive and local import/export",
            bullets = listOf(
                "Flashcards now has an Import / export screen. It imports Spaced Repetition blocks, Anki text, Quizlet, CSV, Markdown tables, plain Markdown and all seven SFC fenced card types; each becomes an ordinary local card.",
                "Export writes Quizlet, Anki text, CSV, Markdown tables, Mochi EDN or the plugin's schema-1 card archive. The archive saves and opens through the system file picker and can skip or overwrite existing cards by id or source path.",
                "The archive uses each card's full note text, so an image-occlusion card keeps its image path, mask box, hidden label, source path and review history instead of losing them on export.",
                "A card row now shows a short back preview and its source path. Opening the source note and rendering Markdown/embeds still need a vault, so those remain the named blocker rather than a dead control.",
                "Room stays at v25: the transfer screen stores no new table. APKG/PDF/GIFT/external-app adapters, AnkiConnect/CouchDB sync and AI card generation remain named boundaries."
            )
        ),
        Release(
            version = "0.40.0",
            date = "December 6, 2026",
            title = "Insights: the local dashboard and knowledge record",
            bullets = listOf(
                "Insights now opens on the plugin's Overview: practice and gradebook grades, course health, FSRS memory, the next seven days of review load, study activity, a 12-week heatmap and the nearest exam's readiness.",
                "Every figure is read from local questions, cards, assignments, Study Workspace rows and study sessions. The practice grade uses the plugin's 90/80/70/60 letter scale and is kept separate from the weighted assignment gradebook.",
                "Courses to watch uses the existing course-health thresholds: a 75% attendance target, a 14-day exam window and three logged sessions before attendance is judged.",
                "The knowledge record now indexes the bodies of service-export notes stored in Room: headings, definitions, bold terms, formulas and cloze markers. Linked question evidence, coverage, due concepts and error-tag misconceptions stay local.",
                "Vault source notes are not retained, so the knowledge record can only index imported note bodies and cannot open a source note. The panel states this instead of pretending a vault exists.",
                "`mcq-dashboard` embeds inside Markdown notes still need a note editor and embed renderer; Android has neither, so that row stays Missing.",
                "No new table is stored, so the Room schema stays at v25 with no migration."
            )
        ),
        Release(
            version = "0.39.0",
            date = "December 6, 2026",
            title = "Data: study bundles, local notes and write-back copies",
            bullets = listOf(
                "A new Data screen browses every local question, card and imported note, with search, pinned rows and a preview. It replaces the vault browser with the notes this app actually owns.",
                "Export builds the plugin's study bundle: one stored ZIP with README.md, manifest.json and question/card note Markdown under questions/ and cards/. It is written through the system file picker and can be shared.",
                "Import reads the same ZIP, validates its schema, plugin name, paths and 20,000-note bound, then previews creates, identical notes and conflicts. A different local note is never overwritten.",
                "Study-bundle notes are rebuilt from the local rows because Android has no vault to copy byte for byte. The properties and headings are the plugin's; the app states this rather than pretending it kept the original note text.",
                "Write back a copy of one question or card note through the file picker. Automatic write-back into the original vault note still needs a vault and a persistent source URI.",
                "CouchDB sync remains a stated boundary: there is no server URL, credentials or transport on this phone. The local offline queue stays latent because Room writes are atomic.",
                "No new table is stored, so the Room schema stays at v25 with no migration."
            )
        ),
        Release(
            version = "0.38.0",
            date = "December 6, 2026",
            title = "Today: study plan, readings, tasks and the due queue",
            bullets = listOf(
                "Today now uses the plugin's live count line, hidden-items link and ordered dashboard: reminder, starter checklist, study plan, readings, next exam, daily quiz, tasks, focus, merged due queue and flashcards.",
                "The merged due queue combines due and new questions with flashcards and vocabulary, puts due before new and the oldest review first, and applies the daily cap to the whole list. The queue dialog can start either practice screen.",
                "The Tasks card uses the plugin's review-first wording and the nearest three assignment deadlines, with the estimated today, next-seven-days and overdue workload.",
                "The Study plan card reads a local topic-planner exam date and shows its countdown, readiness evidence, due/new/card counts, lecture/reading/assignment work and Start 10 min / Cram 10 min actions.",
                "Reading plans are now local: the plugin's reading-plan block parser, reading days, off days, page distribution and behind/today chunk calculations drive a real Readings card and a local progress editor.",
                "The Next up card uses the next local exam plan and recommends the matching AP released-FRQ resource. A calendar class card is not invented because Android has no class calendar.",
                "The flashcards card shows local due/new counts and opens the card review screen. Pending AI grades remain unavailable because no AI grader is configured.",
                "Reading plans live in a new Room table, so the schema moves from v24 to v25 with a real additive migration."
            )
        ),
        Release(
            version = "0.37.0",
            date = "December 6, 2026",
            title = "Import app exports, documents and paper scans",
            bullets = listOf(
                "Service exports now import locally from Evernote .enex, Google Keep JSON/HTML, Airtable JSON/CSV, Notion CSV/Markdown, Bear Markdown and Roam JSON. Content decides the format, so a renamed export still works; the plugin's 500-note, 200,000-character, 60-tag and 40-character tag bounds are kept.",
                "Each record keeps its title, body, tags, created date, source service and URL as one local note in a new Room table, with the plugin's note Markdown, safe file names, (2) collision suffixes and repeated-import skip behaviour.",
                "A new Import app export screen accepts a picked file or pasted text and lists the imported notes. The plugin's empty, invalid JSON, missing note/page/record and binary-bundle errors use its exact wording.",
                "Word, PowerPoint, OpenDocument, text, Markdown, CSV, HTML and RTF documents now have a local reader with page ranges, the readability gate and the plugin's 9,000-character/5-page chunks. PDF text extraction still needs a PDF text engine; Android's PdfRenderer draws pages but does not expose their text.",
                "The exact AI extraction prompt, answer-key/carry blocks, reply splitter and provider request shape are ported behind the existing AgentProvider seam. No provider, key or network call is invented, so document-to-question import stays Partial.",
                "OCR keeps the plugin's vision prompt, cleanup and page-note builder, and the paper scanner keeps its JPEG checks, crop/rotation geometry and JPEG-backed PDF writer. A real run needs a configured vision provider and a camera capture screen, which this batch does not add.",
                "Imported notes live in a new Room table, so the schema moves from v23 to v24 with a real additive migration."
            )
        ),
        Release(
            version = "0.36.0",
            date = "December 6, 2026",
            title = "Study agent: prompts, context, tools and review",
            bullets = listOf(
                "The Study agent ports the plugin's Tutor and Agent modes, all four roles and all seven tutor commands with their exact prompt text. Chats, transcripts and settings stay in local Room tables.",
                "Context is opt-in: a local question or card note, a selected passage, @ mentions, saved memory and skill notes are included only while their switch is on. The local token budget uses four characters per token and refuses over 12,000.",
                "Agent mode can propose a new practice question, a flashcard or one safe section edit in fenced mcqtool blocks. Every action is parsed, shown for review and applied only after you approve it; a local edit journal can undo a created question or card.",
                "Questions and cards are searchable locally for cited excerpts, using the plugin's passage ranking and 5,000-character excerpt block. Citations point at local note paths because Android has no vault.",
                "Branches, local compaction, Markdown transcript preview, memory with secret redaction, projects, skill notes and PDF bounds are ported. PDF page extraction needs a document pipeline Android does not have, and a vault Markdown section edit cannot be applied.",
                "No provider, API key or OpenCode server is invented. Sending shows the one concrete blocker; a real run needs an OpenAI-compatible or Anthropic provider, its key in private settings and a network connection. OpenCode remains desktop-only.",
                "Agent chats and settings live in two new Room tables, so the schema moves from v22 to v23 with a real additive migration."
            )
        ),
        Release(
            version = "0.35.0",
            date = "December 6, 2026",
            title = "Flashcards: decks, review and the four schedulers",
            bullets = listOf(
                "Flashcards now has a local deck library with the plugin's empty-state wording, deck and course filters, search, due/new counts, quality triage and a review screen with flip or typed answers.",
                "The review loop ports the plugin's ladder, SM-2 and FSRS 5.4.1 scheduling, cram ratings and the Know / Do not know mother-cram loop. Intervals are the plugin's values, not new spacing, and switching a card's scheduler replays its local history.",
                "Typed cards use the plugin's strictness levels, accepted variants, small-typo matching, numeric/unit comparison and partial-credit rules. No AI grading is called.",
                "Image occlusion cards keep the image path, mask box and hidden label, but Android has no vault image resolver, so the mask is described rather than drawn over the diagram.",
                "Vault flashcards, note opening, 18 import and 8 export formats, AnkiConnect/CouchDB sync, plain-Markdown/SFC note rendering and AI generation remain stated boundaries rather than invented stand-ins.",
                "Cards and deck settings live in two new Room tables, so the schema moves from v21 to v22 with a real additive migration."
            )
        ),
        Release(
            version = "0.34.0",
            date = "December 6, 2026",
            title = "Assignments and weighted grades",
            bullets = listOf(
                "Assignments adds a local gradebook: title, course, type, due date, status, points, earned score, weight inside a category and an optional time estimate. Create, edit, mark done and delete work without a vault.",
                "Course grades use the plugin's weighted category maths and assignment-weight fallback. Missing work is zero, excused work is excluded, ungraded work waits for a score, and an empty course shows no grade instead of zero.",
                "The screen ports the plugin's workload buckets, credit-weighted and unweighted GPA, A–F letters and “what do I need on the final” estimate, with the Open/All/Graded task filters and exact empty-state wording.",
                "Assignment settings cover the default target grade, final weight, all six category weights, per-course credits, targets and final weights, and adding a course.",
                "Android has no vault, so assignments are local records rather than Markdown notes: opening a note, writing the Tasks checkbox and importing existing assignment notes remain the Assignments boundary.",
                "Assignments live in new Room tables, so the schema moves from v20 to v21 with a real additive migration. The other ten Study workspace tabs remain a boundary; this batch adds no tab."
            )
        ),
        Release(
            version = "0.33.0",
            date = "December 6, 2026",
            title = "Study statistics and Study Tools",
            bullets = listOf(
                "Study statistics ports the plugin's eleven read-only panels from real question and whole-note review histories: totals, answer mix, durable recall, heatmap, retention, memory, distributions, weekday rhythm, decks, day detail and leeches. Counts, windows and wording follow the plugin.",
                "Card-only numbers stay empty because Android has no card model: memory now, interval/ease/stability/difficulty, per-deck rows and retention by card maturity are not faked from question reviews. Durable recall also stays empty because the app does not store the plugin's recall-day log.",
                "The heatmap is rebuilt from stored review history, so trimming a history can lower it; the plugin's permanent counters survive trimming. Leeches are reconstructed for whole notes from their current again streak.",
                "Study Tools adds the plugin's Overview, Goals, Lectures and Cornell notes. Goals keep target minutes, due dates, +15m/+30m, Done, Reopen and Delete; lectures have the single and bulk lines with the plugin's issue wording; Cornell has the cue-first template, parser and generated Markdown.",
                "Android has no vault, so a created Cornell note is kept as local Markdown you can copy, not written to a file and not given Recall mode. That is the remaining Study Tools boundary.",
                "The plugin's web browser is closed as removed-at-source: version 1.308.2 deleted it, so it is not ported."
            )
        ),
        Release(
            version = "0.32.0",
            date = "December 6, 2026",
            title = "Courses, course health, time blocks and task repeats",
            bullets = listOf(
                "Courses adds local grades with a weighted average and letter, plus a lecture log. Lecture and absence counts now produce the plugin's attendance percentage, but the after-class attendance prompt still needs the missing class calendar.",
                "Course health reports Good, Watch or At-risk from grades, attendance, overdue tasks, the topic planner's exam date and the course folder, using the plugin's 75% and 14-day defaults and exact check wording.",
                "Time blocks store a title, day, start and end, type, course and notes. Day and Week show block counts and planned time, with the plugin's time normalisation and Monday-first weeks.",
                "Tasks finish their local half: rename a tag across tasks with a merge note, Remind lists due work inside the app, and daily, weekday and weekly repeats create the next task once when a task is completed.",
                "The plugin's retention forecast is ported and tested, but its tab stays deferred because the app still has no flashcard model to forecast.",
                "Courses, lectures, time blocks, task times and repeats reuse the existing Study workspace JSON row, so the Room schema stays at v20 with no migration."
            )
        ),
        Release(
            version = "0.31.0",
            date = "December 6, 2026",
            title = "Study Flow, Annotations and drafts that survive",
            bullets = listOf(
                "Study Flow captures the plugin's source path, excerpt, explanation and optional card draft, then tracks the excerpt through the inbox, reviewing and understood filters with the same counts and empty states.",
                "Mark an excerpt understood or delete it without touching the source note. The writing-session word count and Open source still need an active vault note, so that tab is Partial.",
                "Annotations keep a quote, question and answer together and search them by quote, question, answer or source. Use current selection and Open source still need a note editor, so that tab is Partial.",
                "Every Study form draft and the selected tab now live in the ViewModel's SavedStateHandle, so a half-written answer and the open section survive rotation and process death.",
                "Flow excerpts and annotations reuse the existing Study workspace JSON row, so no new Room migration is needed."
            )
        ),
        Release(
            version = "0.30.0",
            date = "December 6, 2026",
            title = "Study workspace: Deep Notes and Vocabulary",
            bullets = listOf(
                "Deep Notes runs the plugin's five Socratic prompts from a claim through assumptions, evidence, a counterexample and synthesis, with the same required answers, Back and Finish rules. No model is called.",
                "A finished Deep Notes session shows every saved answer; sessions stay in update order and can be deleted without touching a note.",
                "Vocabulary stores the plugin's term, definition, optional example, language and media fields, with search and the same due-date-then-term ordering.",
                "Again, Good and Easy move a word along the 1/3/7/21/60/120-day ladder, with the plugin's review, correct, streak, lapse and due counters; New words are due immediately.",
                "A bulk list accepts the plugin's term | definition | example | media lines, reports a bad line the same way and keeps media only when it looks like an embed, link or file.",
                "Both tabs reuse the Study workspace's Room row, so no schema migration is needed; saved sessions and words survive rotation, process death and a restart."
            )
        ),
        Release(
            version = "0.29.0",
            date = "December 6, 2026",
            title = "Study workspace: the local core",
            bullets = listOf(
                "Open the Study workspace from the bottom bar: one section picker and four working tabs, laid out like the plugin's tabbed workspace.",
                "Feynman cycles use the plugin's four prompts, require an answer before advancing, and score clarity, accuracy and simplicity from 1 to 5 with the same average and weak-dimension rule.",
                "The topic planner allocates remaining passes one per study day, leaves the buffer free before the exam, tracks progress and lists the same 14-day grid.",
                "Subjects keep their colour, folder, projects and absences; projects can be finished and reopened without creating a note.",
                "Tasks sort high priority first, then due date, then oldest, with done work last; exam tasks spread topic passes evenly before the exam.",
                "The workspace records live in a new Room row, so the schema moves to v20 with a real 19 to 20 migration."
            )
        ),
        Release(
            version = "0.28.0",
            date = "December 6, 2026",
            title = "Study reminder",
            bullets = listOf(
                "Turn on an optional once-a-day study reminder, after the hour you choose, with the plugin's exact counts: due questions first, then new questions, then the daily quiz.",
                "The reminder appears on Today and can be dismissed until tomorrow without changing the schedule.",
                "Operating-system notifications are separate and off by default. Android gets a real notification channel and a daily alarm that is re-armed after a reboot, an app update or a clock change.",
                "Android 13 and later ask for notification permission only when you turn that switch on or press Request permission; the in-app card still works when notifications are blocked.",
                "The alarm is inexact and may arrive after the hour, because Android 12 exact alarms need a separate permission the plugin never required."
            )
        ),
        Release(
            version = "0.27.0",
            date = "December 6, 2026",
            title = "Grading and pick modes: exact parity",
            bullets = listOf(
                "Written answers accept an algebraically equivalent polynomial, using the plugin's one-variable rules: x, numbers, parentheses, + - * / and whole powers from 0 to 12.",
                "Division by x, negative or fractional powers, functions, degree above 12 and malformed input are refused instead of guessed; a wrong expression never becomes correct.",
                "Practice and timed tests offer the plugin's eight pick modes: Smart mix (weighted), Adaptive mastery, Due for review, Never attempted, Missed last time, Cram, Flagged and Pure random.",
                "Adaptive mastery ranks weak course, unit, skill, test, tag and other facets from history, avoids repeating the missed question, and releases it after 75% mastery with at least five attempts.",
                "The importer now keeps topic, subtopic, exam, tags, declared question type and source note for adaptive similarity; the Room schema moves to v19."
            )
        ),
        Release(
            version = "0.26.0",
            date = "December 6, 2026",
            title = "Import trust: preflight, multi-paste and broken-note scan",
            bullets = listOf(
                "Check a folder, files, samples or pasted note before importing: note counts, missing answers, missing choices, duplicate ids and choice-count mismatches are reported first.",
                "Nothing is written when the preflight fails. A clean source waits for your Import button instead of writing on picker close.",
                "Paste many Quick add blocks at once; each Q: block becomes its own note, numbered when titles repeat, with the plugin's parser messages.",
                "Scan imported notes for broken ones. The scan only reports paths and problems; it never repairs or deletes a note."
            )
        ),
        Release(
            version = "0.25.0",
            date = "December 6, 2026",
            title = "Practice: tools, fullscreen and keyboard shortcuts",
            bullets = listOf(
                "Open Testing tools beside the question: the plugin's twelve tools, labels, options and help lines.",
                "Hide the timer until five minutes remain, cross out choices, use the local calculator, reference sheet, question menu, zoom, contrast and expanded passage.",
                "The practice question now hides the app's bottom navigation while it is active, and restores it on the result, Finish or back.",
                "Physical keyboards follow the plugin's map: Space or Enter submits and advances, Escape ends, and F1, Ctrl/Alt and Ctrl shortcuts open the tools. The help panel lists them.",
                "Highlights & notes still needs a live text selection and says so instead of pretending to work."
            )
        ),
        Release(
            version = "0.24.0",
            date = "December 6, 2026",
            title = "Practice: the SAT math reference sheet",
            bullets = listOf(
                "Open the standard SAT math reference sheet from any Practice question with the book icon.",
                "The sheet is the plugin's fixed seven-group formula list; it does not claim per-question reference entries that the plugin does not have.",
                "With no current question the sheet is unavailable, matching the plugin's testing-tool guard.",
                "This closes the Reference module."
            )
        ),
        Release(
            version = "0.23.0",
            date = "December 6, 2026",
            title = "Reference: AP scores and official links",
            bullets = listOf(
                "Estimate an AP score with the plugin's exact 2027 section weights and point values for all eight supported courses.",
                "Edit the practice cut scores, see the weighted composite and likely band, and ask what one section needs for a target score.",
                "Browse each course's official AP Central, AP Students, AP Classroom and exam-calendar links; they open in your browser.",
                "Saving practice-exam history or resource notes needs the plugin's Obsidian vault, so those actions remain a stated boundary."
            )
        ),
        Release(
            version = "0.22.0",
            date = "December 6, 2026",
            title = "Reference: geometry, 3D and vector fields",
            bullets = listOf(
                "Build Euclidean points, segments, lines, rays, circles, polygons, midpoints, intersections, parallels, perpendiculars, bisectors and circumcircles, with measurements and transforms.",
                "Render explicit and implicit 3D surfaces with the plugin's bounded software ray marcher, orbit camera, bounding box, LOD levels, points and parametric curves.",
                "Draw a P/Q vector field with normalized or magnitude-scaled arrows, the plugin's grid density and RK4 streamlines.",
                "Each workspace and its camera/options now survive a restart; the Room schema moves to v18."
            )
        ),
        Release(
            version = "0.21.0",
            date = "December 6, 2026",
            title = "Reference: folders, history, images and export",
            bullets = listOf(
                "Group graph rows into collapsible folders and hide individual expressions.",
                "Undo and redo expression-list changes with the plugin's 50-step cap; the graph and its history survive a restart.",
                "Choose a local background image and calibrate two image points with an opacity slider.",
                "Export the scene as PNG, the data table as CSV, or a paper-ready print sheet at the plugin's canvas size and DPI.",
                "Play/Pause sweeps a slider parameter across its bounds."
            )
        ),
        Release(
            version = "0.20.0",
            date = "December 6, 2026",
            title = "Reference: a fuller grapher",
            bullets = listOf(
                "Plot polar, parametric, implicit and inequality rows, plus points, point lists and sliders.",
                "Switch to complex domain coloring for the first expression in z, x and y.",
                "Edit a data table with computed columns and fit y ~ models with coefficients and R².",
                "Graph images, folders, history and PNG/CSV/print export were deferred to the next batch."
            )
        ),
        Release(
            version = "0.19.0",
            date = "December 6, 2026",
            title = "Reference: a Cartesian grapher",
            bullets = listOf(
                "Plot explicit Cartesian rows with the plugin's expression grammar, function definitions and parameters.",
                "Drag to pan, pinch or use the buttons to zoom, and toggle the grid, tick labels, pi ticks and degrees.",
                "Sampling stays bounded like the plugin; polar, implicit, parametric and regression rows are deferred."
            )
        ),
        Release(
            version = "0.18.0",
            date = "December 6, 2026",
            title = "Reference: units, calculator, structures and matrices",
            bullets = listOf(
                "Convert 60 units across 10 categories, including exact Celsius, Fahrenheit and kelvin offsets.",
                "The local basic/scientific calculator follows the plugin's restricted expression parser; complex mode is optional.",
                "Draw a supported SMILES structure on a canvas, and compute or solve matrices locally."
            )
        ),
        Release(
            version = "0.17.0",
            date = "December 6, 2026",
            title = "Reference: formulas, constants, elements and sheets",
            bullets = listOf(
                "Browse and search the bundled formulas and constants, with subject filters.",
                "The periodic table keeps the AP Chemistry masses and blanks, with an element detail card.",
                "The unit circle, trig identities, codon table and Punnett square work offline."
            )
        ),
        Release(
            version = "0.16.0",
            date = "December 6, 2026",
            title = "A focus timer and a study log",
            bullets = listOf(
                "Start 15, 25 or 45 minutes from Today; the clock survives a restart.",
                "Finishing logs the minutes and optional course, and you can add offline time by hand.",
                "Today shows today's minutes, the daily goal, the last seven days and the streak."
            )
        ),
        Release(
            version = "0.15.0",
            date = "December 6, 2026",
            title = "A daily quiz with its own streak",
            bullets = listOf(
                "Turn on a small daily set in Settings and start it from Today.",
                "The same day always gives the same questions, due ones first.",
                "A separate streak tracks completed days; earned freezes can cover a missed one."
            )
        ),
        Release(
            version = "0.14.0",
            date = "December 6, 2026",
            title = "Concept mastery, calibration and retention",
            bullets = listOf(
                "Insights groups practice by the source note behind each question.",
                "The dashboard shows accuracy at each confidence level.",
                "A retention trend counts repeat attempts and leaves the first try out."
            )
        ),
        Release(
            version = "0.13.0",
            date = "December 6, 2026",
            title = "Starter packs and a What's New page",
            bullets = listOf(
                "Load a 12-question AP World History pack or a 10-question SAT Math pack from Import.",
                "Both packs are original questions, with a worked explanation for every key.",
                "This page now lists what changed after an update."
            )
        ),
        Release(
            version = "0.12.0",
            date = "December 6, 2026",
            title = "A Pomodoro timer",
            bullets = listOf(
                "Run focus and break phases with Start, Pause, Reset and Skip.",
                "Choose the lengths, the long-break cadence and whether breaks start themselves.",
                "The saved clock resumes from the real time when you come back."
            )
        ),
        Release(
            version = "0.11.0",
            date = "December 6, 2026",
            title = "Progress and an error log",
            bullets = listOf(
                "See weekly momentum, mastery bands and the weakest skill.",
                "Group misses by the reason you picked and practise one group at a time."
            )
        ),
        Release(
            version = "0.10.0",
            date = "December 6, 2026",
            title = "A first-run guide",
            bullets = listOf(
                "Try one ready-made question without importing anything.",
                "Follow three short steps to your first review."
            )
        )
    )

    fun cleanVersion(value: String): String = value.trim().removePrefix("v").removePrefix("V")

    fun latest(): Release? = RELEASES.firstOrNull()

    fun releaseFor(version: String): Release? {
        val wanted = cleanVersion(version)
        return RELEASES.firstOrNull { it.version == wanted }
    }

    /**
     * Only an update shows: a first install has no baseline, and a first-run
     * guide would collide with it. This is the plugin's rule verbatim.
     */
    fun shouldShow(seenVersion: String, currentVersion: String, loading: Boolean): Boolean {
        if (loading) return false
        val current = cleanVersion(currentVersion)
        if (releaseFor(current) == null) return false
        val seen = cleanVersion(seenVersion)
        return seen.isNotEmpty() && seen != current
    }

    fun markSeen(currentVersion: String, at: String): State {
        val current = cleanVersion(currentVersion)
        return if (current.isEmpty()) State() else State(current, at)
    }
}
