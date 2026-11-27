# Practice / Review / Dashboard → Compose mapping (mcq-tracker → Android)

Source behavior: https://github.com/ifriedenson/mcq-tracker
Tokens: `ui/tokens/` (Color.kt / Type.kt / Spacing.kt / Theme.kt). Preview: `preview/index.html`.

## 1. Practice screen
mcq-tracker: passage left / question+choices+confidence+Submit right. Mobile: Passage/Question tabs, one scroller, safe-area answer bar, More sheet.
Compose:
- `PracticeScreen(question, passage, selected, confidence, onSubmit)` — `Row` (tablet, 560dp max passage) else `TabRow(Passage, Question)` + `LazyColumn` + `BottomBar(Submit 48dp)` + `ModalBottomSheet(More)`.
- Choices: `RadioButton` list, 48dp rows, `labelLarge`. Confidence: 1-5 segmented buttons.
- Timer: `labelSmall` mono, pause icon. State: unanswered → armed → submitted.

## 2. Review screen
mcq-tracker: question+choices with your pick vs correct, explanation show/hide (default per setting), spaced next-review (1-3-7-21-60, miss=tomorrow).
Compose:
- `ReviewScreen` reuses Practice list with `correct=Success green #1B7A3D`, `wrong=Error #B3261E`, explanation `Card(rMedium)` expandable.
- Buttons: `Again/Hard/Good/Easy` map to next-review chip ("in 3d"). Respect reduced-motion (Instant default, Flip optional).

## 3. Dashboard / Weak-spots
mcq-tracker: At-a-glance (grades, health, FSRS depth, 7-day load, readiness) + Courses to watch + heatmap + accuracy/time by skill + Practice weakest button.
Compose:
- `DashboardScreen` — `LazyVerticalGrid` bento: AtAGlanceCard, HeatmapCard (7xN dots), WeakSpotsTable (skill | acc | time | trend | Practice btn), CoursesToWatch.
- No purple gradient, no 3 generic cards. One accent (`LightPrimary #3342CC`), paper surface (`#FBF8F2`), tight display type.

## Anti-slop checks (from installed skills)
- `no-ai-slop`: no Inter-default stack, no pill eyebrow, contrast ≥ 4.5, real passage content, mobile menu/tabs present.
- `visual-redesign`: Sacred (grading, SRS intervals, timers) untouched; only tokens/type/spacing restyled.
- Verify: `python3 -m http.server -d preview` → check 3 screens, light/dark, 360dp + 840dp widths.
