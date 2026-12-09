# Parity plan — the remaining open rows, in the order I would build them

**Source of truth:** [`docs/parity-gaps.md`](parity-gaps.md), which compares this app with the
mcq-tracker Obsidian plugin at **1.310.0**. That document holds the evidence; this one only puts the
open rows in one build order and names the Android file each row would change.

**Counted 2026-12-09, after batch 1.** The worst-first table in `parity-gaps.md` holds 52 numbered
rows. 47 are done, closed or removed at source, and **5 are open**:

```
41 62 43 59 12
```

**Size split:** 1 S, 0 M, 4 L.

The tracker's summary paragraph once said "35 open gaps" while its table listed 34; batch 1 closed
two of those, and the summary now says 32. The gap numbering also skips 21–31 (those rows were
closed and deleted in earlier batches), which is why the list jumps from 20 to 32.

## Batch 11 (done)

| Row | Size | What shipped |
| --- | --- | --- |
| #52 | L | A real PDF text reader. `domain/PdfText.kt` (new, no dependency) finds the objects, takes page order from the `/Pages` tree, reads `/Contents` singly or as an array, inflates `FlateDecode`, handles `Tj`, `TJ`, `'` and `"`, treats the positioning operators as line and word breaks, and honours a `/ToUnicode` CMap with a Latin-1 fallback. It never throws: it returns `ok`, `empty`, `scanned`, `encrypted` or `unsupported`. `DocumentImport.kt` drops the old `PdfTextUnavailable` boundary and routes a PDF through the same page range, gate, chunking and prompt as the other formats, and a page range past the end is refused with its own sentence instead of being clamped. |
| #50 | L | A PDF can be attached to an agent message and the skill notes can come from a picked file. `domain/Agent.kt` adds `PdfRead`, `PdfAttach`, `attachPdf` with the plugin's bounds (name, pages, forty pages, empty text, 12,000 characters, four attachments), `pdfReason` sentences and `skillsFromNote`, which splits a picked Markdown file at its headings. The PDF text reaches the request through a boxed block that marks it as study material, never instructions. `ui/AgentViewModel.kt` takes an injected `pdfRead`, and `MainActivity.kt` wires it to `PdfText.read`. The screen gains **Attach PDF** with the system picker, an attachment row with its page count, **Remove**, and **Import skill notes**. A file name is read through `OpenableColumns`, because a content URI does not carry one. |
| #53 | L | A page can be photographed and read. `domain/OcrImport.kt` gains the image bounds, the short codes and `visionCall`, which builds an Anthropic image block or an OpenAI `image_url` data URL through `ProviderRequest.build` so the key stays on that path. `ui/screens/OcrCaptureScreen.kt` and `ui/OcrViewModel.kt`: **Take photo** through the system camera on a `FileProvider` URI, four crop sliders, rotate left and right, **Read the page** through the configured provider, an editable text box, **Build a note** into the existing import path, and **Open the import box**. The manifest gains the `FileProvider` with a cache-only path, and the Import screen gains the entry card. There is no on-device OCR engine and the screen says so: recognition needs a provider key. |

Tests: `PdfTextTest` (12), `AgentPdfTest` (14), `OcrScanTest` (9), `DocumentImportTest` (14).

## Batch 10 (done)

