# Audit — Study workspace, Study tools, Study statistics, Assignments

Read-only source audit of `reference/mcq-tracker-plugin` @ `07d7aab` (v1.307.45) against the
Android app in `app/` (scaffold: Today, Practice, Dashboard; Room schema; parser; SRS ladder).
No source was modified and nothing was built.

Legend for the Android column: **MISSING** = no equivalent surface; **PARTIAL** = data model exists
but no UI/behaviour; **DESKTOP** = depends on an Obsidian/desktop capability that has no direct
Android equivalent (name the substitute).

---

## 1. Study workspace — `StudyWorkspaceView`

21 tabs, defined at `src/study-workspace-view.js:49-70`; a tab renders only when its module switch
is on (`:265`, `data[tab.module].enabled`). One view instance, tab state in `this.tab` (`:269`),
section picker + tablist + `tabpanel` (`:344-369`). All workspace data is plugin settings JSON,
normalised by `normalizeStudyWorkspaceSettings` (`src/study-workspace.js:1470`) — feynmanLearning, recallScheduler, lerntracker, studyFlow,
subjectManager, quizIndex, courseHub, studyTasks, annotations, deepNotes, retention, vocabulary,
readAloud, lectureCompiler, courseHealth, audioBookmarks, feynmanAi, pdfAnnotationIndex,
readingLibrary, timeBlocks, citations).

