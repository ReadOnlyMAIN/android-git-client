package fr.readonlymain.gitclient.ui.viewmodel

import fr.readonlymain.gitclient.data.model.UiText
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.transfer.TransferKind
import kotlinx.coroutines.test.advanceTimeBy
import fr.readonlymain.gitclient.data.model.BlockChoice
import fr.readonlymain.gitclient.data.model.ConflictBlock
import fr.readonlymain.gitclient.data.model.ConflictFile
import fr.readonlymain.gitclient.data.model.FileConflict
import fr.readonlymain.gitclient.data.model.MergeState
import fr.readonlymain.gitclient.data.model.GitConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import fr.readonlymain.gitclient.transfer.TransferManager
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.BlockSelection
import fr.readonlymain.gitclient.data.model.Branch
import fr.readonlymain.gitclient.data.model.DiffLine
import fr.readonlymain.gitclient.data.model.DiffLineKind
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.data.model.FileDiff
import fr.readonlymain.gitclient.data.model.CommitInfo
import fr.readonlymain.gitclient.data.model.CommitStatus
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.UiEvent
import fr.readonlymain.gitclient.data.preferences.FakeCredentialsPreferences
import fr.readonlymain.gitclient.data.preferences.FakeGitConfigPreferences
import fr.readonlymain.gitclient.data.preferences.FakeRepositoriesPreferences
import fr.readonlymain.gitclient.data.repository.FakeGitRepository
import fr.readonlymain.gitclient.util.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkspaceViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var viewModel: WorkspaceViewModel
    private lateinit var fakeRepository: FakeGitRepository
    private lateinit var fakeRepoPrefs: FakeRepositoriesPreferences
    private lateinit var fakeCredPrefs: FakeCredentialsPreferences
    private lateinit var fakeConfigPrefs: FakeGitConfigPreferences

    private val testRepo = Repository(
        name = "TestRepo",
        remoteUrl = "https://github.com/test/repo.git",
        localPath = "/fake/path",
        username = "testuser"
    )

    @Before
    fun setup() {
        fakeRepository = FakeGitRepository()
        fakeRepoPrefs = FakeRepositoriesPreferences()
        fakeCredPrefs = FakeCredentialsPreferences()
        fakeConfigPrefs = FakeGitConfigPreferences()

        viewModel = WorkspaceViewModel(
            gitRepository = fakeRepository,
            repositoriesPreferences = fakeRepoPrefs,
            credentialsPreferences = fakeCredPrefs,
            gitConfigPreferences = fakeConfigPrefs, transfers = TransferManager(),
            io = mainDispatcherRule.testDispatcher
        )
    }

    //region Initialization
    @Test
    fun `initial state should load repositories from preferences`() = runTest {
        // Given
        fakeRepoPrefs.addRepository(testRepo)

        // Then
        assertThat(viewModel.repositories.first { it.isNotEmpty() }).containsExactly(testRepo)
    }
    //endregion

    @Test
    fun `deleting several branches only reaches the server for those that are nowhere else`() = runTest {
        fakeRepoPrefs.saveSelectedRepo(testRepo.localPath)
        runCurrent()

        viewModel.onBranchesDeleted(
            listOf(
                Branch("local", isLocal = true, isRemote = false),
                Branch("both", isLocal = true, isRemote = true),
                Branch("server", isLocal = false, isRemote = true)
            ),
            forceDelete = false
        )
        runCurrent()

        assertThat(fakeRepository.deletions).containsExactly("local" to false, "both" to false, "server" to true)
    }

    @Test
    fun `deleting one ticked branch reports it in the singular`() = runTest {
        fakeRepoPrefs.saveSelectedRepo(testRepo.localPath)
        runCurrent()

        viewModel.uiEvent.test {
            viewModel.onBranchesDeleted(listOf(Branch("old", isLocal = true, isRemote = false)), forceDelete = false)

            assertThat((awaitItem() as UiEvent.Success).message)
                .isEqualTo(UiText.Plural(R.plurals.branches_deleted, 1))
        }
    }

    @Test
    fun `picking blocks takes a file in part until all or none are picked`() = runTest {
        fakeRepository.statusToReturn = mapOf("unstaged" to setOf("a.gd"), "staged" to emptySet())
        fakeRepository.diffToReturn = FileDiff(
            lines = listOf(DiffLine(DiffLineKind.HUNK, "@@", hunk = 0), DiffLine(DiffLineKind.HUNK, "@@", hunk = 1)),
            blockVersion = "v1"
        )
        fakeRepoPrefs.saveSelectedRepo(testRepo.localPath)
        runCurrent()
        viewModel.onShowDiff("a.gd", DiffSource.Changes)
        runCurrent()

        viewModel.onToggleBlock(1)
        assertThat(viewModel.uiState.value.selected).containsExactly("a.gd")
        assertThat(viewModel.uiState.value.blocks).containsExactly("a.gd", BlockSelection("v1", setOf(1)))

        viewModel.onToggleBlock(0)
        assertThat(viewModel.uiState.value.selected).containsExactly("a.gd")
        assertThat(viewModel.uiState.value.blocks).isEmpty()

        viewModel.onToggleBlock(0)
        viewModel.onToggleBlock(1)
        assertThat(viewModel.uiState.value.selected).isEmpty()
        assertThat(viewModel.uiState.value.blocks).isEmpty()

        // The file is edited elsewhere: what was picked no longer means anything.
        viewModel.onToggleBlock(1)
        fakeRepository.diffToReturn = FileDiff(blockVersion = "v2")
        viewModel.onShowDiff("a.gd", DiffSource.Changes)
        runCurrent()
        assertThat(viewModel.uiState.value.selected).isEmpty()
        assertThat(viewModel.uiState.value.blocks).isEmpty()
    }

    //region Repository & Branch Selection
    @Test
    fun `onRepositorySelected should update current repo and refresh data`() = runTest {
        // Given
        fakeRepoPrefs.addRepository(testRepo)
        val commits =
            listOf(CommitInfo("hash", "Author", "email", "Message", "Date", CommitStatus.SYNCED))
        fakeRepository.commitsToReturn = commits

        viewModel.repositories.test {
            var initialList = awaitItem()
            if (initialList.isEmpty()) initialList = awaitItem()
            assertThat(initialList).containsExactly(testRepo)

            // When
            viewModel.onRepositorySelected(testRepo.localPath)

            // Then
            assertThat(viewModel.repoName.value).isEqualTo("TestRepo")
            assertThat(fakeRepository.lastActionCalled).isEqualTo("getRepoStatus") // refreshCommitList call
            assertThat(viewModel.commitsByRepo.value).isEqualTo(commits)
        }
    }

    @Test
    fun `onBranchSelected should checkout and update branch name`() = runTest {
        // Given
        fakeRepoPrefs.saveSelectedRepo(testRepo.localPath)
        val newBranch = Branch("develop", isLocal = true, isRemote = false)

        // When
        viewModel.onBranchSelected(newBranch)

        // Then
        assertThat(viewModel.branchName.value).isEqualTo("develop")
        assertThat(fakeRepository.lastActionCalled).isEqualTo("getRepoStatus")
    }
    //endregion

    //region Distant Operations
    @Test
    fun `onPull success should refresh without success notification`() = runTest {
        // Given
        fakeRepoPrefs.saveSelectedRepo(testRepo.localPath)
        fakeRepository.shouldFail = false

        viewModel.uiEvent.test {
            // When
            viewModel.onPull()

            // Then
            runCurrent()
            expectNoEvents()
            assertThat(fakeRepository.lastActionCalled).isEqualTo("getRepoStatus")
            assertThat(viewModel.isPulling.value).isFalse()
        }
    }

    @Test
    fun `onPull failure should emit error event`() = runTest {
        // Given
        fakeRepoPrefs.saveSelectedRepo(testRepo.localPath)
        fakeRepository.shouldFail = true
        fakeRepository.lastError = "Network error"

        viewModel.uiEvent.test {
            // When
            viewModel.onPull()

            // Then
            val event = awaitItem()
            assertThat(event).isInstanceOf(UiEvent.Error::class.java)
            assertThat((event as UiEvent.Error).message.toString()).contains("Network error")
        }
    }

    @Test
    fun `onSynchronize success should refresh without success notification`() = runTest {
        // Given
        fakeRepoPrefs.saveSelectedRepo(testRepo.localPath)
        fakeRepository.shouldFail = false

        viewModel.uiEvent.test {
            // When
            viewModel.onSynchronize()

            // Then
            runCurrent()
            expectNoEvents()
            assertThat(fakeRepository.lastActionCalled).isEqualTo("getRepoStatus")
            assertThat(viewModel.isSynchronizing.value).isFalse()
        }
    }

    @Test
    fun `onPush success should refresh without success notification`() = runTest {
        // Given
        fakeRepoPrefs.saveSelectedRepo(testRepo.localPath)
        fakeRepository.shouldFail = false

        viewModel.uiEvent.test {
            // When
            viewModel.onPush()

            // Then
            runCurrent()
            expectNoEvents()
            assertThat(fakeRepository.lastActionCalled).isEqualTo("getRepoStatus")
            assertThat(viewModel.isPushing.value).isFalse()
        }
    }
    //endregion

    //region Selection and discard
    private fun TestScope.openWith(vararg entries: Pair<String, Set<String>>) {
        fakeRepository.statusToReturn = mapOf(*entries)
        backgroundScope.launch { fakeRepoPrefs.saveSelectedRepo(testRepo.localPath) }
        runCurrent()
    }

    @Test
    fun `files staged elsewhere arrive selected and others do not`() = runTest {
        openWith("staged" to setOf("staged.kt"), "unstaged" to setOf("edited.kt"))

        assertThat(viewModel.selectedFiles.value).containsExactly("staged.kt")
        viewModel.onFilesChecked(listOf("edited.kt", "unknown.kt"), true)
        assertThat(viewModel.selectedFiles.value).containsExactly("staged.kt", "edited.kt")
        viewModel.onFilesChecked(listOf("staged.kt"), false)
        assertThat(viewModel.selectedFiles.value).containsExactly("edited.kt")
    }

    @Test
    fun `discard picks its own files and keeps the commit selection`() = runTest {
        openWith("unstaged" to setOf("change.kt", "other.kt"))
        viewModel.onFilesChecked(listOf("other.kt"), true)

        viewModel.onStartDiscard("change.kt")
        viewModel.onRequestDiscard()
        assertThat(viewModel.uiState.value.discardRequest).isEqualTo(DiscardRequest(listOf("change.kt")))
        assertThat(fakeRepository.lastFilePatterns).isNull()

        viewModel.confirmDiscard()
        runCurrent()
        assertThat(fakeRepository.lastFilePatterns).containsExactly("change.kt")
        assertThat(viewModel.selectedFiles.value).containsExactly("other.kt")
        assertThat(viewModel.uiState.value.discardSelection).isNull()
    }

    @Test
    fun `a canceled discard changes nothing`() = runTest {
        openWith("unstaged" to setOf("change.kt"))

        viewModel.onStartDiscard()
        viewModel.onRequestDiscard()
        assertThat(viewModel.uiState.value.discardRequest).isNull()
        viewModel.onFilesChecked(listOf("change.kt"), true)
        viewModel.onRequestDiscard()
        viewModel.onCancelDiscard()
        viewModel.confirmDiscard()
        runCurrent()

        assertThat(fakeRepository.lastFilePatterns).isNull()
        assertThat(viewModel.selectedFiles.value).isEmpty()
    }

    @Test
    fun `conflicts and merged files cannot be discarded nor merged files left out`() = runTest {
        openWith("staged" to setOf("merged.kt"), "conflicts" to setOf("conflict.kt"))
        // The fake reports a merge only through the status model.
        val state = viewModel.uiState.value.let { it.copy(status = it.status.copy(operationInProgress = true)) }

        assertThat(state.lockedFiles).containsExactly("merged.kt")
        assertThat(state.discardableFiles).isEmpty()
        assertThat(state.canCommit).isTrue()
    }
    @Test
    fun `a conflict is settled once every block is picked, then reviewed`() = runTest {
        fakeRepository.mergeState = MergeState(unresolved = listOf(ConflictFile("conflict.kt", 2, false)))
        val block = ConflictBlock(null, listOf("a"), listOf("b"))
        fakeRepository.conflictToReturn =
            FileConflict("conflict.kt", null, null, listOf(block, block), wholeVersion = false, version = "1")
        openWith("conflicts" to setOf("conflict.kt"))
        assertThat(viewModel.uiState.value.showConflicts).isTrue()

        viewModel.onOpenConflict("conflict.kt")
        runCurrent()
        viewModel.onChooseBlock(0, BlockChoice.OURS)
        viewModel.onResolveConflict()
        runCurrent()
        assertThat(fakeRepository.lastBlockChoices).isNull()

        viewModel.onChooseBlock(1, BlockChoice.BOTH)
        viewModel.onResolveConflict()
        runCurrent()
        assertThat(fakeRepository.lastBlockChoices).containsExactly(BlockChoice.OURS, BlockChoice.BOTH).inOrder()
        assertThat(viewModel.uiState.value.conflict).isNull()
        assertThat(viewModel.uiState.value.showConflicts).isTrue()

        viewModel.onConflictsReviewed()
        assertThat(viewModel.uiState.value.showConflicts).isFalse()
    }
    @Test
    fun `a successful transfer shows its result for a moment`() = runTest {
        openWith("staged" to emptySet())

        viewModel.onPush()
        runCurrent()
        assertThat(viewModel.uiState.value.transferResult?.kind).isEqualTo(TransferKind.PUSH)

        advanceTimeBy(2_001)
        assertThat(viewModel.uiState.value.transferResult).isNull()
    }

    @Test
    fun `a transfer keeps its bar until its result takes its place`() = runTest {
        openWith("staged" to emptySet())
        val hold = CompletableDeferred<Unit>()
        fakeRepository.hold = hold

        viewModel.onPush()
        runCurrent()
        assertThat(viewModel.uiState.value.transfer?.key?.kind).isEqualTo(TransferKind.PUSH)
        assertThat(viewModel.uiState.value.transferResult).isNull()

        hold.complete(Unit)
        runCurrent()
        assertThat(viewModel.uiState.value.transfer).isNull()
        assertThat(viewModel.uiState.value.transferResult?.kind).isEqualTo(TransferKind.PUSH)
    }

    @Test
    fun `a checkout keeps the color of every branch`() = runTest {
        openWith("staged" to emptySet())
        val colors = viewModel.uiState.value.branchColors

        viewModel.onBranchSelected(Branch("develop", isLocal = true, isRemote = false))
        runCurrent()

        assertThat(viewModel.uiState.value.branchName).isEqualTo("develop")
        assertThat(viewModel.uiState.value.branchColors).containsAtLeastEntriesIn(colors)
    }

    @Test
    fun `a checkout is shown as running until the workspace is read again`() = runTest {
        openWith("staged" to emptySet())
        val hold = CompletableDeferred<Unit>()
        fakeRepository.hold = hold

        viewModel.onBranchSelected(Branch("develop", isLocal = true, isRemote = false))
        runCurrent()
        assertThat(viewModel.uiState.value.working).isEqualTo(UiText.Res(R.string.switching_to, "develop"))

        hold.complete(Unit)
        runCurrent()
        assertThat(viewModel.uiState.value.working).isNull()
        assertThat(viewModel.uiState.value.branchName).isEqualTo("develop")
    }

    @Test
    fun `a branch deletion is named while it runs`() = runTest {
        openWith("staged" to emptySet())
        val hold = CompletableDeferred<Unit>()
        fakeRepository.hold = hold

        viewModel.onBranchDeleted(Branch("old", isLocal = true, isRemote = true), true, false)
        runCurrent()
        assertThat(viewModel.uiState.value.working).isEqualTo(UiText.Res(R.string.deleting_branch, "old"))

        hold.complete(Unit)
        runCurrent()
        assertThat(viewModel.uiState.value.working).isNull()
    }

    @Test
    fun `a discard is named while it runs`() = runTest {
        openWith("staged" to emptySet(), "unstaged" to setOf("a.gd"))
        val hold = CompletableDeferred<Unit>()
        fakeRepository.hold = hold

        viewModel.onDiscardFile("a.gd")
        viewModel.confirmDiscard()
        runCurrent()
        assertThat(viewModel.uiState.value.working).isEqualTo(UiText.Res(R.string.discarding_file, "a.gd"))

        hold.complete(Unit)
        runCurrent()
        assertThat(viewModel.uiState.value.working).isNull()
    }

    @Test
    fun `a refresh during an operation keeps the chosen view`() = runTest {
        openWith("staged" to emptySet())
        val hold = CompletableDeferred<Unit>()
        fakeRepository.hold = hold
        viewModel.onBranchSelected(Branch("develop", isLocal = true, isRemote = false))
        runCurrent()

        viewModel.onShowAllBranches(true)
        viewModel.onResume()
        runCurrent()
        assertThat(viewModel.uiState.value.showAllBranches).isTrue()

        hold.complete(Unit)
        runCurrent()
        assertThat(viewModel.uiState.value.showAllBranches).isTrue()
    }
    //endregion

    //region Commit Operations
    @Test
    fun `onCommit with empty message should do nothing`() = runTest {
        // Given
        fakeRepoPrefs.saveSelectedRepo(testRepo.localPath)
        val previousAction = fakeRepository.lastActionCalled

        // When
        viewModel.onCommit("", onCommitSuccess = {})

        // Then
        assertThat(fakeRepository.lastActionCalled).isEqualTo(previousAction)
    }

    @Test
    fun `onCommit success should refresh and notify`() = runTest {
        fakeConfigPrefs.setGitConfig(GitConfig(name = "Test", email = "test@example.invalid"))
        // Given
        // Simulate staged files
        fakeRepository.statusToReturn =
            mapOf("staged" to setOf("file.kt"), "unstaged" to emptySet())

        // Force refresh to update internal stagedFiles state in VM
        fakeRepoPrefs.saveSelectedRepo(testRepo.localPath)

        var successCallbackCalled = false

        viewModel.uiEvent.test {
            // When
            viewModel.onCommit("Initial commit", onCommitSuccess = { successCallbackCalled = true })

            // Then
            assertThat(awaitItem()).isInstanceOf(UiEvent.Success::class.java)
            assertThat(successCallbackCalled).isTrue()
            assertThat(fakeRepository.lastActionCalled).isEqualTo("getRepoStatus") // Part of refresh
        }
    }
    //endregion

}
