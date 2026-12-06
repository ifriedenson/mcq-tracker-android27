# Audit — Today, Onboarding, Settings

Read-only inventory of the Obsidian plugin at `reference/mcq-tracker-plugin` (v1.307.45, commit `07d7aab`).
Android baseline at time of audit: `app/src/main/java/com/mcq_tracker/ui/screens/{Today,Practice,Dashboard}Screen.kt`
render hardcoded strings; Room (`QuestionEntity`, `AttemptEntity`, `QuestionDao`) is declared but never
instantiated; no `Application`, repository, ViewModel, import path, or navigation beyond three tabs.

Legend for "Android needs": **equivalent** work means a complete port must reproduce the behaviour, not the
Obsidian DOM. Everything below is user-visible behaviour, not internal plumbing.

---

## 1. Today (`src/today-view.js`, 938 lines)

The view is a header plus a panel grid; panels are independent modules that appear only when their module is on
and has data. Panel order is fixed by `paintGrid` (today-view.js:150-187): reminder → attendance → mastery →
study plan → readings → FRQ review → daily → tasks → focus → study tools → due queue → flashcards → next up.
A 60 s timer patches counts and the "next" cards in place; a 1 s timer patches the focus clock (today-view.js:70-77,
236-259); midnight rebuilds only the grid (261-277).

| Feature / behaviour | Plugin evidence | Android needs |
| --- | --- | --- |
| Module-off gate: if the MCQ module is off, Today shows a single "MCQ Tracker is off" card with an "Open settings" button instead of the dashboard | today-view.js:97-108 | Conditional screen state driven by a module setting, not a build-time constant |
| Header: `h2 Today`, locale-formatted weekday+month+day date, and a live `role=status` line `"{due} due · {fresh} new · {total} question(s) · {hidden} hidden"` | today-view.js:119-127 | Real date formatting (`java.time` + locale) and counts from the DB |
| "Hidden items" link opens the hidden-study-items manager (study status: known/buried/suspended/excluded) | today-view.js:129-131 | A hidden-items screen and status mutations on questions |
| Hero "Start 5 minutes": pool = due questions when any are due, else all visible questions; mode `due` vs `smart`; label "questions due today" / "available questions" | today-view.js:133-139 | Quick-practice session entry with a real pool and mode |
| "More Quick Practice options" and "Open practice view" secondary actions | today-view.js:140-143 | Quick-practice options sheet + navigation to Practice |
| Empty state (no questions, no hidden): "Get started in 3 steps" checklist — Pick a PDF (done when any question or card exists), Generate questions (done when questions exist), Review 5 flashcards (counter "n of 5 reviewed") with one button each | today-view.js:189-235 | First-run checklist bound to real counts, with import/generate/cards actions |
| All-hidden state: "All questions are hidden" card + "Manage hidden items" | today-view.js:157-175 | Same empty-state branching on visible vs hidden counts |
| Study reminder: shown only when enabled, past the configured hour, not dismissed today, and there is something to say ("N questions due today" / "N new question ready" / "Today's daily quiz is ready"); shows hour and OS-notification status; primary action starts daily quiz or 5-minute practice; "Dismiss today" | today-view.js:346-370; reminder.js:22-67 | Reminder state model + per-day dismissal persisted; Compose card |
| After-class attendance prompt: classes that ended today with no lecture/absence entry get Attended / Absent actions | today-view.js:371-394 | Calendar + lecture-log modules before this can exist |
| Mastery card: scope picker (all questions or saved scope), window chips (All time / 7 / 30 days), mastery percentage per band, trend delta text, "Open progress", and per-band "practice these" actions; hidden entirely when there is no mastery and no scope | today-view.js:395-451 | Mastery computation over attempts within a window, scoped by course |
| Study plan card: days until exam (or "Exam today"), course, readiness %, due/fresh/cards-due/FRQ-due, topic coverage, accuracy/coverage/backlog evidence rows, work items (lectures, reading pages, topic passes, assignments), next FRQ + missed rubric lines; actions Start 10 min, Cram 10 min, Course overview, Practice FRQ | today-view.js:452-496; study-plan.js:151-260 | Study-plan model (exam-scoped readiness 0.5·accuracy + 0.32·coverage + 0.18·(1−backlog), −4 pts inside 2 days) and its actions |
| Readings: up to 4 reading-plan rows with today's page chunk, pages behind, due date | today-view.js:497-515 | Reading-plan module |
| FRQ review: due free-response prompts (weak attempts return in 1–3 days), each with course, score %, missed rubric lines, Practice; "Open AP FRQ practice" | today-view.js:516-548 | FRQ module + rubric model |
| Daily quiz card: enabled-only; `N questions today` or "Today is complete"; streak, best, freeze count; "Start daily quiz" or "Practice again"; finishing twice in a day counts once | today-view.js:549-574; daily-quiz.js:198-260 | Deterministic daily set (date-seeded, due → unseen → rest), streak + freeze ledger |
| Study tools: next lecture (course/date/topics) and the next open study goal with minutes/target/due and a progress bar; "Open Study Tools" | today-view.js:575-608 | Lecture log + study goals modules |
| Due-across-modules panel: merged counts of questions and cards, deferred-by-cap count, up to 5 rows (title, meta, New/Due badge, Pending badge, tap opens the note), then Start mixed review / Practice N questions / Review N cards / Open due queue | today-view.js:609-671 | Merged due queue with a configurable daily cap and per-item navigation |
| Flashcards card: due-or-new count, deck total, "Review flashcards"/"Open flashcards", "New flashcard"; pending AI grades list (up to 3) with per-card Review and "Grade pending" + live status message | today-view.js:672-747 | Card store + pending-grade queue |
| Tasks: generated daily review task plus nearest assignment deadlines; estimated workload (today / next 7 days / overdue) | today-view.js:748-788 | Assignments module + workload estimation |
| Focus: idle shows today/goal minutes and streak, optional course field, Start 15/25/45, "Log study time"; running shows a live elapsed/remaining clock with Pause/Resume, Finish & log, Discard; below, 7-day minutes, goal %, top 3 courses | today-view.js:789-849; focus.js:17-185 | Focus-session state machine (4 h cap, 1 s tick, pause/resume) + study log with manual entries |
| Next up: next class (In class now / Next class, time range, "in 20 minutes", room) and next exam (date, countdown), plus recommended AP resource with Attach/Detach/Open | today-view.js:850-903 | Calendar module; AP resources can follow |
| Filtering semantics: visible = study status `active`; due = active **and** attempts > 0 **and** next_review ≤ today; fresh = attempts == 0 | filters.js:20-30; study-status.js:121-123 | Reproduce exactly in SQL/domain; the Android `dueQuestions` query currently ignores `attempts > 0`, so a new question with no attempt would count as due |

