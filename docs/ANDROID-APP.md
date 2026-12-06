# MCQ Tracker Android

A local-first Android port of the [mcq-tracker Obsidian plugin](https://github.com/ifriedenson/mcq-tracker).
Questions are Markdown notes in the plugin's format; the app reads them, practises them with the
plugin's grading and spaced-review rules, and keeps every attempt in a local database.

**Version:** 0.41.0 (versionCode 41).

**Parity status:** see [`docs/parity-gaps.md`](parity-gaps.md). The core loop (parse → grade →
schedule → import) and the practice settings are equivalent and tested; the plugin's larger modules
are inventoried there surface by surface, worst-first.

## What works today

- **Import** a folder, picked `.md` files, a pasted note, the two bundled samples or the starter
  packs. Every source is preflighted before a write: note counts, missing answers or choices,
  duplicate ids, choice-count mismatches and JSON sources are reported, and a failed preflight
  writes nothing. A clean source waits for the Import button. **Paste questions** accepts many
  `Q:` blocks, writes one note per block and numbers repeated titles. **Import an app export**
  reads an Evernote, Google Keep, Airtable, Notion, Bear or Roam export by content, keeps the
  plugin's bounds/errors/note Markdown and skips notes already imported. A read-only scan reports
  imported notes with broken properties; it never repairs or deletes one. Word, PowerPoint,
  OpenDocument, text, Markdown, CSV, HTML and RTF document reading and the provider-shaped
  extraction/OCR prompts are ported, but PDF text extraction, a real AI provider and camera OCR
  remain named boundaries.
- **Today** with the plugin’s live due/new/questions/hidden line, always-present hidden-items link,
  three-step starter checklist, local study plan (countdown, readiness, due/new/card and work
  evidence, Start/Cram), local reading plans with today’s chunk and progress, next exam with the
  matching AP released-FRQ resource, review-first tasks and workload, the merged
  questions/cards/vocabulary due queue with its daily cap and deferred count, and local flashcard
  due/new counts. The class-calendar cards (attendance and next class), FRQ review, pending
  AI-graded cards and the interleaved mixed-review modal are named boundaries, not stubbed counts.
- **Study reminder** on Today, using the plugin's exact words and order: due questions, then new
  questions, then the daily quiz, only after the configured hour and until Dismiss today. The
  operating-system switch is separate and off by default; Android gets a `Study reminder`
  notification channel, a daily alarm at the next `HH:00` and a boot/update/clock-change receiver
  that re-arms it. Android 13 asks for notification permission only from the opt-in switch or
  Request permission. The alarm is inexact, so Doze may deliver after the hour; the in-app card
  keeps working when notifications are blocked.
- **Study workspace** from the bottom bar: the plugin's section picker with eleven local tabs.
  **Feynman** runs the four prompts, refuses an empty answer, scores Clarity/Accuracy/Simplicity
  1–5 and reports the same average and weak dimensions. **Topic planner** allocates one remaining
  pass per study day, keeps the buffer free before the exam, shows progress and the 14-day grid.
  **Study Flow** captures a source path, excerpt, explanation and optional card draft, then filters
  the inbox by All/Inbox/Reviewing/Understood and marks excerpts understood or deletes them.
  **Subjects** track colour, folder, projects and absences; projects finish and reopen without a
  note. **Courses** keep weighted grades with A–F letters, a lecture log and the attendance
  percentage, while **Course health** reports Good/Watch/At-risk from grades, attendance, overdue
  tasks, exam plans and folders. **Tasks** sort high priority, due date, oldest with done last,
  generate exam passes, rename a tag across tasks, list due work with in-app Remind and schedule
  daily, weekday or weekly repeats. **Time blocks** store a day, start/end, type, course and notes,
  with Day and Week planned-time summaries.
  **Annotations** keep a quote, question and answer and search them by quote, question, answer or
  source. **Deep Notes** runs the five Socratic prompts, requires each answer, and shows every saved
  answer after synthesis; no model is called. **Vocabulary** stores term, definition, example,
  language and media, searches the dictionary, imports `term | definition | example | media` lines
  and rates words Again/Good/Easy on the plugin's 1/3/7/21/60/120-day ladder. Every form draft and
  the active tab live in `SavedStateHandle`, so rotation and process death keep work in progress.
  Study Flow is Partial only for the writing-session word count, which reads the active vault note;
  Annotations is Partial only for Use current selection and Open source, which need a note editor.
  Courses is Partial for class-note dots and Overview, Course health for Overview/Canvas, and Time
  blocks for block tasks, the drag canvas, the calendar overlay, routines, backlog and note export.
  Retention's forecast is ported and tested but its tab is deferred because it is not wired to the
  local card store.
  The other ten tabs are listed as boundaries in `docs/parity-gaps.md`; they are not empty screens.
- **Study Tools**, reached from the Study workspace: the plugin's Overview, Goals, Lectures and
  Cornell notes. Goals keep a title, course, target minutes and due date, with +15m/+30m, Done,
  Reopen, Delete and **Use next exam** from a future plan. Lectures have the single form and the
  `Course | YYYY-MM-DD | title | topics` bulk parser with the plugin's issue wording. Cornell notes
  have the cue-first parser, template, generated Markdown and margin-term highlighting. Android has
  no vault, so **Create note** keeps local Markdown you can copy instead of writing a note or
  enabling Recall mode; that is the stated Tools boundary.
- **Study statistics**, also reached from the Study workspace: the plugin's eleven read-only panels —
  totals, answer button mix, two-day durable recall, Monday-first heatmap, retention by maturity,
  memory now, distributions, weekday rhythm, per-deck breakdown, day detail and leeches. Counts and
  windows come from real question attempts and whole-note review histories, with the plugin's
  headings and wording. Card-only panels stay empty rather than pretending question rows are cards:
  card maturity retention, memory now, interval/ease/stability/difficulty, decks and the maturity
  split. Durable recall is empty because recall days are not stored. The heatmap is built from
  history rather than permanent counters, so trimming history can lower old cells; whole-note
  leeches use the current `again` streak.
- **Assignments & grades**, reached from Dashboard: the plugin's local gradebook with title, course,
  type, due date, status, points, earned score, category weight and optional time estimate. Create,
  edit, mark done and delete work locally. Tasks have Open/All/Graded filters, overdue/today/soon
  labels and the plugin's sorting; the overview ports today/next-seven-days/overdue workload,
  credit-weighted and unweighted GPA and the final-score target. Course cards show category weights,
  ungraded counts, A–F letters and the exact target wording. Assignment settings cover the default
  target grade, final weight, all six category weights and per-course credits, target and final
  weight. **Boundary:** the plugin stores assignments as Markdown notes with a Tasks checkbox;
  Android stores Room rows, so opening a note, writing that checkbox and importing existing
  assignment notes need a vault and are not claimed.
- **Flashcards & decks**, reached from Dashboard: a local deck library with title/front/back, deck,
  course, card type, vocabulary mode, flip or typed answer, strictness and a per-card scheduler.
  Create, edit and delete work; browse shows due/new counts, deck and course filters, search and the
  plugin's empty-state wording, and quality triage reports duplicate fronts, long fronts, echoed
  answers and single-cloze cards. Review ports the plugin's ladder, SM-2, FSRS 5.4.1 (default
  weights, retention clamp, no short-term/fuzz step) and cram (Again 3m / Hard 5m / Good 10m /
  Easy 1d), with four interval previews, same-day and adaptive ladder rules, and local-history
  replay when a card switches scheduler. Typed answers use the plugin's normalization, variants,
  small-typo Levenshtein matching, numeric/unit comparison and partial credit. The mother-cram loop
  offers only Know / Do not know and never changes a due date. Import / export turns Spaced
  Repetition, Anki text, Quizlet, CSV, Markdown tables, plain Markdown and SFC blocks into local
  cards, and exports Quizlet, Anki text, CSV, Markdown tables, Mochi EDN or the plugin's schema-1
  archive. The archive saves and opens through the system file picker, merges by skip or overwrite,
  and keeps an image-occlusion card's path, mask and label. **Boundaries:** cards are Room rows, not
  vault notes, so source-note opening, Markdown/embed rendering, image-occlusion drawing, APKG/PDF/
  GIFT/external adapters, AnkiConnect/CouchDB sync and AI generation remain stated gaps.
