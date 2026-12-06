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

**Totals.** 96 rows were audited across the 16 surfaces. One (the original #2, "undo the last
attempt") was an inventory error and is withdrawn — see the note under the closed table. That leaves
The audit started from 96 gaps; the four Reference summary rows were replaced by one closed core row and eleven section rows, seven of which have since shipped as C42–C48, and the old concepts row was split into mastery and knowledge record.
**61 closed C rows** (12 in the first batch, 8 in the second, 3 in the third, 1 in the
fourth, 1 in the fifth, 2 in the sixth, 1 in the seventh, 1 in the eighth, 1 in the ninth, 1 in the
tenth, 2 in the eleventh, 1 in the twelfth, 2 in the thirteenth, 2 in the fourteenth,
1 in the fifteenth, 1 in the sixteenth, 1 in the seventeenth, 4 in the eighteenth, 1 in the nineteenth, 1 in the twentieth, 1 in the twenty-first, 3 in the twenty-second, 2 in the twenty-third, 1 in the twenty-fourth, 2 in the twenty-fifth, 3 in the twenty-sixth, 2 in the twenty-seventh) and **46 open gaps** — all marked *later*, none *next*. The graph row was split: C46 closes batch 4a, C47 closes batch 4b, C48 closes batch 4c, C49–C51 close geometry, 3D and vector fields, C52–C53 close AP score and AP resources, C54 closes the Practice mini-reference, C55 closes fullscreen, C56 closes the physical keyboard map, C57 closes the preflight half of import trust, C58 closes local multi-note Quick add, C59 closes the broken-note scan, C60 closes expression equivalence and C61 closes the eight pick modes. C57 does not close #55, which stays Partial for the missing-source-file audit, so **60 gaps are fully closed**. Of the 46 open rows, **39 are P1 and 7 are P2**. #4 stays Partial: its drawer and most tools are in place, but text-selection highlights and the break/open-note extras remain open. #25–#31 are no longer open gaps.

At the start of the first batch the app was a visual scaffold: `TodayScreen`, `PracticeScreen` and
`DashboardScreen` rendered hardcoded strings, the Room schema was never instantiated, and there was
no way to get a question into the app. That is why the first batch is engine work rather than
screen polish.

---

## What is equivalent now (closed)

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
| C13 | Skip / "don't know": counters and streak untouched, a `skipped` history row, `skip_count` and `last_skipped`, review pulled forward to tomorrow | `domain/Scheduler.kt` `skip`, `ui/SessionViewModel.kt` `skip`, `ui/screens/PracticeScreen.kt` | `notes.js:451-466` `applySkip` | `SchedulerTest.skip…` (3) |
| C14 | Per-question count-up clock with the note's `target_seconds`, over-target colour, and "time vs target" on the result | `ui/SessionViewModel.kt` ticker, `SessionState.elapsedSec`/`targetSeconds`, `domain/ResultDetail.kt` | `practice-view.js:146-160`, `notes.js:223` | `ResultDetailTest.multipleChoiceMarksTheKeyAndThePick` |
| C15 | Result detail: per-choice "Your answer · correct" / "Correct answer" / "Your answer", select-all both sets, written interpretation, matching rows | `domain/ResultDetail.kt`, `PracticeScreen.VerdictCard` | `practice-view.js:3314-3362` | `ResultDetailTest` (6) |
| C16 | Session survives a restart: queue, position, remaining time and pause packed in preferences; counted sessions never expire, timed ones report expiry | `domain/QuickPractice.kt`, `data/SettingsStore.kt` `SessionStore`, `SessionViewModel.restore` | `practice-view.js:165-190`, `quick-practice.js:16-99` | `QuickPracticeTest` (6) |
| C17 | Due-queue daily cap 0-500: overflow is held out of the session and stays due; Today reports the held count | `domain/QuestionQueue.kt` `build`, `domain/Stats.kt` `heldByCap`, `ui/screens/SettingsScreen.kt` | `due-queue.js:91-93`, `settings-tab.js:325-334` | `QueueStatsTest.dailyCapHoldsDueOverflowOutOfTheQueue` |
| C18 | Settings screen: editable ladder, exactly three labels, cap and default time target — persisted and read by every session | `ui/screens/SettingsScreen.kt`, `domain/AppSettings.kt`, `data/SettingsStore.kt` | `settings-tab.js:284-334`, `:500-511` | `SettingsRulesTest` (5) |
| C19 | Matching options shuffled with the plugin's FNV-1a/xorshift seed, stable across re-renders and restarts | `domain/Matching.kt` `shuffleForSeed`, `PracticeScreen` option order | `matching.js:50-75` | `GradingTest.matchingOptionsShuffleExactlyLikeThePluginSeed` |
| C20 | Quick Practice: due pool when anything is due else smart mix, 2/5/10 minutes and 5/10/20 questions | `domain/QuickPractice.kt`, `PracticeScreen.StartPanel`, `TodayScreen` hero | `today-view.js:132-141`, `quick-practice.js:6-7`, `practice-view.js:1171-1210` | `QuickPracticeTest` pool tests |
| C21 | Study statuses: Known (14 days), Bury (tomorrow), Suspend and Exclude (until restored), each clearing the other status properties, with a confirm before Exclude and the action moving to the next question | `domain/StudyStatus.kt`, `McqRepository.setStudyStatus`, `SessionViewModel.setStudyStatus`, `PracticeScreen` question and result actions | `study-status.js:126-195`, `constants.js:64` (`knownDays: 14`), `practice-view.js:520-541` | `StudyStatusTest` (8) |
| C22 | Hidden-items manager: groups Excluded/Suspended/Buried/Known, search, course filter, per-item summary and Restore; Today shows the hidden count and the all-hidden state | `ui/screens/HiddenItemsScreen.kt`, `TrackerViewModel` `HiddenItem`, `TodayScreen` | `study-status-modal.js:12-170`, `today-view.js:128-171`, `plugin.js:13504-13542` | `StudyStatusTest.hiddenQuestionsLeaveTheQueueUntilTheyExpire` + build |
| C23 | Miss reasons: ten default tags, narrowed to five for non-quantitative subjects, old tags kept, chips toggle and clear, tag stored on the latest history row and in `last_error_type` | `domain/MissReasons.kt`, `McqRepository.tagMiss`, `SessionViewModel.tagMiss`, `PracticeScreen` chips | `constants.js:314-350`, `history.js:90-107`, `practice-view.js:3365-3390` | `MissReasonsTest` (9) |
| C24 | Export: results CSV (28 columns), attempt-history CSV (12 columns), answer-free practice sheet and due-only review sheet, with the plugin's filenames, CSV escaping/formula neutralisation and provenance columns; files are written through the system picker and can be shared | `domain/ResultsExport.kt`, `domain/SourceRef.kt`, `ui/screens/ExportScreen.kt`, `DashboardScreen` | `results-export.js:1-284`, `provenance.js:26-100`, `plugin.js:11175-11265` | `ResultsExportTest` (10) |
| C25 | Practice picker: typed filter values (OR within a field, AND across fields), several OR'd sets, folder chains with subfolder matching and relative labels, per-value counts with the other choices applied, the pool line (N match · N due · N new · N in this mode), and preset save/update/delete with unsaved-change detection. Presets persist in Room; a filtered Start drops hidden/known questions and honours the daily cap | `domain/Filters.kt`, `data/FilterPresetEntity.kt`, `data/FilterStore.kt`, `ui/FilterViewModel.kt`, `ui/screens/FilterScreen.kt`, `SessionViewModel.startFiltered` | `filters.js:56-124`, `practice-view.js:777-930`, `plugin.js:11460-11472`, `plugin.js:12934-12978` | `FiltersTest` (14) |
| C26 | Timed-test setup: ordered sections each with a name, question count and minutes, totals fitted to the 200-question / 300-minute limits, optional 1-based range, pick mode, named blueprints in Room (same name replaces, newest 20 kept), persisted defaults, and a Start that leaves out notes without an answer key | `domain/Exam.kt`, `data/TestBlueprintEntity.kt`, `data/ExamStore.kt`, `ui/ExamViewModel.kt`, `ui/screens/ExamScreen.kt` | `exam-view.js:290-510`, `exam-sections.js:9-133` | `ExamTest` (9) |
| C27 | Taking the test: a section clock plus the overall deadline, automatic move at a section boundary, early "Next section" that carries the remaining time into later sections, a navigation grid limited to the current section, marking for review, MCQ / select-all / True-False / matching / written answers, confidence chips, blank items counted wrong but never logged, only answered items recorded with the chosen answer, confidence and rounded seconds, and a saved test that resumes after a restart (a test whose time ran out is marked on return) | `ui/ExamViewModel.kt`, `ui/screens/ExamScreen.kt`, `domain/Exam.kt`, `data/ExamStore.kt` | `exam-view.js:22-44`, `exam-view.js:114-190`, `exam-view.js:548-945`, `exam-sections.js:104-124` | `ExamTest` (9) + build |
| C28 | Timed-test results: score and percent, answered count, time used and allowed, optional pass mark, confidence calibration, per-section and per-skill tallies, All/Missed/Marked/Blank filter, every item's mark with chosen versus correct answer, and a per-item review with key/yours choices, matching rows, written-answer interpretation, explanation, miss-reason tags and the saved-attempt count | `domain/ExamReview.kt`, `ui/ExamViewModel.kt`, `ui/screens/ExamScreen.kt`, `data/TestBlueprintEntity.kt` | `exam-view.js:859-945`, `exam-view.js:977-1220` | `ExamReviewTest` (7) |
| C29 | Review schedule due list: the whole-note queue from imported notes marked `note_review: true` (question and card notes excluded, Known/Buried/Suspended/removed notes left out), order by Due date / Title / Longest first / Priority, All / Due today / Upcoming / Overdue filters, a 1–90 day upcoming window, per-note estimate from the note's own attempts (0.25–30 min) or 2 minutes, workload total with an add-or-replace target, Overdue / Today / date groups, and Grade (Again–Easy through the ladder), Postpone 1 day and Remove from review; re-imports keep the schedule and history | `domain/NoteReview.kt`, `importer/NoteReviewParser.kt`, `data/NoteReviewEntity.kt`, `ui/ReviewViewModel.kt`, `ui/screens/ReviewScreen.kt` | `review-sidebar-model.js`, `note-review.js:119-186`, `review-calendar.js:55-60` | `NoteReviewTest` (12) |
| C30 | Review calendar: the 400-day due-date forecast (new notes due today, overdue folded into today and counted separately), per-note estimate from its own attempts or the calendar's minutes setting (0.25–60), day and next-7 totals, Monday or Sunday week start, a padded month grid with each day's count and minutes, Previous/Today/Next month navigation, and a selected-day panel with every note's set, new-or-due label and estimate; read-only, it never reschedules. Cards are absent because the app has no card model, so the card count is always zero | `domain/ReviewCalendar.kt`, `data/CalendarStore.kt`, `ui/ReviewCalendarViewModel.kt`, `ui/screens/ReviewCalendarScreen.kt` | `review-calendar.js:67-198`, `review-calendar-view.js:149-319` | `ReviewCalendarTest` (10) |
| C31 | First-run guide: the plugin's quick start and its three setup steps (try the example, answer and check, let the review come back), the four-choice example added as one ordinary MCQ and opened alone in practice, a come-back-tomorrow page explaining that Today lists the next review, Skip for now on every page with Android back treated as skip, the seen state stored in Room so it appears once per install, and no guide when questions already exist. The example's stem asks where Today is, because Android has no command palette; the plugin's Start-here Markdown note and its AI/module pages are not ported | `domain/Welcome.kt`, `data/WelcomeStateEntity.kt`, `ui/WelcomeViewModel.kt`, `ui/screens/WelcomeScreen.kt` | `welcome.js:74-174`, `welcome-modal.js:45-105` | `WelcomeTest` (6) |
| C32 | Progress tab: this-week momentum (accuracy, attempts and active days, with deltas against the previous week), mastery bands Not tried / Needs work / Developing / Strong / Mastered computed from all-time counters or dated history over All time / 7 / 30 days, a course scope filter, the mastered trend against the previous window with the plugin's wording, per-band practice of the studyable questions in that band, 4/8/12-week Monday-first activity, and Next up with due/new/hidden counts and the weakest skill. Study minutes, the daily goal, course study time and FRQ panels are not shown: the app has no focus log, course registry or FRQ model | `domain/Insights.kt`, `ui/screens/InsightsScreen.kt` | `progress.js:1-417`, `insights-view.js:456-691` | `InsightsTest` (11) |
| C33 | Error log tab: questions whose latest attempt was a miss, grouped by `last_error_type`; typed groups first, then by all-time miss count and reason; headings say `N still missed · N in all`; up to 8 rows with official id (or note id), skill, difficulty and date attempted, newest first, with Show all; a group practices as a fixed pool; untyped misses fall under No reason picked. Date attempted is read at import and written on every attempt | `domain/Insights.kt`, `ui/screens/InsightsScreen.kt`, `data/QuestionEntity.kt` | `stats.js:129-152`, `insights-view.js:1042-1087` | `InsightsTest` (11) |
| C34 | Pomodoro: the plugin's dependency-free clock — focus/short/long lengths (25/5/15, each clamped 1–180, long break every 2–12 sessions, default 4), Start/Pause/Resume, Reset, Skip phase, one-phase completion that counts a work session only for focus, a long break on every nth session, auto-start breaks/focus rules, `MM:SS`, `N completed · N work sessions · running/paused`, and the completion chime when sound is on. The saved clock (phase, remaining seconds, running, wall-clock start) lives in Room: a reopened app recomputes from the real start and advances one phase, exactly like the plugin, instead of inventing elapsed minutes. The timer is independent of notes — it records no attempt, time spent or streak, attaches to no note and has no session history; the plugin's study log is a separate focus flow, ported as C40; the Pomodoro timer itself still records no study time | `domain/Pomodoro.kt`, `data/PomodoroStateEntity.kt`, `data/PomodoroStore.kt`, `ui/PomodoroViewModel.kt`, `ui/screens/PomodoroScreen.kt` | `pomodoro.js:1-195`, `pomodoro-view.js:80-160` | `PomodoroTest` (12) |
| C35 | Starter packs: the plugin's two original packs (`samples/starter-pack/ap-world-history.txt`, 12 questions, and `sat-math.txt`, 10) are bundled in assets and read through a port of the quick-add parser, so every block is checked (`Q:`, lettered choices, `Answer:`, `Why:`, course/skill/difficulty) before it becomes an ordinary note and goes through the normal importer. All 22 questions parse with no issues; the AP pack keeps 11 MCQ and 1 select-all, the SAT pack 6 MCQ and 4 short answers, with the same keys and courses as the plugin's own pack test. The two sample notes remain. No AI or vault is involved | `importer/QuickAdd.kt`, `importer/StarterPacks.kt`, `assets/starter-packs/*`, `ui/screens/ImportScreen.kt` | `quick-add.js:1-286`, `samples/starter-pack/*` | `QuickAddTest` (8) |
| C36 | What's New: bundled Android release notes, a saved seen version in Room, and the plugin's rule that only an update shows (a blank baseline never does), with a manual Today link. The 12→13 migration seeds existing installs at 0.12.0 so this update is offered once; a first install seeds the current version silently. The mechanism is the plugin's; the entries are this app's own releases, since the plugin's list describes Obsidian releases | `domain/WhatsNew.kt`, `data/WhatsNewStateEntity.kt`, `ui/WhatsNewViewModel.kt`, `ui/screens/WhatsNewScreen.kt` | `whats-new.js:196-252` | `WhatsNewTest` (5) |
| C37 | Concepts tab: one row per note that generated practice items (`source_note`), weakest first, with its question count, `N/M right over N attempts` or `not tried yet`, a band meter (Needs work <60%, Developing <80%, Strong) and the plugin's empty state. Accuracy uses the note's own counters plus history rows, with the same trimmed-history credit rule as `creditSummary`; the raw source path is now kept in Room (13→14) so notes with the same basename in different folders stay separate. The knowledge-record index on the same plugin tab is not ported — it reads headings and terms from vault notes — so that part stays open as #10 | `domain/Analytics.kt`, `data/QuestionEntity.kt`, `parser/ObsidianParser.kt`, `ui/screens/InsightsScreen.kt` | `concept-mastery.js:1-100`, `insights-view.js:950-993` | `AnalyticsTest` (7) |
| C38 | Calibration and retention: accuracy at each of the three confidence levels from history (explicit 0 is unrated, a blank confidence is ignored, labels follow Settings), the unrated attempt count, and repeat-attempt accuracy in Monday-first weeks over the last 8 weeks with the first try on each question excluded and future rows ignored. Both use the plugin's empty copy and 60/80% bands; the app has no scored/history `score` field, so credit is the plugin's binary case (1 for correct), which is exact for every row the app writes | `domain/Analytics.kt`, `ui/TrackerViewModel.kt`, `ui/screens/DashboardScreen.kt` | `analytics.js:63-155`, `analytics-embed.js:115-166` | `AnalyticsTest` (7) |
| C39 | Daily quiz: an opt-in card on Today (Settings toggles it, count 1–50, freeze switch) with its own streak. Selection is the plugin's: studyable questions only, due first, then unseen, then the rest, each group shuffled by an FNV-1a seed of `today|count` through the same Mulberry32 shuffle; today's ids are cached and regenerated when a saved id stops resolving, and reopened on the same day. The ledger stores completions, last completion, streak, best and up to 3 freezes: a second completion in one day does not count, a consecutive day extends the streak, a gap restarts it at one unless freezes cover every missed day, a freeze is spent per missed day and one is earned every N completions. Completing the last question of a daily session records the day. Settings persist in Room; the set is ids, not vault paths. Folder scoping is not exposed: every imported question is eligible | `domain/DailyQuiz.kt`, `data/DailyQuizStateEntity.kt`, `ui/TrackerViewModel.kt`, `ui/SessionViewModel.kt`, `ui/screens/TodayScreen.kt`, `ui/screens/SettingsScreen.kt` | `daily-quiz.js:1-260`, `today-view.js:548-577` | `DailyQuizTest` (10) |
| C40 | Focus timer and study-time log: the Today card starts a timestamp-derived session for 15, 25 or 45 minutes with an optional course, pauses and resumes it, and finishes or discards it. The active session is one Room row, so an app restart keeps the true elapsed time (capped at 4 hours); finishing under a second is refused, and a real finish records the date, rounded minutes and seconds, course, free-text note and source `focus`. A manual log takes a date, 1–1440 minutes, course and note. Today shows today's minutes against the daily goal, the last seven days, goal percentage, streak and the top three courses; the goal is set in Settings (5–480 minutes, default 60), and a blank course is kept as `No course` in totals. Sessions are capped at 5,000. Course and note are free text, not vault paths: the app stores the text the user typed and nothing that pretends to be a note reference. The plugin's separate Focus day pane (daily-note calendar and scratch tasks) is not part of this Today card and remains out | `domain/StudyLog.kt`, `data/StudySessionEntity.kt`, `data/McqRepository.kt`, `ui/TrackerViewModel.kt`, `ui/screens/TodayScreen.kt`, `ui/screens/SettingsScreen.kt` | `focus.js:1-190`, `focus-modal.js`, `today-view.js:791-850`, `settings-global.js:352-363` | `StudyLogTest` (11) |
| C41 | Reference batch 1: the bundled local catalog — 84 formulas across math/physics/chemistry/biology, 20 constants, 118 elements with the AP Chemistry 2020 masses and blanks, 10 element categories, 16 unit-circle rows, 5 trig-identity groups, 64 RNA codons and the 3 Punnett genotypes — with the plugin's lookup keys (subject ids, element symbol/atomic number/category, codon RNA-or-DNA spelling, genotype normalization) and search rules. The app has a Reference tab with Formulas, Constants, Periodic table and Sheets; formulas filter by subject and search name/formula/note/subject/id, constants search symbol/name/value/unit, elements search number/symbol/name/category and show the plugin's detail panel, and the sheets include the unit circle, grouped identities, searchable codon table and a two-parent Punnett square. Everything is local; no network, AI or vault is involved. The other sections were separate batch rows below; units, calculator, structures and matrix have since shipped as C42–C45, and the remaining section rows stay below | `domain/ReferenceCatalog.kt`, `ui/screens/ReferenceScreen.kt`, `MainActivity.kt` | `reference-data.js:1-900`, `reference-elements.js:1-175`, `reference-sheets.js:1-260`, `reference-view.js:2903-3075,3147-3165,3367-3500` | `ReferenceCatalogTest` (7) |
| C42 | Reference batch 2a: the unit converter — 10 categories and 60 units with the plugin's exact factors, including the offset conversions for Celsius, Fahrenheit and kelvin rather than a temperature factor; blank input coerces to zero and junk is rejected, results use the six-significant-digit formatter with exponent notation outside 1e9/1e-4, and the label suffix is the parenthesised symbol. The UI has category chips, an amount field, independent From/To pickers and the plugin's result line. Local only | `domain/ReferenceUnits.kt`, `ui/screens/ReferenceTools.kt` | `reference-data.js:651-838`, `reference-view.js:3076-3146` | `ReferenceUnitsTest` (6) |
| C43 | Reference batch 2b: the calculator — a direct port of the restricted recursive-descent evaluator behind `evaluateExpression`, with the same number grammar, implicit multiplication, `+ - * / % ^` precedence, right-associative `^`, unary handling, the full function table (`abs`, `sqrt`, trig/inverse trig, `ln`, `log`, `exp`, `floor`, `ceil`, `trunc`, `sign`, `round`, `min`, `max`, `pow`, `mod`), `pi`/`e`, the plugin's exact error text and twelve-significant-digit display. Trigonometry is radians only: the plugin has no degree switch. Basic/scientific keys and append rules match, the optional complex mode ports `i`, `pi`, `e`, `tau` and the complex function table, and no history is shown because the plugin keeps none | `domain/ReferenceCalculator.kt`, `ui/screens/ReferenceTools.kt` | `parameterized.js:21-190`, `calculator.js:1-123`, `complex.js:1-391`, `reference-view.js:461-560` | `ReferenceCalculatorTest` (8) |
| C44 | Reference batch 3a: structures — the plugin's supported SMILES subset (organic and aromatic atoms, bracket hydrogens/charge, single/double/triple/aromatic bonds, branches, ring digits and `%nn` labels, disconnected fragments), its atom/ring limits and exact errors, plus the deterministic ring/branch layout and atom labels. The plugin emits an SVG string; Android has no DOM SVG surface, so the same bond and label geometry is drawn on a Compose Canvas instead. This is a rendering-surface substitution, not a missing feature: no external drawing service or library is used. The UI keeps the plugin's examples and reports parse errors and atom/bond counts | `domain/ReferenceSmiles.kt`, `ui/screens/ReferenceStructuresSection.kt` | `smiles.js:1-346`, `reference-view.js:2980-3020` | `ReferenceSmilesTest` (7) |
| C45 | Reference batch 3b: the matrix calculator — the plugin's 8-row/column limit (6 in the UI), 1e-10 tolerance, exact grid validation and errors, add/subtract/multiply/transpose/scalar multiply, determinant, reduced row-echelon form with pivots and rank, inverse and `A x = b` solving, and ten-significant-digit output. The UI has editable A and B grids with size controls, a scalar and all fourteen operations; the grids and scalar persist in app preferences like the plugin settings. Local only. The solution is shown as a column; the plugin's view passes its one-dimensional solve result to a matrix formatter that rejects it, so that display path is fixed while the maths is unchanged | `domain/ReferenceMatrix.kt`, `ui/screens/ReferenceMatrixSection.kt` | `matrix.js:1-269`, `reference-view.js:561-699` | `ReferenceMatrixTest` (5) |
| C46 | Reference batch 4a: the Cartesian graph core. The plugin's restricted grammar is ported rather than replaced: numbers, implicit multiplication, right-associative powers, comparisons and `and`/`or`, piecewise braces, function definitions, parameter rows, restrictions, all 30 single-argument functions and six multi-argument functions, `pi`/`e`/`tau`, and bounded `sum`/`prod` notation with the plugin's 10,000-step limit and error wording. The viewport ports `clampView`, `zoomView`, `panView` and `fitView` (spans 0.02–20000, centres clamped at ±1e7), decimal/pi/degree ticks with the 80-major/400-minor caps, and 1/2/5 tick steps. Explicit rows, definitions, parameters and `{condition}` restrictions are sampled at `max(3, min(2000, round(width × 1.5)))` points, preserving null gaps and the 0.8-screen jump break. **Boundary:** the plugin paints with the DOM's HTML canvas; Android has no DOM, so the same geometry is drawn on a Compose Canvas. No charting library is used or substituted. **Cache/sampling:** the plugin has no sample cache — it rebuilds on every draw using the bounded count above; the port keeps that count and uses a Compose `remember` only to avoid rebuilding an unchanged rows/view/size key. The docs do not claim a plugin cache that does not exist | `domain/ReferenceGraph.kt`, `ui/screens/ReferenceGraphSection.kt` | `reference-graph.js:1-133,154-246,270-361,371-691,1116-1133`, `graph-summation.js:1-205`, `reference-view.js:2163-2174,2640-2735,2812-2840` | `ReferenceGraphTest` (13) |
| C47 | Reference batch 4b: the rest of the graph maths. Row parsing adds polar `r = f(theta)`, parametric `(x(t), y(t))` with `{low < t < high}` sweeps, points and point lists with `open`/`closed` markers, quoted labels and `fill`, implicit equations and `<`/`>`/`<=`/`>=` inequalities, `y ~ model` regressions (including `y_1`/`x_1`), and slider parameter rows; empty and malformed rows stay visible with the plugin's errors. Polar and parametric sampling use the plugin's 240–4000 bounds and `samples × 2`; parametric fill refuses gaps and curves that do not return within 5% of their span; implicit rows use marching squares at the 220×170 default / 400×400 cap and 20,000-segment limit; inequalities use the 110×70 default / 240×180 cap cell grid with strict boundaries dashed. The data table keeps 2–8 named columns, optional computed columns resolved by name, 1,000 rows, 24/200-character limits, 12-significant-digit export values and 8-significant-digit computed cells; regression reads the chosen x/y columns, skips blank or non-numeric pairs, fits at most 8 parameters with the plugin's deterministic Levenberg–Marquardt solver (60 iterations, lambda 1e-3, finite-difference 1e-6·max(1,|p|)), and shows coefficients and R² with `formatGraphFit`'s exact short form. Complex mode ports `graph-complex.js`/`complex.js`: the restricted complex parser, domain coloring, the 160,000-pixel cap, 16–640 × 16–400 bounds, and the deliberate refusal of 640×400. The UI adds the table editor, column selectors, sliders with editable min/max/step, markers and labels, fills, implicit segments and inequality cells on a Compose Canvas. Slider values can be dragged or typed, and Play/Pause sweeps a parameter through its editable min/max/step at the plugin's 60 ms interval, wrapping to the minimum. **Boundary:** the plugin's canvas and DOM table are replaced by Compose Canvas and ordinary text fields; no charting library or external service is involved. Batch 4c is C48 | `domain/ReferenceGraph.kt`, `domain/ReferenceGraphTable.kt`, `domain/ReferenceGraphComplex.kt`, `ui/screens/ReferenceGraphSection.kt` | `reference-graph.js:807-1133,1135-1644,1645-1880`, `graph-table.js`, `graph-complex.js`, `complex.js`, `reference-view.js:1020-1215,2140-2260` | `ReferenceGraphAdvancedTest` (12), `ReferenceGraphTableTest` (10), `ReferenceGraphComplexTest` (8) |
| C48 | Reference batch 4c: graph folders, images, history and export. Folders are positional header rows with the plugin's 60-character name, collapsed groups that skip drawing, hidden rows, and the same add/remove/rename rules. Undo/redo stores whole expression-list snapshots, caps at 50 (the plugin's 200 maximum is exposed only as the normalizer), drops the redo tail on a new edit, de-duplicates an unchanged snapshot, duplicates a row below it, and refuses to duplicate a folder. The two-point image calibration ports `graph-image.js` exactly: 0–1 image coordinates, axis-aligned placement, the plugin's refusal text, the 0–1 opacity clamp (default 0.45), and the image painted beneath the grid, axes and curves. Export uses the graph's logical width × 320 at `exportScale` (the display density clamped to 1–3), writes PNG through the system picker, writes the table as CSV with the plugin's quoting and blank-row rule, and builds the same self-contained print HTML at the plugin's limits (200 expressions, 500 table rows, 120-character title). A local 12,000,000-pixel budget refuses an oversized PNG with the exact dimensions instead of freezing; rendering and print preparation run off the UI thread with a status line, and every write reports its filename and byte count. **Persistence boundary:** the plugin keeps one graph in global settings and its history is session-only. Android also has one global graph (no per-note graph), but it stores the rows, image calibration and bounded history in Room `reference_graph_state` (migration 16→17), so a restart can recall previous plots. The cap and redo clearing are the plugin's; persistence across launches is the stated Android extension. The plugin's vault-path field becomes the Android document picker and a persisted content URI. Complex-plane export is not offered from the complex canvas; PNG/print export covers the graphed scene | `domain/ReferenceGraphFolders.kt`, `domain/ReferenceGraphHistory.kt`, `domain/ReferenceGraphImage.kt`, `domain/ReferenceGraphExport.kt`, `data/ReferenceGraphStateEntity.kt`, `data/ReferenceGraphStore.kt`, `ui/screens/ReferenceGraphSection.kt` | `graph-folders.js`, `graph-image.js`, `graph-history.js`, `graph-export.js`, `graph-print.js`, `reference-view.js:1020-2163,2285-2639,2736-2800` | `ReferenceGraphBatch4cTest` (12) |
| C49 | Reference batch 5a: local Euclidean geometry. The model keeps stable ids and the plugin's 200-object cap; it adds points, segments, lines, rays, circles, polygons, midpoints, line/circle/circle intersections, parallels, perpendiculars, perpendicular bisectors, angle bisectors, circumcircles and point/segment/line/ray/circle/polygon transforms (translate, rotate, reflect x/y, dilate). Measurements use the plugin's 8-significant-digit formatting: point x/y, segment length/slope/midpoint, line/ray slope, circle radius/circumference/area and polygon vertices/perimeter/area. Degenerate constructions keep the plugin's exact refusals: repeated endpoints, repeated polygon vertices, a co-located circle radius point, collinear circumcircle points, coincident bisector points, a straight angle's ambiguous bisector, a zero/NaN dilation factor and finite-coordinate checks. Removing an object removes every dependent construction. Coordinates are not clipped; the plugin checks only that they are finite, and the Android model does the same. **Rendering boundary:** the plugin paints an HTML canvas; Android paints the same geometry on a Compose Canvas. The plugin's coordinate-and-list interaction is kept (point fields, point ids, type, polygon ids and transform fields); there is no gesture model to miss | `domain/ReferenceGeometry.kt`, `ui/screens/ReferenceGeometrySection.kt` | `geometry.js:1-615`, `geometry-panel.js:1-155`, `reference-view.js:751-828` | `ReferenceBatch5Test` (geometry cases) |
| C50 | Reference batch 5b: the 3D graph. Explicit `z = f(x,y)` and implicit `F(x,y,z) = 0` surfaces share the plugin's screen-space ray marcher: 0.001–1000 ray-box clipping, a 0.9 field of view, 8 bisections on the first sign change, and the 0.45/−0.7/0.65 light with the same height tint. Caps come from `graph-3d.js` and are not invented: 80,000 pixels per render, 32–640 × 24–420 canvas bounds, 24–160 ray steps, LOD Draft/Balanced/High at 36/64/120 steps and 60/160/300 curve samples, at most 8 curves, 400 samples per curve, camera pitch clamped to ±1.45 and distance to 2–100, and a finite min<max box (otherwise the −5…5 default). Curves compile as `(x(t), y(t), z(t))` with `t`/`theta`; points parse as `x, y, z` separated by semicolons/newlines. The 320×200 default render is 64,000 pixels, comfortably inside the plugin's cap, and runs off the UI thread with a status line. PNG and the plugin's self-contained print HTML are written through document pickers; the audio trace keeps the plugin's 48-event schedule and is played through Android AudioTrack. **Boundary:** the plugin's canvas/DOM become a Bitmap/Compose image and picker; no WebGL, mesh library or network renderer is used. **Not verified here:** audible output and the on-device render time have not been heard/measured because this VM has no emulator | `domain/ReferenceGraph3D.kt`, `domain/ReferenceGraph3DAudio.kt`, `domain/ReferenceGraph3DExport.kt`, `ui/screens/ReferenceThreeDSection.kt` | `graph-3d.js:1-399`, `graph-3d-panel.js:1-484`, `audio-trace.js:1-167`, `graph-3d-export.js:1-52` | `ReferenceBatch5Test` (3D, audio and print cases) |
| C51 | Reference batch 5c: the vector field. `P(x,y)` and `Q(x,y)` compile through the same restricted parser as the graph. Settings keep the plugin's defaults and clamps: window −6…6, grid density 3–25 (default 13), arrow scale 0.1–3, streamline steps 12–160, normalized magnitude by default, streamlines on by default, and a `#rrggbb` colour (default `#5b8def`) with the six-colour palette. Samples sit at cell centres; invalid/non-finite components are skipped. Arrows point along the normalized vector and use `max(cell·0.08, cell·scale·min(magnitude,1.5))`, or the magnitude ratio when normalize is off. Streamlines seed at most 16 vectors with the plugin's stride, integrate forward and backward with RK4 at `cell·0.45`, stop at the window edge, and keep 3 px dashes and the 3–7 px arrowhead rule. **Boundary:** the plugin paints a DOM canvas; Android paints the same grid, axes, dashed paths and arrowheads on a Compose Canvas. There is no WebGL or library substitution | `domain/ReferenceVectorField.kt`, `ui/screens/ReferenceVectorFieldSection.kt` | `vector-field.js:1-255`, `vector-panel.js:1-173` | `ReferenceBatch5Test` (vector cases) |

