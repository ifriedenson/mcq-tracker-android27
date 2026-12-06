# Audit — Reference and Insights (plugin 1.307.45)

Read-only. Source: `reference/mcq-tracker-plugin` @ `07d7aab`. Every line cite is `file:line`.
Android baseline: `app/src/main/java/com/mcq_tracker/` — no Reference screen exists; the only
analysis surface is `ui/screens/DashboardScreen.kt` (hardcoded `Grades 82% · Health ok · Due 14 ·
Readiness 68%`, two hardcoded weak-spot rows, no heatmap, no tabs, no data source).
`domain/WeakSpots.kt` exists but returns `avgSec = 60.0` as a placeholder and is not called by any screen.

Portability key: **P** = pure computation, portable to Kotlin as-is · **R** = needs Compose Canvas /
renderer work · **O** = Obsidian-specific (vault files, settings JSON, leaf/workspace, external links).

---

## 1. Reference

Module is off by default (`reference-settings.js:37-44`, `settings.reference.enabled`), gated at
`reference-view.js:370-380`. During a timed test the whole panel and the calculator can be hidden
(`reference-settings.js:47-60`; `reference-view.js:467-478`).

Entry: one view with a 14-item `<select>` picker for narrow panes plus a scrollable button strip;
body is a persistent div repainted per section (`reference-view.js:391-460`). Sections:
`formulas, structures, units, calculator, matrix, graph, geometry, threeD, fields, elements,
constants, sheets, ap, resources` (`reference-view.js:393-409`), dispatch `445-460`.
140 class methods incl. mix-ins: `Object.assign(ReferenceView.prototype, geometryPanel, graph3dPanel,
vectorPanel)` (`reference-view.js:3685`).

