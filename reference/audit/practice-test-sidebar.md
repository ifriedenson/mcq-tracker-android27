# Parity inventory — Practice, Timed test, Review sidebar

Source of truth: `reference/mcq-tracker-plugin` @ `07d7aab` (1.307.45).
Target: `app/` (Kotlin/Compose scaffold). Read-only audit; no app or plugin source changed.

**Android baseline for every row below:** `PracticeScreen.kt` is a mock — three hardcoded
choices (`PracticeScreen.kt:23`), a hardcoded key (`:24`), confidence chips 1..5 (`:47-51`),
one rule per choice, and a result line computed with a fixed `streak = 2`
(`:54-55`). Submit either reveals that line or calls `onDone` (`:62-63`). Nothing is read
from Room, nothing is written, there is no timer, flag, tool, miss reason or next
question. `TodayScreen.kt:19-23` routes both buttons straight to this screen.
`MainActivity.kt:37-38` has exactly three destinations.

---

## 0. Grading and scheduling — does Android match?

### 0.1 The default ladder — **YES, equivalent on the ungraded path**

Plugin default scheduler is the ladder, not FSRS/SM-2 (`src/constants.js:65`,
`intervals: [1, 3, 7, 21, 60]` at `:64`). The decision is in `applyAttempt`
(`src/notes.js:208`):

```js
const prev = Number(fm.streak) || 0;
const streak = grade
  ? grade === "again" ? 0 : grade === "hard" ? prev : prev + 1
  : a.correct ? (a.conf === 1 ? prev : prev + 1) : 0;
...
} else if (!a.correct) days = 1;
else if (a.conf === 1) days = 2;
else days = iv[Math.min(Math.max(streak, 1) - 1, iv.length - 1)];
```
(`src/notes.js:245-283`)

| Pre-attempt streak | Plugin: new streak → days | `SrsLadder.next` | Match |
| --- | --- | --- | --- |
| 0 | 1 → `iv[0]` = 1 | `LADDER[0]` = 1 | ✅ |
| 1 | 2 → `iv[1]` = 3 | `LADDER[1]` = 3 | ✅ |
| 2 | 3 → `iv[2]` = 7 | `LADDER[2]` = 7 | ✅ |
| 3 | 4 → `iv[3]` = 21 | `LADDER[3]` = 21 | ✅ |
| 4+ | ≥5 → `iv[4]` = 60 | `LADDER[4]` = 60 | ✅ |
| any, conf 1 | streak unchanged, 2 days | `if (confidence <= 1) Result(2, streak)` | ✅ |
| any, miss | streak 0, 1 day | `Result(1, 0)` | ✅ |

So the four existing unit tests describe real plugin behaviour. **But the shape is
fragile and incomplete:**

- Android indexes the ladder with the *old* streak (`SrsLadder.kt:18-19`); the plugin
  indexes with the *new* streak. They coincide only because both lists start at 1 day.
  A configurable ladder (`settings-tab.js:285-291`, `cards.js:257-258`) or a
  non-default first rung breaks the equivalence instantly.
- Plugin also applies `adaptiveIntervalDays` (`notes.js:283-285`), exam caps
  (`applyExamCap`, `notes.js:190-206`), leech handling (`notes.js:259-278`) and a
  duplicate-attempt-id guard (`notes.js:211-232`). None exist on Android.
- Cards use explicit grades Again/Hard/Good/Easy (`notes.js:246-256`): `hard` keeps the
  rung and returns in 2 days, `easy` jumps one rung. Android has no graded path.
- FSRS (`fsrs.js`) and SM-2 (`sm2.js`) are selectable per deck; both absent on Android.
- Plugin `conf` is 0..3 with only three labels offered
  (`confidenceLabels: ["Guessing","Probably Right","Confident"]`, `constants.js:75`,
  rendered `slice(0, 3)` at `practice-view.js:1855`). Android offers 1..5 and treats
  any `<= 1` as guessing — same rule, wrong UI cardinality.

### 0.2 Grading — **NO, Android grades only a bare MCQ letter**

Plugin `gradeAnswerDetailed` (`src/numeric-grading.js:699`) dispatches:

| Declared type | Grader | Semantics |
| --- | --- | --- |
| `spr`/`numeric`/`fill`/`short answer` | `gradeNumeric` | units, tolerance, sig-figs, ranges, alternate forms |
| `select all`/`sata`/`multi` | `gradeChoiceSelection` | exact set; reports missing/extra, never partial credit |
| `true/false` | `normalizeTrueFalse` | normalizes True/False, T/F, Yes/No |
| everything else | string compare | uppercase letter equality |
| **no key at all** | returns `null` | UI falls back to self-grade "I got it right/wrong" (`practice-view.js:1831-1846`) |

Matching is graded separately by `gradeMatching` (`practice-view.js:639`), reporting
`right/total` per pair (`:3192-3198`).

`SrsLadder.grade` (`SrsLadder.kt:22-23`) is only
`picked.trim().uppercase() == answer.trim().uppercase()`. Consequences: select-all
`"A,C"` vs `"A"` can never be graded, numeric `0.5` vs `1/2` fails, true/false
`true` vs `T` fails, matching is impossible, and a note with no answer key has no
path at all.

### 0.3 What the attempt writes — missing entirely

`recordAttempt` (`plugin.js:9752`) → `applyAttempt` updates `result, attempts,
correct_count, streak, next_review, history, last_confidence, leech_*, needs_fixing_*,
exam_cap*` and appends one history row
`date|result|seconds|answer|confidence|error_type|attempt_id|variant|score`
(`notes.js:326-330`). Android has the columns (`QuestionEntity.kt:27-36`) but
**nothing writes them**; `AttemptEntity`/`QuestionDao` are never instantiated.

---

## 1. Practice (`src/practice-view.js`)

### 1.1 Entry / picker (idle screen) — **missing**

| Feature | Plugin | Android today |
| --- | --- | --- |
| Empty state with quick-start link when no questions | `renderEmpty`, `practice-view.js:738-746` | none; Practice always shows the mock |
| Import/paste/share shortcuts | `:761-771` | none |
| Filter presets: select, Save as, Update, Delete (with undo), "unsaved changes" | `:773-811` | none |
| Filter sets: tap several values = OR within a field, AND across fields, multiple OR sets, per-value counts, folder chain includes subfolders | `:813-870`, `filters.js:70-100`, `FILTER_FIELDS` `constants.js:33-43` | none |
| Pool summary "N match · N due · N new · N in this mode" | `:929-935` | none |
| Pick mode selector — 8 modes: smart mix (weighted), adaptive mastery, due, unseen, missed last time, cram (most-missed first), flagged, random | `MODES` `constants.js:45-54`, `pickQuestion` `filters.js:241-271` | none |
| Weighting: due ×5, new ×4, last-wrong ×3, flagged ×2; recent repeats avoided in tiers | `filters.js:38-45,250-264` | none |
| Start → builds the whole queue once, then steps through it | `startPlannedSession` `:227-235` | single fake question |
| "Practising only <note>" override + "Practice all notes" | `:750-759` | none |
| Study tools row (weak spots, flashcards, stats, etc.) | `:947-959` | none |

**Needs:** a real picker backed by Room: filter fields, saved presets, 8 pick modes,
weighted queue, counts, empty state.

### 1.2 Quick Practice setup — **missing**

- Length by **time** (2/5/10 min) or **count** (5/10/20), defaults remembered
  (`quick-practice.js:6-7`, `practice-view.js:1160-1195`).
- Adaptive length (opt-in): recommends warm-up ×0.65 / stretch ×1.35 from the last 21
  days of accuracy, skip rate and pace; needs ≥8 attempts; clamps to configured min/max
  (`adaptive-session.js:17-32,118-159`, UI `:1197-1214`).
- Live count "N questions available in <mode>"; Start disabled at 0; falls back with a
  notice if fewer questions matched (`:1159,1216-1228,461-467`).
- Session is persisted and resumed after a restart (`packQuickSession`,
  `:132-190`).

**Needs:** length chooser, adaptive recommendation (pure function), session persistence.

### 1.3 Question screen — chrome — **partial (mock)**