| C52 | Reference batch 6a: the AP score calculator. All eight 2027 profiles are ported with the plugin's published section weights and point totals: AP Biology (50% / 60 MCQ + 34 written), Calculus AB (50/50, 42 + 54), English Language (45/55, 45 + 18), U.S. History (40/20/25/15, 55 + 9 SAQ + 7 DBQ + 6 LEQ), World History (the same four sections), Chemistry (50/50, 60 + 46), Calculus BC (42 + 54) and Statistics (42 + 40). Entered points are clamped to each part's maximum, a blank part leaves its section incomplete rather than zero, the composite is the weighted section-percentage sum rounded to one decimal, and the estimated score uses the unrounded composite with the plugin's editable practice cutoffs and ±4-point band. Cutoffs are clamped 0–100; a reversed curve falls back to 75/62/50/38. Reverse planning holds the other sections and reports the required percent and points for a target 2–5, or says the other sections are needed first / the target is impossible. All arithmetic is local; no exam-year table other than 2027 exists in the plugin. **Boundary:** the plugin's “Save practice exam” and saved-exam history write Markdown notes to the Obsidian vault. The app has no vault, so the save action and history trend are stated boundaries, not dead controls or invented storage; the calculator itself persists nothing | `domain/ReferenceApScore.kt`, `ui/screens/ReferenceApSection.kt` | `ap-score.js:1-317`, `ap-exam-history.js:1-284`, `reference-view.js:3182-3260,3559-3690` | `ReferenceBatch6Test` (score cases) |
| C53 | Reference batch 6b: the AP resources link index. The plugin's eight course packs, six links each, type labels, original descriptions, policy lines and checked date (2026-10-29) are ported as data. Each pack is ordered course page, exam format, released FRQs, AP Students page, AP Classroom and exam calendar; the two shared links are deduplicated across packs (34 unique URLs). Every URL is HTTPS on apcentral, apstudents or apclassroom; an unknown or missing course safely falls back to the first pack. **Boundary:** the app stores and displays links only. Opening one hands it to the user's browser; AP Classroom and AP Videos remain account-gated and are never fetched, embedded, signed in to or stored. The plugin's “Save as note”, saved-resource list, unit field and stale-check tracking all write or read vault notes, so those actions are omitted and stated in the UI rather than shipped as placeholders | `domain/ReferenceApResources.kt`, `ui/screens/ReferenceApSection.kt` | `ap-resources.js:1-169`, `reference-view.js:3263-3358,3501-3558` | `ReferenceBatch6Test` (resource cases) |