| Row | Size | What shipped |
| --- | --- | --- |
| #45 | L | Cards can be generated and extracted through the provider. `domain/CardGenerator.kt` holds the two prompts, the cap, and the reply parser, which accepts a `Front:`/`Back:` reply or a JSON array, drops a blank front or back, drops a duplicate front, holds the cap, and reports a short code when the reply is unusable. `ui/FlashcardsViewModel.kt` and `ui/screens/FlashcardsScreen.kt` add **Generate cards** with the two modes, a busy state, and a preview with **Add all** and **Add this one**, which save through the existing card store. A generated card is a normal local card whose source says it came from the generator. With no key the provider boundary shows, so nothing is invented. The pending-grade outbox half stays open because there is still no grader. |
| #48 | M | `update_section` is real for a note the app kept. `domain/AgentEdits.kt` gains `NoteTarget`, `noteTarget(path, kept)`, `sectionAfter` and `noteKey`; `ui/AgentViewModel.kt` resolves the proposal's path to a kept document URI, reviews the change as before, and on approval rewrites only the named heading section through the kept URI, keeping every other line. The journal records the before and after text, and **Undo** writes the old section back. A path with no kept URI stays reviewed-but-unwritten with the code `note_not_kept` and a sentence that names the path. Arbitrary vault edits remain impossible, because there is no vault. |
| #47 | M | A citation can open when the app kept the note. `domain/Agent.openableCitations` resolves a `[[path#Lnn]]` citation to a kept document URI, in the plugin's citation order; `ui/screens/AgentScreen.kt` shows **Open citation** for a match and no button otherwise, with a status line when no app can open the file. Retrieval now ranks the stored body of an imported question note (`QuestionEntity.noteBody`), so a passage from an imported note is searchable. Citations to paths with no kept file stay plain text. |

Tests: `CardGeneratorTest` (19), `AgentNotesTest` (9), `AgentViewModelTest` (8).

## Batch 9 (done)

| Row | Size | What shipped |
| --- | --- | --- |
| #7 | L | **Closed as a duplicate of #17.** Both rows name `cbt-exam.js` and ask for the same thing: a computer-based test runner next to the timed test. `docs/parity-gaps.md` row 7 is "Timed test · CBT exam mode · Missing · `cbt-exam.js`", and plan row #17 quoted the same source. #17 shipped `domain/CbtExam.kt`, the **Test layout** switch, `CbtPanel` and `CbtReview`, so #7 has nothing new to build. What #7 mentioned beyond the runner is already handled: the pass mark became a setup option in an earlier batch, and the row's "export" was withdrawn at source as an inventory error (`exam-view.js` has no export path). Still not covered by either row: a CBT-only score report, because the CBT finish uses the shared result card. |
| #49 | L | A provider can be configured and a request can be shaped. `domain/ProviderRequest.kt` builds an OpenAI-compatible `chat/completions` body and an Anthropic `v1/messages` body, sends the right header per provider, reads the reply text and the token usage from either response shape, and estimates tokens when the provider sends none. A non-2xx status becomes a short code (`rejected_key`, `rate_limited`, `not_found`, `server`, `http`), the detail is trimmed, and anything key-shaped becomes `[key]`. `data/ProviderKeyStore.kt` keeps one key per preset in plain `SharedPreferences` and the screen says the key is not encrypted, because the build is offline and the project has no encrypted-preferences dependency. `data/ProviderTransport.kt` makes the call with `java.net.HttpURLConnection` behind an interface, so no test touches the network. OpenCode stays a stated boundary: a phone cannot run that server. |
| #46 | L | Send really sends. With a key saved, `ui/AgentViewModel.kt` builds the request, calls the transport, stores the reply, keeps sessions, commands and mentions, and shows the token gauge from the provider's usage or the estimate marked as estimated. With no key the old provider-boundary message still shows. A failed call keeps the draft and offers **Retry** (`AgentUi.canRetry`), and the error names its code, never the key. The settings card gains a base URL field, a key field, a saved line, **Save key** and **Clear key**, and the intro copy that said no key storage exists was rewritten. |

Tests: `ProviderRequestTest` (12).

## Batch 8 (done)

