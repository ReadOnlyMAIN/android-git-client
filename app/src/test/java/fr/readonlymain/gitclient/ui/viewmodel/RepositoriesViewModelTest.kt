package fr.readonlymain.gitclient.ui.viewmodel

import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.UiText
import fr.readonlymain.gitclient.transfer.TransferManager
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.UiEvent
import fr.readonlymain.gitclient.data.preferences.FakeRepositoriesPreferences
import fr.readonlymain.gitclient.data.preferences.FakeCredentialsPreferences
import fr.readonlymain.gitclient.data.repository.FakeGitRepository
import fr.readonlymain.gitclient.util.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RepositoriesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var viewModel: RepositoriesViewModel
    private lateinit var fakeRepository: FakeGitRepository
    private lateinit var fakeRepoPrefs: FakeRepositoriesPreferences

    @Before
    fun setup() {
        fakeRepository = FakeGitRepository()
        fakeRepoPrefs = FakeRepositoriesPreferences()

        viewModel = RepositoriesViewModel(
            gitRepository = fakeRepository,
            repositoriesPreferences = fakeRepoPrefs,
            credentialsPreferences = FakeCredentialsPreferences(), TransferManager()
        )
    }

    @Test
    fun `startClone success should save repository and emit success event`() = runTest {
        // Given
        val url = "https://github.com/test/repo.git"
        val localPath = "/storage/emulated/0/Download"
        fakeRepository.shouldFail = false

        viewModel.uiEvent.test {
            // When
            viewModel.startClone(url, localPath)

            // Then
            val event = awaitItem()
            assertThat(event).isInstanceOf(UiEvent.Success::class.java)
            assertThat((event as UiEvent.Success).message).isEqualTo(UiText.Res(R.string.cloned))
            
            fakeRepoPrefs.repositoriesFlow.test {
                val repos = awaitItem()
                assertThat(repos).hasSize(1)
                assertThat(repos[0].remoteUrl).isEqualTo(url)
                assertThat(repos[0].localPath).isEqualTo("/fake/path")
            }
        }
    }

    @Test
    fun `startClone failure should emit error event`() = runTest {
        // Given
        val url = "https://github.com/test/repo.git"
        val localPath = "/storage/emulated/0/Download"
        fakeRepository.shouldFail = true
        fakeRepository.lastError = "Clone failed"

        viewModel.uiEvent.test {
            // When
            viewModel.startClone(url, localPath)

            // Then
            val event = awaitItem()
            assertThat(event).isInstanceOf(UiEvent.Error::class.java)
            assertThat((event as UiEvent.Error).message.toString()).contains("Clone failed")
        }
    }

    @Test
    fun `startImport success should save repository and emit success event`() = runTest {
        // Given
        val localPath = "/storage/emulated/0/ExistingRepo"
        fakeRepository.shouldFail = false

        viewModel.uiEvent.test {
            // When
            viewModel.startImport(localPath)

            // Then
            val event = awaitItem()
            assertThat(event).isInstanceOf(UiEvent.Success::class.java)
            assertThat((event as UiEvent.Success).message).isEqualTo(UiText.Res(R.string.imported))

            fakeRepoPrefs.repositoriesFlow.test {
                val repos = awaitItem()
                assertThat(repos).hasSize(1)
                assertThat(repos[0].localPath).isEqualTo("/fake/path")
            }
        }
    }

    @Test
    fun `editRepository success should update preferences`() = runTest {
        // Given
        val repo = Repository(name = "Old Name", remoteUrl = "url", localPath = "/path", username = "user")
        fakeRepoPrefs.addRepository(repo)
        val updatedRepo = repo.copy(name = "New Name")
        fakeRepository.shouldFail = false

        // When
        viewModel.editRepository(updatedRepo)

        // Then
        fakeRepoPrefs.repositoriesFlow.test {
            val repos = awaitItem()
            assertThat(repos.find { it.id == repo.id }?.name).isEqualTo("New Name")
        }
    }

    @Test
    fun `deleting a repository keeps its files by default`() = runTest {
        val repo = Repository(name = "repo", remoteUrl = "url", localPath = "/path", username = "")
        fakeRepoPrefs.addRepository(repo)

        viewModel.deleteRepository(repo)
        runCurrent()

        assertThat(fakeRepository.lastActionCalled).isNull()
        fakeRepoPrefs.repositoriesFlow.test { assertThat(awaitItem()).isEmpty() }
    }

    @Test
    fun `failed file deletion keeps the repository listed`() = runTest {
        val repo = Repository(name = "repo", remoteUrl = "url", localPath = "/path", username = "")
        fakeRepoPrefs.addRepository(repo)
        fakeRepository.shouldFail = true

        viewModel.uiEvent.test {
            viewModel.deleteRepository(repo, deleteFiles = true)
            assertThat(awaitItem()).isInstanceOf(UiEvent.Error::class.java)
        }
        fakeRepoPrefs.repositoriesFlow.test { assertThat(awaitItem()).containsExactly(repo) }
    }

    @Test
    fun `files are not deleted when the folder contains another repository`() = runTest {
        val outer = Repository(name = "outer", remoteUrl = "url", localPath = "/path", username = "")
        val inner = Repository(name = "inner", remoteUrl = "url", localPath = "/path/inner", username = "")
        fakeRepoPrefs.addRepository(outer)
        fakeRepoPrefs.addRepository(inner)

        viewModel.uiEvent.test {
            viewModel.deleteRepository(outer, deleteFiles = true)
            assertThat(awaitItem()).isInstanceOf(UiEvent.Error::class.java)
        }
        assertThat(fakeRepository.lastActionCalled).isNull()
    }
}