| C54 | Reference batch 7: the Practice mini-reference. The plugin's reference tool is the fixed standard SAT math sheet in `practice-tools.js`: seven groups (Area and circumference, Volume, Right triangles, Angles, Quadratics, Exponents and growth, Statistics) and 28 name/formula pairs, with the plugin's exact symbols and wording. **The sheet is not keyed to a question or skill.** The plugin's `runTool` refuses unless the Practice state is a question, then renders the same sheet for every question; there is no per-question reference entry to look up, so this port does not invent one. The Android hook reads the live `SessionState.current` from Practice: the book button exists only in the active-question panel, and `PracticeMiniReference.forQuestion(null)` returns null, matching the guard. A question with blank course or skill still gets the full sheet, as the plugin does. The sheet is shown in a scrollable local dialog; no network, account or copied College Board material is involved | `domain/PracticeMiniReference.kt`, `ui/screens/PracticeScreen.kt` | `practice-tools.js:409-473`, `practice-view.js:2376-2417,2589-2605`, `reference/audit/practice-test-sidebar.md:225-232` | `ReferenceBatch7Test` (4) |
| C55 | Practice fullscreen. The plugin adds `mcq-practice-mode` only while a question or result is active, removes it on idle/close/unload/leaf change, and defaults the setting on for mobile. Android derives the same predicate from the live `SessionState` (`current != null && !finished`) on the Practice route, so the bottom `NavigationBar` is absent for a question and its verdict and returns on the start panel, the summary, End/exit or back. No new saved flag exists: rotation and process death restore the session through `QuickPractice`/`SessionStore`, then recompute the same chrome state, so a stale fullscreen flag cannot hide the bar on another screen. **Boundary:** this hides the app's own bottom navigation, the Android equivalent of Obsidian's mobile navbar; it does not take over the OS status or system-navigation bars. **Not verified here:** actual system-bar appearance and a rotation/process-death run need a device/emulator | `domain/PracticeTools.kt`, `ui/screens/PracticeScreen.kt`, `MainActivity.kt` | `practice-fullscreen.js`, `practice-view.js` fullscreen lifecycle | `PracticeToolsBatch8Test.fullscreenIsDerivedFromRestoredSessionStateOnly` |
| C56 | Practice physical keyboard. Both plugin maps are ported: `practice-keys.js` binds Space/Enter to Submit when ready and Next on a result, and Escape to End; it ignores every modifier, text entry, controls and repeated/non-question states. The Android root reads key events after focused fields/buttons have had their chance, tracks answer-field focus so typing keeps Space/Enter/Escape, and performs the same actions. `practice-tools.js` `TOOL_SHORTCUTS` is ported exactly: F1 help; Ctrl/⌘+Alt+C/R/G/T/V/O; Ctrl/⌘+Alt+Shift+D help; Ctrl/⌘+H highlights; Ctrl/⌘+L line reader; Ctrl/⌘+Plus/Minus/0 zoom. Plain Space, Enter and Escape are deliberately not tool shortcuts. The drawer's Directions & help panel prints all thirteen shortcut rows, so they are discoverable in-app rather than silent. **Boundary:** Android has Ctrl and Meta; both satisfy the plugin's `Ctrl/⌘`. **Not verified here:** a physical keyboard and its key repeat behaviour need a device/emulator | `domain/PracticeTools.kt`, `ui/screens/PracticeScreen.kt`, `ui/screens/PracticeToolsSheet.kt` | `practice-keys.js:1-61`, `practice-tools.js:105-157`, `practice-view.js:573-608,2223-2231` | `PracticeToolsBatch8Test` (practice keys and shortcut map) |
| C57 | Import preflight before any write. Every supported source (folder, files, one pasted note, samples, a starter pack or a Quick add paste) is read and checked before the repository is called. The report uses the plugin's `cacheIssues` wording (`No question ID`, `No answer`, `No answer choices`), reports duplicate ids, a declared `choices` count that does not match the bullets, an empty/non-question source, malformed JSON and JSON-as-a-source. A failed source returns no entries to write; a clean source waits for the Import button. **Boundary:** this is the note-source preflight, not the plugin's PDF/document readability gate, which belongs to the unported document import (#52); there is no OCR or page/character check here. | `importer/ImportPreflight.kt`, `ui/TrackerViewModel.kt`, `ui/screens/ImportScreen.kt` | `importer.js:cacheIssues`, `import-preflight.js`, `quick-add.js` | `ImportPreflightTest` (9) |
| C58 | Local multi-note Quick add. A paste of several `Q:` blocks is parsed by the existing plugin port, with its exact messages for too few choices, an unknown key and a missing answer. Each block becomes its own ordinary question note named from the question text, and a repeated title is numbered (` 2`, ` 3`) instead of producing a duplicate id. Any block with an error blocks the whole paste, so the batch is all-or-nothing. AI-generated questions, split-marker conversion from AI replies and deduplication against generated drafts are not part of this local path. | `importer/QuickAdd.kt` `parse`/`entries`, `importer/ImportPreflight.kt`, `ui/screens/ImportScreen.kt` | `quick-add.js:1-286`, `plugin.js:7911-7970` | `ImportPreflightTest.multi-block`, `ImportPreflightTest.quick add reports…`, `QuickAddTest` (8) |
| C59 | Broken-note scan over the app's stored question rows, the Android equivalent of scanning the question folder. It groups rows that look like questions into passing and broken, and reports `No question ID`, `No answer` and `No answer choices`; matching questions use their Pairs section and are not marked unanswered. Paths and problems are listed, with a count and the plugin's empty wording. The scan only reads; there is no repair, rewrite or delete action. **Boundary:** the app stores parsed rows, not source note text, so figure/image checks and an empty Answer section are not visible; the scan checks the same property-level defects as the plugin's `cacheIssues`. | `domain/ImportHealth.kt`, `ui/TrackerViewModel.kt` `scanBrokenNotes`, `ui/screens/ImportScreen.kt` | `empty-state.js:scanQuestionNotes`, `importer.js:cacheIssues` | `ImportHealthTest` (5) |
| C60 | Algebraic expression equivalence for written answers, a direct port of `polynomial.js`. It normalises superscripts to `^`, minus/dash variants, multiplication signs and `÷`, `**` to `^`, removes `$`, `\left` and `\right`, then tokenises one variable `x`, numbers (including scientific notation), parentheses, `+ - * / ^` and implicit multiplication. It expands to coefficients by exponent and compares them within the plugin's relative `1e-9` epsilon. Both sides must contain `x` and the expanded degree must be at least one, so `x^0`, `x-x` and constants never count as an x answer. Division is allowed only by a polynomial that is exactly a non-zero constant, which permits `x/2` and `x/(1)` but refuses `1/x`, `x/x`, `x/(x-x)` and `x/0`. Powers must be a constant whole number from 0 to 12; negative, fractional, variable and larger exponents are refused, as are unsupported characters/functions, missing or extra parentheses, malformed numbers, degree above 12 and more than 200 terms. Any refusal returns false, never a guess or a sample. Accepted grading keeps the plugin's wording: `Equivalent to <stored>: <raw>` and `The expression expands to the same polynomial.` A wrong or undecidable expression falls through to the existing numeric/text refusal, so it cannot pass silently. | `domain/ExpressionEquivalence.kt`, `domain/NumericGrading.kt` | `polynomial.js:1-258`, `numeric-grading.js:562-568` | `ExpressionEquivalenceTest` (19) |
| C61 | All eight plugin pick modes, in the plugin's menu order and with its exact predicates and weights: `smart` (any studyable item, weighted due 5 / unseen 4 / missed 3 / otherwise 1, flagged ×2), `adaptive`, `due`, `unseen`, `missed` (last result incorrect), `cram` (returns the planner's first item), `flagged` and `random` (weight 1). A queue repeats `pickQuestion` over the shrinking pool, avoids the recent paths, then the last recent path, then stops avoiding them, so a planned session holds every eligible question once. Adaptive is the separate `mastery-picker.js` selector: course-scoped skill/unit/topic/subtopic/test/exam/course/section/tag facets plus source-note/difficulty/question-type context, a course-scoped shrinkage prior, weakness priority with evidence, pace, skips and unseen bonus, a 75%-with-five-attempts release for a missed item, a similar different question first, a same-area second pass, an any-eligible fallback and an exhausted least-recently-attempted last resort. `ADAPTIVE` uses that selector, not just difficulty weighting. The app keeps `WEAK` as its own weakest-skill shortcut, outside the plugin picker, and parses old `MIXED`/`NEW` preset and session strings to `SMART`/`UNSEEN`. The daily due cap still applies to due and smart pools as the app's C17 rule; plugin modes themselves do not change grading, so every mode uses the same answer rules. | `domain/QuestionQueue.kt`, `domain/MasteryPicker.kt`, `domain/Filters.kt`, `ui/screens/FilterScreen.kt`, `ui/screens/ExamScreen.kt`, `ui/SessionViewModel.kt` | `constants.js:45-54`, `filters.js:32-40,219-275`, `mastery-picker.js:1-448`, `quick-practice.js:11-23` | `PickModesTest` (23) |