Android Today today (`TodayScreen.kt`) is a static card: "Due 14 · New 6 · Next exam in 21d", "Readiness 68%",
two buttons that both navigate to a hardcoded Practice. It has none of the panels and no module gating.

---

## 2. Onboarding / welcome (`src/welcome.js`, `welcome-modal.js`, `whats-new*`, `empty-state.js`)

| Feature / behaviour | Plugin evidence | Android needs |
| --- | --- | --- |
| First run: creates a persistent "MCQ Tracker Start here.md" note once and opens it; the interactive guide opens if the note cannot be created; state is per device | plugin.js:473-476; welcome.js:99-150 | First-run detection + a Start-here screen/note equivalent (Android: an onboarding screen, no vault note) |
| Guide step 0 "Start here": lead copy, three numbered setup steps (Try a ready-made question / Answer and check / Let the review come back), a fully worked example question with 4 choices, "Try the example question", "Open practice", "Skip for now", links to Modules and More workflows | welcome-modal.js:54-120; welcome.js:69-98 | Three-step explainer + one-tap example question inserted into the DB and opened in Practice |
| Example question actually writes an ordinary question note to `Questions/Getting started example.md` (deduped with ` 2`, ` 3`…) and opens Practice limited to that note in `unseen` mode | plugin.js:2379-2406 | Insert a seeded question row; start a single-question session |
| AI section: on mobile it says OpenCode is desktop-only and points at a Direct API key in Settings; on desktop it detects an installed OpenCode, can install it with live progress and a two-step instruction, or offers "Use Direct API" | welcome-modal.js:121-183 | Decide whether the AI section is shown at all on Android; at minimum the honest mobile copy + Settings link |
| Module presets: 7 one-tap presets (AP courses, SAT prep, University courses, Language learning, STEM problem sets, Just flashcards, Everything off), each toggling five modules plus adaptive sizing/frequency | welcome.js:16-67; welcome-modal.js:209-232 | Module settings model + preset application |
| Module toggles: MCQ Tracker, Flashcards, Calendar, Assignments, AI features, Reference, each with a description; turning one off never deletes data | welcome.js:7-14; welcome-modal.js:233-250 | Six boolean settings with explanation copy |
| More workflows: six steps (Get questions in / Practice / Review what is due / Add flashcards / Add your schedule / Find settings later), each with a Done/To do badge persisted locally and a button that performs the action | welcome.js:90-98; welcome-modal.js:251-282 | Onboarding progress persisted per device; deep links into each area |
| Support links: Send feedback, Support the plugin (both hideable), Open Start here note, Read the quick start guide (external URL) | welcome-modal.js:184-208 | Optional; needs a browser intent, not a web view |
| Welcome state model: `seenVersion`, `dismissed`, `completed[]` with unknown step ids filtered; storage key `mcqTrackerWelcome`; show only when no `seenVersion` | welcome.js:4, 103-150 | Persisted DataStore/prefs model with the same normalisation rules |
| What's New: bundled release list (15 releases, newest first), each version/date/title/4 short bullets; auto-shows once **after an update** (never on first install), "Got it" and "Open practice"; reopenable from a command | whats-new.js:15-170, 226-244; whats-new-modal.js:27-56 | Version tracking + a What's-new dialog; no network |
| Practice empty state: a real note scan separating valid questions from "broken" notes (problems listed per file), and an AI-readiness check that tells the user import needs a provider before it starts | empty-state.js:8-65 | Import/validation diagnostics before import exists |
| Starter pack: 2 original packs (AP World History 12 questions incl. 1 select-all; SAT Math 10 incl. 4 numeric), pasted through Quick add, plus a format template | samples/starter-pack/README.md | Seed content or a "load a sample pack" action |

