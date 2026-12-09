# MCQ Tracker for Android

A local-first Android port of the [mcq-tracker Obsidian plugin](https://github.com/ifriedenson/mcq-tracker).
The plugin is the specification: questions and cards use its note format, grading, spaced-review
ladders and four schedulers, and everything runs offline with no account and no AI provider on the
core path.

**Version:** 0.42.0 (versionCode 42).

## Build and test

The whole toolchain lives in `$HOME/toolchain` (JDK 17, Gradle 8.7, Android SDK 34):

```bash
export JAVA_HOME=$HOME/toolchain/jdk
export ANDROID_HOME=$HOME/toolchain/android-sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
export GRADLE_USER_HOME=$HOME/.gradle
./gradlew test          # 660 unit tests
./gradlew assembleDebug # app/build/outputs/apk/debug/app-debug.apk
```

## Where things are

- [`docs/ANDROID-APP.md`](docs/ANDROID-APP.md) — architecture, screens, schema history, what is
  verified and what is not.
- [`docs/parity-gaps.md`](docs/parity-gaps.md) — every surface compared with the plugin, worst
  first, with what is closed and why.
- [`docs/device-pass.md`](docs/device-pass.md) — the first emulator pass: what was walked, what
  passed, what broke and what was fixed.

Spanish is partly translated. Navigation, every screen title, the Data screen, the Settings screen,
the Practice tools sheet, the Today screen and the Practice screen read their text from
`app/src/main/res/values/strings.xml`, and `values-es/strings.xml` holds a complete Spanish version
of those 1204 keys. The other screens still hold English text in Kotlin.
`StringResourceParityTest` fails the build when a key or a format argument is missing from the
Spanish file. Notes, schedules and settings stay canonical English.