Export writes question rows only: the app has no card model yet, so there are no `card` rows and
the `deck` column is always empty. Source label and link are parsed at import from
`source_pdf`/`source_document`/`source_note`/`source_file`/`source_path` plus `source_page`,
`source_heading` and `source_link`, and the note path is stored at import for the `path` column.

Presets live in the Room `filter_presets` table (migration 4→5); the unsaved picker state is kept in
`mcq-filters`. Deleting a preset asks for confirmation rather than offering the plugin's inline undo.
The picker shows every folder as a chip: the plugin's optional search box for very large vaults is
not ported. The mode list stays the app's six modes — the plugin's adaptive, random, unseen and
missed-last-time predicates are gap #2, not this one.

Timed-test setup offers sections, range and pick mode, but not the plugin's choice shuffle, pass
mark or FRQ count: shuffle and the pass mark belong to the review screen (gap #7), and the app has
no FRQ prompt model. Finishing shows answered/correct and the saved attempts only; the per-section
score, explanations, pass mark and export remain gap #7. Questions are picked with the app's queue
modes, so adaptive and random selection stay gap #2. As in the plugin, an early section advance
carries the remaining time forward and only answered items are recorded.

The results gap's "export" was an inventory error: `exam-view.js` has no export, CSV or download
path, and no other file builds a timed-test report. The only export in the plugin is the
results/attempts CSV and the practice/review sheets already ported (C24), so the export part of
this row is withdrawn rather than invented. The plugin's "make flashcards from misses" and "open
note" actions are also not ported: the app has no card model (flashcards gap) or note viewer. The
pass mark is now a setup option, saved with blueprints and restored with a running test.

The original #2 ("undo the last attempt") is withdrawn as an inventory error. `undo-everywhere.test.js`
covers deletion notices, not practice attempts, and `practice-view.js:1748` documents the plugin's
only practice-level undo: the cross-out control, pressed again to bring a choice back. That toggle
is ported on the question screen (`PracticeScreen.ActivePanel`). An attempt rollback was not
invented: reversing a written attempt would have to undo counters, schedule and history the plugin
never reverses. Practice fullscreen and the keyboard maps are closed by C55/C56; #4 remains Partial
for text-selection highlights and the break/open-note extras.

The default time target in Settings is a small app extension: the plugin reads only a note's
`target_seconds`. The note property still wins; the setting fills in when a note has none.

Deliberate deviation inside C7: the plugin also accepts an algebraic expression equal to a text
answer (`polynomial.js`). That is **not** ported; it is open gap **#3**.

---

## Surface overview (after this turn)

| Surface | Equivalent | Partial | Missing |
| --- | --- | --- | --- |
| Today | counts, readiness, weakest skill, quick start from the due pool or smart mix, the opt-in daily quiz with its separate streak/freezes, the focus timer and study log with today/goal, 7-day total and streak, settings and hidden-items entries, all-hidden state | merged due queue covers questions only; the study plan and task/workload cards are absent; study minutes are not repeated in Insights | cards (plan, cards, tasks, readings/FRQ, attendance, reminder, next class) |
| Onboarding | first-run quick start with three setup steps, example question opened in practice, come-back-tomorrow page, skip, once-per-install state, suppressed when questions exist, both starter packs through the ported quick-add parser, a one-release What's New page gated by the saved seen version, and a read-only scan of imported question rows | no Start-here note or AI page (no vault, no AI module); the scan cannot inspect source note text or figures | module presets and toggles |
| Settings | ladder, three confidence labels, due cap, default time target and the daily study goal — persisted and read by the engine | validation mirrors the plugin; most plugin pages absent | module toggles, folders, FSRS, AI, backup, the other 40+ pages |
| Practice | six types, grading, gate, verdict with per-choice tags and time vs target, miss-reason chips, Known/Bury/Suspend/Exclude, flag, pause, skip, cross-out undo, session resume, seeded matching shuffle, quick lengths, filter sets/presets/folder chains/pool counts, the plugin's twelve-tool Testing tools drawer, automatic fullscreen while a question is active, and both physical-keyboard maps with an in-app shortcut table | cram UI, adaptive pick modes, highlights & notes (needs a live text selection), unscheduled break and open-note (vault) extras | whole-note skins |
| Timed test | setup, sections and range, blueprints, pass mark, section clock and navigation, flags, answers and confidence, resume, answered-only recording, score review with filters and details | — | CBT, report |
| Review sidebar | whole-note due list from `note_review` notes, four orders and filters, upcoming window, per-note estimates and add/replace target, groups, grade/postpone/remove, the due-date calendar with month grid, day panel and month navigation, and the Pomodoro clock (also reachable from Today) | no card rows or card counts (no card model); no note viewer, so a row cannot open its note or start a note review | — |
| Reference | formulas with subject/search filters, constants, the periodic table and element detail, the unit-circle, trig-identity, codon and Punnett sheets, the unit converter, the calculator, SMILES structures, the matrix calculator, the graph through batch 4c (parser, viewport, axes/grid/ticks, explicit/implicit/inequality/polar/parametric/point/slider rows, complex domain coloring, the editable table and regressions, folders, background images, bounded history, slider Play and PNG/CSV/print export), batch 5 (Euclidean geometry, the 3D surface/camera/curve view, and the P/Q vector field), batch 6 (the eight-course AP score calculator and official AP link packs), and the Practice SAT reference sheet — all local | AP practice-exam history and saved resource notes are vault-only boundaries | — |
| Insights / analytics | at-a-glance, weak spots, heatmap, Progress (momentum, mastery bands/trend/scope, per-band practice), Error log grouping, Concepts mastery by source note, confidence calibration and the 8-week retention trend | the study log is not repeated here, so there are no study-minute or goal tiles, no course or FRQ panels, no card counts; five tabs reduced to Overview, Progress, Error log and Concepts | knowledge-record index (needs a vault), course health panels, note embeds |
| Study statistics | heatmap (dashboard) | — | 11 panels |
| Study workspace | — | — | 21 tabs |
| Study tools | — | — | goals, lectures, Cornell |
| Assignments | — | — | gradebook, workload, GPA |
| Flashcards / Cards | — | — | browse, review, 4 schedulers, import/export, sync, occlusion |
| Agent | — | — | chat, retrieval, tools, edits, providers |
| Web browser | — | — | tabs, bookmarks, history, search engines |
| Import | folder/files/paste/samples, both starter packs, preflight report before a write with no partial writes, local multi-block Quick add, post-import broken-row scan, issues and duplicates reported | PDF/OCR/AI/service imports | vault missing-source audit, AI extraction, all other formats |

---

## Worst-first gap list

Ordered by user impact: the engine behaviour that makes a practice answer wrong comes first, then
the screens that block daily use, then the large optional modules, then polish.

| # | Sev | Surface | Gap | Android now | Evidence | Plan |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | P1 | Grading | Algebraic expression equivalence for written answers | Closed by C60 — exact one-variable polynomial expansion, with every unsupported case refused | `numeric-grading.js:equivalentExpression`, `polynomial.js` | done |
| 2 | P1 | Practice | Adaptive, random, unseen and missed-last-time pick modes | Closed by C61 — all eight plugin modes, including the full adaptive mastery selector | `filters.js:32` `MODE_PRED` | done |
| 3 | P1 | Practice | Whole-note review and study-card skins (flip / choice / Learn / Test / Match) | Missing | `review-session.js`, `study-skin.js` | later |
| 4 | P1 | Practice | Testing tools drawer: the plugin's twelve tools, help, shortcuts, contrast, line reader, zoom, expand passage, open note and break | Partial — drawer and help panel hold all twelve plugin tools in order; timer, eliminator, line reader, calculator, reference sheet, flag, question menu, zoom, contrast, expand and directions work. **Highlights & notes** states the live-selection boundary instead of faking it; the unscheduled-break action (more menu, not drawer) and open-note (vault) remain open. The question menu lists the whole session queue, including unvisited items, where the plugin lists only visited paths outside Quick Practice. **Not verified here:** line-reader gesture, zoom/contrast layout and the header's icon fit need a device | `practice-tools.js` (33 exports) | later |
| 5 | P1 | Practice | Fullscreen / distraction-free practice | Closed by C55 | `practice-fullscreen.js` | done |
| 6 | P1 | Practice | Physical-keyboard shortcuts (Space, Enter, Esc, F1, the tool map) | Closed by C56 | `practice-keys.js`, `practice-tools.js` | done |
| 7 | P1 | Timed test | CBT exam mode | Missing | `cbt-exam.js` | later |
| 8 | P1 | Onboarding | Broken-note scan and import readiness diagnostics | Closed by C59 — scans stored question rows and lists each path's problems without repairing or deleting. There is no retained vault source text or figure check | `empty-state.js`, `importer.js:noteIssues` | done |
| 9 | P1 | Onboarding | Module presets and module toggles | Missing — no module registry; the presets switch cards, calendar, assignments, AI, Reference and adaptive sizing | `welcome.js:16-77`, `settings-global.js` | later |
| 10 | P1 | Insights | Knowledge record index over source notes (headings and terms) | Missing — needs a vault of notes to index; the concept-mastery rows are now in the Concepts tab | `knowledge-record.js`, `insights-view.js:803-948` | later |
| 11 | P1 | Insights | Grade snapshot, courses to watch, course health, next exam | Partial — no courses/exams model | `analytics.js:buildDashboard`, `course-health.js` | later |
| 12 | P1 | Insights | `mcq-dashboard` embeds inside notes | Missing | `analytics-embed.js` | later |
| 13 | P1 | Today | Study plan card: exam countdown, readiness evidence, plan actions | Missing — needs an exam and course registry (the plugin plans from a calendar exam, cards, FRQ, readings and lectures); the app has none of those, so a plan would have no target | `study-plan.js:183`, `today-view.js` | later |
| 14 | P1 | Today | Flashcards due card and pending AI grades | Missing | `today-view.js` cards section | later |
| 15 | P1 | Today | Tasks, workload and assignment deadlines | Missing — needs the assignments model and its minute estimates; the app has no assignments, so the workload totals cannot be computed and a review-only row would be a shell | `assignments.js:489-523`, `today-view.js` tasks | later |
| 16 | P1 | Today | Readings and FRQ review cards | Missing | `reading-plan.js`, `frq.js` | later |
| 17 | P1 | Today | Attendance prompt | Missing | `today-view.js` attendance | later |
| 18 | P1 | Today | Study reminder card + OS notification | Missing | `reminder.js`, `os-notifications.js` | later |
| 19 | P1 | Today | Next class/exam and AP resource attach | Missing | `today-view.js`, `ap-resources.js` | later |
| 20 | P1 | Today | Merged due queue across questions and cards, deferred-by-cap row | Partial — questions only | `due-queue.js:buildDueQueue` | later |
| 32 | P1 | Study workspace | All 21 tabs (Feynman, recall, planner, flow, subjects, courses, tasks, time blocks, annotations, deep notes, retention, vocabulary, reading, citations, quiz index, course health, lectures, read aloud, bookmarks, AI feedback, PDF annotations) | Missing | `study-workspace-view.js:451-3638` | later |
| 33 | P1 | Study tools | Goals, lectures and Cornell notes | Missing | `study-tools-view.js:174-450` | later |
| 34 | P1 | Study statistics | Eleven panels (totals, answer mix, durable recall, retention, memory, distributions, weekday rhythm, decks, day detail, leeches) | Partial — one heatmap on the dashboard | `study-stats-view.js`, `study-stats.js` | later |
| 35 | P1 | Assignments | Gradebook, workload, GPA, letter grades | Missing | `assignments-view.js`, `assignments.js` | later |
| 36 | P1 | Assignments | Course/category settings and grade math | Missing | `assignments-settings.js` | later |
| 37 | P1 | Flashcards | Browse / review / summary card states | Missing | `cards-view.js:432-1519` | later |
| 38 | P1 | Flashcards | Card model, decks, quality triage, archive | Missing | `cards.js`, `card-triage.js`, `card-archive.js` | later |
| 39 | P1 | Flashcards | Four schedulers: ladder, SM-2, FSRS, cram | Missing | `sm2.js`, `fsrs.js`, `cram.js` | later |
| 40 | P1 | Flashcards | Typed-answer card grading (strictness, variants, Levenshtein, numeric) | Missing | `card-grading.js` | later |
| 41 | P1 | Flashcards | Import (18 formats) and export (8 formats + JSON archive) | Missing | `cards-import.js`, `apkg-export.js`, `mochi-export.js` | later |
| 42 | P1 | Flashcards | Image occlusion | Missing | `image-occlusion-modal.js` | later |
| 43 | P1 | Flashcards | AnkiConnect and CouchDB sync | Missing | `anki-connect.js`, `couchdb-sync.js` | later |
| 44 | P1 | Flashcards | Plain-Markdown and SFC fenced cards | Missing | `plain-cards.js`, `sfc-cards.js` | later |
| 45 | P1 | Flashcards | AI card generation/extraction | Missing | `card-generator.js`, `cards-extract.js` | later |
| 46 | P1 | Agent | Chat panel: messages, composer, mentions, commands, context toggles, token gauge | Missing | `agent-view.js`, `chat-panel.js` | later |
| 47 | P1 | Agent | Retrieval, note context and citations | Missing | `agent-retrieval.js`, `note-context.js`, `citations.js` | later |
| 48 | P1 | Agent | Proposed edits, review and edit journal | Missing | `agent-edit-review.js`, `agent-edit-journal.js` | later |
| 49 | P1 | Agent | Providers, keys, models, local OpenCode server | Missing — OpenCode is desktop-only | `ai-connection.js`, `opencode-manager.js` | later |
| 50 | P1 | Agent | PDF attachments, branches, memory, skills, projects | Missing | `chat-pdf.js`, `chat-branches.js`, `chat-memory.js` | later |
| 51 | P1 | Web browser | Tabs, bookmarks, history, zoom, search engines, private tab | Missing | `web-browser-view.js`, `web-browser.js` | later |
| 52 | P1 | Import | PDF / PowerPoint / Word import with AI extraction | Missing | `pdf.js`, `importer.js`, `ai-import-modal.js` | later |
| 53 | P1 | Import | OCR and paper scanner | Missing | `ocr.js`, `paper-scanner.js` | later |
| 54 | P1 | Import | Quick add: paste many notes, split markers, AI-generated questions | Closed by C58 for the local paste path; AI generation and AI split markers remain out | `quick-add.js`, `importer.js:splitNotes` | done |
| 55 | P1 | Import | Preflight and import-health report | Partial — C57 checks the note source before any write, and the scan reports unstamped notes, but the plugin's missing-source-file audit still needs a retained vault | `import-preflight.js`, `import-health.js` | later |
| 56 | P1 | Import | Service exports (Notion, Evernote, Keep, Bear, Roam, Airtable) | Missing | `service-import.js` | later |
| 57 | P2 | Data | Attempt write-back into the Markdown note (round-trip) | Missing — SQLite copy only | `notes.js` frontmatter writes | later |
| 58 | P2 | Data | Vault/note browser and "open note" | Missing | `file-explorer.js`, `recent-files.js` | later |
| 59 | P2 | Data | Sync (CouchDB) and study-bundle import/export | Missing | `couchdb-sync.js`, `study-bundle.js` | later |
| 60 | P2 | Data | Offline pending-attempt queue and duplicate guard | Missing (local DB makes it latent) | `offline.js`, `notes.js:hasAttemptId` | later |
| 61 | P2 | Settings | Settings backup/restore | Missing | `settings-backup.js` | later |
| 62 | P2 | Import | Legacy/other question formats (Anki, Quizlet, CSV, JSON, QTI) | Missing | `cards-import.js`, `qti-archive.js` | later |
| 63 | P2 | App | Accessibility pass: TalkBack labels, dynamic type, reduced motion, 48dp targets | Partial — content descriptions on icons, tokens at 48dp, never audited on device | plugin `a11y.js`, `docs/ui-conventions.md` | later |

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

The screen reads a real queue, writes real attempts and now shows the plugin's detail: each choice
carries "Your answer"/"Correct answer", select-all lists both sets, matching reviews every row,
written answers show the numeric interpretation, and the clock reports time against the note's
target. A skip is separate from a miss (counters untouched, review pulled forward), and the live
session is packed so a restart resumes it. A miss can be tagged with the plugin's reasons (ten for
quantitative subjects, five otherwise), and Known/Bury/Suspend/Exclude hide the current question and
move on. The tools drawer, fullscreen and both keyboard maps are now present; what remains is the
*whole-note study skins*, the adaptive/cram pick modes, and #4's text-selection highlights, break and
vault-only open-note extras.