---

## 3. Settings (`src/settings-tab.js` 1884 lines + per-module settings files)

Navigation model: **category → page → controls** (`settings-categories.js:31-120`). Six categories and 47 pages:
Practice (8), Flashcards & memory (6), Courses & planning (14), Notes & tools (22), Study agent (1), App & documents (1).
New installs default to **Simple settings** (`simpleSettings: true`): only Practice session, Review and scheduling,
AI, Global, plus Cards/Calendar/Assignments pages when that module is already on. One toggle switches to the full tree
(settings-tab.js:1725-1771). On phones the page list becomes one grouped picker (settings-navigation.md).

| Feature / behaviour | Plugin evidence | Android needs |
| --- | --- | --- |
| Global → Modules: five main toggles (MCQ Tracker, Flashcards and vocabulary, Calendar, Assignments, Reference) with on/off count "N of M main modules on", plus a disclosure indexing 36 study tools with On/Off state that opens each tool's page | settings-global.js:81-188; study-tool-settings.js:35-72 | Module toggles that actually gate UI; tool index can wait for the tools |
| Global → General: Show ribbon icons, ribbon layout (grouped/classic), open practice on startup, daily study goal 5–480 min (default 60), study-plan window 1–365 days (default 30), daily reminder (on/off, hour 0–23 default 9, dismiss today, OS notifications + permission), version row | settings-global.js:307-445 | Settings screen with persisted values; ribbon/startup rows are desktop-only equivalents |
| Global → About: Start here note, Welcome guide, What's new, README, feedback toggle + feedback/donation URLs + preview links, local-only 5-question feedback survey with "Copy feedback", version | settings-global.js:189-306 | About page; survey is optional |
| MCQ → Practice: question folder, share/import question folders as ZIP, folder filter style (auto/buttons/search, auto threshold 8), adaptive session length + hard caps (minutes 2–15, questions 3–20, lookback 21 days), study cards skin (off/flip/choice) and mode (Flashcards/Learn/Test/Match), whole-note review (enable, note sets `Name | folders | tags | priority`), Spaced Everything, presets | settings-tab.js:236-260, 500-610, 1672+ | Practice and session settings that the session code reads |
| MCQ → Review: review intervals as an editable day list (default `1, 3, 7, 21, 60`; a miss always returns in 1 day), history limit 100–5000 (default 500), Known snooze 14 days, due-queue daily cap 0–500 (0 = no cap), per-course snooze overrides, leech threshold 0–50 + flag/suspend, needs-fixing after 5 missed days, hidden-items manager, scheduler ladder/FSRS + desired retention 85/90/95 % + per-deck fit, error types list (10 defaults), 3 confidence labels | settings-tab.js:262-500 | Every one of these is read by practice/review logic; the ladder must become data, not a `const` |
| MCQ → Daily quiz: enable, questions/day 1–50 (default 5), adapt the count, streak freeze (max 3, earn one every 2–50 completions, default 5), folders (one per line), current streak + best, simple quiz stats, simple note quiz (question marker `?`, separator blank/bullet, shuffle) | daily-quiz-settings.js:16-190; daily-quiz.js:10-24 | Daily quiz settings + surface |
| MCQ → AI: backend (OpenCode / Direct API), provider presets, base URL, model, API keys per provider, panel verification, concurrency 1–4, per-feature model overrides, reply/daily/run limits, context toggles (stats/due/exams, all off), think-first countdown 5–120 s, study commands, skills folder, memory, projects, pricing, agent edit review, agent shell (off) | settings-tab.js:600-1670 | Only relevant if the Agent surface is ported; on Android the backend is Direct API |
| MCQ → About: open practice, export results CSV + attempt-history CSV, GitHub repository, report bug, version | settings-tab.js:1852-1878 | Export path via Android share sheet / SAF |
| Flashcards settings — 4 tabs: Decks (default deck `General`, new card folder `Cards`, plain Markdown cards, add deck per deck with course/answer mode/strictness, import/export cards), Review (cards per session 20, what to review due/all, reveal animation instant/fade/flip, answer mode flip/type/speak/auto, grading strictness, AI fallback, same-day reviews, adaptive frequency, due markers, scheduler), Sync (AnkiConnect ~20 options, CouchDB sync), About | cards-settings.js:13-18, 50-920; constants.js:252-298 | Card store + card review settings; sync can be later |
| Calendar settings — 7 tabs: About, Schedules & Sync (enable, .ics feeds/URLs, sync on startup, term start/end, reading weeks, export visible schedule), Notes & Templates (folder, name format, template, subject folders), Courses (registry: name/code, folder, total topics, semester/instructor, credits/colour), Exclusions (subjects, keywords), Appearance (max width, breaks: show/style/icon/min/max, keep free before class, class colours), Language & Region (week start, time format) | calendar-settings.js:19-27, 88-620 | Calendar module; term dates and courses feed Today's next-class and study plan |
| Assignments settings — 4 tabs: assignments folder, category weights (per category), courses (credits, target grade, final weight), add assignment, Tasks-compatible due date, "local only" statement | assignments-settings.js:7-10, 58-250 | Gradebook model + Today's task/workload panel |
| Reference settings — 2 tabs: enable, hide while a timed test runs, calculator panel + hide during tests, default subject, AP score calculator (4 courses, editable cut scores, reverse calculation), AP resources links, license | reference-settings.js:13-137 | Reference surface |
| Pomodoro: enable, work/short/long minutes, long break every N, auto-start breaks/work, sound on phase end, open timer | pomodoro-settings.js:20-95; constants.js:238 | Timer module |
| Review sidebar: enable, default sort, upcoming window 14 days, time estimates, manual override (add/replace hours+minutes), show Pomodoro strip, due-now count | review-sidebar-settings.js:15-120; constants.js:234 | Review list surface |
| Study statistics: enable, leech threshold 5, durable recall + days 2–10, heatmap weeks 4–52 (default 12), open dashboard | review-settings.js:renderStudyStatsSettings; constants.js:235 | Stats dashboard |
| Note review: dock enable, keyboard grading 1–4/n/p/u, requeue missed + limit 1–25, grade layout auto/row/stacked, session report + folder, lapse checkpoint 1–50, due count + "open next due note" | review-settings.js:renderNoteReviewSettings; constants.js:232 | Whole-note review queue |
| Review calendar: enable, minutes/note 2, minutes/card 1, include cards, detect a folder's main note, next-7-day forecast + add note/folder | review-settings.js:renderReviewCalendarSettings; constants.js:233 | Due-date calendar |
| Local events: enable, default category, week start, event count, open/new | review-settings.js:renderLocalEventsSettings; constants.js:239 | Local events |
| Settings backup: rotating JSON backups in the plugin config dir, max 10, `mcq-settings-backup-<timestamp>.json`, "Back up now" and a fuzzy restore picker, both also commands | settings-backup.js:17-19; plugin.js:615-620, 8094-8160 | Android equivalent: export/import settings JSON via SAF |