| Tab (id / module) | Concrete features | Data R/W | Interactions (cited) |
| --- | --- | --- | --- |
| Feynman (`feynman`, `feynmanLearning`) `:451` | Start a 4-step cycle (Explain / Find gaps / Simplify / Teach back — `study-workspace.js:38-40`); score clarity, accuracy, simplicity 1–5 (`:40`); saved cycles list (max 100, `MAX_FEYNMAN`); average + weak points (`feynmanAverage`, `feynmanWeakPoints`). | Local sessions in settings | Start cycle `:460`; step through / "Finish and score" `:547`; open for editing `:526`; delete `:500` |
| Recall (`recall`, `recallScheduler`) `:591` | Build a queue from a note's headings or fragments (`RECALL_MODES` `study-workspace.js:42`), spaced review per unit (`recallDueUnits`, `reviewRecallUnit`). | Note text read; review state local | Build queue `:608`; Reveal `:641`; grade buttons `:648` |
| Topic planner (`planner`, `lerntracker`) `:660` | Create plan from exam topics (`Use exam topics` seed), per-topic pass counter, day-level allocation (`allocatePlan`), plan progress/summary. | Local plans (max 80) | Create `:695`; Add topic `:744`; +1 pass `:759`; Remove `:765`; Delete plan `:786`; switch plan `:799` |
| Study Flow (`flow`, `studyFlow`) `:808` | Capture a source excerpt into inbox → review → understood (`FLOW_STATUSES` `:41`); filter by status; open source; delete; writing session with word count/start/finish. | Local excerpts (max 500) + source path | Add to inbox `:824`; Understood `:875`; Source `:881`; Count words `:905`; Finish/Cancel/Start session `:918-931` |
| Subjects (`subjects`, `subjectManager`) `:1837` | Subjects with per-subject projects (done/reopen/delete) and absences; attendance summary (`subjectSummary`); limits 80 subjects / 500 absences. | Local | Add subject `:1849`; Add project `:1926`; Add absence `:1953`; delete rows `:1897,1904,1971` |
| Courses (`courses`, `courseHub`) `:1054` | Manual course grade entries (title, course, score) → letter grade (`letterGrade`), course dashboard link (`openCourseOverview`), delete grade; max 500. | Local grades + `courseHub` settings | Add grade `:1070`; Overview `:1116`; toggle grade row `:1126`; delete `:1146` |
| Tasks (`tasks`, `studyTasks`) `:1157` | Local study tasks (course, tags, due, time, priority, repeat, doneAt — `normalizeStudyTask` in `study-workspace.js`); agenda sections Overdue/Today/next 7 days/Later/No date/Done today (`agendaSections`); summary counts (`taskSummary`); add, done/reopen, delete, rename tag, generate tasks from plans, scan vault for checkbox tasks (`vaultTaskIndex`), "Remind" (OS notification), "Mirror to note". | Local tasks (max 500) + optional vault scan/write | Add task `:1169`; Rename tag `:1194`; Generate tasks `:1209`; Scan vault `:1219`; Open note `:1247`; Remind `:1260`; Mirror to note `:1263`; Done/Reopen `:1291`; Delete `:1296` |
| Time blocks (`timeBlocks`, `timeBlocks`) `:2122` | Sub-views Day / Week / Grid / Backlog / Routines / Projects & domains / Timeline (`:2071-2889`). Blocks own time; study tasks are scheduled inside blocks; daily-note **read-only** preview (`:2365-2394`); Backlog.md and Routines.md writers; course colours; block "Start practice"/"Start cards"; day navigation; grid of project×day minutes; 14-day timeline. | Local blocks/backlog/routines/projects; optional note writes and practice launch | Prev/Today/Next `:2100-2114`; Add block `:2323`; Start practice/cards `:2419`; Edit/Save `:2424,2451`; Add backlog `:2680`; Schedule `:2715`; Add routines `:2745`; Add project/domain `:2808` |
| Annotations (`annotations`, `annotations`) `:1305` | Capture a text selection (editor) or paste; searchable annotation index; open source; delete; max 500. | Local + source path | Use current selection `:1316`; Add annotation `:1333`; Open source `:1373`; Delete `:1375` |
| Deep Notes (`deepNotes`, `deepNotes`) `:1384` | Guided Socratic session over fixed prompts (`SOCRATIC_STEPS` `study-workspace.js:43`), step-by-step, finish; saved sessions (max 100); review/delete. | Local | Start session `:1393`; Next prompt/Finish `:1471`; Review `:1423`; Delete `:1428` |
| Retention (`retention`, `retention`) `:1491` | Scan cards → 14-day due forecast (`retentionForecast`), due/future list; optional per-deck FSRS retention fit with Apply/Reset (`:1552-1594`). | Card state; settings write on Apply | Scan cards `:1499`; Apply recommendation `:1580`; Reset `:1587`; Open `:1548` |
| Vocabulary (`vocabulary`, `vocabulary`) `:1599` | Word list with ladder 1/3/7/21/60/120 (`VOCAB_LADDER` `:36`), add/import/review (`reviewVocabWord`), glossary builder, WordNet import from files; max 1000. | Local + WordNet files | Add word `:1612`; Import words `:1630`; Review buttons `:1684`; Build glossary `:1708`; Import WordNet `:1768`; Load from folder `:1789` |
| Reading library (`readingLibrary`, `readingLibrary`) `:3079` | Shelves want/reading/finished, page progress, ratings, quotes, hide-finished filter, finished-today card. | Local library | Add book `:3119`; Start/Finish/Reopen/Want `:3169-3186`; Save page `:3199`; Add quote `:3220` |
| Citations (`citations`, `citations`) `:3013` | Import `.bib` from vault, list entries, copy formatted citation, create a citation note, delete. | `.bib` read + note write | Import .bib `:3022`; Copy citation `:3054`; Create note `:3065` |
| Quiz index (`quizIndex`, `quizIndex`) `:958` | Scan vault for quiz blocks, topic index, wrong-answer index, open note; max 500 rows/attempts. | Vault read | Scan vault `:970`; Open note `:1048` |
| Course health (`health`, `courseHealth`) `:3242` | Local consistency checks across course dashboard, topic planner and tasks; per-course Overview link. | Read-only | Overview `:3281` |
| Lecture notes (`lectures`, `lectureCompiler`) `:3288` | Compile one lecture (course/date/topics) into a formatted study note with Preview then Save. | Note write | Preview `:3309`; Save study note `:3327` |
| Read aloud (`readAloud`, `readAloud`) `:3493` | Speak a note/selection with local TTS, progress and stop. | Desktop/browser speech API | (render only; speech engine call in `read-aloud.js`) |
| Bookmarks (`bookmarks`, `audioBookmarks`) `:3638` | Audio/voice memo bookmarks tied to a note + timestamp; open/delete. | Local + audio URI | (render only) |
| AI feedback (`feynmanAi`, `feynmanAi`) `:1980` | Optional second-opinion scores + two sentences on a saved Feynman explanation; clear feedback; own scores unchanged. | External AI provider | Score with AI `:2006`; Clear `:2022` |
| PDF annotations (`pdfAnnotations`, `pdfAnnotationIndex`) `:2889` | Read-only index of `.annotations.md` sidecars; open PDF at page; copy `[[file.pdf#page=N]]` links; export Markdown; open annotator. | PDF + sidecars (desktop PDF stack) | Scan `:2894`; Open annotator `:2904`; Export Markdown `:2915`; page links `:2996` |

