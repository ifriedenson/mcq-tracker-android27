# MCQ Tracker Android — full-clone v1 (local-first, sync-ready)

Scope built per your answers: full clone (Practice + Review + SRS + Dashboard + weak-spots),
Obsidian parity questions, Room local + sync-ready schema, phone light+dark 360dp.

## Obsidian parity (same as your vault)
- One question = one `.md` note. See `app/src/main/assets/samples/q12-photosynthesis.md`.
- Reads: `course, skill, domain, difficulty, question_type` (+ `tf/sata` aliases),
  `choices, answer, stimulus_id`, `## Stimulus`, `## Answer` (`Correct Answer: B` fallback).
- `stimulus_id` borrows passage from another note with same id (resolved at query time).
- SRS: correct → 1-3-7-21-60d; guessing (confidence 1) → 2d; miss → tomorrow.
- Logic lives in pure-Kotlin `domain/SrsLadder.kt` + `parser/ObsidianParser.kt` (unit-tested).

## Storage (local + later sync)
- Room: `questions` + `attempts`. `QuestionEntity` carries `updatedAt` + `origin` for future sync;
  tracking fields mirror Obsidian (`attempts, streak, next_review, history, flagged, study_status`).

## Run it (Android Studio)
1. Open this repo in Android Studio (Hedgehog+).
2. Let Gradle sync (`settings.gradle.kts`, `app/build.gradle.kts`: minSdk 26, target/compile 34).
3. Run `app` on a phone emulator (360dp) — toggle system dark mode to check `#BEC2FF/#131318`.
4. Run unit tests: `app/src/test/.../SrsLadderTest.kt` (ladder, miss, guessing, grading).

## Build & run from the CLI
Requires JDK 17, Gradle 8.7+, Android SDK 34 (`platforms;android-34`, `build-tools;34.0.0`).
Point the env at them (`ANDROID_HOME`, `JAVA_HOME`) instead of writing `local.properties`:

```bash
. tools/gradle-env.sh          # exports JAVA_HOME / ANDROID_HOME / GRADLE_USER_HOME
. tools/gradle-env.sh && gradle :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.mcq_tracker/.MainActivity
```

## Verified on this VM (2026-11-29)
- `gradle :app:assembleDebug` → BUILD SUCCESSFUL, `app/build/outputs/apk/debug/app-debug.apk` (16 MB).
- `gradle :app:testDebugUnitTest` → 4/4 pass: `ladderAdvances`, `missReturnsTomorrow`,
  `guessingReturnsIn2Days`, `gradingIsCaseInsensitive`.
- Emulator `mcq34` (Pixel 6, API 34 x86_64, KVM): app installed, launched, `Displayed … +5s627ms`,
  no crash in `logcat -b crash`; Today / Practice / Dashboard all render
  (`artifacts/emulator-{today,practice,dashboard}.png`).
- Toolchain lives at `$HOME/toolchain` (JDK, Gradle, SDK, plus X11/Qt `.deb`s extracted into
  `$HOME/toolchain/sysroot` because the container ships no libX11).

## Verify without Studio (static)
`python3 tools/verify.py` — ALL PASS covers: all app files exist, Kotlin brace/package
sanity, Obsidian frontmatter/answer/stimulus parity, SRS ladder/miss/guessing parity,
preview token parity + HTTP 200. No JVM needed.