| Feature | Plugin | Android |
| --- | --- | --- |
| Passage left / question right on wide; **Passage · Question tabs on phone** | `:1419-1456`, mobile `:1619-1650` | yes, two tabs, but hardcoded passage text (`PracticeScreen.kt:34`) |
| Header meta: course · unit · skill/section · difficulty | `:1273-1281` | fixed "Q12 · Photosynthesis" |
| Question number badge | `:1274`, `questionNumber()` `:1899-1903` | static |
| Section title ("Section 1: Reading and Writing" / "Math") | `sectionTitle()` `:1975-1985` | none |
| **Timer counts up per question**, shows target, hides when hidden, 5-second warning un-hides it | `tick()` `:144-165`, `practiceTools.shouldWarnFive` `:193-203` | fake "02:14" inside the Submit label (`PracticeScreen.kt:64`) |
| **Pause / resume** freezes elapsed time and survives navigation | `:1296-1310`, `plugin.js:13101-13117` | none |
| Flag for review (toggle, persisted) | `:1358-1381` | none |
| Timer show/hide (desktop) | `:1313-1323` | none |
| More menu: question menu, help, shortcuts, assistive tech, line reader, contrast, zoom, expand passage, open note, break, end session | `renderMoreMenu` `:1943-1963` | none |
| Distraction-free mode on mobile (hides Obsidian chrome during question/result) | `practice-fullscreen.js:8-14,34-38` | n/a (full-screen app), but no equivalent state |

**Needs:** ViewModel-owned elapsed clock with pause, target seconds, flag, header meta,
and a real section label.

### 1.4 Question types — **1 of 6 implemented**

Plugin infers the mode from `question_type`, the key shape and the choices
(`inferMode`, `notes.js:145-163`) and renders six:

| Mode | Render | Grade | Android |
| --- | --- | --- | --- |
| `mcq` | lettered choices; always draws `fm.choices` letters (default 4, up to H), even where text is missing | letter equality | ✅ only this |
| `multi` (select-all) | same list, independent toggles, "Select all that apply." | exact set + missing/extra | ❌ |
| `tf` | two big True/False buttons from the choices, or normalized key | normalized word | ❌ |
| `spr` (numeric / fill-in) | text input, placeholder "Your answer" / "Type the missing word or phrase" | numeric with units/tolerance, or accepted variants | ❌ |
| `match` | pull-down per left item, "Match every item, then submit." | per-pair right/total | ❌ |
| `self` (no key) | read-only choices + "I got it right / I got it wrong" | self-report | ❌ |

**Needs:** a renderer + grader per mode. This is the single biggest Practice gap after
data wiring, and `gradeAnswerDetailed`/`gradeMatching` are the semantics to port.

### 1.5 Answer → confidence → submit — **partial and wrong gate**

- **Submit is disabled until both an answer and a confidence exist**; the gate names
  "Choose how sure you are to enable Submit." (`:1663-1682`).
- Confidence is three labelled buttons, `aria-pressed` follows the paint
  (`:1849-1868`).
- MCQ: selecting a different choice releases the first; **re-tapping does not clear**
  (`:1732-1746`). Multi toggles each letter (`:1731-1735`).
- Cross-out mode: tapping a choice crosses it out instead of choosing it; a crossed
  choice cannot be submitted; crossed-out selection is cleared (`:1706-1727`,
  `practice-tools.js:212-236`).
- Keyboard: Space/Enter submits when ready, Esc ends the session; text fields and
  focused controls keep native keys; deliberately **no 1/2/3/U hotkeys**
  (`practice-keyboard` map, `practice-keys.js:5-9,41-56`, wired `:578-611`).
- Submit is single-shot: disabled before work starts (`:1878-1886`).

Android: Submit enables on selection alone, confidence defaults to 4
(`PracticeScreen.kt:20,62-63`), 5 chips, no keyboard map, no cross-out.

### 1.6 Result screen — **partial (one line)**

