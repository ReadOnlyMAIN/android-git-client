package fr.readonlymain.gitclient.sync

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.SyncSettings
import fr.readonlymain.gitclient.data.preferences.FakeCredentialsPreferences
import fr.readonlymain.gitclient.data.preferences.FakeRepositoriesPreferences
import fr.readonlymain.gitclient.data.preferences.FakeSyncPreferences
import fr.readonlymain.gitclient.data.repository.FakeGitRepository
import fr.readonlymain.gitclient.data.repository.LocalNetworkGate
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AutoFetchTest {
    private val git = FakeGitRepository()
    private val repositories = FakeRepositoriesPreferences()
    private val preferences = FakeSyncPreferences()
    private var now = 0L
    private val autoFetch = AutoFetch(
        git, repositories, FakeCredentialsPreferences(), preferences, LocalNetworkGate.Open
    ) { now }

    private suspend fun addRepository() =
        repositories.addRepository(Repository(name = "a", remoteUrl = "https://example.invalid/a", localPath = "/a"))

    @Test fun `opening the app fetches only when enabled and not too often`() = runTest {
        addRepository()
        autoFetch.fetchOnOpen()
        assertThat(git.lastActionCalled).isNull()

        preferences.setSyncSettings(SyncSettings(fetchOnOpen = true))
        autoFetch.fetchOnOpen()
        assertThat(git.lastActionCalled).isEqualTo("fetch")

        git.lastActionCalled = null
        now = 60_000
        autoFetch.fetchOnOpen()
        assertThat(git.lastActionCalled).isNull()

        now = 600_000
        autoFetch.fetchOnOpen()
        assertThat(git.lastActionCalled).isEqualTo("fetch")
    }
}
