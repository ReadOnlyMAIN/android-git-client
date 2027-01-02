# AGit Client

> A modern Git client for Android built with Kotlin, Android Studio, and Material Design 3.

![Platform](https://img.shields.io/badge/platform-Android-green)
![Language](https://img.shields.io/badge/language-Kotlin-purple)
![Status](https://img.shields.io/badge/status-Pre--release-orange)
![Version](https://img.shields.io/badge/version-0.1-blue)

**Next version:** v0.2 — in development. See [ROADMAP.md](ROADMAP.md).


AGit Client is an open-source Android application designed to provide a clean, fast, and native Git experience directly on mobile devices.

The project focuses on simplicity, responsiveness, and modern Android UI/UX while progressively integrating more advanced Git features.

This README describes the **v0.2 development code** (the `0.2` branch). It is pre-release software: keep your work pushed or backed up.

**Contents:** [Installation](#-installation) · [User guide](#-user-guide) · [Limitations](#-limitations) · [Privacy and security](#-privacy-and-security) · [Contributing](#-contributing)

# 📸 Screenshots

The v0.1 interface on a tablet.

<img width="2944" height="1840" alt="Workspace screen" src="https://github.com/user-attachments/assets/3f042ce8-9564-44ab-83ca-d15dc49b5d16" />

<img width="2944" height="1840" alt="Settings screen" src="https://github.com/user-attachments/assets/4e9a5569-3e5c-4a84-b02e-c316cd80159c" />

# 📦 Installation

Requires **Android 14 or later**. The interface is in English only.

* **Published pre-release:** [AGit Client 0.1.0](https://github.com/ReadOnlyMAIN/android-git-client/releases/tag/0.1.0) provides an APK. It is much older than this guide: it has no SSH, diffs, reset or background fetch.
* **Upgrading from 0.1.0:** 0.2 is signed with a new key, so Android cannot install it over 0.1.0. Uninstall 0.1.0 first, then add your repositories and credentials again. Repository folders are not affected.
* **Current code:** no APK is published yet, [build it from source](#-build-from-source).

# 📖 User guide

The app has three screens: **Workspace**, **Repositories** and **Settings**.

## 1. First setup

1. In **Repositories**, tap **Allow permission** and grant access to all files. Repositories are ordinary folders, so that other applications (Godot, a text editor) can edit them.
2. In **Settings > Git identity**, enter your name and email. Committing fails without them, and Pull can then only fast-forward, not merge.
3. For a private repository, or to push, add a [credential (HTTPS)](#https-token) or an [SSH key](#ssh-key).

## 2. Connect to your server

### HTTPS token

1. Create a Personal Access Token on your Git host, with read and write access to your repositories.
2. In **Settings > HTTPS credentials**, tap **Add account**.
3. Enter an account name (a label of your choice), your username or email, the token and the server or repository URL. The URL defaults to `https://github.com`.

The token is only sent to that address. A URL with a path limits it to that one repository. To keep the saved token while editing a credential, leave the token field empty; changing the URL requires typing it again.

### SSH key

1. In **Settings > SSH keys**, tap **Add SSH key**. Enter a name and the server (for example `github.com`): the key is only offered to that server.
2. Leave **Private key** empty to generate a key, or paste an existing **RSA or ECDSA** key and its passphrase. **Ed25519 keys are not supported.**
3. Tap **Copy public key** and add it to your account on the server. The copy button of each saved key does the same later.
4. Use an SSH URL, such as `git@github.com:user/project.git` or `ssh://git@host:port/user/project.git`.

The first connection to a server fails and asks whether to trust it. Compare the fingerprint with the one published by the server owner ([GitHub's fingerprints](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/githubs-ssh-key-fingerprints)), tap **Trust**, then run the operation again. If a trusted server later presents another key, the connection is refused; use **Forget** under **SSH keys > Trusted servers** only if you expected the change.

## 3. Add a repository

Tap **+** in **Repositories**, or **Clone** and **Import** when the list is empty.

* **Clone:** enter an HTTPS or SSH URL and choose a folder. A subfolder named after the repository is created in it, and must not exist yet. You can keep the folder as the default.
* **Import:** choose a folder that already contains a `.git` directory.

Choose a folder in the internal storage or on an SD card. Cloud and document providers are not supported.

Each repository shows where it comes from, its branch and what is waiting: commits to push or pull, or changed files. Tap it to open it in **Workspace**. Its **⋮** menu offers **Edit**, to change its name or the URL of its `origin` remote, and **Delete**, which only removes it from the list, unless you tick **Also delete the repository files**, which permanently deletes the folder, including uncommitted and unpushed work.

## 4. Work in a repository

**Workspace** shows the repository opened from **Repositories**. Select the branch next to its name. **Synchronize** (fetch), **Pull** and **Push** are above the history, or in the floating toolbar on a phone. A badge or count on Pull or Push means there is something to receive or send. While one runs, a progress bar takes the place of these buttons; its cross cancels it.

On a phone, **Commit** in the toolbar opens the changed files and the message. On a larger screen, both are always visible.

### Commit

1. Tick the files to commit. Filter the list by name or kind of change, or tick a whole folder. Tap a file to preview it.
2. Write a commit message. Press Enter to add a description, then tap **Commit**. Only the ticked files are committed.
3. Tap **Push**. A new branch is published on its first push.

To discard changes, tap the **bin** button, tick the files, then tap **Discard**. It asks for confirmation; **new files are permanently deleted**.

### File previews

Tapping a file opens its preview: a sheet on a phone, beside the list on a larger screen.

* **Text:** the whole diff, with line numbers. For a modified file, tick the **blocks** that go into the next commit; the others stay uncommitted. If the file changes in the meantime, pick them again.
* **Images:** the versions before and after.
* **Audio:** play each version, with its format.
* **Other files:** their type and size. Text files over 1 MB have no diff.

The preview also includes the file in the commit or discards its changes. Files opened from a past commit are read-only.

### History

The history of the current branch is grouped by day. A merge commit unfolds the commits it brought in.

| Mark | Meaning |
|---|---|
| **To push** | Local only |
| **To pull**, faded with a dotted outline | On the remote only |
| Branch name | Last commit of that branch; a check marks the current one |

The button next to the branch switches to the graph of **all branches**. Tap a branch chip above it to highlight, check out or hide that branch; the eye in the branch list hides it too. The current branch is always shown. **Settings > Compact history** replaces author pictures with dots.

Tap a commit to see its details and changed files, copy its hash, or use **Reset here**:

| Mode | Effect |
|---|---|
| Soft | Moves the branch; changes stay staged, ready to commit |
| Mixed | Moves the branch and unstages; files are not modified |
| Hard | Moves the branch and overwrites tracked files; uncommitted changes are lost |

The app states what will be lost before resetting. A hard reset is refused if it would overwrite untracked content, ignored or not. It is also refused if the index or uncommitted files changed since that summary: review the reset again. Do not let another application write to the repository while a reset runs.

### Branches

The branch button opens the branch list: a sheet on a phone, a menu on a larger screen. It switches branches and creates new ones from any existing one. Selecting a remote branch creates a local branch that tracks it. The current branch cannot be deleted. On a larger screen, **Delete branches…** removes several at once. Deleting a branch that only exists on the remote, or ticking **Also delete**, **deletes it on the server**.

### Merge a branch

In the graph of all branches, tap a branch chip and choose **Merge into current branch**:

The window tells whether conflicts are expected, before anything changes.

| Method | Effect |
|---|---|
| Merge commit | Keeps both histories, with the message you write |
| Squash | Brings the changes in, ready to commit; not offered when conflicts are expected |
| Fast-forward | Moves the current branch forward; only when it has not moved |

The default method is chosen in **Settings**. **Delete** removes the merged local branch afterwards; after a squash it is deleted by force, as its commits are not linked. A merge that would overwrite uncommitted changes is cancelled and reported; one that conflicts is left in progress (see below).

### Merge conflicts

When a pull or a merge stops on conflicts, **Resolve conflicts** takes the place of the workspace and lists the files. The merge stays in progress until it is committed or aborted; on a phone, Back leads to the repositories.

| Conflict | How to resolve it |
|---|---|
| Text | Pick **This device**, **Incoming** or **Both** for each block, or one side for all of them, then **Mark as resolved** |
| Binary file, image or audio | Pick one whole version, then **Use selected version** |
| Changed on one side, deleted on the other | Pick the file or its deletion |

**Edit in another app** lends the file to the editor you choose. Once it has no conflict marker left, mark it as resolved. **Undo** brings a resolved file back to its conflict. It is refused if the file or its index entry changed since it was resolved, so that newer edits are not lost. Files resolved with an earlier development build cannot be undone.

When every file is resolved, **Continue**, then **Commit merge**. Files brought by the merge are always included; your other changes are committed only if you tick them. **Abort merge** discards the resolutions and the merged changes.

A squash that conflicts is cancelled: merge with a merge commit to resolve it. A rebase in progress cannot be resolved in the app, only aborted.

## 5. Settings

* **Appearance:** light, dark or system theme, and **Compact history**.
* **Git identity:** your name and email, SSH keys and HTTPS accounts.
* **Merge:** the method offered first when you merge a branch.
* **Fetch when the app opens** and **Background fetch** (every hour, 6 hours or day): both are off by default. Background fetch uses unmetered networks only unless you change it, and waits while the battery is low. Automatic fetch never merges, pushes or changes your files.
* **Download author pictures:** on by default, see [Privacy and security](#-privacy-and-security).

## Background transfers

Clone, fetch, pull and push continue when you leave the app, with a progress notification. **Cancel** in the notification stops all transfers. A transfer interrupted because the app was stopped is not resumed; after an interrupted clone, delete the partial folder before cloning again.

## Permissions

* **All files access:** to read and write your repositories.
* **Notifications:** progress and result of transfers. Transfers also work without it.
* **Local network:** requested on Android 17, only for Git servers on your local network.
* **Run at startup:** keeps the periodic background fetch scheduled after a restart.

# 🚫 Limitations

* **No Git LFS and no submodules:** LFS files are not downloaded and submodules are not cloned. Check this for game projects that store assets with LFS.
* No creation of a new empty repository, and no adding of remotes.
* No rebasing, no cherry-pick, revert, stash, tags or force push.
* No line-by-line conflict editor: text conflicts are settled by block, or in another application.
* Plain `http://` remotes do not work: use HTTPS or SSH.
* TLS certificates are always verified: `http.sslVerify=false` in a repository is ignored, so a server needs a certificate that the device trusts.
* Text changes are not shown for files over 1 MB.

# 🔒 Privacy and security

* Tokens and SSH private keys are encrypted with a key held by the Android Keystore.
* App settings are excluded from Android backups and device transfers: after changing device, add your repositories, credentials and keys again. Repository folders are not affected.
* With **Download author pictures** on, the app requests pictures from GitHub and Gravatar; Gravatar receives a hash of each author's email address.

# 📱 Tech Stack

* **Language:** Kotlin
* **IDE:** Android Studio
* **UI:** Jetpack Compose and Material Design 3
* **Platform:** Android 14+ (API 34+)
* **Git engine:** JGit
* **Architecture:** ViewModels, coroutines, Flow, and Hilt dependency injection
* **SSH:** JSch
* **Storage:** Preferences DataStore; Git credentials and SSH private keys encrypted with Android Keystore

# 🧪 Project Status

AGit Client is currently in **pre-release** stage. The published version is `0.1.0`; `0.2` is not published yet.

Development is focused on **v0.2**. Its first priority is to correct, optimize, and stabilize the existing application logic. Functional additions and UX/UI improvements belong to a second phase, after the internal reliability work has been validated, although some of them are already present in the development code.

The application is under active development and some features may be incomplete, unstable, or subject to major changes.

Feedback, ideas, and contributions are welcome.

# 📄 License

The Android robot in the [launcher icon](docs/branding/agit-mandarin-wave.svg) is adapted from [Google's artwork](https://developer.android.com/distribute/marketing-tools/brand-guidelines#android_robot).

The Android robot is reproduced or modified from work created and shared by Google and used according to terms described in the [Creative Commons](https://creativecommons.org/licenses/by/3.0/) 3.0 Attribution License.

AGit Client is licensed under the GNU General Public License v3.0.

This means you are free to use, study, modify, and redistribute the software, including commercially, provided that any distributed modified versions also remain open-source under the same license.

# 🗨️ Developer Note

I am currently the sole developer of this project and originally started building AGit Client for my own workflow.

I develop projects using the Godot Engine on Android devices and needed a Git client with:

* a clean and intuitive user experience,
* a responsive and optimized interface,
* low resource consumption,
* and a modern Android-native architecture built with Kotlin and Material Design 3.

Most existing mobile Git clients either felt outdated, overloaded, or not optimized for the workflow I wanted.
AGit Client aims to provide a lightweight, reactive, and efficient Git experience designed specifically for Android devices.

The project is still in early development, with v0.2 in progress, and evolves progressively as my own needs grow.

# 🐛 Issues & Suggestions

If you encounter a bug or have a feature request, feel free to open an issue in the GitHub repository.

# 🤝 Contributing

Contributions are welcome.

If you'd like to contribute:

1. Fork the repository
2. Create a feature branch
3. Commit your changes
4. Open a Pull Request

Please keep the codebase clean and consistent with the existing architecture and Material Design 3 guidelines.
See [Architecture](docs/ARCHITECTURE.md) and [Testing and release validation](docs/TESTING.md) for implementation boundaries and verification commands.
Follow the phase ordering in [ROADMAP.md](ROADMAP.md): internal reliability work comes before new functionality or UX/UI changes.

# 🚧 Roadmap

See [ROADMAP.md](ROADMAP.md) for version-specific goals, implementation status, and the separation between internal logic work and subsequent functional / UX/UI improvements.

# 🔧 Build from source

You need Android Studio, or JDK 21 and the command line, with Android SDK platform 37.2 and build-tools 37.0.0.

```bash
git clone https://github.com/ReadOnlyMAIN/android-git-client.git
cd android-git-client
git switch 0.2   # current development code
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. On Windows, use `gradlew.bat`. In Android Studio, open the cloned folder, sync Gradle and run the app.
