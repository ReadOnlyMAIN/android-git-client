package fr.readonlymain.gitclient.ui.screen

import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.transfer.TransferManager
import fr.readonlymain.gitclient.data.model.CommitInfo
import fr.readonlymain.gitclient.ui.components.workspace.WorkspaceCommitLists
import fr.readonlymain.gitclient.ui.viewmodel.WorkspaceUiState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.GitConfig
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.preferences.*
import fr.readonlymain.gitclient.data.repository.DefaultGitRepository
import fr.readonlymain.gitclient.data.repository.RepositoryOperationCoordinator
import fr.readonlymain.gitclient.data.repository.SerializedGitRepository
import fr.readonlymain.gitclient.ui.components.workspace.CommitAction
import fr.readonlymain.gitclient.ui.components.workspace.WorkspaceFileLists
import fr.readonlymain.gitclient.ui.theme.GitClientTheme
import fr.readonlymain.gitclient.ui.theme.ThemeMode
import fr.readonlymain.gitclient.ui.viewmodel.WorkspaceViewModel
import kotlinx.coroutines.runBlocking
import org.eclipse.jgit.api.Git
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class WorkspaceWorkflowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var directory: File? = null

    private fun workspace(withUntrackedFile: Boolean = false): WorkspaceViewModel {
        val root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "workflow-${UUID.randomUUID()}")
        directory = root
        Git.init().setDirectory(root).setInitialBranch("main").call().use { git ->
            File(root, "file.txt").writeText("initial")
            git.add().addFilepattern(".").call()
            git.commit().setMessage("initial").setAuthor("Test", "test@example.invalid")
                .setCommitter("Test", "test@example.invalid").call()
        }
        File(root, "file.txt").writeText("modified")
        if (withUntrackedFile) File(root, "untracked.txt").writeText("untracked")
        val preferences = FakeRepositoriesPreferences()
        val config = FakeGitConfigPreferences()
        runBlocking {
            preferences.addRepository(Repository(name = "workflow", localPath = root.path))
            preferences.saveSelectedRepo(root.path)
            config.setGitConfig(GitConfig(name = "Test", email = "test@example.invalid"))
        }
        lateinit var vm: WorkspaceViewModel
        compose.runOnUiThread {
            vm = WorkspaceViewModel(SerializedGitRepository(DefaultGitRepository(), RepositoryOperationCoordinator()),
                preferences, FakeCredentialsPreferences(), config, TransferManager())
        }
        return vm
    }

    @After fun cleanup() { directory?.deleteRecursively() }

    @Test fun stage_unstage_and_commit_update_real_repository_without_navigation() {
        val vm = workspace()
        compose.setContent {
            val state = vm.uiState.value
            GitClientTheme(ThemeMode.LIGHT) {
                Column(Modifier.fillMaxSize()) {
                    WorkspaceFileLists(state, Modifier.weight(1f), vm::discardSelection, vm::stageSelection,
                        vm::stageAll, vm::unstageSelection, vm::unstageAll, vm::toggleUnstagedFileSelection, vm::toggleStagedFileSelection)
                    CommitAction(vm::onCommit, rememberTextFieldState(), false)
                }
            }
        }
        compose.waitUntil(10_000) { vm.unstagedFiles.value.contains("file.txt") }
        compose.onNodeWithContentDescription("Stage all files").performClick()
        compose.waitUntil(10_000) { vm.stagedFiles.value.contains("file.txt") }
        compose.onNodeWithContentDescription("Unstage all files").performClick()
        compose.waitUntil(10_000) { vm.stagedFiles.value.isEmpty() }
        compose.onNodeWithContentDescription("Stage all files").performClick()
        compose.waitUntil(10_000) { vm.stagedFiles.value.contains("file.txt") }
        compose.onNodeWithText("Commit message").performTextInput("UI validation commit")
        compose.onNodeWithText("Commit", useUnmergedTree = true).performClick()
        compose.waitUntil(10_000) { vm.commitsByRepo.value.any { it.commitMessage == "UI validation commit" } }
        assertThat(vm.stagedFiles.value).isEmpty()
        Git.open(directory!!).use { git -> assertThat(git.log().call().first().shortMessage).isEqualTo("UI validation commit") }
    }

    @Test fun history_shows_a_new_head_commit_without_scrolling() {
        fun commit(number: Int) = CommitInfo("hash$number", "Test", "test@example.invalid", "commit $number", "today")
        var state by mutableStateOf(
            WorkspaceUiState(repositoryPath = "/workflow", repositoryName = "workflow", branchName = "main", commits = (30 downTo 1).map(::commit))
        )
        compose.setContent {
            GitClientTheme(ThemeMode.LIGHT) {
                WorkspaceCommitLists(state, { _, _ -> }, Modifier.fillMaxSize(), rememberTextFieldState(),
                    isCompact = true, onManageFiles = {}, onNewCommit = {})
            }
        }
        compose.onNodeWithText("commit 30").assertIsDisplayed()
        compose.runOnUiThread { state = state.copy(commits = listOf(commit(31)) + state.commits) }
        compose.onNodeWithText("commit 31").assertIsDisplayed()
    }

    @Test fun compact_workspace_opens_and_closes_commit_panel() {
        val vm = workspace()
        compose.setContent {
            GitClientTheme(ThemeMode.LIGHT) {
                WorkspaceScreen(remember { SnackbarHostState() }, isCompact = true, viewModel = vm)
            }
        }
        compose.waitUntil(10_000) { vm.unstagedFiles.value.isNotEmpty() }
        compose.onNodeWithText("New Commit").performClick()
        compose.onNodeWithText("Review commit").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Review commit").assertDoesNotExist()
    }

    @Test fun compact_commit_panel_closes_after_a_successful_commit() {
        val vm = workspace()
        compose.setContent {
            GitClientTheme(ThemeMode.LIGHT) {
                WorkspaceScreen(remember { SnackbarHostState() }, isCompact = true, viewModel = vm)
            }
        }
        compose.waitUntil(10_000) { vm.unstagedFiles.value.contains("file.txt") }
        compose.runOnUiThread { vm.stageAll() }
        compose.waitUntil(10_000) { vm.stagedFiles.value.contains("file.txt") }
        compose.onNodeWithText("New Commit").performClick()
        compose.onNodeWithText("Commit message").performTextInput("Compact commit")
        // The keyboard moves the button while it opens: close it, or the tap can land beside it.
        Espresso.closeSoftKeyboard()
        compose.waitForIdle()
        compose.onNodeWithText("Commit", useUnmergedTree = true).performScrollTo().performClick()
        compose.waitUntil(10_000) { vm.commitsByRepo.value.any { it.commitMessage == "Compact commit" } }
        compose.waitForIdle()
        compose.onNodeWithText("Review commit").assertDoesNotExist()
    }

    @Test fun compact_workspace_summarizes_discard_before_modifying_files() {
        val vm = workspace(withUntrackedFile = true)
        val tracked = File(directory!!, "file.txt")
        val untracked = File(directory!!, "untracked.txt")
        compose.setContent {
            GitClientTheme(ThemeMode.LIGHT) {
                WorkspaceScreen(remember { SnackbarHostState() }, isCompact = true, viewModel = vm)
            }
        }
        compose.waitUntil(10_000) { vm.unstagedFiles.value.size == 2 }
        compose.onNodeWithContentDescription("More commit options").performClick()
        compose.onNodeWithText("Changes").performClick()
        compose.onNodeWithContentDescription("Discard").performClick()
        compose.onNodeWithText("Discard all unstaged changes in 2 files.").assertIsDisplayed()
        compose.onNodeWithText("Untracked files in this list will be permanently deleted.").assertIsDisplayed()
        assertThat(tracked.readText()).isEqualTo("modified")
        assertThat(untracked.exists()).isTrue()

        compose.onNodeWithText(compose.activity.getString(R.string.cancel)).performClick()
        compose.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertThat(tracked.readText()).isEqualTo("modified")
        assertThat(untracked.exists()).isTrue()

        compose.onNodeWithContentDescription("Discard").performClick()
        compose.onNodeWithText("Discard", useUnmergedTree = true).performClick()
        compose.waitUntil(10_000) { vm.unstagedFiles.value.isEmpty() }
        assertThat(tracked.readText()).isEqualTo("initial")
        assertThat(untracked.exists()).isFalse()
    }
}