| Section | What it is (cite) | Computation that must be ported | Kind | Android gap |
|---|---|---|---|---|
| Formulas | Search + subject chips + formula cards (`renderFormulas` 3022, `renderFormulaList` 3055) | 84 formulas, 5 subjects (`reference-data.js:21-27,29`); `searchFormulas` 848 over `normalizeText` 840 | P + list UI | Entire section missing |
| Structures | SMILES box → SVG drawing, 5 example chips (`renderStructures` 2980) | `renderSmilesSvg` (`smiles.js`, 346 lines): tokenizer, bracket atoms/charge/H count, bond orders, branches, ring labels, disconnected fragments; refuses unsupported input | R | Missing; needs Compose Canvas or SVG path renderer |
| Unit converter | Category chips, amount, From/To selects, live result (`renderUnits` 3076) | 10 categories (`reference-data.js:651`): length 8, mass 6, volume 10, temperature 3, time 5, speed 4, energy 6, pressure 7, angle 4, data 7 units; `convertUnit` 812 + temperature Kelvin bridge 794-810; `formatReferenceNumber` 829 | P | Missing |
| Calculator | Basic/Scientific toggle, complex checkbox, expression field, live result + error (`renderCalculator` 463) | Restricted arithmetic evaluator (`calculator.js`, 123 lines; no `eval`), complex extension (`complex.js`), mode persisted in settings | P | Missing |
| Matrix | A and B editable grids (UI max 6×6), row/col +/-, scalar, 15 operations, `<pre>` result (`renderMatrix` 586) | `matrix.js`: add/sub/mul/scalar/transpose/det/inverse/rref/rank/solve `A x = b` using first column of B; tolerance 1e-10; core max 8×8 | P | Missing |
| Graph | Expression rows (Desmos-like), sliders, style, folders, history undo/redo, zoom/pan/lock, polar grid, complex mode, points of interest, keypad, examples, data table + regressions, export (`renderGraph` 835; rows 900-1520; image 1978; data/statistics 1600-1700) | `reference-graph.js` 1910 lines: explicit/implicit/polar/parametric/point/list/inequality/piecewise parsing, `{…}` domain restrictions, `~` regression with R², sliders; `graph-table.js` 448 (columns, computed expression columns, `regressionPair` 376); `statistics.js` `statisticsReport`; `calculus.js` `parseScalar/numericDerivative/definiteIntegral/summation/productOver`; `graph-history.js`, `graph-folders.js`, `graph-export.js`, `graph-image.js`, `graph-print.js`, `graph-accessibility.js` (text summary for AT) | R + large P core | Missing; this is the single biggest port in the plugin (~3.5k lines of parser/plotter) |
| Geometry | Point form, object form (segment/line/ray/circle/polygon/midpoint/intersection/parallel/perpendicular/perp-bisector/angle-bisector/circumcircle/transform), object list with measurements and delete (`renderGeometry` 751; mix-in `geometry-panel.js`; `Object.assign` 3685) | `geometry.js` 615: model ops 18-210, intersections 216-268, resolve/lazy 269-350, measurements 351-428 (distance, midpoint, slope, polygon area/perimeter, angle), 200-object cap | P + R | Missing |
| 3D | Explicit `z=f(x,y)` or implicit surface, bounds, camera orbit, LOD, points, parametric curves, audio trace, save image, print, persisted state (`graph-3d-panel.js:188` `renderThreeD`, exports 464-480; state init `reference-view.js:220-248`) | `graph-3d.js` 23 exports (surface sampling, camera, lod, curves, audio trace hooks) | R | Missing |
| Vector field | P/Q expressions, grid, quiver, streamlines, settings (`vector-panel.js:98` `renderVectorField`; exports 165-173) | `vector-field.js` 255: `compileField` 60, `sampleField` 77, `quiverArrows` 110, RK4 integrator 133, `buildStreamlines` 144 (16 seeds, 160 steps), 25×25 grid cap, magnitude summary 175 | R + P | Missing |
| Periodic table | Category grid + element detail (`renderPeriodic` 2903, `renderElementGrid` 2928, `renderElementDetail` 2961) | 118 elements (`reference-elements.js`), `categoryLabel`, `searchElements` | P + list UI | Missing |
| Constants | Search + rows of symbol / name / `value unit` (`renderConstants` 3147) | 20 constants (`reference-data.js:628`), `searchConstants` 859 | P | Missing |
| Sheets | Sub-tabs: unit circle, trig identities, codon table (searchable), Punnett square (`renderSheets` 3367; 3392/3408/3420/3456) | Static tables + `punnettSquare` (2×2 genotypes, counts, ratio, dominant/recessive) and codon lookup accepting DNA T; `reference-sheets.js` 212 lines; `stem-diagrams.js` 687 | P | Missing |
| AP score | Exam select, per-section/part score inputs, editable cut scores, live estimate + ±4 range, "what do I need for a N", reset cutoffs, saved-exam history list (`renderApScore` 3559, `renderApResult` 3640, history 3218) | `ap-score.js`: 6 profiles (Biology, Calc AB, English Lang, US History, Calc BC, Statistics), 2027 weights/part maxima; default cutoffs `{5:75,4:62,3:50,2:38}` (:10); `normalizeCutoffs` rejects non-monotonic curves; `calculateApScore` weighted composite 0-100; `estimateScore`; `requiredForTarget` solves `(cut − subtotal)/weight` per section | P + UI; save is **O** (writes a vault note) | Missing |
| AP resources | Course select, official links, per-course released FRQ / rubric / format / dates (`renderApResources` 3501) | `ap-resources.js` / `ap-exam-resources.js` / `ap-resource-notes.js` index of external links | O (intent) + static data | Missing |
| Settings (Reference) | Two tabs Tools/About; toggles enable, hide-during-tests, calculator, hide-calc-during-tests; default subject; open buttons; bundled-content counts (`reference-settings.js:13-16, 26-131`) | Settings model only | P (DataStore) | Missing |
| Practice mini-reference | Practice tools drawer "Reference" panel with SAT math sheet groups (`practice-view.js:2589-2605`, `practiceTools.SAT_REFERENCE_SHEET`) | Static grouped name/formula list | P | Missing (but belongs to Practice audit, not this screen) |

Bundled content totals (from module): **84 formulas · 20 constants · 10 unit categories · 118 elements · 5 subjects · 6 AP profiles · 4 AP resource courses.**

Non-obvious behaviours worth porting rather than simplifying: chemistry subject shows the AP Chem
2025 equation-sheet provenance note (3022-3053); geometry measurements are lazy-resolved objects, not
stored numbers; graph has a text accessibility summary (`graph-accessibility.js`) and a print path;
matrix/graph/3D/vector/matrix state persists in settings, so it survives view close/reopen.

---

## 2. Insights

`insights-view.js` 1088 lines; five tabs, selected by `this.tab` (`paint` 174-224):
`overview, progress, weak, concepts, errors` (`:186-196`). Re-renders are debounced 600 ms (`later()`),
scroll position and focus are restored (`render` 155-173).

### 2.1 Overview (`renderOverview` 226-416, data from `buildDashboard` `analytics.js:244-317`)