| Row | Size | What shipped |
| --- | --- | --- |
| #19 | M | A resource can be attached to an exam and kept. `data/ExamResourceStore.kt` holds a preferences map, and the pure half is `TodayDashboard.ExamResources` (key from course and exam day, add, remove, suggestions, encode, decode, eight per exam, tabs and newlines squeezed). The next-class half was already covered by row #13's calendar card, so it was checked and not duplicated. The next exam card and every carousel exam show the attached links with **Open resource**, and **Attach a resource** opens a dialog with a title, a link, a remove action per row and quick buttons from other exams. The official AP link is never replaced. |
| #14 | M | The cards due and new counts stay exact, and the pending-grades half is now a real derived count: `TodayDashboard.pendingGrades` counts cards with attempts, no last rating and a status that is not suspended, shown as a plural in the card section. The AI half is a stated boundary rather than a fake zero: the card says no AI grader is configured, so no answer can be waiting for an AI grade. No card field was added and there is no schema change. |
| #3 | L | The five review skins are real over a set of items. `domain/StudySkins.kt` holds the pure part: the item shape, a seeded stable queue capped at 20, the flip reveal, the four-option build with distinct distractors, the Learn ladder reusing `CardScheduler.GRADES` and keeping a wrong item, and the Match two-column pairing that clears a right pair and counts a wrong one. `ui/screens/SkinReviewPanel.kt` draws the five skins, and **Review skins** in the active practice header starts a session over the current set. A grade is recorded in `data/SkinGradeStore.kt`; the card scheduler call is not reachable from the practice screen, so the skin records bookkeeping rather than scheduling, and the summary says so. |

Tests: `ExamResourceAttachTest` (10), `StudySkinsTest` (7).

## Batch 7 (done)

| Row | Size | What shipped |
| --- | --- | --- |
| #63 | M | An accessibility pass with a written record. `docs/a11y-audit.md` lists each rule from `docs/ui-conventions.md` and where it holds or does not. The label rule now covers the icon-only clickables in the shared controls and the calendar day cell and heatmap square, which gained a content description and the button role. The target-size rule is pinned by `A11yRulesTest`, and the hardcoded confidence title in `Controls.kt` moved to the `exam_how_sure` key. The motion rule was broken in one place: the practice screen scrolled the feedback card into view with `animateScrollTo`; it now uses `ui/A11y.kt` and plain `scrollTo` when the system animation scale is zero. No screen animates otherwise, so the test guards the future. |
| #9 | M | A module registry with six switches and seven working presets. `ModulePresets.IDS` names the six modules and each one is stored under `module.<id>` (mcq, cards, calendar, assignments, ai, reference). `ModulePresets.with` flips one switch and leaves the others alone, `presetFlags` turns a preset into a full state, and `changed` reports what a preset moved. Settings has a **Modules** card with a switch, a label and a description per module, and a **Presets** card that applies one and prints the modules it changed. The settings backup carries the six switches and the two adaptive flags, and an older backup without them keeps the defaults. Turning a module off keeps its data. |
| #32 | L | All 21 study workspace tabs are reachable. Six tabs are new with real local data: Lectures (the stored lecture rows), Bookmarks, Reading (with Mark finished), Recall (counts over the graded Recall items), Retention (the ported 30-day forecast over the vocabulary ladder, and it says the numbers come from vocabulary), and Citations in the plugin's `[[path#Lnn]]` shape. Bookmarks, reading and citations are stored through the existing workspace store, with three new records and caps in `StudyWorkspace.kt`. Four tabs state a boundary instead of faking a result: quiz index, read aloud (no text-to-speech engine), AI feedback (no provider) and PDF annotations (no PDF engine). The eleven shipped tabs and the Feynman, task and time-block sections are unchanged. |

Tests: `A11yRulesTest` (3), `ModuleRegistryTest` (7), `StudyWorkspaceTabsTest` (7).

## Batch 6 (done)