- **Study agent**, reached from Dashboard: the plugin's Tutor and Agent modes, four roles and seven
  tutor commands with their exact prompt text. The panel keeps local sessions and transcripts,
  renders the plugin's empty/error states, and has opt-in switches for a local question/card note,
  a selected passage, @ mentions, memory and skill notes. A four-characters-per-token gauge warns at
  80% and refuses over 12,000 tokens. Search ranks passages over imported questions and cards with
  the plugin's limits and cites `[[path#Lnn]]`; because Android has no vault those paths are local
  `Questions/…md`/`Cards/…md` records, not openable notes. Agent mode parses only
  `create_question`, `create_card` and `update_section` proposals, shows them for review, and writes
  a question or card only after Apply; a bounded journal can undo a created item. Branches, local
  compaction, Markdown transcript preview, memory with secret redaction, projects, skill notes and
  PDF bounds are ported. **Boundaries:** no model provider, API key or OpenCode server is invented;
  Send shows the exact missing-provider message until a real provider is added, so chat cannot
  reply. `update_section` needs a vault Markdown note, citations are local rather than vault links,
  and PDF page extraction and vault skill-folder reading are absent. Those are why #46–#50 stay
  Partial in `docs/parity-gaps.md`.
- **Practice** with all six question types (MCQ, select-all, True/False, written/numeric, matching,
  self-graded), the answer-and-confidence gate, skip, cross-out with undo, the per-choice result
  review (your answer / correct answer, both select-all sets, matching rows, time vs target),
  miss-reason tags, Known/Bury/Suspend/Exclude from the question or the result, flag, pause and a
  session that resumes after a restart. A Testing tools drawer holds the plugin's twelve tools with
  its labels and help; timer, eliminator, line reader, calculator, reference, question menu, zoom,
  contrast, expand and directions work, while Highlights & notes states its text-selection boundary.
  While a question or result is active the bottom navigation is hidden, and a physical keyboard
  follows the plugin's Space/Enter/Escape and F1/Ctrl maps, with the shortcut table in Help.
  Written answers accept an equivalent one-variable polynomial, using the plugin's exact expansion
  rules; division by `x`, negative or fractional powers, functions, malformed input and expressions
  above degree 12 are refused instead of guessed.
