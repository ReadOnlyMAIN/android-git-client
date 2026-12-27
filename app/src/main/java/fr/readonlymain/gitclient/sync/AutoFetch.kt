package fr.readonlymain.gitclient.sync

import android.os.SystemClock
import fr.readonlymain.gitclient.data.preferences.CredentialsPreferences
import fr.readonlymain.gitclient.data.preferences.RepositoriesPreferences
import fr.readonlymain.gitclient.data.preferences.SyncPreferences
import fr.readonlymain.gitclient.data.repository.AndroidLocalNetworkGate
import fr.readonlymain.gitclient.data.repository.GitRepository
import fr.readonlymain.gitclient.data.repository.LocalNetworkGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

private const val REOPEN_INTERVAL_MS = 5 * 60 * 1000L

/** Fetches the saved repositories without asking or reporting anything. */
@Singleton
class AutoFetch(
    private val git: GitRepository,
    private val repositories: RepositoriesPreferences,
    private val credentials: CredentialsPreferences,
    private val preferences: SyncPreferences,
    private val network: LocalNetworkGate,
    private val clock: () -> Long
) {
    @Inject
    constructor(
        git: GitRepository,
        repositories: RepositoriesPreferences,
        credentials: CredentialsPreferences,
        preferences: SyncPreferences,
        network: AndroidLocalNetworkGate
    ) : this(git, repositories, credentials, preferences, network, SystemClock::elapsedRealtime)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val running = Mutex()
    private var lastOpenFetch: Long? = null
    private val fetched = MutableSharedFlow<String>(extraBufferCapacity = 64)

    /** Paths of the repositories that were just fetched. */
    val fetchedRepositories: SharedFlow<String> = fetched.asSharedFlow()

    fun onAppOpened() {
        scope.launch { fetchOnOpen() }
    }

    /** Coming back after a short absence, such as a rotation, does not fetch again. */
    suspend fun fetchOnOpen() {
        try {
            if (!preferences.syncSettingsFlow.first().fetchOnOpen) return
            val last = lastOpenFetch
            if (last != null && clock() - last < REOPEN_INTERVAL_MS) return
            lastOpenFetch = clock()
            fetchAll()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Unreadable preferences are reported by the screens that show them.
        }
    }

    suspend fun fetchAll() = running.withLock {
        val saved = repositories.repositoriesFlow.first()
        val known = credentials.credentialsFlow.first()
        for (repository in saved) {
            if (!network.isAllowed(repository.remoteUrl)) continue
            // A failure, such as a repository without remote, does not stop the others.
            if (git.fetch(repository.localPath, known).isSuccess) fetched.emit(repository.localPath)
        }
    }
}