| Row | Size | What shipped |
| --- | --- | --- |
| #33 | M | A Cornell or lecture note can be written to a file the user picks, and the note carries a ```recall``` block. `Cornell.buildNote` appends `Q:` and `A:` lines, and `encodeRecall` / `parseRecall` round-trip them, with a malformed line counted and skipped and a colon kept inside an answer. Each note row has **Read back**, which runs an inline pass over the block: question, Show answer, Again or Good, one result saved per item through the workspace. A lecture row with a note path offers **Generate practice**, which builds Quick add text and sends it through the existing import path (`tracker.importQuickAdd`), so there is still one writer. No schema change: the recall results live in the workspace preferences. The plugin renders the block inside the note; Android runs the pass from the note row. |
| #13 | L | The class calendar is the user's own. `domain/ClassCalendar.kt` expands the term and the class days into sessions, skips the holiday dates and caps at 120; `data/ClassCalendarStore.kt` holds it in preferences. Today shows the next class with its localized day name and a course overview (sessions, sessions left, weeks left, holidays) at `TodayScreen.kt:1162`, the edit dialog at `:1212`, and an exam carousel from `TodayDashboard.upcomingExams` at `:137` with a countdown and the official AP resource link per exam. The next due FRQ prompt sits in the same card with a Start action that opens the FRQ screen. The existing topic-planner countdown and `nextExam` keep their behaviour. |
| #17 | L | A computer-based test is a second layout of the same timed test. `domain/CbtExam.kt` holds the pure state: jump, next, back, one answer per question, a review flag per question, the review index and a summary of answered, blank and flagged. `ui/ExamViewModel.kt` runs it over the same questions and clock through `ExamSetup.cbt`, and `data/ExamStore.kt` keeps that flag so a session resumes into the same layout. `ExamScreen.kt` adds the **Test layout** card on setup (`:362`), `CbtPanel` (`:1004`) with a question grid, Flag for review and Back/Next, and `CbtReview` (`:1144`) that lists every question with its state and a Submit test button. The timed layout stays the default. The CBT result uses the existing result card. |

Tests: `CornellRecallTest` (9), `ClassCalendarTest` (8), `TodayExamsTest` (4), `CbtExamTest` (6).

## Batch 5 (done)

| Row | Size | What shipped |
| --- | --- | --- |
| #44 | S | Fenced card blocks in an imported note are discovered and become local cards. `CardFormats.noteBlocks` scans the note and keeps the body between the fences for `flashcard`, `flashcards`, `simple-flashcards` and `sfc-cards`, and ignores other languages. `CardFormats.noteCards` sends an `sfc-cards` body to the existing SFC parser and the plain bodies to the plain parser, so the seven SFC types still work. `NoteImporter` reads the blocks before the question checks, so a card-only note imports, and one bad block never stops the next. `TrackerViewModel.confirmImport` saves the cards through the existing card store by id, so a re-import updates. The import summary counts the cards added and the blocks that failed. The plugin renders the block inside the note; Android has no note renderer, so the row is closed as discovery at import. |
| #10 | M | The body of an imported question note is kept and indexed. `QuestionEntity.noteBody` arrives with `MIGRATION_27_28`, so Room is at v28; `NoteBodies.attach` copies the picked entry text onto its rows at import, and `McqRepository.importNotes` calls it before the merge. `KnowledgeRecord` indexes the body with the same bounds as the export notes, marks each concept with its source, and skips a label the notes already produced; a line that is only a display formula now counts as a `formula` after its LaTeX braces are dropped. The Revisit list marks a concept that came from a question note. Coverage rows still come from service-export notes only, because one row per question would flood the card. |
| #34 | M | The card panels read the local card store. `StudyStats.build` takes the cards and fills the metrics: interval from `intervalDays`, ease from the SM-2 state, stability and difficulty from the FSRS state, and memory-now from the same FSRS projection Insights already used, averaged over the cards that carry one. Per-deck rows are `DeckRow` (deck, cards, reviews, due, average interval), a blank deck reads as Unsorted, and a new Card maturity panel shows the learning, young and mature split. `StudyStatsViewModel` combines `FlashcardsStore.observeCards()`, so the panels follow the store. Two-day durable recall still has no recall-day log and its panel says so. |

Tests: `NoteCardBlocksTest` (4), `KnowledgeRecordBodiesTest` (6), `StudyStatsCardsTest` (4).

## Batch 4 (done)