| Block | Content | Cite |
|---|---|---|
| At a glance (5 tiles) | **Grades** (practice grade letter + accuracy, else top-3 weighted gradebook letters), **Course health** `good/total` + watch/at-risk, **FSRS depth** (memory-now % + cards with stability), **Due load** (7-day forward total, cards due now, scheduled days), **Readiness** (`study plan`) | 274-330 |
| Courses to watch | non-good course rows, up to 3 warning lines each | 331-368 |
| Study activity tiles | Attempts, Accuracy (questions vs FRQ), Study today + streak, Cards due, Memory now, Due next 7 days, Assignments (open/due today/overdue), Logged skips | 336-357 |
| Grade snapshot | `renderGrade` → `buildGradeSnapshot` | 358 |
| Study heatmap | 12 Monday-first weeks, 5 levels, future days dimmed, legend | 359-383 |
| Calibration + retention | `renderCalibration`, `renderRetention` | 385-386 |
| Breakdown chips | Skill / Domain / Difficulty, bars, per-row "Practice" | 388-400 |
| Logged skips | skipped rows by facet | 401 |
| Study time by course | minutes bars | 403-418 |
| Next exam | days away, course, readiness, due/fresh/cards, topics mastered, "Start 10 min" | 419-425 |
| Empty state | explains what fills the dashboard, offers practice/review/log-time | 418-456 |

### 2.2 Progress (`renderProgress` 457-691, `buildProgress` `progress.js`)

- Goal hero: minutes today vs daily goal, remaining, streak, 7-day minutes, sessions today, log/start-25 actions (`472-505`).
- This week tiles with deltas vs last week: accuracy (pts), attempts, study minutes, mastery (`510-540`); `buildMomentum` `progress.js:298-311`.
- Question mastery: scope picker (course, from registry + note `course` values, `masteryScopes` 214), window chips All/7/30 (`MASTERY_WINDOWS` `progress.js:27`), 5-band stacked bar + legend with per-band Practice, trend text vs previous window (`buildMastery` 131-169, `buildMasteryTrend` 171-191, `masteryTrendText` 192).
- Bands: `untried | weak <60% | developing 60–79% | strong 80–99% | mastered =100% AND FSRS recall ≥90%` (`masteryBandOf` `progress.js:120-129`). Band counts include hidden/suspended/excluded; band practice starts only studyable questions (`MASTERY_POOL_NOTE` `progress.js:30`).
- Adaptive focus: the selector's ranked facets with attempts, skipped, pace vs target, effective credit-weighted accuracy, per-row Practice (`renderAdaptiveFocus` 692-731; `mastery-picker.js`).
- Range chips 4/8/12 weeks + heatmap (`546-563`).
- Course progress rows: attempts or untried notes, minutes, accuracy meter, Practice (`565-600`; `buildCourses` `progress.js:313-347`).
- FRQ practice: saved attempts, average %, per-course bands (`602-628`).
- Next up: weakest skill + attempts, `due/fresh/hidden/dueCards`, Review due / Practice new / Flashcards (`630-660`).
- Privacy line (`663`).

### 2.3 Weak spots (`renderWeak` 733-805)

- Overall line: attempts, seen/notes, accuracy, average seconds/question (`stats.overallStats` `stats.js:62`).
- Weekly accuracy chart, 8 weeks, suppressed unless ≥2 active weeks (`renderWeekly` 993-1040; `weeklyAccuracy` `stats.js:197-220`).
- Weakest-skill primary button; caveat text when attempts < `WEAK_MIN_ATTEMPTS = 5` (`stats.js:8`, `weakestRow` 54).
- Per-facet rows (skill default) with attempts, accuracy, avg time, practice link; uses `computeStats(questions, field)` with credit summary (`stats.js:18-52,108`).
- FRQ criteria to review (missed rubric criteria from saved FRQ attempts) — shown even when no questions exist (`renderFrqWeak` 1000-1040 area).

### 2.4 Concepts (`renderConcepts` 950-992 + knowledge record 806-949)

- **Knowledge record**: off by default; build/rebuild writes a local JSON index of note headings/terms; KPIs Notes/Concepts/Known/Due; missing-source count; coverage by note (banded meters); misconceptions (open/fixed, miss count, notes, concepts); concepts to revisit (`knowledgeRecord.js`, `knowledge-store.js`). Copy learner digest.
- **Concept mastery**: one row per `source_note`, weakest first; questions, attempts, accuracy meter; bands weak <60 / developing <80 / strong (`concept-mastery.js:9-21,35-71`). Untried sorted last.
- Note links open the vault file — **O**.

