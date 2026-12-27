# AGit Client

> A modern Git client for Android built with Kotlin, Android Studio, and Material Design 3.

![Platform](https://img.shields.io/badge/platform-Android-green)
![Language](https://img.shields.io/badge/language-Kotlin-purple)
![Status](https://img.shields.io/badge/status-Pre--release-orange)
![Version](https://img.shields.io/badge/version-0.1-blue)

**Next version:** v0.2 — in development. See [ROADMAP.md](ROADMAP.md).


AGit Client is an open-source Android application designed to provide a clean, fast, and native Git experience directly on mobile devices.

The project focuses on simplicity, responsiveness, and modern Android UI/UX while progressively integrating more advanced Git features.

⚠️ **Current UI status:**
The v0.1 interface primarily targets **tablets and large screens**.
Smartphone layouts are part of the v0.2 development code. They still require validation and refinement.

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

AGit Client is currently in **pre-release** stage (`v0.1`).

Development is focused on **v0.2**. Its first priority is to correct, optimize, and stabilize the existing application logic. Functional additions and UX/UI improvements belong to a second phase, after the internal reliability work has been validated, although some of them are already present in the development code.

The application is under active development and some features may be incomplete, unstable, or subject to major changes.

Feedback, ideas, and contributions are welcome.

# 📄 License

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

# ✨ Features

## Current Features (v0.1)

* HTTP(S) Git connections *(no SSH yet)*
* Repository cloning/import
* Repository list management
* Git credential storage and management *(in-place credential editing is not yet implemented)*
* Fetch, Pull, Commit and Push

## Already present in the v0.2 development code

* Responsive workspace and selection dialogs for compact screens
* Local branch creation, checkout, and deletion, with an optional remote deletion action
* Cancellation controls for fetch, pull, and push
* Automatic creation of a repository subfolder when cloning
* Clone, fetch, pull and push continue in the background, with a progress notification
* Optional commit author pictures from GitHub and Gravatar (Settings > Privacy)
* Confirmation before discarding changes or removing a repository
* Banner for an interrupted merge, with the number of conflicted files and an abort action
* Readable authentication and network errors, with the technical detail available through **Copy**
* Cleanup of partial downloads left behind when Android kills the app during a transfer
* A Baseline Profile to speed up startup and history scrolling
* SSH connections, with keys generated in the app or imported (RSA or ECDSA, not Ed25519) and server fingerprints confirmed on first use
* File statuses, diffs and commit details
* Commit description, and a confirmed **Reset here** action
* Editing of saved credentials
* Default clone folder, and a warning before cloning an already registered remote
* Optional fetch on reopening the app and periodically in the background (Settings)

These implementations still require reliability and device testing; their presence does not imply release readiness.

## 🚧 Roadmap

See [ROADMAP.md](ROADMAP.md) for version-specific goals, implementation status, and the separation between internal logic work and subsequent functional / UX/UI improvements.

# 📦 Installation

No packaged release is published yet: build the application from source.

## Requirements

* Android Studio, or JDK 21 and the command line
* Android SDK platform 37.2 and build-tools 37.0.0
* An emulator or device running Android 14 or later

## Clone the repository

```bash
git clone https://github.com/ReadOnlyMAIN/android-git-client.git
cd android-git-client
git switch 0.2   # current development code
```

## Run from Android Studio

1. Open Android Studio
2. Select **Open**
3. Choose the cloned project folder
4. Sync Gradle dependencies
5. Run the application on an emulator or Android device

## Build from the command line

```bash
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. On Windows, use `gradlew.bat`.

## Permissions

* **All files access:** repositories live in ordinary folders, so that other applications such as Godot can edit them.
* **Notifications:** progress of clone, fetch, pull and push.
* **Local network:** requested on Android 17 only for Git servers on your local network.
* **Run at startup:** keeps the periodic background fetch, off by default, scheduled after a restart.