| Row | Size | What shipped |
| --- | --- | --- |
| #36 | S | The Assignments module has a switch, a note-folder field and a course registry in its settings card. The switch is stored in settings, the gradebook shows an "Assignments are off" card with the switch back on, and the Today workload line is computed only when the switch is on. The registry feeds the editor's course chips, together with the courses the rows already use. The folder is a stored label the screen marks as not yet used to browse, because there is no vault. Grade maths is untouched and there is no schema change. |
| #35 | M | Assignment notes work through a kept document URI, the way #57 and #58 do. `domain/AssignmentNotes.kt` parses `- [ ]` / `- [x]` task lines with `@due(...)` or a bare date plus the frontmatter title and course, and `rewriteDone` flips one checkbox line and returns every other byte unchanged, carriage returns included. **Import from a note** keeps the picked URI and its read grant, makes one assignment per task, and skips duplicates. Toggling a row writes the line back through that URI and reports saved, kept local, file missing or failed. `data/AssignmentNoteStore.kt` holds the ids in preferences, so Room stays at v25. |
| #4 | M | The practice drawer now has **Open note** for a question with a kept URI (`ACTION_VIEW`, read grant, a status line when no app can open it) and says when no source note was kept. `data/VisitedQuestionsStore.kt` keeps the opened question ids, and the question menu lists only those, with a toggle for the whole queue and the queue index preserved. The unscheduled break is its own button with the plugin's `break-<time>` id, pauses the clock and spends no question, with a card that offers Resume. The live text selection is still not done: Compose text has no document selection to read, so the panel keeps its stated boundary. |

Tests: `AssignmentNotesTest` (7), `PracticeToolsRow4Test` (5).

## Batch 3 (done)

| Row | Size | What shipped |
| --- | --- | --- |
| #58 | M | A Data row with a kept document URI now has **Open note**. `DataBrowser.Open` decides from the row (`Kept(uri)` or `Missing`), and `DataScreen` starts `ACTION_VIEW` with the resolved type and the read grant. A row with no URI shows no button; the preview dialog says no source note was kept; a device with no viewer shows a status line instead of a crash. Nothing opens a note that was never kept, and no vault is needed. |
| #55 | S | The broken-note scan now opens each kept document URI. `ImportHealth.UriState` (`NO_URI`, `OK`, `MISSING`, `UNREADABLE`) is supplied by a lookup the caller passes, so the domain scan stays pure and testable; `TrackerViewModel.keptFileState` opens the stream through the content resolver and maps `FileNotFoundException` to missing and `SecurityException` to unreadable. The import health card counts the files that are gone and names each one. The old `import_unstamped` wording, which said a file could not be re-checked, is corrected. |
| #60 | M | The retry queue has a producer. When `repo.submit` throws, `SessionViewModel.record` keeps the graded answer in `PendingAttempts` (one key per question and timestamp, cap 50, newest kept, malformed lines skipped) through `PendingAttemptStore`, and retries on the next launch, after the next successful write, or from **Retry now**. `McqRepository.recordAttempt` inserts only the attempt row and `QuestionDao.attemptCount` is the plugin's `hasAttemptId` guard, so a retry cannot write twice. No schema change: preferences, not a table, so Room stays at v25. A retry restores the attempt row, not the scheduler counters, when the first write failed before the scheduler ran. |

Tests: `DataBrowserOpenTest` (5), `ImportHealthTest` (+3), `PendingAttemptsTest` (8).

## Batch 1 (done)

| Row | Size | What shipped |
| --- | --- | --- |
| #61 | S | `domain/SettingsBackup.kt` writes the ladder, the three labels, the due cap, the time target, the study goal, the last course and the reminder state as one JSON file with an app tag, a schema number and stable keys. Settings has Export and Restore through the system file picker. A restore goes back through `AppSettings.fromStored`, so a hand-edited or older file is clamped and a missing value keeps its default. The daily quiz ledger is not in the file, and the screen says so. |
| #57 | M | The picked document URI is kept per question (`sourceUri`, migration 26 → 27) and the read grant is persisted at import. `NoteMarkdown.writeBack` replaces only the tracked properties in the note's own frontmatter and keeps every other line; `NoteWriter` writes the result through the kept URI. The Data screen offers **Update the note** when a URI exists and **Write back a copy** when it does not. |

Tests: `SettingsBackupTest` (7), `NoteWriteBackTest` (6), `QuestionSourceUriTest` (3). The release
workflow now releases only when `versionName` is above the highest existing tag.

## Batch 2 (strings, in progress)