Statuses live in the app's database only; writing them back into the Markdown note is still part of
the note round-trip gap.

### Today and Settings

Today's numbers are live and its hero uses the plugin's pool rule (due when anything is due,
otherwise everything available) with the 2/5/10-minute and 5/10/20-question lengths. Its remaining
cards are the nine modules the app cannot compute yet. Settings is no longer empty: the ladder,
three labels, due cap and default time target are editable and read by every session. The
hidden-items manager (search, course filter, grouped Restore) is reachable from Today's header, and
a vault whose every question is hidden gets the plugin's all-hidden card instead of a start button.
The other plugin pages (module toggles, folders, FSRS, AI, backup) are still absent.

Onboarding now also carries the plugin's two starter packs: a port of `quick-add.js` reads the
shipped pack text, checks every block, and imports it as ordinary notes, so the packs arrive through
the normal duplicate-and-issue path. What's New is the plugin's stored-seen-version mechanism with
this app's release notes. Two onboarding rows stay open on purpose: the broken-note scan walks a
vault of source notes, and the app has no vault (import reports defects before writing them, and
does not keep rejected notes to re-scan); the presets switch module flags for cards, calendar,
assignments, AI, Reference and adaptive sizing, and the app has no module registry to receive them.
Shipping switches that toggle nothing would be a shell, so neither is claimed.

