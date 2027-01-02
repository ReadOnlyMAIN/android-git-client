# AGit Client — Roadmap

This roadmap separates released functionality from ongoing development. Version scope may evolve; planned items are not release guarantees.

**Status legend:**
* 🟢 **Baseline:** functionality documented for v0.1, not a new validation claim.
* 🟢 **Implemented — validation pending:** present in the development code, but not yet considered release-ready.
* 🟡 **In progress:** partially implemented.
* 🔴 **Planned:** work remains to be done.

## v0.1 — Initial pre-release baseline

Published as the [0.1.0 pre-release](https://github.com/ReadOnlyMAIN/android-git-client/releases/tag/0.1.0).

| Goal | Status |
|---|---|
| HTTP(S) Git connections | 🟢 Baseline |
| Repository cloning and local import | 🟢 Baseline |
| Repository list management | 🟢 Baseline |
| Git credential storage and management | 🟡 Baseline; in-place editing remains incomplete |
| Fetch, pull, commit, and push | 🟢 Baseline |
| Tablet and large-screen interface | 🟢 Baseline |

## v0.2 — In development

### Next steps

Status on 2027-01-02.

#### Done

* Merges created by a pull are signed with the configured name and email. Without them, pull only fast-forwards.
* The instrumented suite passes locally on API 34 and API 36 emulators. A compact commit panel test that failed intermittently on API 34 is fixed.
* Material 3 review, with Material 3 1.5.0, the latest stable release: standard selector dialogs, secure text fields for secrets, full-row checkboxes, assist chip for the commit hash, app theme applied to the system bars, no state loss when the theme changes.
* `versionName` 0.2 and `versionCode` 2.
* New release signing key created (the 0.1.0 key is lost).
* Smoke test of the signed release on a Galaxy S22 with a private GitHub repository: clone, commit and push over SSH and HTTPS, merge of diverged branches on pull, branch switch, repository deletion. It found two defects, both fixed: a new commit stayed hidden above the history, and some cancel buttons followed the device language.

* Stabilisation of the candidate, without new features: hard resets and conflict undo no longer overwrite local content, TLS verification cannot be disabled by a repository, faster conflict, history and repository reads. Local checks and the instrumented suite pass on API 34 and API 36.1 emulators.

#### Remaining, in order of priority

The [interface redesign](#interface-redesign) comes first. The steps below close the release once it is done, so the checks cover the new interface.

| # | Step | Status |
|---|---|---|
| 1 | Finish the end-to-end checks: Godot editing step, interrupted clone and push | 🔴 Pending |
| 2 | Validate the Phase 2 features and the Material 3 changes on physical devices and tablets, including TalkBack | 🔴 Pending |
| 3 | Measure battery-related use (CPU, storage, network) before and after the history cache | 🔴 Pending |
| 4 | Sign the release again with the fixes made since the smoke test and check it on a device. State in the release notes that 0.1.0 must be uninstalled first | 🔴 Planned |
| 5 | Merge `0.2` into `main`, which has one README commit that `0.2` lacks, then tag and publish the APK | 🔴 Planned |

Possible Material 3 refinements, not required for 0.2: tooltips on icon buttons, and a vertical floating toolbar on large screens.

Git LFS and submodules are not supported. Decide whether v0.2 needs them for Godot projects, or move them to a later version.

### Interface redesign

A Material 3 Expressive redesign of the whole app for phones and tablets, in portrait and landscape, in light and dark themes. The design mockup is validated; the table below tracks the lots. The redesign ships in v0.2.

| Lot | Scope | Status |
|---|---|---|
| 1. Foundations | Light and dark colors, including the custom file and branch colors; Material Symbols Rounded as the only icon family. Shared components are added with the lot that first uses them | 🟢 Implemented — checked on a Galaxy S22 and a tablet emulator |
| 2. Workspace | Phone and tablet layouts, toolbar, commit fields, tree view of changed files, filters. Fix the tablet defects: "Unstaged" wrapping letter by letter in portrait, "Settings" clipped in the navigation rail | 🟢 Implemented — checked on a Galaxy S22 and a tablet emulator; the view switch button comes with lot 4 |
| 3. Branch view | History grouped by day, expandable merges, commits to push and to pull | 🟢 Implemented — checked on a Galaxy S22 and a tablet emulator |
| 4. All branches view | Load every branch, draw the graph, highlight or hide branches, optional compact mode | 🟢 Implemented — checked on a Galaxy S22 and a tablet emulator |
| 5. Actions | Branches, reset, commit details, discarding changes, merging a branch | 🟢 Implemented — checked on a tablet emulator, at tablet and phone sizes; Galaxy S22 check after the whole redesign |
| 6. Files | Diffs without the 2,000-line limit, file previews, committing blocks of a file | 🟢 Implemented — checked on a tablet emulator, at tablet and phone sizes; Galaxy S22 check after the whole redesign |
| 7. Other screens | Repositories, settings, progress and messages | 🟢 Implemented — checked on a tablet emulator, at tablet and phone sizes; Galaxy S22 check after the whole redesign |
| 8. Conflicts | Conflict resolution by block and by version, undo, merge commit | 🟢 Implemented — checked on a tablet emulator, at tablet and phone sizes; Galaxy S22 check after the whole redesign |

Each lot gets its own branch and tests, is checked on a physical phone and on a tablet emulator, then merged with `--no-ff`.

Lot 4 carries the most risk: prototype the graph layout first, on a repository with many branches.

Still to design, when the related lot starts:

* Maximum height of bottom sheets.
* Confirmation when closing a form would discard its input.
* Graph wider than about ten lanes on a phone (horizontal scrolling is the proposed answer).
* Long repository names, truncated in the phone header.

### Phase 1 — Correct, optimize, and stabilize existing logic

**This is the first objective and the immediate development priority.**

Improve the existing application internally before extending its functionality. During this phase, **do not add, remove, or modify UI**: no new dialogs, controls, screens, labels, layout changes, or redesigned interactions. Existing responsive layouts remain in place without further UI work.

Correcting the data and behavior behind the existing interface is in scope. New user-facing capabilities, confirmation flows, and UX/UI changes are deferred to Phase 2. Backend prerequisites may be prepared here, but must not introduce new user-facing functionality.

#### Correctness and data integrity

| Goal | Status |
|---|---|
| Refresh repository status consistently after staging, unstaging, checkout, pull, and commit | 🟢 Implemented — validation pending |
| Identify selected repositories by stable identity / canonical path, rather than display name | 🟢 Implemented — validation pending |
| Read the actual checked-out branch instead of assuming `main` or a saved default | 🟢 Implemented — validation pending |
| Clear or reconcile file selections when switching repository or branch | 🟢 Implemented — validation pending |
| Prevent stale asynchronous results from overwriting the current repository state | 🟢 Implemented — validation pending |
| Prevent duplicate local imports using canonical repository paths and existing error reporting | 🟢 Implemented — validation pending |
| Validate remote branch deletion results and distinguish partial local / remote success | 🟢 Implemented — validation pending |
| Distinguish authentication failures, transport failures, Git rejections, and merge conflicts internally | 🟢 Implemented — validation pending |
| Avoid retrying state-changing Git operations with other credentials after a non-authentication failure | 🟢 Implemented — validation pending |
| Preserve conflict information in the repository status model, ready for later UI integration | 🟢 Implemented — validation pending |
| Audit destructive operations and filesystem cleanup so they cannot affect unintended files | 🟢 Implemented — validation pending |

#### Security and persistence

| Goal | Status |
|---|---|
| Restrict credential use to the intended host / repository; prevent indiscriminate credential fallback | 🟢 Implemented — validation pending |
| Validate remote URLs and require HTTPS when transmitting HTTP credentials | 🟢 Implemented — validation pending |
| Propagate encryption and decryption failures instead of silently treating them as empty credentials | 🟢 Implemented — validation pending |
| Keep credential updates atomic and avoid overwriting data after a failed read or encryption | 🟢 Implemented — validation pending |
| Define backup and restore rules for Keystore-encrypted credentials | 🟢 Implemented — validation pending |
| Validate supported local storage paths and report unsupported providers through existing error handling | 🟢 Implemented — backend validation and feedback through existing snackbar handling |

#### Performance and maintainability

| Goal | Status |
|---|---|
| Coordinate operations per repository to prevent conflicting mutations and duplicate refreshes | 🟢 Implemented — validation pending |
| Preserve coroutine cancellation through exception handling and stop retry loops after cancellation | 🟢 Implemented — validation pending |
| Consolidate repeated authentication, progress-monitor, and error-handling logic | 🟢 Implemented — validation pending |
| Optimize history traversal and commit tracking calculations without changing the interface | 🟢 Implemented — validation pending |
| Close JGit resources consistently and avoid unnecessary full-history reloads | 🟢 Implemented — validation pending |
| Introduce typed repository status and coherent read-only workspace state while preserving the UI | 🟢 Implemented — validation pending |
| Align dependency versions and review release shrinking rules without changing UI behavior | 🟢 Implemented — validation pending; conservative JGit keep rules retained pending device smoke tests |

#### Validation before Phase 2

| Goal | Status |
|---|---|
| Bring existing ViewModel tests back in line with current behavior | 🟢 Implemented — local tests passed |
| Add integration tests using temporary Git repositories and local remotes | 🟢 Implemented — local tests passed |
| Cover staging, deleted files, conflicts, branch operations, rejected pushes, and destructive operations | 🟢 Implemented — local tests passed |
| Cover duplicate imports, repository switching, concurrent operations, cancellation, and persistence failures | 🟢 Implemented — local tests passed |

**Phase 1 completion criteria:** regression tests cover the corrected logic; supported existing Git workflows pass; cancellation and failure paths leave consistent state; no UI additions, removals, or modifications are included. Device validation must also check that existing layouts and interactions remain unchanged.

#### Local validation and remaining release gates

The initial logic cleanup introduced a 58-test JVM suite. The Android/architecture follow-up extends it with settings, real loopback HTTPS and multi-remote regression tests. No personal repository or external Git account is used by these tests.

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease compileDebugAndroidTestKotlin
```

The local checks cover unit / integration tests, Android lint, debug and release builds (including R8), and compilation of instrumented tests. Lint warnings remain; a successful build is not a claim that lint is warning-free.

The project does not use CI: checks are run locally. The follow-up adds real loopback HTTPS tests, Android Keystore/DataStore instrumentation, Compose workflows and activity recreation. See [Testing and release validation](docs/TESTING.md) for the distinction between implemented tests and remaining release sign-off.

Credentials are restricted by their stored `providerUrl` (default: GitHub), and cross-origin HTTP redirects are rejected. Broader credential-association controls remain a Phase 2 UI task. Unsupported document-picker providers are now reported through the existing error snackbar.

#### Android validation and architecture consolidation

This follow-up changes presentation wiring and testability, not the visual design or the planned Git feature set.

| Goal | Status |
|---|---|
| Move settings persistence and credential reads out of composables | 🟢 Implemented — safe ViewModel-owned state and writes |
| Keep workspace components state/callback based and observe flows with lifecycle awareness | 🟢 Implemented |
| Preserve Git operation results independently of refresh failures and read atomic workspace snapshots | 🟢 Implemented — regression tests |
| Preserve full branch identity across multiple remotes | 🟢 Implemented — regression tests |
| Add real loopback HTTPS authentication, redirect and cancellation tests | 🟢 Implemented — local tests passed |
| Test actual Android Keystore, persistence, UI workflows and activity recreation | 🟢 Implemented — 21 instrumented tests passed locally on API 36 |

Physical-device testing, real hosting-provider checks, recovery UX, and a signed release smoke test remain release gates. This section does not declare the application production-ready solely because builds or tests pass.

Local follow-up validation: 76 JVM tests passed, lint completed without errors, debug/release APKs built, and the 21-test Android suite passed on an isolated API 36 emulator. The 200-commit history diagnostic recorded 648 ms for the first read and 313 ms for the repeated read on that emulator; this is not a large-repository performance guarantee.

#### Next step before Phase 2

1. Reconcile workspace state after an interrupted Git operation or a failed branch preference write. **Implemented** with JVM regression coverage for a pull cancelled after repository changes and a successful checkout followed by a failed preference write. Physical-device validation is pending.
2. Reuse commit history when the refs that determine it and its sync status are unchanged. **Implemented** with JVM regression coverage for worktree-only changes, new commits, and remote ref changes. Before/after measurements of elapsed time and CPU, storage, and network activity on a physical Android device with a representative Godot repository are pending.
3. **Signed release smoke test — partly done.** On a Galaxy S22, a minified release signed with the local debug key cloned a private GitHub repository, checked out a remote branch, fetched, pulled, committed and pushed. A cancelled fetch, a network cut, a killed process and a revoked token left the repository usable. The project file was edited over adb: **the Godot editing step is still pending**, as are interrupted clones and pushes, and a release signed with a release key.
   The test found an abandoned partial pack after the process was killed, a truncated authentication error, a raw network error message, a snackbar covering the toolbar, and a commit panel staying open after a commit. All are fixed. The network message is covered by JVM tests only.

Local follow-up validation: All 81 local JVM tests passed, and all 22 instrumented tests passed on an Android 16 (API 36.1) emulator. A minified release signed with the local debug key installed and launched on that emulator. The 200-commit history diagnostic measured 3,694 ms for the first read and 22 ms for a repeated read on that emulator. Physical-device battery measurements are pending. The instrumented suite covers local staging and commits. The full Godot clone-to-push workflow, revoked credentials, and interrupted transfers still need end-to-end coverage.

**Battery use is the optimization priority.** Compare idle, history refresh, and fetch scenarios on the same physical device and network. Measure CPU, storage, and network activity before and after reducing redundant work.

* **Avatar downloads and caching:** GitHub and Gravatar requests now use the pixel size of the 40 dp avatar. On the emulator, an instrumented test measured one request with an empty Coil disk cache and zero additional requests after recreating the image loader, including with simulated network failure. The initials fallback remains in place. A two-run instrumentation check also verified that a cached avatar and the initial for an uncached author display after stopping and restarting the app process on an emulator without a default network. Authors without a picture are now remembered for the life of the process, and the download setting below is available. Evaluate bounded WebP storage only if measurements show significant disk use, and account for encoding cost.
* **APK size:** Defer further size reductions, including narrowing the JGit keep rules. The signed, minified release smoke test remains part of validation.

### Phase 2 — Functional additions and UX/UI improvements

These features were developed while part of the Phase 1 device validation was still open. They still need testing and may depend on Phase 1 corrections.

#### Existing implementations to validate and finish

| Goal | Status |
|---|---|
| Responsive smartphone layouts, including workspace, branch selector, and repository selector | 🟢 Implemented — checked on an emulator |
| Local branch creation, checkout, and deletion | 🟢 Implemented — validation pending |
| Optional remote branch deletion | 🟢 Implemented — validation pending |
| Fetch, pull, and push cancellation controls | 🟢 Implemented — validation pending |
| Keep clone, fetch, pull, and push running in the background with a progress notification | 🟢 Implemented — validated on emulator |
| Precompile startup and history scrolling with a Baseline Profile | 🟢 Implemented — measured on emulator; physical-device measurement pending |
| Automatic creation of a repository subfolder when cloning | 🟢 Implemented — validation pending |

#### Platform

The app targets Android 17 (API 37). Servers on the local network require the `ACCESS_LOCAL_NETWORK` permission, requested only for such remotes.

#### UX/UI and safety

| Goal | Status |
|---|---|
| Explicit confirmation before discarding changes; clearly distinguish selection from all changes | 🟢 Implemented — scope covered by JVM tests; physical-device validation pending |
| Warn before cloning a repository whose remote is already registered locally | 🟢 Implemented — validation pending |
| Show added, modified, deleted, and conflicted file statuses | 🟢 Implemented — validation pending |
| Show file change details / diffs | 🟢 Implemented — validation pending |
| Show a commit details panel | 🟢 Implemented — validation pending |
| Provide a safe “Reset here” action with explicit scope, reset mode, and confirmation | 🟢 Implemented — validation pending |
| Add further commit actions after their scope and safety requirements are defined | 🔴 Planned |
| Provide a dedicated commit description input | 🟢 Implemented — validation pending |
| Complete in-place Git credential editing and host / repository association controls | 🟢 Implemented — validation pending |
| Show clone progress even when cloning the first repository | 🟢 Implemented — validated on emulator |
| Add a persistent **Download author pictures** switch in Settings, enabled by default. When off, make no avatar network requests, reuse saved pictures, and show initials otherwise. | 🟢 Implemented — physical-device validation pending |
| Validate small screens, landscape, keyboard insets, large fonts, and accessibility | 🟡 Main screens checked on an emulator at 360 × 640 dp, in landscape and with a doubled font size; TalkBack and physical devices pending |
| Externalize UI strings and replace generic accessibility descriptions | 🟢 Implemented — validation pending; English only |

#### Functional improvements

| Goal | Status |
|---|---|
| Save and reuse a default clone directory | 🟢 Implemented — validation pending |
| Add SSH Git connections, including key management and host-key verification | 🟢 Implemented — tested against a loopback server; a clone and push with a key registered at a hosting provider are pending. RSA and ECDSA keys only |
| Add automatic fetch on app reopen | 🟢 Implemented — validation pending |
| Add configurable periodic background fetch with appropriate network and battery constraints | 🟢 Implemented — validation pending |

Automatic synchronization means fetching remote information, not silently pulling, merging, or pushing user changes.

## Later versions — Scope not assigned

No later version number or delivery date is committed yet. Any v0.2 item deferred during implementation should be explicitly moved to a future version section rather than silently removed from the roadmap.