- **Quick Practice** by time (2/5/10 minutes) or count (5/10/20), starting from the due pool when
  anything is due and from everything available otherwise, with matching options shuffled stably.
- **Settings** for the review ladder, three confidence labels, the due-queue daily cap, the
  default time target and the reminder's on/off, hour, dismissal and Android-notification switch —
  persisted and read by every session; a note's own `target_seconds` wins.
- **Hidden items** manager: Excluded, Suspended, Buried and Known groups, search, course filter,
  per-item summary and Restore; Today reports how many are hidden.
- **Export** from Stats: results CSV (28 columns), attempt-history CSV (12 columns), an answer-free
  practice sheet and a due-only review sheet, with the plugin's filenames and CSV escaping. Files
  are written through the system file picker and can be shared from the app.
- **Data** from Dashboard: a local browser for every question, card and imported note, with search,
  pinned rows, relative times, a preview and the stored source path. **Study bundle** export writes
  one stored ZIP with the plugin's `README.md`, `manifest.json`, `questions/` and `cards/` notes
  through the system picker; import validates the schema, plugin name, paths and 20,000-note bound,
  previews creates/identical/conflicts and never overwrites a different local row. A question or
  card note can be written back as a copy through the picker. **Boundaries:** Android has no vault,
  so bundle note text is rebuilt from the local row rather than copied byte for byte, the original
  note cannot be updated in place, CouchDB has no server/transport, and the plugin's offline attempt
  queue has nothing to retry because Room writes are atomic.
- **Timed-test results**: score and percent, pass mark, confidence calibration, per-section and
  per-skill tallies, All/Missed/Marked/Blank filters, and a per-item review with your answer versus
  the key, explanations and miss-reason tags.
- **Timed test** from Today or the Practice setup: sections with their own clocks, an optional
  question range, pick mode, saved blueprints, a per-section navigation grid, marking for review,
  confidence chips, early section advance that carries the remaining time, resume after a restart,
  and answered-only recording (blank items count wrong but are not logged).