### Timed test and Review sidebar

The timed test has its setup, taking and results; only CBT mode and the report remain. The review
sidebar's due list and the review calendar are now present, and the Pomodoro strip becomes a
standalone timer screen reached from Today: the strip only starts and pauses the same clock, so the
view no longer has a gap.

The due list is fed by whole-note review: `note-review.js` excludes notes that carry a question or
card identity, so the app imports only notes marked `note_review: true` and never mixes questions
into it. Two plugin row actions cannot be ported yet for the same reason — opening the note and
starting its note review need a note viewer, which the app does not have. Cards appear in the plugin
sidebar because it reads the card store; the app has no card model.

### Reference, Study, Assignments

These are large but self-contained. Reference is now an ordered series: batch 1 shipped the
catalog plus Formulas, Constants, Periodic table and Sheets; batch 2 added the unit converter and
calculator; batch 3 added SMILES structures and the matrix calculator. Batch 4 is split: 4a shipped the
graph parser, viewport and explicit Cartesian plotting; 4b added polar, complex and parametric rows,
implicit/inequality and point/slider rows, the data table and regression, and 4c adds folders, images,
history and exports; batch 5 added Euclidean geometry, the software-rendered 3D surface/camera/curve view and the P/Q vector field; batch 6 added the eight-course AP score calculator and AP resources link packs; batch 7 adds the Practice SAT reference sheet. **Reference is complete.** Study workspace is 21 independent tabs; Assignments is pure local arithmetic and the most portable once courses exist.