Workspace defaults/gating: module switches live in Global → Modules, one per tab; the view itself
has no tab-level settings beyond that (`:265`). All list caps are in `study-workspace.js:21-36`.

**Android requirement**

- Feynman, Recall, Planner, Flow, Subjects, Courses, Tasks, Annotations, Deep Notes, Reading library, Citations (metadata only), Quiz index, Course health: all pure-local state; need Room tables + Compose screens. **MISSING** — no table, no screen.
- Study tasks can reuse the app's existing single-user local model, but the app has no task table at all. **MISSING**.
- Time blocks: local blocks + week/day grid are portable; **DESKTOP** for daily-note preview, `Backlog.md`/`Routines.md` writers, vault scanning, and launching practice from a block (Android can launch its own session instead; note writing has no vault, so export/import replaces it).
- Annotations: capture-from-editor is **DESKTOP**; Android needs share-sheet/selection capture from an imported note. Index itself is portable.
- Vocabulary WordNet import is **DESKTOP** (file import → SAF picker); ladder/review portable.
- Lecture compiler writes Markdown: Android can write to app storage and share, not a vault. **PARTIAL/DESKTOP**.
- Read aloud: Android has `android.speech.tts.TextToSpeech` — portable, different API. **MISSING**.
- AI feedback: needs the app's own provider/keys; not portable as-is. **DESKTOP**.
- PDF annotations: the plugin's PDF annotator is a desktop `pdf.js` stack. Android would need its own PDF renderer; index-only is feasible. **DESKTOP**.

---

## 2. Study tools — `StudyToolsView`

4 tabs, `src/study-tools-view.js:22-27`, each gated by module switch (`:65`); real tablist with
arrow/Home/End (`:74-83,129-145`).

| Tab | Concrete features | Data | Interactions |
| --- | --- | --- | --- |
| Overview `:174` | Stat cards: open goals, lectures logged, "Cornell notes ready"; next goal with progress bar; next lecture; Cornell explainer; 3-step guide. | Read goals/lectures settings | Open goals/lectures/Cornell `:204,215,221` |
| Goals `:260` | Add goal (title, course, target minutes, due date); "Use next exam" builds a goal from the study plan (`examGoalFromPlan`, `study-tools.js`); list with progress; +15m / +30m / Done / Reopen / Delete; summary counts/minutes/percent; max 200 goals. | `settings.studyGoals` | `:270,288,324,330,336,343,351` |
| Lectures `:357` | Log one lecture (course, date, title, topics); bulk paste `Course | YYYY-MM-DD | Title | topics` with per-line issues (`parseLectureLines` `study-tools.js`); lecture log list (max 300) with "Generate practice" and Delete; "after class" prompt flag. | `settings.lectureLog` + optional note write for practice | `:369,394,440,443` |
| Cornell notes `:450` | Create a Cornell note (cue-first template from `cornell.js:cornellTemplate`) in a chosen folder; block-format guidance. | Note write | Create note `:458` |

