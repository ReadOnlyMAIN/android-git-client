# Architecture

AGit Client keeps all application code in the `app` module. Separate feature modules or a mandatory use-case layer are not needed at its current size. The `baselineprofile` module only holds the profile generator and the startup benchmark, and ships nothing.

## Dependency direction

```text
Activity / navigation routes
    -> ViewModels and read-only presentation state
        -> GitRepository / preference interfaces
            -> serialized JGit implementation / DataStore / Android Keystore
```

* `SettingsScreen` and workspace components receive state and callbacks. They do not construct preferences, access tokens from storage, or execute Git commands.
* `SettingsViewModel` owns settings observation, serialized writes, and safe error reporting. Only credential metadata is exposed in its UI state. Forms close only after successful persistence.
* `RepositoriesViewModel` loads credentials when cloning. A corrupt credential store is an operation failure, not an empty credential collection.
* `WorkspaceViewModel` captures repository context before queuing actions and ignores stale snapshots. A completed mutation and a failed refresh are distinct outcomes; refresh errors must not hide an original Git rejection.
* `SerializedGitRepository` serializes repository reads and writes by canonical path. `readWorkspace` holds the same lock across the whole snapshot, not a separate lock for each field.
* Branch models preserve full refs. A branch's display name must never determine which remote ref gets deleted.

The repository lock is **in-process only**. It does not prevent another application from modifying project files; JGit's filesystem locking and error handling remain necessary.

Operations that can lose local content check the repository again before they write:

* A hard reset is revalidated just before it runs, and refused if it would overwrite untracked content or if the index or uncommitted contents changed since the preview.
* Undoing a conflict resolution is refused if the file or its index entries no longer are what the resolution left.

These checks narrow the window but give no atomicity with other applications writing to the repository.

Every transport goes through `safeGitTransport`, which keeps TLS verification on whatever a Git configuration says. A new transport command must use it.

## Long-running transfers

Clone, fetch, pull and push belong to `TransferManager`, an application-scoped singleton, not to a ViewModel. A screen only starts, observes and cancels them, so leaving the screen or the app does not interrupt them. A transfer is identified by its kind and repository path; starting it twice returns the running one.

`TransferJobService` is a user-initiated data transfer job. It performs no Git work: while it runs, Android keeps the process alive and awake, and the service mirrors the manager's state in a notification refreshed at most twice per second. The job can only be scheduled while the app is visible; if scheduling fails, the transfer still runs without that protection. The notification's cancel action stops every transfer. Stopping the app from the system task manager kills the process, and an interrupted Git operation is not resumed.

A result notification is posted only when the app is not on screen. Without the notification permission, transfers still run and the notifications stay hidden.

## Permissions for remotes

The app targets API 37, where reaching a server of the local network needs `ACCESS_LOCAL_NETWORK`. `DefaultGitRepository` calls `LocalNetworkGate` with the actual remote URL before any network operation; the Android implementation resolves the host and, only for local addresses, waits for the user's answer. Remotes on the internet never trigger the request.

`PermissionRequests` is the single place that shows permission dialogs, one at a time, because Android refuses a request made while another one is on screen.

## State and lifecycle

Settings use a read-only `StateFlow`. Workspace exposes one read-only Compose state with compatibility projections. Both approaches retain a single state owner in the ViewModel.

Flow collection in routes is lifecycle-aware. Notification channels retain errors produced before the UI starts collecting, and are consumed by one presentation observer. Cancellation is propagated rather than shown as an operation error.

Persisted repository selection and Git's actual HEAD rebuild workspace state after process recreation. Do not save authentication tokens in Android saved state. A transfer interrupted by process death is not resumed; an interrupted clone can leave a partial directory.

## Persistence and cryptography

`CredentialPersistence` handles transactional read/decrypt/transform/encrypt/write. `AndroidKeystoreCredentialCipher` exclusively owns AES-GCM and device-bound key access. Missing keys and malformed ciphertext are explicit failures; decryption never creates a replacement key.

The existing key alias and encrypted payload format are preserved. Settings containing encrypted credentials are excluded from backup and device transfer. Tests use isolated aliases and files, never production credentials.

## Further changes

Add a domain service when a workflow is reused or becomes too complex for a ViewModel. Split JGit implementations further when adding large features, rather than creating empty abstraction layers now. Keep protocol policies and ref interpretation outside composables.
