package fr.readonlymain.gitclient.ui.viewmodel

import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.UiText
import fr.readonlymain.gitclient.transfer.TransferManager
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.*
import fr.readonlymain.gitclient.data.preferences.*
import fr.readonlymain.gitclient.data.repository.FakeGitRepository
import fr.readonlymain.gitclient.data.repository.GitRepository
import fr.readonlymain.gitclient.util.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.awaitCancellation
import org.junit.Rule
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class WorkspaceReliabilityTest {
    @get:Rule val main = MainDispatcherRule()
    private val preferences = FakeRepositoriesPreferences()
    private val fake = FakeGitRepository()
    private fun viewModel(repository: GitRepository = fake) = WorkspaceViewModel(
        repository, preferences, FakeCredentialsPreferences(), FakeGitConfigPreferences(), TransferManager()
    )

    @Test fun `repositories with the same name can be switched and clear selections`() = runTest {
        val first = Repository(name = "same", localPath = "/first/repo")
        val second = Repository(name = "same", localPath = "/second/repo")
        preferences.addRepository(first); preferences.addRepository(second)
        fake.currentBranch = "develop"
        val vm = viewModel()
        vm.onRepositorySelected(first.localPath)
        vm.toggleUnstagedFileSelection("old.txt")
        vm.toggleStagedFileSelection("old-staged.txt")
        vm.onRepositorySelected(second.localPath)
        assertThat(vm.uiState.value.repositoryPath).isEqualTo(canonicalRepositoryPath(second.localPath))
        assertThat(vm.branchName.value).isEqualTo("develop")
        assertThat(vm.selectedUnstagedFiles.value).isEmpty()
        assertThat(vm.selectedStagedFiles.value).isEmpty()
    }

    @Test fun `a late old repository snapshot cannot overwrite a newer selection`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = object : GitRepository by fake {
            override suspend fun readWorkspace(repoPath: String, historyLimit: Int) =
                super<GitRepository>.readWorkspace(repoPath, historyLimit)
            override suspend fun getCommits(repoPath: String, branchName: String?, limit: Int): List<CommitInfo> {
                if (canonicalRepositoryPath(repoPath) == canonicalRepositoryPath("/old")) {
                    withContext(NonCancellable) { gate.await() }
                    return listOf(CommitInfo("old", "old", "", "old", "", CommitStatus.UNKNOWN))
                }
                return emptyList()
            }
        }
        val vm = viewModel(repository)
        vm.onRepositorySelected("/old")
        vm.onRepositorySelected("/new")
        gate.complete(Unit)
        assertThat(vm.uiState.value.repositoryPath).isEqualTo(canonicalRepositoryPath("/new"))
        assertThat(vm.commitsByRepo.value).isEmpty()
        assertThat(vm.isLoadingCommits.value).isFalse()
    }

    @Test fun `branch changes clear file selections and staging refreshes status`() = runTest {
        fake.statusToReturn = mapOf("unstaged" to setOf("file.txt"))
        val vm = viewModel()
        vm.onRepositorySelected("/repo")
        vm.toggleUnstagedFileSelection("file.txt")
        vm.onBranchSelected(Branch("feature", true, false))
        assertThat(vm.selectedUnstagedFiles.value).isEmpty()
        vm.toggleUnstagedFileSelection("file.txt")
        fake.statusToReturn = mapOf("staged" to setOf("file.txt"))
        vm.stageSelection()
        assertThat(vm.stagedFiles.value).containsExactly("file.txt")
        assertThat(vm.unstagedFiles.value).isEmpty()
    }

    @Test fun `duplicate imports report an error and preserve the original entry`() = runTest {
        val vm = RepositoriesViewModel(fake, preferences, FakeCredentialsPreferences(), TransferManager())
        vm.uiEvent.test {
            vm.startImport("/repo")
            assertThat(awaitItem()).isInstanceOf(UiEvent.Success::class.java)
            vm.startImport("/repo/.")
            val error = awaitItem() as UiEvent.Error
            assertThat(error.message.toString()).contains("already imported")
            assertThat(preferences.repositoriesFlow.first()).hasSize(1)
        }
    }

    @Test fun `canonical aliases are rejected by the repository uniqueness rule`() {
        val existing = Repository(localPath = "/repo")
        assertThat(runCatching {
            requireUniqueRepository(listOf(existing), Repository(localPath = "/repo/child/.."))
        }.isFailure).isTrue()
    }

    @Test fun `remote cancellation clears busy state and emits no failure`() = runTest {
        val repository = object : GitRepository by fake {
            override suspend fun fetch(repoPath: String, credentials: List<GitCredential>, onProgress: (String, Float) -> Unit): Result<Unit> = awaitCancellation()
        }
        val vm = viewModel(repository)
        vm.onRepositorySelected("/repo")
        vm.uiEvent.test {
            vm.onSynchronize()
            assertThat(vm.isSynchronizing.value).isTrue()
            vm.onSynchronize()
            assertThat(vm.isSynchronizing.value).isFalse()
            expectNoEvents()
        }
    }

    @Test fun `cancelled pull refreshes state after repository changes`() = runTest {
        val commit = CommitInfo("new", "Author", "", "Pulled commit", "", CommitStatus.SYNCED)
        val repository = object : GitRepository by fake {
            override suspend fun pull(repoPath: String, credentials: List<GitCredential>, identity: GitConfig, onProgress: (String, Float) -> Unit): Result<Unit> {
                fake.commitsToReturn = listOf(commit)
                fake.statusToReturn = mapOf("unstaged" to setOf("conflict.txt"))
                fake.trackingStatusToReturn = 0 to 0
                awaitCancellation()
            }
        }
        fake.trackingStatusToReturn = 0 to 1
        val vm = viewModel(repository)
        vm.onRepositorySelected("/repo")

        vm.uiEvent.test {
            assertThat(vm.needPull.value).isTrue()
            vm.onPull()
            assertThat(vm.isPulling.value).isTrue()
            assertThat(vm.commitsByRepo.value).isEmpty()
            vm.onPull()

            assertThat(awaitItem().message).isEqualTo(UiText.Res(R.string.pull_cancelled))
            assertThat(vm.isPulling.value).isFalse()
            assertThat(vm.needPull.value).isFalse()
            assertThat(vm.commitsByRepo.value).containsExactly(commit)
            assertThat(vm.unstagedFiles.value).containsExactly("conflict.txt")
            expectNoEvents()
        }
    }

    @Test fun `failed branch persistence refreshes the checked out workspace`() = runTest {
        val commit = CommitInfo("feature", "Author", "", "Feature commit", "", CommitStatus.SYNCED)
        val repository = object : GitRepository by fake {
            override suspend fun checkoutBranch(repoPath: String, branch: Branch): Result<String> {
                fake.commitsToReturn = listOf(commit)
                fake.statusToReturn = mapOf("unstaged" to setOf("feature.txt"))
                fake.trackingStatusToReturn = 1 to 0
                return fake.checkoutBranch(repoPath, branch)
            }
        }
        val failingPreferences = object : RepositoriesPreferences by preferences {
            override suspend fun saveSelectedBranch(branchName: String) {
                error("disk unavailable")
            }
        }
        fake.statusToReturn = mapOf("unstaged" to setOf("main.txt"))
        val vm = WorkspaceViewModel(repository, failingPreferences, FakeCredentialsPreferences(), FakeGitConfigPreferences(), TransferManager())
        vm.onRepositorySelected("/repo")
        vm.toggleUnstagedFileSelection("main.txt")

        vm.uiEvent.test {
            vm.onBranchSelected(Branch("feature", true, false))

            assertThat((awaitItem() as UiEvent.Error).message.let { (it as UiText.Res).id }).isEqualTo(R.string.error_save_branch)
            assertThat(vm.branchName.value).isEqualTo("feature")
            assertThat(vm.commitsByRepo.value).containsExactly(commit)
            assertThat(vm.unstagedFiles.value).containsExactly("feature.txt")
            assertThat(vm.selectedUnstagedFiles.value).isEmpty()
            assertThat(vm.needPush.value).isTrue()
            assertThat(preferences.selectedBranchFlow.first()).isNull()
            expectNoEvents()
        }
    }

    @Test fun `queued mutations cannot run in a newly checked out branch`() = runTest {
        val gate = CompletableDeferred<Unit>()
        var staged = false
        val repository = object : GitRepository by fake {
            override suspend fun checkoutBranch(repoPath: String, branch: Branch): Result<String> {
                gate.await()
                fake.currentBranch = branch.name
                return Result.success(branch.name)
            }
            override suspend fun stageFiles(repoPath: String, filePatterns: List<String>): Result<Unit> {
                staged = true
                return Result.success(Unit)
            }
        }
        fake.statusToReturn = mapOf("unstaged" to setOf("file.txt"))
        val vm = viewModel(repository)
        vm.onRepositorySelected("/repo")
        vm.toggleUnstagedFileSelection("file.txt")
        vm.onBranchSelected(Branch("feature", true, false))
        vm.stageSelection()
        gate.complete(Unit)
        assertThat(staged).isFalse()
        assertThat(vm.branchName.value).isEqualTo("feature")
    }

    @Test fun `successful commit remains successful when the following refresh fails`() = runTest {
        var failRefresh = false
        val repository = object : GitRepository by fake {
            override suspend fun readWorkspace(repoPath: String, historyLimit: Int): WorkspaceSnapshot {
                if (failRefresh) error("refresh unavailable")
                return fake.readWorkspace(repoPath, historyLimit)
            }
        }
        fake.statusToReturn = mapOf("staged" to setOf("file.txt"))
        val vm = viewModel(repository)
        vm.onRepositorySelected("/repo")
        failRefresh = true
        var saved = false
        vm.uiEvent.test {
            vm.onCommit("commit") { saved = true }
            assertThat((awaitItem() as UiEvent.Error).message).isEqualTo(UiText.Res(R.string.error_refresh_completed))
            assertThat(awaitItem()).isInstanceOf(UiEvent.Success::class.java)
            assertThat(saved).isTrue()
        }
    }

    @Test fun `refresh failure does not hide the original Git rejection`() = runTest {
        var failRefresh = false
        val rejection = IllegalStateException("original push rejection")
        val repository = object : GitRepository by fake {
            override suspend fun readWorkspace(repoPath: String, historyLimit: Int): WorkspaceSnapshot {
                if (failRefresh) error("secondary refresh failure")
                return fake.readWorkspace(repoPath, historyLimit)
            }
            override suspend fun push(repoPath: String, credentials: List<GitCredential>, onProgress: (String, Float) -> Unit) = Result.failure<Unit>(rejection)
        }
        val vm = viewModel(repository)
        vm.onRepositorySelected("/repo")
        failRefresh = true
        vm.uiEvent.test {
            vm.onPush()
            assertThat((awaitItem() as UiEvent.Error).message.toString()).contains("original push rejection")
            assertThat(rejection.suppressed).hasLength(1)
            assertThat(vm.isPushing.value).isFalse()
        }
    }

    @Test fun `failed selection persistence restores the previous workspace`() = runTest {
        val preferences = object : RepositoriesPreferences by this@WorkspaceReliabilityTest.preferences {
            override suspend fun saveSelectedRepo(path: String) {
                if (path == canonicalRepositoryPath("/bad")) error("disk unavailable")
                this@WorkspaceReliabilityTest.preferences.saveSelectedRepo(path)
            }
        }
        val vm = WorkspaceViewModel(fake, preferences, FakeCredentialsPreferences(), FakeGitConfigPreferences(), TransferManager())
        vm.onRepositorySelected("/good")
        vm.uiEvent.test {
            vm.onRepositorySelected("/bad")
            assertThat((awaitItem() as UiEvent.Error).message).isEqualTo(UiText.Res(R.string.error_save_selection))
            assertThat(vm.uiState.value.repositoryPath).isEqualTo(canonicalRepositoryPath("/good"))
        }
    }
}