| Feature | Plugin | Android |
| --- | --- | --- |
| Correct / Incorrect banner, `role=status`, focus moves to verdict | `:3172-3190` | colour-only Text (`:56-57`) |
| "You chose X, answer Y" · time vs target | `:3192-3196` | none |
| Per-choice tags: Your answer · correct / Correct answer / Your answer; key and miss styling | `:3262-3288`, `:3352-3360` | none |
| Multi: "Correct answers … · Your answer …"; SPR: your answer, key, numeric interpretation + reason; match: per-row right/wrong | `:3290-3312` | none |
| Streak · correct/attempts · next review date | `:3245-3250` | fake "next review in Nd" |
| Exam-ready badge (opt-in, N in a row) | `:3234-3242` | none |
| Leech warning / suspension message | `:3259-3267` | none |
| "Needs fixing" (missed on 5 distinct days) + Mark fixed | `:3268-3286` | none |
| Source provenance + "Reread this" on a miss | `:3288-3306` | none |
| Explanation toggle, default show/wrong-only/hide | `:3395-3410` | none |
| **"Why did you miss it?" chips** — subject-narrowed list (`careless, content gap, misread, ran out of time, guessed` for non-quant; plus setup/algebra/unit/sign/formula for quant); toggle saves to the note | `:3363-3388`, `constants.js:314,346-350` | none |
| Notes box written back to `## My Notes` | `:3390-3400`, `notes.js:165-172` | none |
| Open note · flag · Known Nd · Exclude · Next question | `:3199-3225` | none |
| Mobile-specific result with review/notes tabs | `:2079+`, `:2246-2270` | none |
| AI "Ask about this" panel per question | `:3412-3430` | none |

**Needs:** a real result surface; at minimum verdict, key vs pick, per-choice marking,
streak/next-review from the write, miss-reason chips, next question.

### 1.7 Session actions & study status — **missing**

- Skip without logging, "Don't know" (logs a skip, not a miss), Known for N days,
  Bury until tomorrow, Suspend, Exclude, End session
  (`:1527-1536`, mobile sheet `:1577-1582`).
- Study statuses and their date props: `active | known | excluded | suspended | buried`
  with `known_until/known_days/excluded_on/suspended_on/buried_until`
  (`study-status.js:6-25,108-121`). A hidden item is filtered out of every queue.
- Skip writes a history row with `result = "skipped"` and leaves the schedule alone
  (`:1467`).
- Session tally "This session: X/Y correct" (`:955`).

Android `QuestionEntity.studyStatus` exists (`QuestionEntity.kt:33`) but no UI or queue
honours it beyond the `active` filter in `QuestionDao.dueQuestions:14`.

### 1.8 Tools drawer — **missing**

Tool inventory (`:2440-2490`): timer show/hide, cross-out (option eliminator),
highlights & notes, calculator, reference sheet, question menu, zoom, help/directions,
shortcuts, assistive technology, unscheduled break, expand passage. Calculator and
reference are real mini-apps (`practice-tools.js`, `calculator.js`, `reference-*.js`).
Highlights are stored per note/section with quote probes
(`practice-tools.js:254-370`).

**Needs:** on a phone the legitimately useful subset is: question navigator, timer
toggle, calculator, reference sheet, cross-out, help/shortcuts. Treat highlights as a
later batch (it needs the note write path).

### 1.9 Weak spots — **partial and mis-modelled**

Plugin `weakSpot.js` is **AI generation of new questions/cards for a weak skill**
(`pickWeakSpot`, `buildWeakSpotPrompt`, `weak-spot.js:11-65`) — not "practice the
weakest skill" in the current session. The dashboard's "Practice weakest skill" button
(`DashboardScreen.kt:30`) has an empty callback, so it currently does nothing at all.
Rows come from `computeStats(questions, "skill")` with `accuracy !== null` and a
minimum of 3 attempts (`weak-spot.js:13-20`).

**Needs:** decide and document the Android behaviour: filter-by-weakest-skill is easy
and useful; AI generation is out of scope until the Agent exists.

### 1.10 Keyboard, fullscreen, resume — **missing**

`practice-keys.js:41-56` (Space/Enter/Esc only), `practice-fullscreen.js:8-14` and the
quick-session resume path (`practice-view.js:166-190`) have no Android counterpart.
Android has no hardware-key or Back-button contract for a running session.