### Flashcards, Agent, Web browser

Flashcards is effectively a second product (its own model, four schedulers, 18 import formats).
The Agent depends on a model provider; OpenCode downloads and runs a local server binary and should
not be ported to Android — the feasible path is the OpenAI-compatible direct-API chat plus local
vault retrieval. The web browser is only an iframe in Obsidian, so a native WebView can exceed the
plugin's rendering; only its chrome needs parity.

---

## Verification

- `gradle :app:testDebugUnitTest` — **399 tests, 0 failures** across forty-three classes: parser,
  grading (including the seeded shuffle against the plugin's own JS output and the polynomial
  expression suite with every refusal case), scheduler (including skip), queue/stats (including the
  daily cap and history-based heatmap, the eight pick modes and the adaptive mastery selector),
  import, settings rules,
  quick-practice sessions, result detail, study statuses, miss reasons, export, filters, the timed
  test and its results, the review sidebar model and actions, the review calendar forecast and grid,
  the first-run guide's visibility, state and example, the Insights progress and error-log model, the
  Pomodoro clock, the quick-add parser and multi-block notes with both starter packs, the import
  preflight gate (including the no-write failure test, duplicate ids, choice counts and JSON), the
  broken-note scan, What's New, the Reference catalog,
  the Reference units, calculator (real and complex), matrix and SMILES ports, and the graph
  parser, summation notation, viewport, ticks, sampling, advanced row builders, data table and
  complex domain coloring, graph folders, bounded history, image calibration and the export/print
  limits, plus geometry constructions/transforms/measurements, the 3D ray marcher/camera/curves/audio/print
  documents and the vector field sampling/arrows/streamlines/caps, the eight AP score profiles,
  their weighted composites, cutoffs and reverse plans, the AP resource packs and official URLs,
  the Practice SAT sheet's groups, exact formulas and no-question guard, and the Practice tools
  catalogue, shortcut map, zoom/timer rules, fullscreen predicate and Space/Enter/Escape map.