### Defaults that matter (constants.js:56-300)

| Key | Default |
| --- | --- |
| `intervals` | `[1, 3, 7, 21, 60]` days; miss → 1 day |
| `scheduler` | `ladder` (optional `fsrs`, retention 0.9) |
| `confidenceLabels` | `Guessing, Probably Right, Confident` (3 labels, not 5) |
| `errorTypes` | careless, content gap, misread, ran out of time, guessed, setup error, algebra/arithmetic slip, unit error, sign error, wrong formula |
| `historyLimit` | 500 (100–5000) |
| `knownDays` | 14 |
| `dueQueue.dailyCap` | 0 (no cap) |
| `leechThreshold` | 0 (off); card stats threshold 5 |
| `studyPlanDays` | 30 |
| `quickDefaults` | 5 questions / 5 minutes |
| `quickAdaptive` | off, 2–15 min, 3–20 questions, 21-day lookback |
| `testDefaults` | 10 questions / 12 minutes, from 1, no pass mark |
| `dailyQuiz` | disabled; 5/day; freeze off, every 5, max 3 freezes |
| `studyLog.dailyGoalMinutes` | 60 |
| `reminder` | disabled, hour 9, no OS notifications |
| `pomodoro` | 25 / 5 / 15, long break every 4 |
| `cards.reviewLimit` | 20; order `due`; answer mode `flip`; strictness `standard` |
| `noteReviewDock` | enabled, keyboard on, requeue 3, lapse checkpoint 8 |
| `reviewCalendar` | 2 min/note, 1 min/card, cards on |
| `modules` | mcq/cards/calendar/assignments/reference on; AI off; web browser, table editor, spaced everything off |