- **Practice filters** from Today or the Practice setup: typed values per field (OR inside a field,
  AND across fields), several OR'd sets, folder chains that include subfolders, per-value counts,
  the `N match · N due · N new · N in this mode` line, and named presets with Save/Update/Delete.
  The picker offers the plugin's eight modes: Smart mix (weighted), Adaptive mastery, Due for review,
  Never attempted, Missed last time, Cram, Flagged and Pure random. Adaptive mastery uses the
  plugin's course-scoped facet ranking, similarity and 75%-with-five-attempts release. Starting a
  filtered session leaves hidden, known and suspended questions out.
- **Reference graph**: explicit, implicit, inequality, polar, parametric, point, point-list, slider
  and complex rows with the plugin's expression grammar and bounded sampling; drag to pan, pinch or
  use buttons to zoom, toggle the minor grid, tick labels, pi ticks and degrees, and fit or reset the
  view. The editable data table has named and computed columns plus `y ~ model` regressions with the
  plugin's coefficients and R². Folders group and collapse rows, a local background image is
  calibrated with two points and an opacity slider, Undo/Redo keeps the plugin's 50-step history,
  Play/Pause sweeps a slider, and PNG, CSV and a paper-ready print sheet export at the graph's
  logical size and clamped display density. The graph row, image and history persist globally in
  Room.
- **Reference geometry**: points, segments, lines, rays, circles, polygons, midpoints, intersections,
  parallels, perpendiculars, perpendicular and angle bisectors, circumcircles, measurements and the
  five transforms, with the plugin's 200-object cap and exact degenerate refusals.
- **Reference 3D**: explicit and implicit surfaces through the plugin's bounded software ray marcher,
  a 320×200 default inside an 80,000-pixel cap, Draft/Balanced/High detail, an orbit camera and
  finite box, points, parametric curves, PNG/print export and the 48-note audio trace.
- **Reference vector field**: P/Q sampling on the plugin's 3×3–25×25 grid, normalized or
  magnitude-scaled arrows, RK4 streamlines (16 seeds, 160 steps), the six-colour palette and a custom
  hex colour.
- **Reference AP score**: the plugin's eight 2027 exam profiles with their exact section weights and
  point totals, per-part score entry, incomplete sections kept distinct from zero, editable practice
  cut scores, the one-decimal weighted composite and ±4 band, and reverse planning for a target 2–5.
- **Reference AP resources**: six official College Board links per course for all eight courses
  (course, exam format, released FRQs, AP Students, AP Classroom and exam calendar), with the
  plugin's type labels, descriptions and link-only policy. Links open in the system browser; the app
  never fetches or signs in to them.
- **Practice reference sheet**: the plugin's standard SAT math sheet (seven groups, 28 formulas),
  opened from the book button while a question is active. It is static for every question and is
  unavailable when no question is loaded, matching the plugin's testing-tool guard. Reference is now
  complete.
- **Stats** with accuracy, attempts, due, readiness, skill weak spots and a twelve-week heatmap.
- The plugin's ladder scheduling (1-3-7-21-60; guess 2 days; miss tomorrow), select-all set
  grading, numeric tolerances/units, `stimulus_id` borrowing and the note answer-key formats.

Not built yet: the study workspace's vault and card-only readings, Insights' `mcq-dashboard` note
embeds, the AI agent, the web browser and the plugin's remaining settings pages.
They are listed in the parity doc with the plugin source evidence for each.

## Note format

One question per `.md` note, exactly as MCQ Tracker writes it:

```markdown
---
course: AP Biology
skill: Photosynthesis
question_type: mcq
answer: B
---

## Stimulus
Stroma pH rises to 8 during the light reactions.

## Question
Which carrier is directly affected?

## Answer Choices
- A. NADP+ reductase
- B. ATP synthase
- C. Plastocyanin

## Answer
Correct Answer: B

ATP synthase uses the proton gradient.
```

`## Pairs` (`- Left :: Right`) drives matching questions; `tolerance`, `tolerance_type`, `units`,
`sig_figs`, `accepted_answers` and `stimulus_id` are read from properties. Notes without an answer
key are imported and self-graded in practice.

## Build and test

Requires JDK 17, Gradle 8.7+, Android SDK 34. The VM toolchain is exported by
`tools/gradle-env.sh` (adjust `$HOME/toolchain` if yours differs):