---

## 2. Timed test (`src/exam-view.js`, `exam-*.js`, `cbt-exam.js`)

Entirely **missing** on Android — no route, no screen, no model.

### 2.1 Setup

| Feature | Evidence |
| --- | --- |
| Pool + count "(of N)", tells you to change Practice filters for a different set | `exam-view.js:355-361` |
| Multiple sections: name, question count, minutes each, add/remove, running total | `:372-409` |
| Optional question range From/To ("Bluebook-style section practice") | `:411-427` |
| Shuffle answer choices (letters still match the note) | `:429-441` |
| Pass score % (0/blank = none) | `:442-455` |
| Pick mode (same 8 modes) | `:456-460` |
| Written responses (FRQ) count, 0..20, counted in section totals | `:462-470` |
| Saved blueprints: load and save named section/range/mode/FRQ/shuffle/pass presets | `:472-510` |
| Explanations stay hidden until finish; answers can be changed; blanks are counted wrong but not logged | `:361-366` |

### 2.2 Taking the test

| Feature | Evidence |
| --- | --- |
| One section timer at a time; auto-advance at zero | `advanceSection`, `:272-297`, `tick` `:254-271` |
| Header "Section N · Question i of c" / "Question i of N · FRQ" + clock + Finish test | `:659-669` |
| Stimulus split, single pane when none | `:670-680` |
| Flag "Mark for review" toggles and repaints the navigator | `:674-688` |
| MCQ/multi: pressed state follows every click; **tap the same choice again to clear**; multi toggles | `:697-722` |
| True/False, match picker, SPR input, FRQ textarea | `:730-810` |
| Confidence (0..3, optional — calibration only) | `:800-816` |
| Question-number navigator for the current section, states current/answered/unanswered/flagged | `:818-831` |
| Previous / Next; last item becomes "Next section" or "Finish test" | `:832-845` |
| Test state persisted and restored after reload (`restore`, `persist`) | `:165-252` |

### 2.3 Finishing and review

| Feature | Evidence |
| --- | --- |
| Blank confirmation naming how many are blank and what happens to them | `tryFinish` `:846-857` |
| Grades all items at finish, records an attempt per **answered** objective item only | `:859-930` |
| Confidence calibration: per-level correct/total, rated count, average seconds | `:932-946`, review `:1049-1067` |
| Result: correct/total + %, FRQ to grade, answered, used vs allowed, pass/fail, "Time's up" | `:977-1046` |
| By-section chips (correct/total, FRQ, seconds) | `:1069-1080` |
| By-skill chips sorted weakest first | `:1082-1098` |
| Review filters All / Missed / Marked / Blank + per-item detail expansion | `:1100-1180` |
| "Make N flashcards from misses" | `:948-976`, `:1091-1100` |
| New test / Back to practice | `:1087-1100` |
| FRQ grading against a rubric afterwards | `frq.js`, `frq-modal.js` |

### 2.4 Around the timed test

| Feature | Notes |
| --- | --- |
| CBT-style ```cbt-exam``` blocks — one exam per block, up to 300 questions, local navigator + history | `cbt-exam.js:1-40` |
| Session report Markdown (`type: review_session_report`, counts by grade) | `session-report.js:11-60` |
| CSV export: per-question summary and per-attempt history (28 + 14 columns) | `results-export.js:11-60` |
| Answer-free practice sheet / error-log review sheet exports | `practice-sheet` tests, commands table |
| Whole-note review session with requeue (miss returns later in the session, limited) | `review-session.js:1-70` |

**Needs for equivalence:** a `TimedTestScreen` with setup → taking → review phases, a
test model (items, sections, seconds, flags, persisted), the same grading functions,
per-answer attempt writes, and the review summary. This is a self-contained vertical
slice and the best candidate for the second batch.

---

## 3. Review sidebar (`src/review-sidebar.js`, `review-sidebar-model.js`)

Entirely **missing** on Android. There is no sidebar, drawer or schedule surface.

### 3.1 Layout

