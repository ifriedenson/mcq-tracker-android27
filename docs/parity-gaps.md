# Parity gaps — Android app vs the mcq-tracker Obsidian plugin

**Source of truth.** [`ifriedenson/mcq-tracker`](https://github.com/ifriedenson/mcq-tracker), branch
`main`, commit `07d7aab` ("Close the Flashcards section of the UI audit"), plugin version
**1.307.45** (476 module groups, 3351 exports, 256 commands, 22 registered views).

The plugin is vendored read-only at `reference/mcq-tracker-plugin/` (git-ignored: it is a 65 MB
clone). Refresh it with:

```bash
git -C reference/mcq-tracker-plugin pull --ff-only
```

The evidence for every row below comes from reading that source, not from prose. The plugin's own
`docs/capability-inventory.md`, `docs/ui-audit-1.307.36.md` and view files are cited by
`file:line`.

**Method.** Each of the sixteen surfaces named in the brief was read in the plugin, then compared
with the Android code. Five independent read-only audits covered Today/onboarding/settings,
Practice/timed test/review sidebar, Reference/Insights, Study workspace/tools/statistics/assignments,
and Flashcards/Agent/Web browser (`reference/audit/*.md`). The core engine (note format, grading,
scheduling, queue, import) was checked line by line against `src/notes.js`,
`src/numeric-grading.js`, `src/answer-types.js`, `src/matching.js`, `src/filters.js`,
`src/study-plan.js` and `src/study-status.js`.

**Status vocabulary**

| Mark | Meaning on Android |
| --- | --- |
| **Equivalent** | The same inputs produce the same decisions as the plugin; covered by a unit test. |
| **Partial** | The surface exists but a named behaviour differs; the difference is stated. |
| **Missing** | No Android implementation. |

**Totals.** 96 gaps identified across the 16 surfaces. **12 closed this turn** (the core loop and
the import path), **84 remain open**: 21 marked *next*, 63 marked *later*.

At the start of the turn the app was a visual scaffold: `TodayScreen`, `PracticeScreen` and
`DashboardScreen` rendered hardcoded strings, the Room schema was never instantiated, and there was
no way to get a question into the app. That is why the first batch is engine work rather than
screen polish.

---

## What is equivalent now (closed this turn)

| # | Gap closed | Android evidence | Plugin reference | Tests |
| --- | --- | --- | --- | --- |
| C1 | Note parsing: YAML frontmatter scalars, inline **and block lists**, block scalars, quoted values | `parser/YamlFrontmatter.kt` | `importer.js:229` `parseNote`, `parseYaml` | `ObsidianParserTest.readsBlockListProperties` |
| C2 | Section aliases for stimulus/question/hint/choices/pairs/answer/notes, wrapped choice lines, hard-wrapped blockquote repair | `parser/NoteSections.kt` | `notes.js:47` `parseSections`, `:24` `tidyStimulus` | `ObsidianParserTest.rejoinsHardWrappedStimulusParagraphs` |
| C3 | Answer-key formats: property, `Correct Answer: B`, `Answers: A, C`, `Correct Answer: False`, letter-only fallbacks | `parser/ObsidianParser.kt` | `notes.js:99-143` | `ObsidianParserTest.answerKeyFormatsAndSectionFallbacks` |
| C4 | Mode inference (`mcq/multi/tf/spr/match/self`) from declared type, key shape, choices and pairs | `domain/QuestionMode.kt` | `notes.js:145` `inferMode` | `ObsidianParserTest.infersSelectAllAndTrueFalseAndWritten`, `readsMatchingPairs` |
| C5 | `stimulus_id` borrowing the passage from a sibling note | `importer/NoteImporter.kt` | `importer.js:435` | `ImporterTest.stimulusIdBorrowsThePassageFromTheSourceNote` |
| C6 | Grading for all six modes: MCQ letter, select-all set with missing/extra, True/False normalisation, written text, numeric with fractions/decimals/scientific/percent, matching rows | `domain/NumericGrading.kt`, `AnswerTypes.kt`, `Matching.kt` | `numeric-grading.js:699` `gradeAnswerDetailed`, `answer-types.js:113`, `matching.js:97` | `GradingTest` (13 tests) |
| C7 | Numeric extras: 80-entry unit table with conversions, absolute/relative/percent tolerance, accepted ranges, significant-figure rules, accepted answer alternatives | `domain/NumericGrading.kt` | `numeric-grading.js:37-552` | `GradingTest.tolerance…`, `ranges…`, `units…`, `significantFigures…`, `acceptedAnswers…` |
| C8 | Scheduler ladder 1-3-7-21-60 with editable interval list, guess = 2 days, miss = 1 day and streak reset | `domain/Scheduler.kt` | `notes.js:245-283` | `SchedulerTest`, `SrsLadderTest` |
| C9 | Attempt writes: counters, streak, next review, interval, time spent, result, first attempted, history row, needs-fixing | `domain/Scheduler.kt`, `data/McqRepository.kt` | `notes.js:208` `applyAttempt` | `SchedulerTest.applyWrites…`, `historyRowsNeverSplit…` |
| C10 | Due/new semantics: due requires `attempts > 0` and a review date on or before today; expired Known/Buried become active | `domain/QuestionQueue.kt` | `filters.js:20`, `study-status.js:106` | `QueueStatsTest.neverAttempted…`, `expiredKnown…` |
| C11 | Session composition (weighted mixed, due-only, new, weakest skill, flagged, cram), readiness formula, overall stats, skill weakness, twelve-week Monday-first heatmap | `domain/QuestionQueue.kt`, `domain/Stats.kt` | `filters.js:43`, `study-plan.js:85`, `analytics.js:168-199` | `QueueStatsTest` (11 tests) |
| C12 | Working data loop: Room database + repository + view models, real Today/Practice/Stats screens, import from folder/files/paste/samples, three confidence labels (was five), self-grading when a note has no key | `data/*`, `ui/TrackerViewModel.kt`, `ui/SessionViewModel.kt`, `ui/screens/*`, `importer/AndroidNotes.kt` | `practice-view.js:1855`, `welcome.js` starter data | `tools/verify.py` + build |

Deliberate deviation inside C7: the plugin also accepts an algebraic expression equal to a text
answer (`polynomial.js`). That is **not** ported; it is open gap **#10**.

---

## Surface overview (after this turn)

| Surface | Equivalent | Partial | Missing |
| --- | --- | --- | --- |
| Today | counts, readiness, weakest skill, start actions | quick-practice pool semantics, merged due queue | 8 cards (daily quiz, plan, cards, tasks, focus, readings/FRQ, attendance, reminder, next class) |
| Onboarding | — | — | first-run guide, example question, What's New, presets, starter pack, broken-note scan |
| Settings | — | scheduler accepts an interval list | the whole screen, module toggles, backup |
| Practice | six question types, grading, gate, verdict, flag, pause, result → schedule | filters/presets, result detail, session resume, cram UI, matching shuffle, quick-practice pool | tools menu, fullscreen, shortcuts, whole-note review |
| Timed test | — | — | setup, taking, review, CBT, report |
| Review sidebar | — | — | due list, model, calendar, Pomodoro |
| Reference | — | — | all 14 sections, tools, AP score, mini-reference |
| Insights / analytics | at-a-glance, weak spots, heatmap | five Insights tabs reduced to one dashboard | progress, mastery, retention, concepts, error log, calibration, embeds |
| Study statistics | heatmap (dashboard) | — | 11 panels |
| Study workspace | — | — | 21 tabs |
| Study tools | — | — | goals, lectures, Cornell |
| Assignments | — | — | gradebook, workload, GPA |
| Flashcards / Cards | — | — | browse, review, 4 schedulers, import/export, sync, occlusion |
| Agent | — | — | chat, retrieval, tools, edits, providers |
| Web browser | — | — | tabs, bookmarks, history, search engines |
| Import | folder/files/paste/samples, issues and duplicates reported | PDF/OCR/AI/quick-add/service imports | preflight report, AI extraction, all other formats |

---

## Worst-first gap list

Ordered by user impact: the engine behaviour that makes a practice answer wrong comes first, then
the screens that block daily use, then the large optional modules, then polish.

| # | Sev | Surface | Gap | Android now | Evidence | Plan |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | P0 | Practice | Skip / "don't know" action | Missing | `notes.js:451` `applySkip`; no skip in `SessionViewModel` | next |
| 2 | P0 | Practice | Undo the last attempt (counters, schedule, history) | Missing | plugin `undo-everywhere` tests; app has no undo path | next |
| 3 | P0 | Practice | Per-question count-up timer with a target, and "time vs target" on the result | Partial — only a session countdown exists | `practice-view.js` chrome/timer; `SessionState.remainingSec` | next |
| 4 | P0 | Practice | Result detail: per-choice "your answer"/"correct answer" styling, multi/SPR/match breakdown, focus move | Partial — verdict, answer, explanation and next review only | `practice-view.js` result screen | next |
| 5 | P0 | Practice | Session survives app restart / navigation | Missing — in-memory only | `quick-practice.js:unpackQuickSession`; `SessionViewModel` | next |
| 6 | P0 | Practice | Study status actions (Known / Bury / Suspend / Exclude) | Missing UI — entity has status columns | `study-status.js:126` `setStudyStatus` | next |
| 7 | P0 | Practice | Due-queue daily cap (0–500) | Missing | `due-queue.js:normalizeDailyCap`; `constants.js:73` | next |
| 8 | P0 | Practice | Miss-reason tags (10 default error types) | Missing — `lastErrorType` is always blank | `constants.js` error types; `practice-view` miss chips | next |
| 9 | P0 | Settings | The entire settings screen, including editable intervals, confidence labels, caps, folders | Missing | `settings-tab.js` (1884 lines), 6 categories / 47 pages | next |
| 10 | P1 | Grading | Algebraic expression equivalence for written answers | Missing | `numeric-grading.js:equivalentExpression`, `polynomial.js` | later |
| 11 | P1 | Export | Results CSV, attempt-history CSV, answer-free practice sheet, review sheet | Missing | `results-export.js`, `practice-sheet.js` | next |
| 12 | P1 | Practice | Matching options are not shuffled; the display order gives away the answer | Partial | `matching.js:shuffleForSeed` | next |
| 13 | P1 | Practice | Quick Practice pool/mode: due pool when anything is due else smart, 2/5/10-minute and 5/10/20-count choices | Partial — Today always starts weighted mixed | `today-view.js` hero, `quick-practice.js` | next |
| 14 | P1 | Practice | Filter presets, filter sets, folder chains, per-value counts, pool summary (N match · N due · N new) | Missing — only six coarse modes | `filters.js`, `practice-view.js` picker | next |
| 15 | P1 | Practice | Adaptive, random, unseen and missed-last-time pick modes | Partial — due/new/mixed/weak/flagged exposed | `filters.js:32` `MODE_PRED` | later |
| 16 | P1 | Practice | Whole-note review and study-card skins (flip / choice / Learn / Test / Match) | Missing | `review-session.js`, `study-skin.js` | later |
| 17 | P1 | Practice | Question tools: help, shortcuts, contrast, line reader, zoom, expand passage, open note, break | Missing | `practice-tools.js` (33 exports) | later |
| 18 | P1 | Practice | Fullscreen / distraction-free practice | Missing | `practice-fullscreen.js` | later |
| 19 | P1 | Practice | Physical-keyboard shortcuts (1–5, Enter, F, P, N) | Missing (phone-first) | `practice-keys.js` | later |
| 20 | P1 | Timed test | Test setup: question count, sections, timing, blueprints | Missing | `exam-view.js` setup, `exam-sections.js` | next |
| 21 | P1 | Timed test | Taking the test: navigation grid, section clocks, review flags, chosen answers | Missing | `exam-view.js`, `exam-block.js` | next |
| 22 | P1 | Timed test | Results and review: score, per-section breakdown, explanations, export | Missing | `exam-view.js` review, `session-report.js` | next |
| 23 | P1 | Timed test | CBT exam mode | Missing | `cbt-exam.js` | later |
| 24 | P1 | Review sidebar | Due list, toolbar, row expander model | Missing | `review-sidebar.js`, `review-sidebar-model.js` | next |
| 25 | P1 | Review sidebar | Review calendar | Missing | `review-calendar.js` | later |
| 26 | P1 | Review sidebar | Pomodoro strip + timer | Missing | `review-sidebar.js` timer | later |
| 27 | P1 | Onboarding | First-run guide, worked example question written and opened | Missing | `welcome.js`, `welcome-modal.js` | next |
| 28 | P1 | Onboarding | Broken-note scan and import readiness diagnostics | Partial — import reports issues, no scan | `empty-state.js`, `importer.js:noteIssues` | later |
| 29 | P1 | Onboarding | Module presets and module toggles | Missing | `welcome.js` presets, `settings-global.js` | later |
| 30 | P1 | Onboarding | Starter packs (AP World 12, SAT Math 10) | Missing — 2 sample notes only | `welcome.js` starter pack | later |
| 31 | P1 | Onboarding | What's New after an update | Missing | `whats-new.js` | later |
| 32 | P1 | Insights | Progress tab: mastery bands, trend, scope, per-band practice | Missing | `insights-view.js:457-691`, `progress.js` | next |
| 33 | P1 | Insights | Concepts tab and knowledge record | Missing | `insights-view.js:806-992` | later |
| 34 | P1 | Insights | Error log tab | Missing | `insights-view.js:1042-1087` | next |
| 35 | P1 | Insights | Calibration and retention trend | Missing | `analytics.js:buildCalibration`, `buildRetention` | later |
| 36 | P1 | Insights | Grade snapshot, courses to watch, course health, next exam | Partial — no courses/exams model | `analytics.js:buildDashboard`, `course-health.js` | later |
| 37 | P1 | Insights | `mcq-dashboard` embeds inside notes | Missing | `analytics-embed.js` | later |
| 38 | P1 | Today | Hidden-items manager | Missing | `today-view.js` hidden link, `study-status.js` | next |
| 39 | P1 | Today | Daily quiz card + streak/freeze engine | Missing | `daily-quiz.js` | later |
| 40 | P1 | Today | Study plan card: exam countdown, readiness evidence, plan actions | Missing | `study-plan.js:183`, `today-view.js` | later |
| 41 | P1 | Today | Flashcards due card and pending AI grades | Missing | `today-view.js` cards section | later |
| 42 | P1 | Today | Tasks, workload and assignment deadlines | Missing | `today-view.js` tasks | later |
| 43 | P1 | Today | Focus timer and study-time log | Missing | `focus.js`, `focus-day.js` | later |
| 44 | P1 | Today | Readings and FRQ review cards | Missing | `reading-plan.js`, `frq.js` | later |
| 45 | P1 | Today | Attendance prompt | Missing | `today-view.js` attendance | later |
| 46 | P1 | Today | Study reminder card + OS notification | Missing | `reminder.js`, `os-notifications.js` | later |
| 47 | P1 | Today | Next class/exam and AP resource attach | Missing | `today-view.js`, `ap-resources.js` | later |
| 48 | P1 | Today | Merged due queue across questions and cards, deferred-by-cap row | Partial — questions only | `due-queue.js:buildDueQueue` | later |
| 49 | P1 | Reference | The Reference view and its 14 sections | Missing | `reference-view.js` (3689 lines) | later |
| 50 | P1 | Reference | Reference tools: calculator, matrix, graph, geometry, 3D, vector, periodic table, constants, sheets | Missing | `reference-*.js`, `graph-*.js`, `matrix.js` | later |
| 51 | P1 | Reference | AP score calculator and AP resources | Missing | `ap-score.js`, `ap-resources.js` | later |
| 52 | P1 | Reference | Practice mini-reference | Missing | `reference-view.js` mini panel | later |
| 53 | P1 | Study workspace | All 21 tabs (Feynman, recall, planner, flow, subjects, courses, tasks, time blocks, annotations, deep notes, retention, vocabulary, reading, citations, quiz index, course health, lectures, read aloud, bookmarks, AI feedback, PDF annotations) | Missing | `study-workspace-view.js:451-3638` | later |
| 54 | P1 | Study tools | Goals, lectures and Cornell notes | Missing | `study-tools-view.js:174-450` | later |
| 55 | P1 | Study statistics | Eleven panels (totals, answer mix, durable recall, retention, memory, distributions, weekday rhythm, decks, day detail, leeches) | Partial — one heatmap on the dashboard | `study-stats-view.js`, `study-stats.js` | later |
| 56 | P1 | Assignments | Gradebook, workload, GPA, letter grades | Missing | `assignments-view.js`, `assignments.js` | later |
| 57 | P1 | Assignments | Course/category settings and grade math | Missing | `assignments-settings.js` | later |
| 58 | P1 | Flashcards | Browse / review / summary card states | Missing | `cards-view.js:432-1519` | later |
| 59 | P1 | Flashcards | Card model, decks, quality triage, archive | Missing | `cards.js`, `card-triage.js`, `card-archive.js` | later |
| 60 | P1 | Flashcards | Four schedulers: ladder, SM-2, FSRS, cram | Missing | `sm2.js`, `fsrs.js`, `cram.js` | later |
| 61 | P1 | Flashcards | Typed-answer card grading (strictness, variants, Levenshtein, numeric) | Missing | `card-grading.js` | later |
| 62 | P1 | Flashcards | Import (18 formats) and export (8 formats + JSON archive) | Missing | `cards-import.js`, `apkg-export.js`, `mochi-export.js` | later |
| 63 | P1 | Flashcards | Image occlusion | Missing | `image-occlusion-modal.js` | later |
| 64 | P1 | Flashcards | AnkiConnect and CouchDB sync | Missing | `anki-connect.js`, `couchdb-sync.js` | later |
| 65 | P1 | Flashcards | Plain-Markdown and SFC fenced cards | Missing | `plain-cards.js`, `sfc-cards.js` | later |
| 66 | P1 | Flashcards | AI card generation/extraction | Missing | `card-generator.js`, `cards-extract.js` | later |
| 67 | P1 | Agent | Chat panel: messages, composer, mentions, commands, context toggles, token gauge | Missing | `agent-view.js`, `chat-panel.js` | later |
| 68 | P1 | Agent | Retrieval, note context and citations | Missing | `agent-retrieval.js`, `note-context.js`, `citations.js` | later |
| 69 | P1 | Agent | Proposed edits, review and edit journal | Missing | `agent-edit-review.js`, `agent-edit-journal.js` | later |
| 70 | P1 | Agent | Providers, keys, models, local OpenCode server | Missing — OpenCode is desktop-only | `ai-connection.js`, `opencode-manager.js` | later |
| 71 | P1 | Agent | PDF attachments, branches, memory, skills, projects | Missing | `chat-pdf.js`, `chat-branches.js`, `chat-memory.js` | later |
| 72 | P1 | Web browser | Tabs, bookmarks, history, zoom, search engines, private tab | Missing | `web-browser-view.js`, `web-browser.js` | later |
| 73 | P1 | Import | PDF / PowerPoint / Word import with AI extraction | Missing | `pdf.js`, `importer.js`, `ai-import-modal.js` | later |
| 74 | P1 | Import | OCR and paper scanner | Missing | `ocr.js`, `paper-scanner.js` | later |
| 75 | P1 | Import | Quick add: paste many notes, split markers, AI-generated questions | Missing — one pasted note per import | `quick-add.js`, `importer.js:splitNotes` | later |
| 76 | P1 | Import | Preflight and import-health report | Partial — issues listed after import | `import-preflight.js`, `import-health.js` | later |
| 77 | P1 | Import | Service exports (Notion, Evernote, Keep, Bear, Roam, Airtable) | Missing | `service-import.js` | later |
| 78 | P2 | Data | Attempt write-back into the Markdown note (round-trip) | Missing — SQLite copy only | `notes.js` frontmatter writes | later |
| 79 | P2 | Data | Vault/note browser and "open note" | Missing | `file-explorer.js`, `recent-files.js` | later |
| 80 | P2 | Data | Sync (CouchDB) and study-bundle import/export | Missing | `couchdb-sync.js`, `study-bundle.js` | later |
| 81 | P2 | Data | Offline pending-attempt queue and duplicate guard | Missing (local DB makes it latent) | `offline.js`, `notes.js:hasAttemptId` | later |
| 82 | P2 | Settings | Settings backup/restore | Missing | `settings-backup.js` | later |
| 83 | P2 | Import | Legacy/other question formats (Anki, Quizlet, CSV, JSON, QTI) | Missing | `cards-import.js`, `qti-archive.js` | later |
| 84 | P2 | App | Accessibility pass: TalkBack labels, dynamic type, reduced motion, 48dp targets | Partial — content descriptions on icons, tokens at 48dp, never audited on device | plugin `a11y.js`, `docs/ui-conventions.md` | later |

---

## Per-surface notes

### Core engine

The engine is where parity is exact now. `Scheduler.days` is the plugin's ladder, including the
counter-intuitive detail that the *new* streak selects the rung (streak 1 → 3 days), and
`NumericGrading` reproduces the dispatch order in `gradeAnswerDetailed`: numeric/fill first, then
select-all, then true/false, then a letter comparison. `QuestionQueue.isDue` requires
`attempts > 0`, which the previous SQL got wrong.

Two engine behaviours are still plugin-only: explicit card grades (Again/Hard/Good/Easy), and the
alternative schedulers. Both are listed under Flashcards (#60) rather than hidden.

### Practice

The screen now reads a real queue and writes real attempts. What is still mock-like is the *detail*:
the plugin tells a student exactly which choice they picked, which one was right, how long they took
against the note's target, and why a written answer was accepted or rejected (its `interpreted` and
`reason` fields). The app stores those strings but only shows `reason`; the richer result layout is
gaps #3, #4.

### Today and Settings

Today's numbers are live. Its cards are not: the plugin's Today is a dashboard of nine modules
(plan, daily quiz, cards, tasks, focus, readings, FRQ, attendance, reminder). The Android screen
deliberately shows only what the app can compute today. Settings is the single largest block:
nothing is configurable, including the review ladder that the engine already accepts as a
parameter.

### Timed test and Review sidebar

Both are absent. The timed test is the largest single missing view (1227 lines in `exam-view.js`
plus sections, blocks, CBT and reports); the review sidebar is the smallest coherent next surface
(464 lines plus a pure model).

### Reference, Study, Assignments

These are large but self-contained. Reference is dominated by the graph/geometry tooling
(~3.5k lines); Study workspace is 21 independent tabs; Assignments is pure local arithmetic and the
most portable of the three once courses exist.

### Flashcards, Agent, Web browser

Flashcards is effectively a second product (its own model, four schedulers, 18 import formats).
The Agent depends on a model provider; OpenCode downloads and runs a local server binary and should
not be ported to Android — the feasible path is the OpenAI-compatible direct-API chat plus local
vault retrieval. The web browser is only an iframe in Obsidian, so a native WebView can exceed the
plugin's rendering; only its chrome needs parity.

---

## Verification

- `gradle :app:testDebugUnitTest` — **46 tests, 0 failures**; `SrsLadderTest` holds the original
  four, the other five classes cover parsing, grading, scheduling, queue/stats and import.
- `gradle :app:assembleDebug` — **BUILD SUCCESSFUL**, `app/build/outputs/apk/debug/app-debug.apk`
  (16 MB).
- `python3 tools/verify.py` — **ALL PASS** (file set, Kotlin brace/package sanity, Obsidian
  frontmatter/answer/stimulus mirror, SRS mirror, preview tokens, preview HTTP 200).
- Not verified: no emulator was started in this VM, so the APK has not been launched; UI layout and
  TalkBack behaviour were not inspected on a device.

## Next batch (proposed)

1. Settings screen with the engine parameters that already exist: intervals, confidence labels,
   daily cap, target seconds.
2. Practice completion: skip, undo, per-choice result detail, session resume, matching shuffle.
3. Study status actions + hidden-items manager.
4. Timed test setup and taking.
5. Review sidebar model + due list.