### 2.5 Error log (`renderErrors` 1042-1087)

- Groups questions whose **latest** attempt was a miss, by the reason recorded (`stats.errorLog` `stats.js:129-156`).
- Header: "N still missed · M in all"; per-note rows with id, skill, difficulty, date attempted; "Show all"; "Practice these (N)"; "Practice all missed".
- "Export due review sheet" command hook (`exportReviewSheet`).

### 2.6 Embeds (`analytics-embed.js`, 383 lines)

`mcq-dashboard` markdown block container: `metric:` one of
`overview, stats, mastery, heatmap, calibration, retention, weak, skips, grades, courses, exam`
(+ aliases, `:7-36`), `weeks: 1-26`, `course:`, `masterydays: 0-365`, `field: skill|domain|difficulty`,
`title:` (`parseDashboardBlock` 39-68). Same builders as the view. **O** as an embed, **P** as a renderer.

---

## 3. Shared computation inventory (must match exactly)

| Metric | Rule | Cite |
|---|---|---|
| Credit accuracy | per-history-entry credit; `creditSummary(fm)` → attempts/correct/credit; accuracy = credit/attempts | `stats.js:108-127` |
| overallStats | attempts, seen, notes, accuracy, skipped, avgSeconds | `stats.js:62-79` |
| computeStats(field) | group by facet; attempts, correct, credit, skipped, avg seconds; sort weakest first | `stats.js:18-52` |
| weakestRow | lowest accuracy, min attempts optional | `stats.js:54-60` |
| weak skill (plan) | lowest accuracy, prefers ≥2 attempts, tie → more attempts | `study-plan.js:42-59` |
| grade letter | A ≥90, B ≥80, C ≥70, D ≥60, else F | `analytics.js:33-41` |
| calibration | buckets confidence 1-3, explicit 0 = unrated, blank (timed test) ignored; credit accuracy | `analytics.js:63-89` |
| retention trend | **repeat attempts only** (index ≥1 per question), weekly buckets, credit accuracy | `analytics.js:91-128` |
| heatmap | N Monday-first weeks ending this week; level 0 none, 1 base, 2 >15 min or ≥5 attempts, 3 >30 or ≥10, 4 >60 or ≥20; `future` flag | `analytics.js:149-201` |
| forward load | studyable items with `next_review` in [today, today+N), count per day, total | `analytics.js:225-243` |
| knowledge summary | question credit + FRQ credit merged into one accuracy | `analytics.js:202-217` |
| readiness | `round(100*(0.5*accuracy + 0.32*coverage + 0.18*(1 − due/total)) − (daysLeft<=2 ? 4 : 0))`, clamped 0-100; 0 when no questions | `study-plan.js:85-98` |
| due question | `attempts > 0 && next_review <= today` | `study-plan.js:30-32` |
| cram pool score | missed +50, due +30, unseen +15, flagged +10, `round((1−accuracy)*20)`; skip future >30d unless missed/flagged; cap 200 | `study-plan.js:99-123` |
| topic coverage | mastered skills / declared topics, cap 500, pct ≤100 | `study-plan.js:63-83` |
| mastery band | see 2.2; windowed accuracy uses dated history rows only within [today−(d−1), today] | `progress.js:70-129` |
| FSRS memory | retrievability = forgetting curve(elapsed, stability); only if `scheduler == fsrs` and stability > 0 | `progress.js:96-118` |
| momentum | current vs previous week: accuracy delta in points, attempts delta, minutes delta | `progress.js:298-311` |
| course health | per course: no grades → warn; no lectures/absences → warn; attendance below threshold (with min sessions) → warn; overdue open tasks → warn; exam within window → warn; 0 warns good, 1 watch, ≥2 at-risk | `course-health.js:76-155` |
| concept band | <60 weak, <80 developing, else strong; no attempts untried, sorted last | `concept-mastery.js:15-21,35-71` |
| study-stats maturity | interval <1d learning, <21d young, else mature | `study-stats.js:52-57` |
| true retention | correct/attempts per maturity bucket from replayed reviews | `study-stats.js:173-192` |
| distributions | edge buckets, median (even → mean of middle two), min/max | `study-stats.js:226-252` |
| timing | slow = seconds > 1.5× `target_seconds`; fast = ≤0.75×; untargeted counted separately | `study-stats.js:254-292` |
| leeches | lapses ≥ threshold (default 5) | `study-stats.js:35,396-410` |
| AP composite | Σ(section percent × weight); estimate from cutoffs; range at ±4 | `ap-score.js`, `calculateApScore` |