---

## Cross-cutting notes for the parent

1. **Android's SRS ladder is already the plugin's default data** but is hardcoded (`SrsLadder.LADDER`); the plugin
   treats intervals as an editable setting and a miss as "tomorrow" regardless of ladder position. Android's
   `dueQuestions` SQL also treats never-attempted questions as due, which the plugin's `isDue` explicitly excludes.
2. **Confidence is 3 labels in the plugin**, not 5. The Android Practice screen shows chips 1..5 and feeds them to
   `SrsLadder.next(confidence <= 1 → 2 days)`, which only distinguishes "Guessing" from everything else.
3. **Nothing on Today is real on Android.** Even the header counts are literal text. Every Today panel depends on
   modules (cards, calendar, assignments, FRQ, readings, study tools, focus) that do not exist in the app yet, so
   Today will be built incrementally; the header, hero, empty checklist, daily-quiz, tasks and focus panels are the
   ones that can come alive with only the question store.
4. **Settings in Android must be a real persisted store before most of the above can be honoured** (ladder, caps,
   reminder, daily goal, module switches). Today there is no settings object at all.
5. **Onboarding has no vault-note equivalent on Android**, so the Start-here note becomes an in-app screen; the
   Welcome guide's step model (`completed[]`, `seenVersion`) maps directly to SharedPreferences/DataStore.
