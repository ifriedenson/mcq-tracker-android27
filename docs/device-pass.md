# Device pass — first run of the Android build on an emulator

**Date:** 2026-12-08 · **Build:** 0.42.0 (versionCode 42) · **APK:** `app-debug.apk`,
20,664,755 bytes (19.7 MB)

## What it ran on

| Piece | Value |
| --- | --- |
| Emulator | Android emulator 37.3.10.0 (build 16970787), no Xvfb |
| System image | `system-images;android-30;default;x86_64` (Android 11, smallest installed image) |
| Screen | 1080 × 1920 at 480 dpi = **360 dp × 640 dp** (`hw.lcd.width=1080`, `height=1920`, `density=480`) |
| Launch flags | `-no-window -no-snapshot -no-audio -no-boot-anim -gpu swiftshader_indirect -no-metrics` |
| Boot time | 31–36 s to `sys.boot_completed` |
| Installation | `adb install -r app-debug.apk` → `Success`, launched with `am start -n com.mcq_tracker/.MainActivity` |

`-no-window` is why Xvfb was not needed: the emulator never opens a window. The host libraries the
emulator needs (libX11/libX11-xcb, libpulse0 + libpulsecommon, libdbus-1-3, libpng16-16t64, libXext,
libXi, libdrm2, NSS/NSPR, libxkbfile1, libsndfile1, FLAC/mpg123/vorbis/opus/ogg, libasyncns,
libxcb-glx/present/dri3/sync/xfixes, libxshmfence) were extracted from Ubuntu debs into
`$HOME/toolchain/sysroot` and put on `LD_LIBRARY_PATH`, because this VM has no sudo and therefore no
`apt`.

## Screens walked

Every screenshot below is a real `adb exec-out screencap -p` of the running app in
[`docs/screenshots/`](screenshots/).

| Screen | What was done | Result | Fix |
| --- | --- | --- | --- |
| First-run welcome | Fresh install, launched, scrolled the three-step card | **Pass** — renders at 360 dp, "Try the example question" present | — |
| Onboarding step 2 | Tapped "Try the example question", read the follow-up card | **Pass** | — |
| Practice — question | Opened practice, read the stem, four choices, confidence row, timer | **Pass** — "Multiple choice · Plugin setup · easy", 1/1, timer running | — |
| Practice — answering | Selected A, tapped "Probably Right" | **Pass** — Submit becomes enabled only with an answer and a confidence | — |
| Practice — graded | Submitted; scrolled to read the feedback | **Pass after scroll** — "Correct", "Your answer · correct", the explanation and "Next review 2026-12-09" are all there | **Fixed:** the feedback card rendered below the fold behind the fixed Finish button. Grading now auto-scrolls the question pane to the feedback (screenshot 05) |
| Practice — summary | Tapped Finish | **Pass** — "Session complete · 1 answered · 1 correct · 100% accuracy", Done and Start another session | — |
| Today | Bottom nav → Today | **Pass** — date, `0 due · 0 new · 1 question`, Hidden items, Focus card, Flashcards card | — |
| Bottom navigation | Looked at all five tabs at 360 dp | **Fail → fixed** — "Reference" wrapped to two lines ("Referenc/e") | Labels are single-line `labelSmall` now; all five fit (screenshot 16) |
| Study | Bottom nav → Study | **Pass** — Study workspace with the eleven local sections | — |
| Stats | Bottom nav → Stats | **Pass** — 100% accuracy, 1 attempt, 0 due, readiness, and the Insights/Assignments/Flashcards/Agent entries | — |
| Reference | Bottom nav → Reference | **Pass** — Formulas/Structures/Unit converter/Calculator, search, 84 formulas | — |
| Settings | Today → gear | **Pass** — reads the plugin's canonical English defaults: `1, 3, 7, 21, 60`, `Guessing, Probably Right, Confident`, no due cap, 60-minute goal, daily quiz 5 | — |
| Data screen | Settings → "Data and study bundles" | **Fail → fixed** — this screen (and with it study-bundle export **and** import) had **no reachable entry point at all**; the only route to it came from a dashboard screen nothing navigated to | New button + caption at the bottom of Settings (screenshots 17, 18) |
| Flashcards — empty | Stats → Flashcards & decks | **Pass** — empty state with "Create the first flashcard" | — |
| Card editor | "Create the first flashcard" | **Pass** — Title, Type (Flashcard/Vocabulary), Card style, Front, Back, deck and course | — |
| Card style chips | Looked at the four style chips at 360 dp | **Fail → fixed** — "Image occlusion" wrapped onto three lines and was clipped | The chip row is a `FlowRow` now, so it wraps as a whole chip instead of inside a label (screenshot 15) |
| Image occlusion editor | Chose "Image occlusion", scrolled to Diagram, tapped "Pick a local image" | **Partial** — the editor, the "Image path or URL" field and the "no image path" hint all render; the picker opens | Picker limitation below |
| Study bundle export | Data → "Export study bundle" → SAVE to Downloads | **Pass** — writes `mcq-study-bundle-2026-12-08.zip`; pulled it back and checked: `manifest.json` (`schema 1`, `plugin mcq-tracker`, `plugin_version 0.42.0`, counts, note paths), `README.md`, `questions/Questions/Getting started example.md` | — |
| Study bundle import | Data → "Import a study bundle" → picked the plugin-format ZIP | **Blocked** — the system picker opens on Downloads and lists both ZIPs, but its file rows do not respond to taps (`input tap`, `motionevent`, long-press, double-tap) while its own buttons, chips and drawer do | Not an app defect that can be fixed here; see below |
| FRQ review | Today → FRQ review → "New AP free-response note" | **Fail → fixed (entry)**, **Partial (save)** — the card did not exist at all when no prompt existed, so the screen was unreachable; now the card offers the first prompt (screenshot 20). The new-prompt form renders Title/Course/Prompt/Stimulus/Rubric/Sample answer and a live "0 criteria · 0 points" counter (screenshots 21, 22) | Card added; rubric entry could not be typed by `adb input text` |
| Interleaved mixed review | — | **Not reached** — it is offered only when a due question and a due card both exist; this fresh profile had one question scheduled for tomorrow and no cards | — |

