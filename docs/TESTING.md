# Testing and release validation

## Requirements

* JDK 21 for Gradle; compilation targets Java 17.
* Android SDK platform 37.2 and build-tools 37.0.0.
* An Android 14+ emulator or a disposable test device for instrumentation.

On Windows, use `gradlew.bat` instead of `./gradlew`. Set `JAVA_HOME` to a working JDK installation; do not depend on an Android Studio installation that has been moved or replaced.

## Local network and notifications

Android 17 asks for local network access when a remote resolves to a private address. From an emulator, `https://10.0.2.2/...` is enough to see the request.

## Test suites

| Location | Purpose |
|---|---|
| `app/src/test` | JVM ViewModel, transactional persistence, ref identity, concurrency, local JGit and loopback HTTPS tests |
| `app/src/sharedTest` | Fakes shared by JVM and instrumented tests; no production code |
| `app/src/androidTest` | Real Android Keystore/DataStore, Compose workflows, actual Hilt graph, activity recreation and history validation |

Only shared fakes are included in both test source sets. JVM tests must not be silently duplicated into the instrumented APK.

### Local checks

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease assembleDebugAndroidTest
```

### Android execution

```bash
./gradlew :app:connectedDebugAndroidTest
```

Use a dedicated emulator with no personal projects or credentials. Restrict the connected device selection when multiple devices are running; alternatively install the debug and test APKs and invoke the runner explicitly:

```bash
adb -s SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
adb -s SERIAL install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s SERIAL shell am instrument -w -r fr.readonlymain.gitclient.test/androidx.test.runner.AndroidJUnitRunner
```

Inspect the runner's `OK (...)` / `FAILURES` result, not only the adb process exit code. `:app:connectedDebugAndroidTest` handles this and generates XML/HTML reports automatically.

## What is covered

* Stage/unstage, commits, branches, conflicts, rejected pushes and constrained destructive operations.
* Repository switching, stale loads, queued mutation cancellation and original-error preservation when refresh also fails.
* Real loopback HTTPS object transfer, Basic authentication challenges, host scoping, server failures, downgrade redirects and cancellation.
* Real Android AES-GCM round trips, fresh IVs, ciphertext tampering, missing keys, DataStore reopen and concurrent encrypted writes.
* Visible settings errors without secret disclosure; forms stay open after failed writes.
* Hard resets against ignored files, file and directory collisions and stale previews; conflict resolutions and their undo after external edits.
* Refusal of untrusted TLS certificates, including when a repository sets `http.sslVerify=false`; import of generated encrypted SSH keys.
* UI-driven staging and commits against a temporary real repository; compact commit panels and activity recreation.

HTTPS fixtures trust a certificate created for that test only and restore the JVM's original TLS factory afterward. No production TLS checks are disabled. No external Git account, real token or personal repository is required.

Windows JVM file-replacement behavior is not Android's filesystem behavior. The concurrent persistence unit test verifies the transaction contract in memory; a separate instrumented test exercises 30 writes against real encrypted Android DataStore.

## Validation history

The project does not use CI: run the local checks and the Android suite, on API 34 and 36, before a release.

The v0.2 stabilisation was validated locally on 2027-01-02 with JDK 21: 237 JVM tests, Lint without errors, debug, unsigned release and test APK builds, and 41 instrumented tests on disposable API 34 and API 36.1 emulators. The two remaining Lint warnings (`TrustAllX509TrustManager`) point to a class of JGit that the app neutralizes. No signed release and no physical device were part of this round.

Measured on the desktop JVM with synthetic repositories, so only comparable with each other: reading the merge state of 500 conflicts among 20,000 files went from 4.2 s to 0.1 s (median), and loading 4,800 commits page by page, two commits ahead of the remote, from 2.4 s to 0.4 s.

The architecture follow-up was validated locally with Gradle 9.4.1 and then 9.6.0 / JDK 21: 76 JVM tests and successful lint/debug/release builds. The 21 instrumented tests passed on a dedicated API 36 emulator. Local build outputs were isolated from Android Studio's locked output files.

## Baseline Profile and startup benchmark

The `:baselineprofile` module records the Baseline and startup profiles committed in `app/src/release/generated/baselineProfiles`. Regenerate them after significant UI or startup changes, on a dedicated emulator or device where the app already has a selected repository, so that the history list is profiled:

```bash
./gradlew :app:generateReleaseBaselineProfile
```

`StartupBenchmark` compares a cold start and history scrolling without and with the profile:

```bash
./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.class=fr.readonlymain.gitclient.baselineprofile.StartupBenchmark
```

On an emulator add `-Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR`; such figures only compare runs with each other. Reference run on an Android 16 emulator, 8 iterations each:

| Metric | Without profile | With profile |
|---|---|---|
| Cold start, median | 324 ms | 291 ms |
| Frame overrun, P90 / P95 | 19.5 / 54.1 ms | 10.4 / 24.7 ms |

## Performance scope

The Android history test creates 200 commits, verifies complete and consistent repeated reads, and logs timings under `AGitValidation`. These timings are diagnostic, not a hardware-independent benchmark or a guarantee for very large repositories. Profile representative Godot projects on physical devices before release.

## Release gates still requiring explicit sign-off

* Local checks and Android suites (API 34 and 36) pass for the exact candidate commit.
* Physical smartphone/tablet checks, rotation, keyboard, accessibility and representative repository sizes.
* Real hosting-provider authentication, revoked tokens and interrupted transfers.
* Recovery UX for lost Keystore keys; activity recreation tests are not an end-to-end OS backup/restore test.
* Signed, minified release installation and Git smoke tests; release compilation alone does not validate runtime R8 behavior.

A green test suite is a release prerequisite, not a declaration that all these product gates are complete.
