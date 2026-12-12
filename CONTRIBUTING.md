# Contributing to Skull King Score

This page is for people who build, change or release the app. What the app does for players is in the
[README](README.md).

- [Pull requests](#pull-requests)
- [Architecture](#architecture)
- [Build](#build)
- [Checks](#checks)
- [Translations](#translations)
- [Demo data and screenshots](#demo-data-and-screenshots)
- [Continuous integration](#continuous-integration)
- [Releasing](#releasing)

## Pull requests

Fixes, translations and new features are welcome.

- Work on a branch and open the pull request against `main`. Never push to `main` directly: it is what gets released.
- Keep one change per pull request, with a title that says what it changes for the player.
- Run the checks listed in the [pull request template](.github/PULL_REQUEST_TEMPLATE.md) before asking for a review.
  The CI runs them again, plus the instrumented tests.
- A change to a scoring rule needs a test in `core-scoring`.
- A new or changed text needs its translation in every language (see [Translations](#translations)).
- A change to a screen shown in the README needs a new screenshot (see
  [Demo data and screenshots](#demo-data-and-screenshots)).

## Architecture

| Module         | Role                                                                                           |
| -------------- | ---------------------------------------------------------------------------------------------- |
| `core-scoring` | Rules, modes, `RoundScorer`, validation. Pure Kotlin, no Android dependency, tested with JUnit |
| `app`          | Compose application, organized in `domain` / `data` / `ui` layers                              |

Inside `app` (`app/src/main/java/com/gamso/skullkingscore`):

| Package  | Content                                                                                                  |
| -------- | -------------------------------------------------------------------------------------------------------- |
| `domain` | Models, repository interfaces, use cases, game scoring, ranking, statistics, undo history, CSV export    |
| `data`   | Room 3 (entities, DAOs), repositories, JSON backup, automatic backup, settings                           |
| `ui`     | Jetpack Compose screens (Material 3) with their ViewModels, navigation, charts, image rendering to share |
| `di`     | Hilt modules                                                                                             |

A few principles hold the app together:

- **The score is never typed in.** It is recomputed from what was entered (bids, tricks, captured cards, events) by
  `GameScoreCalculator`, which calls `RoundScorer` of `core-scoring` for each round. Correcting a past round, or
  changing the mode, the rules or the expansion of a game, recomputes the whole game.
- **A game keeps its rules.** The scoring mode, the custom rules and the expansion are stored with each game, so
  editing a set of custom rules never changes a game already played.
- **No network.** The app has no Internet permission. Backups go through the Android file picker, and the open
  source licenses are generated at build time by [AboutLibraries](https://github.com/mikepenz/AboutLibraries).
- **Charts and images are drawn by the app.** `LineChart` is drawn with Compose and the shared images with an Android
  `Canvas`, without a chart library.

Stack: Kotlin 2.4, Jetpack Compose, Hilt, Room 3, kotlinx.serialization. `minSdk` 26 (Android 8.0), `compileSdk` and
`targetSdk` 37.

## Build

Requirements: a JDK 17 or later to start Gradle (Android Studio's JBR works) and the Android SDK. Gradle downloads by
itself the JDK its daemon runs on (see `gradle/gradle-daemon-jvm.properties`).

```bash
./gradlew :app:assembleDebug      # debug APK: app/build/outputs/apk/debug/
./gradlew :app:installDebug       # install on a device or an emulator
```

The release build (`:app:assembleRelease`) is signed only when the keystore is provided through the `SIGNING_*`
environment variables (see [`release.yml`](.github/workflows/release.yml)). Otherwise it produces an unsigned APK.

## Checks

```bash
./gradlew ktlintCheck             # code style (Ktlint), ktlintFormat fixes it automatically
./gradlew detekt                  # static analysis (Detekt), configured in config/detekt/detekt.yml
./gradlew :app:lintDebug          # Android Lint
./gradlew :core-scoring:test :app:testDebugUnitTest

# Instrumented tests (emulator or connected phone): data layer, import / export, end-to-end flows
./gradlew :app:connectedDebugAndroidTest
```

Style rules live in [`.editorconfig`](.editorconfig) (lines up to 120 characters). Detekt 2 is used in its alpha
version, the only one compatible with Kotlin 2.4 at the moment. The instrumented tests uninstall the app when they
finish.

### Code coverage

JaCoCo reports are generated for the unit tests and for the instrumented tests:

```bash
./gradlew :core-scoring:jacocoTestReport                 # core-scoring/build/reports/jacoco/test/
./gradlew :app:createDebugUnitTestCoverageReport         # app/build/reports/coverage/test/debug/
./gradlew :app:createDebugAndroidTestCoverageReport      # needs an emulator or a phone
```

The CI sends these reports to [Codecov](https://codecov.io/gh/Gamso/skullking_score), which merges them into the
global coverage shown by the README badge and comments on each pull request (`unit` and `instrumented` flags).

## Translations

The app is in English (`app/src/main/res/values`), French (`values-fr`), German (`values-de`), Spanish
(`values-es`), Italian (`values-it`) and Portuguese (`values-pt`). English is the reference: a string added there must
be added to every other language in the same pull request.

- Keep the same placeholders (`%1$s`, `%2$d`…) in every language. A score can hold a half point, so it is always
  formatted as text (`%s`, filled with `formatScore`), never as `%d`.
- To add a language, copy `values/strings.xml` to `values-xx/strings.xml` and translate it. The list of languages
  Android shows in the app settings is generated from the `values-xx` folders (`generateLocaleConfig`).

## Demo data and screenshots

[`demo/skullking-demo.json`](demo/skullking-demo.json) holds 12 players and 40 finished games (3 to 8 players, with or
without the expansion, in the three modes). Import it from **History → Import** to get a full history, statistics and
charts. How to use it and how to regenerate it: [`demo/README.md`](demo/README.md).

The screenshots of the README are taken with it on an emulator, following
[`docs/screenshots/README.md`](docs/screenshots/README.md).

## Continuous integration

| Workflow                                                           | Trigger         | Content                                                                         |
| ------------------------------------------------------------------ | --------------- | ------------------------------------------------------------------------------- |
| [`ci.yml`](.github/workflows/ci.yml)                               | push `main`, PR | Ktlint, Detekt, Android Lint, unit tests with coverage, instrumented tests (emulator, cached AVD), coverage sent to Codecov, test reports as checks, then debug APK as an artifact |
| [`dependency-review.yml`](.github/workflows/dependency-review.yml) | PR              | Flags newly added dependencies that have known vulnerabilities                  |
| [`release.yml`](.github/workflows/release.yml)                     | tag `v*`        | Checks, release APK + AAB, GitHub release publication                           |

Third-party actions are pinned to a commit SHA, and Dependabot keeps them and the Gradle dependencies up to date. The
instrumented-tests job can be turned off by setting the repository variable `SKIP_INSTRUMENTED_TESTS` to `true`.

## Releasing

1. Set the default `versionName` and `versionCode` in [`app/build.gradle.kts`](app/build.gradle.kts), with
   `versionCode = major * 1000000 + minor * 10000 + patch * 100 + 99`. They are used by local builds. The CI
   overrides them from the tag.
2. Merge into `main`, then tag: `git tag vX.Y.Z && git push origin vX.Y.Z`.

The [`release.yml`](.github/workflows/release.yml) workflow publishes the GitHub release, with notes generated from
the merged pull requests: edit them on GitHub to add the highlights.

A tag with a pre-release suffix ending in a number (`v1.9.0-rc1`) publishes a pre-release, whose `versionCode` ends
with that number instead of 99. A manual run of the workflow (**Actions → Release → Run workflow**) only builds the
artifacts for a given version, without publishing anything.
