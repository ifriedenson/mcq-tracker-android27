# Known unverified behaviour

Everything here is built, compiles and (where it has logic of its own) is unit-tested, but it was
**not** shown working on the emulator during the first device pass. Each item names the single
manual step that would prove it. The pass itself, with screenshots, is in
[`device-pass.md`](device-pass.md).

Emulator used: Android emulator 37.3.10.0, API 30 x86_64, 1080x1920 at 480 dpi (360 dp), booted
`-no-window -no-snapshot -no-audio -gpu swiftshader_indirect`, APK installed with
`adb install -r app/build/outputs/apk/debug/app-debug.apk`.

## 1. Study-bundle import through the system file picker

**Not shown:** the picker (`com.android.documentsui`) opens on Downloads and lists both
`mcq-study-bundle-*.zip` and the plugin-format bundle, but its file rows ignored every synthetic
tap (`input tap`, `input motionevent`, long-press, double-tap) while its toolbar buttons, filter
chips and roots drawer responded normally. Export through the same picker's SAVE flow did work, and
the written ZIP was pulled back and inspected (schema-1 manifest, README, one question note).

**Manual step that proves it:** on a real device (or an emulator driven by a real mouse), open
**Today → Settings → Data and study bundles → Import a study bundle**, pick any
`mcq-study-bundle-*.zip` from Downloads, and confirm the restore preview appears with
`1 create / 0 identical / 0 conflicts`, then **Apply** and see the question count rise to 2 on the
Data screen.

## 2. FRQ save and grade (typing the rubric)

**Not shown:** `adb shell input text` types `--` and stops when given the rubric marker
`- [points]`, so the form kept reporting `0 criteria · 0 points` and refused to save. The form
itself renders (Title, Course, Prompt, Stimulus, Rubric, Sample answer, live criteria/points
counter). `FrqTest` covers the parsing, scoring, rating bands and the review-interval ladder.

**Manual step that proves it:** **Today → FRQ review → New AP free-response note**, type in the
Rubric field:

```
- [2] Hydrogen bonding: water forms hydrogen bonds between molecules
```

confirm the counter reads `1 criteria · 2 points`, tap **Save prompt**, then open the prompt, write
an answer, mark the criterion missed or earned, save the attempt and check that the next review date
lands 1–3 days out when the criterion is missed.

## 3. Interleaved mixed review

**Not shown:** the session is offered only when a due question **and** a due card exist at the same
time. The fresh profile had one question scheduled for tomorrow and no cards, so the entry never
appeared and the screen was never opened on the device. `MixedReviewTest` covers the weaving,
the 20-item cap and the four grade mappings.

**Manual step that proves it:** answer one question **wrong** and create one flashcard (wrong answers
and new cards come back the same day), return to **Today**, tap **Start mixed review**, and confirm
that question and card items alternate in that order, that grading each one updates its own schedule,
and that the session stops at 20 items.

## 4. Notifications

**Not shown:** the permission request, the notification channel, the daily reminder actually
delivering, and the re-arm after a reboot or a time-zone change were not exercised. Allow-always on
API 30 hides the permission prompt in ways that make automated checking unreliable here.

**Manual step that proves it:** **Today → Settings**, enable **Operating-system notifications** and
accept the permission prompt, set the reminder hour to one minute from now, background the app and
wait — the reminder must appear in the shade; then `adb reboot`, unlock and confirm it still fires on
the following day without reopening the app.

## 5. Rotation

**Not shown:** the pass ran entirely in portrait at 360 dp. Drafts, tab selection and scroll
positions across an orientation change were not exercised, and neither were long forms with the
software keyboard open (the FRQ form and card editor are the two longest that were touched).

**Manual step that proves it:** start a practice session, choose an answer, rotate the device to
landscape and back, and confirm the chosen answer, the confidence choice and the ticked timer survive
— then repeat inside the card editor with text typed in Front and Back.

## 6. Process death

**Not shown:** nothing was killed under the app; `SavedStateHandle` restoration is covered only by a
unit test.

**Manual step that proves it:** with a practice session mid-question and the card editor open with
text typed, run `adb shell am kill com.mcq_tracker` (or enable **Developer options → Don't keep
activities**), then resume from Recents and confirm the session, the question index and the typed
draft are still there.

## 7. Agent send path

**Not shown:** the app ships with no model provider, by design, so no real send was attempted; the
prompt construction, context bounds, retrieval, parsing, review/journal actions and refusal paths are
unit-tested against a fake provider.

**Manual step that proves it:** configure a provider in the Agent settings, open **Stats → Study
agent**, ask a question against a selected context item and confirm a reply arrives, the journal
records it, and the proposal card can be accepted or rejected without touching any question, card or
schedule unless accepted.