Defaults: `normalizeStudyToolsSettings` (`study-tools.js:141`) — all three `enabled` default true,
lecture `afterClassPrompt` default false, goal target default 60 min, `dayValue` rejects impossible
dates, 200 goals / 300 lectures, 160-char titles. Bulk paste is `parseLectureLines`
(`study-tools.js:151`); the exam-goal shortcut is `examGoalFromPlan` (`:251`); the Cornell template
is `cornell.js:133`. Settings UI is `study-tool-settings.js` (1166
lines): per-module toggles plus Cornell folder, lecture folder, goal defaults, and the rest of the
48 study-tool settings rows.

**Android requirement**

- Goals and Lectures are pure local records with small validation rules — portable almost verbatim (Kotlin port of the normalisers + Compose list/forms). **MISSING**.
- "Use next exam" depends on the plugin's study plan; Android has no exam schedule/plan model. Needs a `plan` source or hide the button.
- Cornell note creation writes into a vault folder — **DESKTOP**; Android needs its own note store/export. **MISSING**.
- "Generate practice" from a lecture depends on the import/generation pipeline. **DESKTOP** (AI generation) / depends on batch 1 import.

---

## 3. Study statistics — `StudyStatsView`

Read-only, derived from stored history — `src/study-stats-view.js:85-110` renders 11 panels:

| Panel | Feature | Engine |
| --- | --- | --- |
| Totals `:96-105` | reviews, card reviews, study days, memory-now %, leeches | `buildStudyStats` (`study-stats.js`) |
| Answer button mix `:149` | Again/Hard/Good/Easy counts + share + again rate; split by maturity table | `buttonMix` (`study-counters.js:78`), `buttonMixByMaturity` (`study-stats.js:298`) |
| Two-day durable recall `:203` | durable vs still-learning counts; first 20 rows with day counts and durable date | `durabilitySummary` (`durability.js:64`) |
| Study heatmap `:244` | Monday-aligned N-week grid, 5 levels, click a day → counters detail (reviews, accuracy, minutes, cards/questions/notes, rating split) | `counterHeatmap` (`study-counters.js:100`), `counterDay` (`:92`) |
| True retention by maturity `:335` | Learning <1d / Young <21d / Mature 21d+, attempts + retention bars + all-reviews total | `retentionByMaturity` (`study-stats.js:173`) |
| Memory now `:370` | FSRS probability of recall now + card count | `cardMetrics` (`study-stats.js:317`) |
| Distributions `:389` | Answer time (<10s…5m+), interval, ease, FSRS stability, FSRS difficulty; medians; slow-answer list vs `target_seconds` (1.5× threshold) | `timingMetrics` (`study-stats.js:254`), `distribution` |
| Weekday rhythm `:458` | Mon–Sun attempts + accuracy bars | `weekdayRhythm` (`study-stats.js:361`) |
| Per-deck breakdown `:305` | deck, cards, reviews, retention, avg interval | `deckBreakdown` (`study-stats.js:194`) |
| Day detail `:498` | last 30 days, expandable to per-item rows (kind/title/correct/maturity) | `dayDetail` (`study-stats.js:373`) |
| Leeches `:530` | items at/over threshold, kind + lapse count, open note | `leechList` (`study-stats.js:396`) |

Settings (`normalizeStudyStatsSettings` `study-stats.js:31`): enabled, `leechThreshold` 5 (1–50),
`maxRows` 200 (20–500), `durableRecall` true, `durableDays`, `heatmapWeeks` 12 (4–52).
Data: per-item `history` replay under the item's scheduler (FSRS / SM-2 / ladder), permanent
per-day counters (`study-counters.js`, max 2000 days), durability, leech counters. Nothing here
schedules a review.

**Android requirement**

- The counters + retention + weekday + day detail + distributions are all derivable from the app's
  `attempts` table; a Kotlin port of `study-counters.js` + `study-stats.js` is the honest path.
  **MISSING** — Dashboard is hardcoded text.
- FSRS-specific panels (memory now, stability/difficulty distributions, scheduler fit) have no
  Android equivalent because only the ladder exists. Either port FSRS or hide those panels.