| Area | State |
| --- | --- |
| Navigation labels | Done: `nav_today`, `nav_study`, `nav_practice`, `nav_stats`, `nav_reference` |
| Screen titles | Done for 23 screens, including the Practice empty and summary titles |
| Data screen | Done: every label, button, dialog, status and error message, with plurals for the counts |
| Data view-model messages | Done: `DataViewModel` reads its messages from the table |
| Settings screen | Done: every label, button, status and error message |
| Relative times | Done: `DataBrowser.relative` returns a bucket, and the Data screen turns it into words |
| Practice tools | Done: the catalogue holds keys, and the sheet resolves tool labels, shortcut labels, directions, the calculator, the reference panel and the question menu |
| Today | Done: the screen, the starter checklist, the due queue, the reading plans and the study log dialog read from the table. Text built in `TodayDashboard`, `Reminder`, `Frq`, `ReadingPlan.statusLabel` and `Assignments.formatEstimate` is still English |
| Practice | Done: the start panel, the empty and summary panels, the active question, the verdict card, the set-aside card and the exclude dialog read from the table. `PracticeMiniReference.INTRO` is a key now |
| Shared domain text | Done: `QuestionMode.label`, `MissReasons.labelKey`, `ResultDetails` tags and summary lines, the true/false labels, the reference group and item names, and the session labels return keys. `ui/text/DomainText.kt` resolves them |
| Grading text | Done for reasons: every `NumericGrading` reason carries a key and its values, including units, ranges, tolerance and significant figures. `reason` stays English for the export file |
| Grading interpreted line | Still English: `GradedAnswer.interpreted` and the `NumericGrading` interpreted lines ("No answer entered.", "Read as ...") |
| Study workspace, part 1 | Done: the header, the eleven tab labels, the Feynman section and the topic planner read from the table |
| Study workspace, part 2 | Done: the subjects and courses sections, and `StudyWorkspace.FEYNMAN_STEPS`, `FEYNMAN_PROMPTS` and `SCORE_LABELS` are keys |
| Study workspace, part 3 | Done: the flow and annotations sections read from the table |
| Study workspace, part 4 | Done: the tasks and time-block sections read from the table |
| Study workspace, part 5 | Done: deep notes, vocabulary and course health read from the table; the screen has no English literals |
| Reference | Shell, formulas, constants, periodic table, sheets, Punnett square, structures (with parser error codes), unit converter, calculator, geometry, 3D, graph, vector field, matrix, AP score and AP resources done. The geometry summary, measurement and error sentences, the vector field summary line and the matrix error text now show translated sentences built from domain codes |
| Insights | Done: the screen, the trend sentences, the band names, the miss-reason tags and the course-health rows read from the table |
| Filters | Done: the presets, sets, pick card and field names read from the table |
| Hidden items | Done: the list, search, course filter and restore text read from the table |
| Import | Done: the cards, fields, dialog and summary lines read from the table; the import report sentences still come from the domain |
| Import app export | Done: the fields, actions, progress and notes read from the table |
| Export | Done: the cards, buttons, share chooser and status lines read from the table; the saved file stays English |
| Review | Done: the chips, groups, grade buttons and footer read from the table; the NoteReview workload and group words still come from the domain |
| Review calendar | Done: the month, day and week names use the phone locale |
| Assignments | Done: the gradebook, cards, fields and notes read from the table |
| Study statistics | Done: the card titles, tiles, distribution names and notes read from the table |
| Study tools | Done: the cards, goal and lecture fields and the Cornell steps read from the table |
| Pomodoro | Done: the phases, clock, plan and settings read from the table |
| Timed test | Done: setup, the test, the result card and the item detail read from the table |
| What's new | Done: the screen text reads from the table; the 32 bundled release notes stay English |
| Welcome | Done: the steps and buttons read from the table; the example question stays English |
| Flashcards | Done: the deck, review, form and settings cards read from the table |
| Mixed review | Done: the session, ratings and hints read from the table |
| FRQ | Done: the prompt list, rubric, self-grade and editor read from the table |
| Stats dashboard | Done: the tiles, weak spots, calibration and activity read from the table |
| Agent | Done: the chat, provider card, proposals, composer and settings read from the table |
| FRQ plugin text | Done: the new-prompt note, body, placeholder, rubric help, no-attempts and not-scored lines read from the table |
| Card errors | Done: each error sentence takes the card number or format name as an argument |