---

## 4. Android equivalence, group by group

| Plugin group | Android today | Needs for equivalence | Portable core | UI-specific work |
|---|---|---|---|---|
| Reference shell | absent | New route + section picker/strip + per-section state (default subject, last section), enable/hide-during-test settings | — | Compose scaffold, settings (DataStore) |
| Formulas/Constants/Elements/Sheets | absent | Bundle 84 formulas, 20 constants, 118 elements, 4 sheets as app assets; search normalisation | Full | List/detail UI, tables |
| Unit converter | absent | 10 categories + conversion + formatting | Full | Selects + live result |
| Calculator | absent | Evaluator + complex mode | Full | Keypad/field, error display |
| Matrix | absent | 15 ops + formatting/errors | Full | Editable grid (6×6) |
| Graph | absent | Parser (explicit/implicit/polar/parametric/lists/inequalities/piecewise/regressions), table + stats + calculus, history | Large but pure | Canvas plotter, sliders, keypad, accessibility text |
| Geometry | absent | Construction model + intersections + measurements | Full | Canvas + object list |
| 3D / Vector field | absent | Surface/camera/LOD; field sampling/RK4 streamlines | Mostly pure | Canvas renderer |
| SMILES structures | absent | Tokenizer + layout + bond rendering | Parser pure | Draw paths |
| AP score | absent | 6 profiles + composite + reverse target + cutoff validation | Full | Forms; history = Room instead of a note |
| AP resources | absent | Static link index | — | Custom Tabs; needs INTERNET only for links |
| Insights shell/tabs | hardcoded single dashboard | 5 tabs, debounced recompute, restored scroll/focus, empty states | — | Compose tab scaffold |
| Overview | 3 hardcoded tiles + 2 hardcoded weak rows, no heatmap | All tiles above, watch list, heatmap 12 weeks, calibration, retention, breakdown, course time, next exam | Full (analytics.js + study-plan.js) | Tile/heatmap composables |
| Progress | absent | Goal ring, week deltas, mastery bands + trend + scope/window, adaptive focus, heatmap, courses, FRQ, next-up | Full (progress.js + mastery-picker.js) | Ring/stacked bar/meters |
| Weak spots | `WeakSpots.kt` unused, avgSec faked | Overall line, 8-week chart, weakest skill w/ min-attempts caveat, facet rows, FRQ criteria | Full (stats.js) | Rows + mini chart |
| Concepts | absent | Concept mastery by `source_note`; Knowledge record is a separate indexer (headings/terms → JSON) and is optional | Mastery full; record is an indexer | Note-source navigation → question list, not file open |
| Error log | `AttemptEntity.errorType` exists, never aggregated | Group by latest error type, still-missed vs all, practice-this-group | Full (stats.js:129) | Group list |
| Study statistics | absent | Button mix, durability, heatmap w/ day detail, decks, retention by maturity, memory now, distributions, weekday, days, leeches | Full (study-stats.js) | Charts/tables |
| Embeds | n/a | Skip unless wanted: no markdown container on Android; the same composables can back a dashboard widget | — | Not required for parity of views |

Cross-cutting porting notes:

1. Dates: all windows are local-date, Monday-first. Use `java.time.LocalDate` + explicit `DayOfWeek.MONDAY` maths; do not rely on `Calendar`.
2. History: analytics reads per-attempt `history` rows (`when`, `result`, `conf`, `seconds`, `score`) — Android already stores `historyJson`, but `AttemptEntity` (createdAt/picked/correct/confidence/elapsedSec/errorType) is the better source; the analysis layer needs a projection that yields the same fields.
3. Hidden/suspended/excluded questions count in mastery **bands** but never enter a practice pool — keep that split (`MASTERY_POOL_NOTE`).
4. Several surfaces read *cards* and *study log*; without a Cards and Focus-log port, Overview/Progress must degrade to question-only numbers rather than show zeros.
5. Settings persistence: plugin keeps graph/matrix/3D/calculator state in settings JSON; on Android use DataStore (or Room) keyed per section.
6. AP exam save and knowledge-record links are the only vault writes — replace with Room rows / in-app navigation.

Not verified in this audit: rendered pixels, contrast, mobile widths (see the plugin's own
`docs/ui-audit-1.307.36.md` for those); numbers above are read from source, not executed.