| Feature | Evidence |
| --- | --- |
| Two tabs, **List** and **Calendar**, pressed state follows | `:120-136` |
| Stats row: overdue, due today, estimate, target ("with extra time" or "target") | `:153-166` |
| Header action: open the full review calendar; note that times are estimates and never change a schedule | `:107-112` |
| Narrow-pane handling (<360px) | `:71-73` |

### 3.2 Toolbar and list

| Feature | Evidence |
| --- | --- |
| Sort: Due date / Title / Longest first / Priority (persisted) | `:9,169-181` |
| Filter: All / Due today / Upcoming / Overdue (persisted) | `:10,183-196` |
| Extra time: hours, minutes, **Add or Replace** mode; target recalculated | `:198-232`, model `:31-60` |
| Groups: Overdue / Today / each date, with per-group minutes | model `:110-135` |
| Row: title, `new` badge, meta = set · due label (`3d overdue` / `due today` / date) · estimate · scheduler (FSRS/SM-2) | `:265-280`, model `:63-86` |
| Row actions: Review (opens the note review modal), Actions (expander) | `:282-300` |
| Expander: grade **Again / Hard / Good / Easy**, Postpone 1 day, Remove from review | `:302-325` |
| Empty state explains the horizon ("No whole notes are due in the next N days") and the day-filter empty | `:236-243` |
| Clicking a calendar day filters the list to that day and switches to List | `:359-371` |

### 3.3 Calendar tab

- Month grid with weekday labels, per-day due counts, month navigation, today
  highlight, selectable day (`:331-380`, `monthCells` from `utc-dates.js`).
- Week start configurable Monday/Sunday (`model:24`).

### 3.4 Pomodoro strip

- Shown only when enabled and only on the List tab; label, clock, Start/Pause/Resume
  pressed state, patched in place each second (`:23-35,425-440`).
- Full Pomodoro view is a separate surface (`pomodoro-view.js`).

### 3.5 Model invariants

`buildReviewSidebar` joins the calendar snapshot with the due queue, de-duplicates by
path, derives `overdue/due/upcoming` from the day key, filters by horizon
(`upcomingDays`, default 14), sorts with stable tie-breaks, and returns counts,
`minutes`, `targetMinutes`, `overrideMinutes` (`review-sidebar-model.js:100-160`).
It is pure and directly portable to Kotlin.

**Needs:** a `ReviewSchedule` screen or drawer with the List tab (stats, sort/filter,
extra-time target, grouped rows, grade/postpone/remove) first; Calendar tab and
Pomodoro later.

---

## 4. Ranked equivalence list (this surface set)

1. **Attempt writes + real question data.** Nothing below matters until Practice reads
   a question from Room, writes an attempt, and updates `attempts/correctCount/streak/
   nextReview/history`. Blocks Today, Dashboard and the review sidebar too.
2. **Practice grading for all six modes** — without it 5 of 6 note formats load but
   cannot be answered (`gradeAnswerDetailed`, `gradeMatching`).
3. **Practice question screen state:** timer/pause, confidence gate (3 labels), flag,
   header meta, stimulus/passage from data.
4. **Result screen:** verdict, pick vs key with per-choice marks, streak/next review,
   miss-reason chips, Next question.
5. **Queue + picker:** filters, 8 modes, weighted selection, Quick Practice by
   time/count, session persistence.
6. **Timed test** (setup → take → review), a self-contained vertical slice.
7. **Review sidebar List tab** (stats, sort/filter, target, rows with grades).
8. **Study statuses** (known/bury/suspend/exclude/skip) honoured by every queue.
9. **Tools drawer** subset: navigator, calculator, reference, cross-out.
10. **Highlights/notes, FSRS/SM-2, adaptive length, Pomodoro, calendar tab, exports.**

## 5. Caveats

- Plugin line numbers are from the shallow clone at `07d7aab`; they will drift.
- Claims about what a learner *sees* are source-derived. No Obsidian window or Android
  emulator was used in this pass, so contrast, target sizes and real keyboard traversal
  are unmeasured here.
- `practice-view.js` is 3,640 lines; the inventory covers its user-visible surface, not
  every helper (e.g. parameterized variants, AI panels, CT/MRI-style figure
  decoration) — those are named where they change what the learner sees.