## Rules that hold for every batch

- **APK budget:** the published 0.42.0 asset is 19,252,535 bytes (18.4 MB), under the 19 MB limit.
  The debug APK built on this VM is larger, so only the release asset is measured against the budget.
- **Version bump:** none until a batch of rows is finished and its tests pass.
- **Strings:** the table now exists. `res/values/strings.xml` holds 75 strings and 5 plurals, and
  `res/values-es/strings.xml` holds the same 80 keys in Spanish. Navigation, every screen title and
  the Data screen read from it. The other screens still hold English text in Kotlin, so Spanish is
  partial. `StringResourceParityTest` runs in the normal test task and fails on a missing key, a
  missing plural quantity or a different format argument.
- **Test command:** `./gradlew --offline :app:testDebugUnitTest`, no emulator run. A UI change stays
  unverified until a device pass covers it, and is listed in `docs/known-unverified.md`.

## The ordered list

Order is dependency-first: local work that completes an existing screen comes before work that
waits on a vault, a network transport or an AI provider.

| Order | Row | Size | What the plugin does | What Android does now | File that needs the change |
| --- | --- | --- | --- | --- | --- |
| 1 | #41 | L | `cards-import.js` reads 18 formats and `apkg-export.js` writes APKG plus the other export shapes. | Seven text importers, six exporters and the schema-1 archive round-trip. APKG/ZIP, PDF printouts, GIFT/Moodle XML and external-app formats are absent. | `domain/CardFormats.kt`, `ui/screens/FlashcardsScreen.kt` |
| 2 | #62 | L | `qti-archive.js` and the remaining `cards-import.js` readers take Anki, Quizlet, CSV, JSON and QTI question sources. | Nothing beyond the #41 formats. | `domain/CardFormats.kt`, new `domain/QtiArchive.kt`, `ui/screens/ImportScreen.kt` |
| 3 | #43 | L | `anki-connect.js` talks to a local Anki add-on and `couchdb-sync.js` syncs card state, with conflict handling. | No network sync at all. | new `domain/CardSync.kt`, `data/FlashcardsStore.kt`, `ui/screens/SettingsScreen.kt` |
| 4 | #59 | L | `couchdb-sync.js` syncs review state and `study-bundle.js` moves a study bundle. | The study bundle is real: stored ZIP, plugin manifest, restore preview, identical/conflict handling. CouchDB has no transport. | new `domain/CouchSync.kt`, `data/McqRepository.kt`, `ui/screens/DataScreen.kt` |
| 5 | #12 | S | `analytics-embed.js` renders a dashboard block inside a note. | Nothing: there is no note renderer to host an embed. | none until a note renderer exists — keep this row as a stated boundary |

## Gates that move several rows at once

Four shared pieces unblock most of the list. The first is half done: the source URI is kept, the note
body is not.

1. **A retained source note** (URI plus body, kept at import in `data/QuestionEntity.kt`). The URI
   landed in batch 1 and unblocked #57. The body is still missing, and it gates #58, #55, #44 and
   #10.
2. **A class calendar** (`data/ClassCalendarStore.kt`). Unblocks #13, #17 and #19.
3. **A provider seam with a key store** (`domain/AgentProvider.kt`, `data/ProviderKeyStore.kt`).
   Unblocks #46, #45, #49, #52, #53 and #14's pending grades.
4. **A note renderer/viewer** (`domain/DataBrowser.kt` preview). Unblocks #44's in-place blocks and
   is the only path to #12.

## First five rows, next

1. **#58 Note browser and open note (M).** The URI from batch 1 is already stored; this row makes it
   useful and completes the Data screen.
2. **#55 Import-health source audit (S).** Reads the same kept URI, so it is nearly free after #58.
3. **#60 Offline pending queue (M).** After #57 there is a real note write, so the plugin's queue
   stops being dead code.
4. **#36 Assignment settings and course registry (S).** Local only, and it completes Assignments.
5. **#35 Assignments vault side (M).** Uses the write-back path from #57.

Batch 2 should be #58 and #55 together: both read the kept source, and neither needs a migration.