```bash
. tools/gradle-env.sh
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`python3 tools/verify.py` runs the static checks that do not need a JVM (file set, parser and SRS
mirrors, preview tokens).

## Verified on this VM (2026-12-06)

- `gradle :app:testDebugUnitTest` → 605 tests, 0 failures (66 classes).
- `gradle :app:assembleDebug` → BUILD SUCCESSFUL, `app/build/outputs/apk/debug/app-debug.apk`
  (version 0.41.0, 20,471,830 bytes / 20.5 MB).
- `python3 tools/verify.py` → ALL PASS.
- **Not verified:** no emulator was started here, so the APK has not been launched and the Compose
  screens have not been inspected on a device. Notification permission, channel delivery, Doze and
  inexact-alarm timing, alarm re-arming after a reboot and the Today/Settings reminder UI were not
  run; they are compiled and their pure decision logic is unit-tested. The Study workspace was not
  rendered on a device: the eleven-tab row, long forms, keyboard/IME behaviour, score chips and the
  subject/plan chip selectors need an emulator pass, as do the Courses grade/lecture forms, Course
  health rows, the Time blocks Day/Week controls and the task repeat/tag/Remind controls. The
  Assignments gradebook, task filters, editor fields, course cards and category/course settings
  were not rendered on a device either; their maths, codec and ViewModel actions are unit-tested,
  but layout, keyboard/IME behaviour and rotation were not run. The new Flashcards library, editor,
  review and settings screens were not rendered on a device either; their scheduling, grading,
  codec and ViewModel actions are unit-tested, but layout, long forms, chips, the four grade
  buttons and rotation were not run. The new Study agent screen was not rendered on a device: its
  role/command chip rows, long transcript, context picker, proposal cards and settings forms need an
  emulator pass. Its prompt construction, context bounds, retrieval, parsing, review/journal actions
  and ViewModel send/refusal paths are unit-tested with a fake provider; the shipped app has no
  provider, so no real send was attempted. The new Today dashboard and reading-plan dialogs were
  not rendered on a device: the counts, cards, due-queue dialog, starter checklist, reading-plan
  editor and the new navigation callbacks are compiled and their domain/store logic is unit-tested,
  but the Compose layout, picker flow and keyboard handling were not run. The service-export import screen was also not rendered: its file
  picker, paste field, result/error cards and imported-note list are compiled and its parser/store are
  unit-tested, but the Compose layout and picker flow were not run. The new
  Study Tools and Study statistics screens were not rendered either: their tab row, long forms,
  heatmap cells, day-detail expansion, goal progress actions and Cornell copy button need an
  emulator pass. The new Data screen and its study-bundle file pickers were not rendered or run on
  a device either; the ZIP builder/parser, note round-trip, restore plan and browser ordering are
  unit-tested, but the Compose layout and the system picker flow were not. Draft and tab restoration is proven by a `SavedStateHandle` unit test, but no live
  rotation or process death was run.

Build memory: 4 GB VM, no swap. `gradle.properties` caps Gradle at 1280 MB, the Kotlin daemon at
1024 MB, disables parallel execution and limits workers to 2. Do not raise these on this host.

## Architecture

- `parser/` — YAML frontmatter subset, section/choice/pair extraction, the plugin's answer-key
  readers and mode inference (pure Kotlin).
- `domain/` — grading (`NumericGrading`, `ExpressionEquivalence`, `AnswerTypes`, `Matching`),
  `Scheduler`, `QuestionQueue`, `MasteryPicker`, `StudyStatus`, `MissReasons`, `Stats`, history
  encoding. Pure and unit-tested.
- `domain/` — `ServiceImport` (the six service exports), `DocumentImport` (Office/text readers,
  page ranges, preflight, chunks and the exact extraction prompt), `OcrImport` and `PaperScanner`
  (provider-shaped OCR prompts and the JPEG-backed PDF writer), `TodayDashboard` and `ReadingPlan`.
  Pure and unit-tested; provider calls stay behind `AgentProvider`.
- `data/` — Room `questions`, `attempts`, `filter_presets`, `test_blueprints`, `note_reviews` and
  `welcome_state`, `pomodoro_state`, `whats_new_state`, `daily_quiz_state`, `study_sessions`,
  `focus_session`, `reference_graph_state`, `reference_studio_state`, `study_workspace_state`,
  `assignments`, `assignment_settings`, `flashcards`, `flashcard_settings`, `agent_sessions`,
  `agent_state`, `imported_notes` and `reading_plans` (schema v25, with migrations through 24→25; 0.39.0, 0.40.0 and 0.41.0 add no table, so the schema stays v25; 0.32.0 adds grades, lectures, time blocks and task
  time/repeat inside the existing JSON row and needs no new migration, just as 0.31.0 added Study
  Flow and Annotations; 0.33.0 adds goals, Cornell notes and the extra lecture fields to the same
  JSON row, so it also needs no Room migration; 0.34.0 adds the `assignments` and
  `assignment_settings` tables in the real 20→21 migration, 0.35.0 adds `flashcards` and
  `flashcard_settings` in the real 21→22 migration, and 0.36.0 adds `agent_sessions` and
  `agent_state` in the real 22→23 migration, 0.37.0 adds `imported_notes` in the real
  23→24 migration, and 0.38.0 adds `reading_plans` in the real 24→25 migration; 0.39.0, 0.40.0 and 0.41.0 store no new row and need no migration;
  8→9 indexes
  the note due date, 9→10 adds the first-run state, 10→11 adds date attempted, 11→12 adds the saved
  Pomodoro clock, 12→13 adds the seen release version, 13→14 keeps the raw source note path, 14→15
  adds the daily quiz ledger, 15→16 adds the study log and the one active focus session, 16→17
  adds the one Reference graph's folders, image calibration and bounded history, 17→18 adds the
  geometry, 3D and vector-field workspaces, and 18→19 adds the six adaptive-facet columns to
  `questions`; 0.28.0 kept v19 because the reminder lives in `mcq-settings`, and 0.29.0 adds
  19→20, the one `study_workspace_state` row that holds Feynman cycles, plans, subjects, absences
  and tasks as a bounded JSON document), 20→21 adds the `assignments` and `assignment_settings`
  tables, `McqRepository`,
  `SettingsStore`, `FilterStore`, `ExamStore`, `ReviewStore`, `CalendarStore`, `PomodoroStore`,
  `ReferenceGraphStore`, `ReferenceStudioStore`, `StudyWorkspaceStore`, `AssignmentsStore`,
  `FlashcardsStore`, `AgentStore`, `ImportedNoteStore`, `ReadingPlanStore`
  (import preserves tracking; submit writes the attempt and the new schedule; skip logs without
  counting an attempt), `SettingsStore`/`SessionStore`, `AppContainer`.
- `domain/StudyWorkspace.kt` and `ui/screens/StudyScreen.kt` — the eleven local workspace tabs:
  Feynman sessions, topic plans and day allocation, Study Flow excerpts, subjects/projects/absences,
  courses/grades/lectures and attendance, study tasks with tag rename, Remind and repeats, time
  blocks with Day/Week summaries, selection annotations, the five-prompt Deep Notes sessions, the
  Vocabulary dictionary with its ladder and parser, and the Course health report. `StudyViewModel` owns the actions and one save lock;
  `StudyDrafts` keeps every form field and the active tab in `SavedStateHandle`; the store
  serialises the models to the single `study_workspace_state` row and normalises every read. The
  plugin's ids use the shared FNV-1a helper, so fixed id expectations are unit-tested.
- `domain/Assignments.kt`, `data/AssignmentEntity.kt`, `data/AssignmentsStore.kt`,
  `ui/AssignmentsViewModel.kt`, `ui/screens/AssignmentsScreen.kt` — the local assignment gradebook.
  The domain keeps the plugin's types, statuses, due state, category and assignment weights, the
  graded/missing/excused rules, letters, GPA and `neededOnFinal`; `AssignmentsStore` serialises
  category and course settings to one JSON row and owns the `AssignmentDao`; the screen has the
  task filters, edit form, course cards and settings. There is no vault note or Tasks write.
- `domain/Flashcards.kt`, `domain/CardScheduler.kt`, `domain/CardGrading.kt`,
  `data/FlashcardEntity.kt`, `data/FlashcardsStore.kt`, `ui/FlashcardsViewModel.kt`,
  `ui/screens/FlashcardsScreen.kt` — the local card library. `Flashcards` owns normalisation,
  create/edit, due/new queues, stats, decks, triage, cloze/mask parsing and Markdown export;
  `CardScheduler` owns the ladder, SM-2, FSRS 5.4.1 and cram arithmetic; `CardGrading` owns typed
  matching and partial credit. `FlashcardsStore` serialises card extras and deck settings, and the
  screen covers browse, review, summary, editor and settings.
- `domain/StudyStats.kt`, `domain/Cornell.kt`, `ui/StudyStatsViewModel.kt`,
  `ui/StudyToolsViewModel.kt`, `ui/screens/StudyStatsScreen.kt` and
  `ui/screens/StudyToolsScreen.kt` — the Study statistics and Tools ports. Statistics reads
  `QuestionEntity.historyJson` and `NoteReviewEntity.historyJson`, keeps card-only panels empty
  because they are not wired to the Flashcards store, and documents every count that can differ; Tools owns goal/lecture/Cornell actions over the same
  workspace row. Goals and Cornell notes are normalised and round-tripped by
  `StudyWorkspaceStore`; `StudyToolsTest` covers the parser/template and id rules.
- `reminder/` — `ReminderNotifications` (channel and post), `ReminderScheduler` (AlarmManager),
  `ReminderNotifier` (the one locked delivery decision) and the alarm/boot receivers. `domain/Reminder.kt`
  is the plugin's pure state machine; `domain/Attendance.kt` and `domain/ModulePresets.kt` port the
  attendance rule and the seven preset records without inventing a UI for the missing modules.
- `domain/ImportHealth.kt` — the read-only broken-row scan: the plugin's `No question ID`,
  `No answer` and `No answer choices` checks, matching-pair handling, and a count of notes with no
  stamped source. It never edits or deletes a row.
- `importer/ImportPreflight.kt` — the write gate. It validates every entry, reports the plugin's
  wording, and exposes `writeIfClean`/`writeIfCleanSuspending` so a failed report cannot reach the
  repository. `QuickAdd.entries` turns each parsed block into its own note.
- `domain/Exam.kt` and `ExamReview.kt` — timed-test sections, range slicing, answered-item rules,
  the packed in-progress test and the result summary. Pure and unit-tested.
- `domain/Filters.kt` — filter sets, folder chains, option counts, the pool summary and the preset
  encoding. Pure and unit-tested.
- `domain/ResultsExport.kt` and `SourceRef.kt` — the plugin's CSV columns, CSV escaping, printable
  sheets and provenance links. Pure and unit-tested.
- `importer/` — note → question rules, the whole-note review candidate reader (`note_review: true`,
  question and card notes excluded), plus Android folder/file/asset readers.
- `domain/NoteReview.kt` — the review-schedule queue, ordering, filters, upcoming window, estimates,
  add/replace target, grouping, and the Grade/Postpone/Remove row actions. Pure and unit-tested.
- `ui/screens/ReviewScreen.kt` — the review schedule reached from Today: workload and target, order
  and filter chips, upcoming window, grouped notes, and the per-row grade/postpone/remove expander.
  The new Insights Overview, its 12-week heatmap and the knowledge-record list were not rendered on a
  device; their aggregation and extraction are unit-tested, but scrolling, long course lists,
  TalkBack and the four-tab layout were not inspected.
- `domain/ReviewCalendar.kt` and `ui/screens/ReviewCalendarScreen.kt` — the read-only due-date
  forecast, padded month grid, day panel and month navigation reached from the review schedule.
- `domain/Welcome.kt` and `ui/screens/WelcomeScreen.kt` — the first-run quick start, the example
  MCQ opened alone in practice, and the come-back-tomorrow page. Its state lives in Room, so it
  shows once per install and never when questions already exist.
- `domain/Insights.kt` and `ui/screens/InsightsScreen.kt` — the Insights progress tab (weekly
  momentum, mastery bands, windows, scope, trend, per-band practice), the error log (misses
  grouped by reason, newest first, with show-all and a fixed practice pool), and the local Overview
  (practice/gradebook grades, course health, FSRS memory, seven-day due load, activity, heatmap,
  study time by course, calibration, retention and the nearest exam's readiness).
- `domain/InsightsOverview.kt` — the Overview aggregation over local questions, cards, assignments,
  Study Workspace rows and study sessions; practice letters use 90/80/70/60 and stay separate from
  the weighted gradebook.
- `domain/KnowledgeRecord.kt` — the local knowledge record over service-export note bodies in
  `imported_notes`: headings, definitions, bold terms, formulas, cloze markers, coverage, due
  concepts and error-tag misconceptions. Vault source notes and note opening remain boundaries.
- `domain/DailyQuiz.kt` — the opt-in daily set, its date seed, cached ids and its separate streak and
  freeze ledger; Settings toggles it and the completed last question records the day.
- `domain/StudyLog.kt` — the focus clock (timestamp-derived, capped at 4 hours), the session log,
  daily/weekly totals, goal percentage, study streak and per-course totals. Today runs 15/25/45-minute
  sessions and takes manual entries; Settings holds the 5–480 minute daily goal.
- `domain/ReferenceCatalog.kt` — the bundled local reference data (84 formulas, 20 constants, 118
  elements, unit-circle rows, trig identities, 64 codons and the Punnett genotypes) plus the plugin's
  search and lookup keys. `ui/screens/ReferenceScreen.kt` browses and searches Formulas, Constants,
  the periodic table and Sheets.
- Reference additions: `ReferenceUnits.kt` (10 categories, 60 units, offset temperature conversion),
  `ReferenceCalculator.kt` (the plugin's restricted real-expression parser plus the optional complex
  mode), `ReferenceSmiles.kt` (the SMILES subset, layout and Canvas geometry) and
  `ReferenceMatrix.kt` (matrix arithmetic), `ReferenceGraph.kt` (the plugin's restricted graph
  parser, summation/product notation, viewport, ticks and bounded row builders),
  `ReferenceGraphTable.kt` (named/computed data columns and the regression pair),
  `ReferenceGraphComplex.kt` (complex parser and domain coloring), `ReferenceGraphFolders.kt`
  (positional folders and visibility), `ReferenceGraphHistory.kt` (bounded undo/redo),
  `ReferenceGraphImage.kt` (two-point calibration), `ReferenceGraphExport.kt` (CSV, PNG sizing
  and print HTML), `ReferenceGeometry.kt` (the Euclidean model, measurements and transforms),
  `ReferenceGraph3D.kt` (surface compiler, ray marcher, camera, curves), `ReferenceGraph3DAudio.kt`
  (the bounded audio schedule and PCM) and `ReferenceVectorField.kt` (P/Q sampling, arrows and RK4
  streamlines). `ReferenceTools.kt`, `ReferenceStructuresSection.kt`,
  `ReferenceMatrixSection.kt`, `ReferenceGraphSection.kt`, `ReferenceGeometrySection.kt`,
  `ReferenceThreeDSection.kt`, `ReferenceVectorFieldSection.kt` and `ReferenceApSection.kt` hold their
  UI. The converter, calculator, structures, matrix, graph through batch 4c, batch 5 and the AP score
  and resources tabs are on the Reference tab, and `PracticeMiniReference.kt` feeds the Practice
  reference dialog. `ReferenceApScore.kt` and `ReferenceApResources.kt` hold the AP tables,
  arithmetic, links and policy. Reference is complete in `docs/parity-gaps.md`.
- `domain/Analytics.kt` — concept mastery by source note, confidence calibration and the 8-week
  retention trend, with the plugin's bands, empty states and trimmed-history credit rule.
- `importer/QuickAdd.kt` and `StarterPacks.kt` — the plugin's plain-text parser and its two shipped
  packs (AP World 12, SAT Math 10), bundled in assets and imported through the normal note path.
- `domain/WhatsNew.kt` and `ui/screens/WhatsNewScreen.kt` — this app's release notes with the
  plugin's stored seen-version rule; an update shows once, a first install starts silently, and
  Today has a manual link.
- `domain/Pomodoro.kt` and `ui/screens/PomodoroScreen.kt` — the plugin's standalone work/break clock:
  lengths, long-break cadence, auto-start rules, start/pause/resume, reset and skip. The saved clock
  keeps its wall-clock start in Room so a reopened app continues honestly and advances one phase.
  It attaches to no note and records no attempt, study time or streak; the plugin's study log is a
  separate focus flow the app has not ported.
- `ui/` — `TrackerViewModel` (live counters/stats), `SessionViewModel` (queue, grading, timer,
  persistence), Compose screens, design tokens.
