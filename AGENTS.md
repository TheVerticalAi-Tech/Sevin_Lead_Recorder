# AGENTS.md

Fossify Voice Recorder: single-module Android app (Kotlin, classic Views + ViewBinding, no Compose). Most framework code (`BaseSimpleActivity`, `FossifyApp`, `BaseConfig`, theming, permissions) comes from the external `org.fossify:commons` artifact, not this repo.

## Build & verification

- JDK 17+ (CI uses Temurin 17); compileSdk/targetSdk 36, minSdk 26, JDK target 17. Android SDK resolves via `local.properties`/`ANDROID_HOME`; on this machine it is at `~/Android/Sdk`.
- Two flavors: `foss` (F-Droid/IzzyOnDroid) and `gplay` (Play Store). Always give flavor + type; debug uses the `.debug` application-id suffix.
  - `./gradlew assembleFossDebug` -> `app/build/outputs/apk/foss/debug/`
  - `./gradlew assembleFossRelease`, `./gradlew bundleGplayRelease`
- CI check order (from FossifyOrg/.github `pr.yml`): `./gradlew :app:testFossDebugUnitTest` -> `./gradlew detekt` -> `./gradlew lint`.
- There are no tests in this repo (`app/src/test`, `androidTest` do not exist), so the test task passes trivially. Verify changes with `assembleFossDebug` + detekt + lint.
- Release builds enable R8 + resource shrinking and are unsigned unless `keystore.properties` (see `keystore.properties_sample`) or `SIGNING_*` env vars exist.

## Codebase map

- All Kotlin lives under `app/src/main/kotlin/org/fossify/voicerecorder/` (custom source dir wired in `app/build.gradle.kts`).
- Recording runs in the foreground `services/RecorderService.kt`, communicating with UI via EventBus; `recorder/Recorder.kt` is the interface with `MediaRecorderWrapper` (AAC/Opus) and `Mp3Recorder` (LAME) implementations.
- Activities extend `SimpleActivity` -> commons `BaseSimpleActivity`; preferences extend commons `BaseConfig` (`helpers/Config.kt`).
- Flavors differ only in `app/src/{foss,gplay}/res/values/bools.xml` (Play build disables donations via `is_google_play_build`).
- Versioning lives in `gradle.properties` (`VERSION_NAME`, `VERSION_CODE`, `APP_ID`), not `build.gradle.kts`. Dependency versions are in `gradle/libs.versions.toml`; `org.fossify:commons` is deliberately excluded from Dependabot and updated by its own workflow.

## Conventions and gotchas

- detekt (`detekt.yml`, baseline `app/detekt-baseline.xml`) runs with `maxIssues: 0`: new violations fail CI even when the baseline hides legacy ones. Limits: 120-char lines, LongParameterList 10/8, ReturnCount <= 4.
- lint has `abortOnError = true` with `app/lint-baseline.xml`. Regenerate with `./gradlew updateLintBaseline` only when intentionally accepting findings, since CI treats the baseline as committed state.
- Add strings only to the English `app/src/main/res/values/strings.xml`; all `values-*` translations are maintained externally (per `CONTRIBUTING.md`) and should not be hand-edited.
- Formatting per `.editorconfig` (4 spaces, LF, final newline); note `.editorconfig` allows 160 columns but detekt enforces 120.

## Release flow

- A release = bump `gradle.properties`, add a `CHANGELOG.md` entry under Unreleased, and update `.fossify/release-marker.txt`. Pushing that marker to `main` triggers `release.yml`; don't touch these files for normal changes.
- Nearly all CI is reusable workflows from `FossifyOrg/.github`; these local files only wire them in. The on-PR testing build runs only with the `testers needed` label.