- "Open note" on leeches is **DESKTOP**; Android opens its own question detail.

---

## 4. Assignments — `AssignmentsView`

Gradebook + task list from assignment notes — `src/assignments-view.js`. Not tabbed: one screen.

| Area | Feature | Citation |
| --- | --- | --- |
| Header | open / overdue / graded / course counts | `:55-62` |
| Empty/onboarding | "One place for every deadline" + 3 steps | `:142-160` |
| Workload card | estimated minutes Today / Next 7 days / Overdue | `:86-104` |
| GPA card | credit-weighted GPA, unweighted GPA, graded courses, credits | `:106-127` |
| Courses | per-course card: letter + %, category bars (label, weight, percent, ungraded count), target/final text (`neededFinal` secured / hard), "Practice this course", "Add assignment" | `:186-238` |
| Tasks | open/all/graded filters (`aria-pressed`), rows with course · type · due state · estimate · %, status chip, Open / Mark done / Grade | `:162-184, 240-285` |
| Actions | Add assignment, Assignment settings | `:64-67` |

Engine `src/assignments.js`:
- Assignment note = `assignment: true` frontmatter (+ `assignment_id`), Tasks line in body
  (`taskLineOf` `assignments.js:174`); frontmatter is source of truth for grades.
- Types: homework/quiz/test/exam/project/other (`assignments.js:14-21`); categories with default weights
  25/20/25/20/10/0 (`:23-31`); statuses todo/in-progress/submitted/graded/missing/excused (`:32-40`).
- Defaults: enabled true, folder `Assignments`, target 90, final weight 20 (`:41-49`).
- Estimate parsing: `45`, `45m`, `1h`, `1h 30m`, `1.5h`, `90 min` → minutes (`estimateMinutes` `:195`).
- Grade math: score from `percent` | `grade` (number or letter) | `score/points` (`scoreOf` `:359`);
  parsed per note by `parseAssignment` (`:377`); missing = 0;
  excused excluded; category percent = weighted average of graded; course current = category
  weighted average, falling back to per-assignment weights when no category has a grade;
  `neededOnFinal = (target − current·(1−f)) / f` for 0 < f < 100; letter thresholds
  93/90/87/83/80/77/73/70/67/63/60; GPA points A+..F; credit-weighted GPA with default 3 credits.
- Workload: open + due + estimate > 0, split overdue/today/next N days (`workload` `:489`);
  aggregate grades/GPA/summary in `assignmentStats` (`:525`); per-course rows in `courseRow` (`:435`).
- Due states: overdue / due today / tomorrow / in ≤7 days / upcoming / no date (`dueState` `:569`).
- Letter scale and GPA points: `letterForPercent` (`:322`), `LETTER_POINTS` (`:80-86`);
  needed-final: `neededOnFinal` (`:348`).

Settings `ASSIGNMENTS_TABS` = Grading / Courses / About (`assignments-settings.js:7-11`):
enable, folder, default target, default final weight, six category weights, per-course credits /
target / final weight (blank = default), add course.

**Android requirement**

- The whole gradebook is local arithmetic over records the app can own; no Obsidian dependency.
  Needs an `assignments` table + settings + Compose screens. **MISSING** (no assignment model).
- "Open" / note-per-assignment is **DESKTOP**; Android edits the row in a form instead.
- "Practice this course" maps to the app's own course filter practice. Needs the course field on
  questions (exists) and a session filter (missing).
- Settings tabs can become a Compose settings section; no vault paths needed.

---

## Candidate first-batch items this audit supports

1. **Assignments engine + screen** — self-contained arithmetic, no Obsidian APIs, testable as pure
   Kotlin (parsers, grade math, GPA, workload, due states). Highest portability/severity ratio.
2. **Study goals + lecture log** — small normalisers, pure local state, clear forms.
3. **Study statistics from attempts** — counters + retention + weekday + day detail; needs the app
   to actually record attempts first.