## Findings in detail

1. **The Data screen was unreachable.** `composable("data")` had exactly one caller, the Dashboard
   screen's `onData`, and nothing in the app navigated to `dashboard`. On a fresh install the
   study-bundle export and import — the plugin interop feature — could not be opened at all.
   Fixed by adding "Data and study bundles" to Settings, which is where the plugin keeps its data
   commands, and verifying the export end to end from there.
2. **Two 360 dp label overflows.** `Image occlusion` in the card-style chip row and `Reference` in
   the bottom bar both wrapped inside their own label. Fixed with a `FlowRow` for the chips and a
   single-line `labelSmall` label in `NavigationBarItem`.
3. **Graded feedback was hidden behind the fixed footer.** The verdict, the explanation and the next
   review date rendered under the scroll viewport, so a reader saw "Correct" clipped by the Finish
   button. Grading now scrolls the pane to the feedback once, so the result and the explanation are
   visible without hunting.
4. **FRQ had no way in.** The screen and its "New AP free-response note" form were implemented, but
   Today only showed the card when a prompt was already due, and prompts can only come from the local
   store. Without a vault there is no note to scan, so the feature was dead on arrival. Today now
   shows the card with a "New AP free-response note" action when the store is empty.
5. **Emulator-only limitations, recorded rather than papered over.**
   - The system file picker (`com.android.documentsui`) lists the bundles but does not act on taps on
     file rows; its toolbar buttons, filter chips and roots drawer do respond. The same picker was
     used successfully for *saving* the export (the SAVE flow), so the block is specific to opening a
     document in this image. The ZIP parser, restore planner and applier remain covered by unit
     tests; the import was **not** completed on device.
   - `adb shell input text` cannot type the rubric marker `- [points]` (it types `--` and stops), so
     the FRQ form kept reporting "0 criteria · 0 points" and rejected the save. `FrqTest` covers
     scoring, the rating bands and the review-interval ladder.
   - No assertion is made about GPU rendering quality: `swiftshader_indirect` logged
     "Failed to create EGL fence sync" / "invalid GLESv2 context version" at boot. Everything drawn
     in the screenshots is the app's Compose output; no crash or visual corruption was observed.

## What this pass does not cover

Each item below, with the one manual step that would prove it, is tracked in
[`known-unverified.md`](known-unverified.md).

- Rotation, process death, dark theme and font-scale changes.
- System notifications: the permission request, channel delivery, the daily reminder and the
  boot/time-change re-arm.
- The Agent send path (no provider is configured, by design).
- Long forms with the software keyboard beyond the FRQ form and the card editor.
- Grading an FRQ attempt and completing a study-bundle import on device (see above).
- Mixed review, which needs a due question and a due card at the same time.
