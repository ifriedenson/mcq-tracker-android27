# Accessibility audit

Row #63 of `docs/parity-plan.md`. The plugin's rules live in `a11y.js` and
`docs/ui-conventions.md`; this app had content descriptions and a 48 dp token but had never been
audited. This file records what was checked, what was changed and what is still unchecked.

The rules used here, in the plugin's words reduced to one line each:

1. **Label.** Every icon-only or unlabelled clickable is spoken. A decorative icon says `null`.
2. **Focus.** A dialog or sheet takes focus when it opens and gives it back when it closes.
3. **Motion.** Nothing that matters moves when the phone is set to remove animations.
4. **Target size.** Every touch target is at least 48 dp (`McqSpacing.touchMin`).

## Where each rule holds

| Rule | Where it holds now | Evidence |
| --- | --- | --- |
| Label | Every `IconButton` in the screens carries a `contentDescription` from the table. | `TodayScreen.kt:180`, `PracticeScreen.kt:560`, `:567`, `:575` |
| Focus | Every dialog is a Material3 `AlertDialog` or `Dialog`: 18 of them across `DataScreen`, `ExamScreen`, `FilterScreen`, `ImportScreen`, `PracticeScreen`, `TodayScreen`. Compose gives each its own window, moves focus into it and returns it to the trigger. The only menus are Material3 `DropdownMenu`s (`ExamScreen.kt:964`, `PracticeScreen.kt:781`), which do the same. | no `Popup` and no custom dialog surface exists in `ui/` |
| Motion | `ui/` contains no `AnimatedVisibility`, no `animate*` call and no `Transition`. The only motion is Material's own ripples and indeterminate progress bars, and Compose scales those with the platform animator setting. `A11yRulesTest.everyAnimatedScreenNamesTheSystemMotionFlag` fails the build when a screen adds an animation without naming the flag. | `grep` over `app/src/main/java/com/mcq_tracker/ui` |
| Target size | `McqSpacing.touchMin = 48.dp` is used on every button and clickable row that needed it. A test pins the value. | `Spacing.kt`, `A11yRulesTest.theTouchTargetTokenIsStill48Dp` |

## What did not hold, and what changed

| Where | Problem | Change |
| --- | --- | --- |
| `ui/components/Controls.kt` | `ConfidenceRow` had the English question "How sure are you?" built into the component, so a Spanish screen showed English and no caller could change it. | The component takes `title: String`. `PracticeScreen.kt:817` passes `stringResource(R.string.exam_how_sure)`, so both languages come from the table. |
| `ui/screens/ReviewCalendarScreen.kt` | A calendar day was a 56 dp clickable `Box` with no spoken name and no button role; a screen reader read only the bare day number. | The cell now has `semantics { contentDescription = …, role = Role.Button }` with `a11y_day_reviews` ("%1$s · %2$d reviews"), so the date and its review count are spoken. The 56 dp height already met the target rule. |
| `ui/screens/StudyStatsScreen.kt` | A heatmap day is a 14 dp clickable square with no label. The size is by design, and Compose already widens a clickable's touch area to 48 dp without changing the drawing, so the size rule holds; the missing spoken label did not. | The square stays 14 dp and no layout modifier was added, because forcing a 48 dp box would spread the grid. It now carries `a11y_day_reviews` and `Role.Button`. |
| `ui/screens/ExamScreen.kt` | The CBT review row was a clickable `Row` with no role, so it was announced as text rather than a control. | The row keeps its `heightIn(min = touchMin)` and gains `semantics { role = Role.Button }`. |

New label: `a11y_day_reviews`, English `%1$s · %2$d reviews`, Spanish `%1$s · %2$d repasos`.
It is the only new string, and `A11yRulesTest` keeps the two languages in step.

## Still open

- **Overlapping heatmap targets.** Compose widens each 14 dp square to a 48 dp touch area, so
  neighbouring targets overlap. Hit testing picks the nearest, which is the intended square in a grid
  this dense, but a device pass should confirm that a tap on the edge of a week still selects the
  right day. If it does not, the honest fix is a wider cell in a scrollable row, which is a layout
  change and is not made here because no device was available to check it.
- **Screens not audited this batch.** `SettingsScreen.kt` and `StudyScreen.kt` belong to another
  batch this turn, and the Reference sections (geometry, graphs, matrices) were read for labels but
  not for focus. `StudyToolsScreen.kt` gained new controls in the same batch and was checked only
  for the label rule.
- **Colour and contrast** are not covered: that needs a screenshot or a device pass, and the theme
  is Material3's default palette.
- **No TalkBack run and no device pass.** Everything above is read from the source and from tests.
  The real proof is one pass with TalkBack on a phone, which stays on
  `docs/known-unverified.md` until it happens.