- `gradle :app:assembleDebug` — **BUILD SUCCESSFUL**, `app/build/outputs/apk/debug/app-debug.apk`
  (version 0.27.0, 17.8 MB).
  The Room schema moves to v19: 18→19 adds six `TEXT NOT NULL DEFAULT ''` columns on `questions`
  for the adaptive facets (`topic`, `subtopic`, `exam`, `tagsJson`, `declaredType`, `sourceNote`).
  This is a real additive migration, not a destructive fallback; existing tracking is preserved.
  Migration 17→18 still creates `reference_studio_state`; migrations 1→2 through 16→17 are unchanged.
- `python3 tools/verify.py` — **ALL PASS** (file set, Kotlin brace/package sanity, Obsidian
  frontmatter/answer/stimulus mirror, SRS mirror, preview tokens, preview HTTP 200).
- Not verified: no emulator was started in this VM, so the APK has not been launched; the drawer's
  bottom-sheet layout, the import preflight/paste/scan cards, the two paste dialogs, header icon fit,
  zoom/contrast surfaces, the line-reader drag overlay and TalkBack were not inspected on a device. Fullscreen hiding the app's bottom bar is derived and
  unit-tested, but system-bar appearance, rotation and process-death restoration were not run live;
  no physical keyboard was attached, so Space/Enter/Escape, F1, key repeat and the Ctrl/⌘ map are
  compile- and unit-tested only. Opening an AP link through the system browser and the AP screens
  also remain device-unverified.

## Recommended order after Reference

Reference is complete. Batch 8 closes fullscreen (#5) and the physical keyboard (#6); batch 9 closes
local multi-note Quick add (#54) and the broken-note scan (#8); batch 27 closes expression
equivalence (#1) and the eight pick modes (#2). #4 and #55 remain Partial, so **39 P1 rows are
open**: #4, #55 and 37 scheduled below. Size means engineering size, not user value.

**Cheap, roughly one focused pass:** #17, #55's missing-source half, #18, #9,
#14 and #44. **Largest surfaces:** #32, #34, #33, #35/#36, the eight card rows, the Agent rows,
#51, #52/#53, #56, #3, #7 and the course/exam cards (#11, #13, #15, #16).

The order is dependency-first and front-loads small work that makes the existing screens complete.
There is no attempt to start any of these in this batch.

| Order | Row | Size | Why here |
| --- | --- | --- | --- |
| 1 | #4 Finish Practice testing tools | M | The drawer and eleven tools are in place. Remaining: a real text-selection highlight model, the unscheduled break and the vault-only open-note boundary; these are not guessed without a selection surface. |
| 2 | #5 Fullscreen practice | — | Closed in C55. |
| 3 | #6 Physical-keyboard shortcuts | — | Closed in C56. |
| 4 | #55 Import-health source audit | S | Preflight before a write is closed (C57). What remains is the plugin's missing-source-file check, which needs a retained vault path; Android deliberately does not keep the picked folder. |
| 5 | #54 Multi-note quick add | — | Closed in C58 for local paste blocks; AI generation stays out. |
| 6 | #8 Broken-note and readiness scan | — | Closed in C59 over stored question rows. |
| 7 | #1 Algebraic expression equivalence | — | Closed in C60. |
| 8 | #2 Random, unseen, missed and adaptive pick modes | — | Closed in C61. |
| 9 | #17 Attendance prompt | S | A read-only Today card, small and independent. |
| 10 | #18 Study reminder and OS notification | M | Small card plus an Android notification channel and permission flow. |
| 11 | #9 Module presets and toggles | M | A settings registry is low-risk groundwork for every later module decision. |
| 12 | #35 Assignments gradebook | L | The first large data model after cards: courses, categories, weights and letter grades. |
| 13 | #36 Assignment settings and grade maths | L | Must ship with #35 or the gradebook has no configurable weights. |
| 14 | #11 Grade snapshot and course health | L | Becomes mostly presentation once #35/#36 provide courses, categories and grades. |
| 15 | #13 Study-plan card | L | Needs exams, courses and readiness evidence; write it against the #35 model rather than a second one. |
| 16 | #15 Tasks, workload and deadlines | L | Also reuses assignments, so doing it here avoids duplicating course and due-date logic. |
| 17 | #19 Next class/exam and AP resource attach | M | Reads the course/exam model; resource attach stays a link boundary, not a vault write. |
| 18 | #16 Readings and FRQ review cards | M | Needs its own small reading/FRQ model and should not be folded into assignments. |
| 19 | #38 Card model, decks and archive | L | The foundation every other card row and the card-dependent Today/Practice rows need. |
| 20 | #14 Flashcards due card | S | Trivial once #38 exists. |
| 21 | #20 Merged due queue across questions and cards | M | Needs cards and the due-queue cap; pair it with #14. |
| 22 | #37 Browse, review and summary card states | L | The core card UI, written after the model is stable. |
| 23 | #39 Four card schedulers | L | Math-heavy but isolated once cards exist; keep each scheduler separately tested. |
| 24 | #40 Typed-answer card grading | M | Reuses the existing numeric, variant and Levenshtein grading rules. |
| 25 | #44 Plain-Markdown and SFC cards | S | Parser work once the card model and normal import path exist. |
| 26 | #41 Card import/export formats | L | Eighteen importers and eight exporters are a wide adapter surface; do it after the core loop. |
| 27 | #42 Image occlusion | L | Needs image regions, an editor and storage beyond the text card model. |
| 28 | #43 AnkiConnect and CouchDB sync | L | Network, conflict and retry semantics; last among the card essentials. |
| 29 | #45 AI card generation | L | Depends on an Agent/provider decision and should not block local cards. |
| 30 | #3 Whole-note review and card skins | L | Large practice surface that needs cards and overlaps the existing Review work. |
| 31 | #34 Study statistics panels | L | Most panels derive from attempts already stored, so start the Study cluster here. |
| 32 | #33 Study tools: goals, lectures, Cornell | L | Three standalone note tools; contain them before the 21-tab workspace. |
| 33 | #32 Study workspace, 21 tabs | L | The single largest screen; it should consume models built above, not invent them. |
| 34 | #7 CBT exam mode | L | A separate test runner over the existing timed-test engine. |
| 35 | #46 Agent chat panel | L | Needs provider networking and a new conversation UI. |
| 36 | #47 Agent retrieval, note context and citations | L | Note context needs a vault; imported-question retrieval is the honest subset until then. |
| 37 | #48 Agent proposed edits and journal | L | Depends on #46 and a safe write path. |
| 38 | #50 Agent PDFs, branches, memory and skills | L | Expands the Agent only after its core loop works. |
| 39 | #51 Web browser | L | A native WebView is self-contained but only reaches parity after its chrome and security model. |
| 40 | #52 PDF, PowerPoint and Word AI import | L | Needs provider extraction and file parsing, with a clear cost and privacy boundary. |
| 41 | #53 OCR and paper scanner | L | Needs camera capture and an OCR pipeline; highest setup cost of the imports. |
| 42 | #56 Notion, Evernote, Keep, Bear, Roam and Airtable import | L | Many one-off adapters with low daily value compared with the core loop. |
| — | #10 Knowledge-record index | — | Do not schedule: it reads headings and terms from vault notes, and this app has no vault. |
| — | #12 `mcq-dashboard` note embeds | — | Do not schedule: note embeds need a vault and Obsidian renderer. |
| — | #49 Agent providers and local OpenCode server | — | Do not schedule: OpenCode is a desktop-only local server; a direct API provider would be a new row, not this one. |

Complex-plane PNG export remains outside C48: the 4c export covers the graphed scene, while the
complex canvas keeps its own domain-coloring renderer and no file export.
