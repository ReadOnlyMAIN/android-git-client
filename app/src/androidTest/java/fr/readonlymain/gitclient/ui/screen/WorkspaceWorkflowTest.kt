package fr.readonlymain.gitclient.ui.screen

import fr.readonlymain.gitclient.transfer.TransferManager
import fr.readonlymain.gitclient.data.model.CommitInfo
import fr.readonlymain.gitclient.ui.components.workspace.WorkspaceHistory
import fr.readonlymain.gitclient.ui.viewmodel.WorkspaceUiState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import fr.readonlymain.gitclient.R
import androidx.compose.foundation.layout.fillMaxSize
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

    private fun WorkspaceViewModel.changedFiles() = uiState.value.status.changedFiles

    @Test fun wide_workspace_commits_the_checked_files_only() {
        val vm = workspace(withUntrackedFile = true)
        compose.setContent {
            GitClientTheme(ThemeMode.LIGHT) {
                WorkspaceScreen(remember { SnackbarHostState() }, isCompact = false, viewModel = vm)
            }
        }
        compose.waitUntil(10_000) { vm.changedFiles().size == 2 }
        compose.onNodeWithContentDescription("file.txt").performClick()
        compose.onNodeWithContentDescription("Commit message").performTextInput("UI validation commit")
        Espresso.closeSoftKeyboard()
        compose.waitForIdle()
        compose.onNodeWithText("Commit", useUnmergedTree = true).performClick()
        compose.waitUntil(10_000) { vm.commitsByRepo.value.any { it.commitMessage == "UI validation commit" } }
        assertThat(vm.changedFiles()).containsExactly("untracked.txt")
        Git.open(directory!!).use { git -> assertThat(git.log().call().first().shortMessage).isEqualTo("UI validation commit") }
    }

    @Test fun history_shows_a_new_head_commit_without_scrolling() {
        fun commit(number: Int) = CommitInfo("hash$number", "Test", "test@example.invalid", "commit $number", "today")
        var state by mutableStateOf(
            WorkspaceUiState(repositoryPath = "/workflow", repositoryName = "workflow", branchName = "main", commits = (30 downTo 1).map(::commit))
        )
        compose.setContent {
            GitClientTheme(ThemeMode.LIGHT) {
                WorkspaceHistory(state, isCompact = true, onAbortOperation = {}, onLoadMore = {}, onShowCommit = {},
                    modifier = Modifier.fillMaxSize())
            }
        }
        compose.onNodeWithText("commit 30").assertIsDisplayed()
        compose.runOnUiThread { state = state.copy(commits = listOf(commit(31)) + state.commits) }
        compose.onNodeWithText("commit 31").assertIsDisplayed()
    }

    private fun compactWorkspace(vm: WorkspaceViewModel) {
        compose.setContent {
            GitClientTheme(ThemeMode.LIGHT) {
                WorkspaceScreen(remember { SnackbarHostState() }, isCompact = true, viewModel = vm)
            }
        }
    }

    @Test fun compact_workspace_opens_and_closes_the_commit_screen() {
        val vm = workspace()
        compactWorkspace(vm)
        compose.waitUntil(10_000) { vm.changedFiles().isNotEmpty() }
        compose.onNodeWithText("Commit").performClick()
        compose.onNodeWithText("Changes").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Changes").assertDoesNotExist()
    }

    @Test fun compact_commit_screen_closes_after_a_successful_commit() {
        val vm = workspace()
        compactWorkspace(vm)
        compose.waitUntil(10_000) { vm.changedFiles().contains("file.txt") }
        compose.onNodeWithText("Commit").performClick()
        compose.onNodeWithContentDescription("file.txt").performClick()
        compose.onNodeWithContentDescription("Commit message").performTextInput("Compact commit")
        // The keyboard moves the button while it opens: close it, or the tap can land beside it.
        Espresso.closeSoftKeyboard()
        compose.waitForIdle()
        // The toolbar button of the workspace stays behind the dialog: take the enabled one of the field.
        compose.onAllNodes(hasText("Commit") and hasClickAction() and isEnabled()).onLast().performClick()
        compose.waitUntil(10_000) { vm.commitsByRepo.value.any { it.commitMessage == "Compact commit" } }
        compose.waitForIdle()
        compose.onNodeWithText("Changes").assertDoesNotExist()
    }

    @Test fun compact_workspace_summarizes_discard_before_modifying_files() {
        val vm = workspace(withUntrackedFile = true)
        val tracked = File(directory!!, "file.txt")
        val untracked = File(directory!!, "untracked.txt")
        compactWorkspace(vm)
        compose.waitUntil(10_000) { vm.changedFiles().size == 2 }
        compose.onNodeWithText("Commit").performClick()
        compose.onNodeWithContentDescription("Discard").performClick()
        compose.onNodeWithContentDescription("file.txt").performClick()
        compose.onNodeWithContentDescription("untracked.txt").performClick()
        compose.onNodeWithText("Discard 2 files").performClick()
        compose.onNodeWithText("Discard the changes in 2 selected files.").assertIsDisplayed()
        compose.onNodeWithText("New files in this list will be permanently deleted.").assertIsDisplayed()
        assertThat(tracked.readText()).isEqualTo("modified")
        assertThat(untracked.exists()).isTrue()

        compose.onNodeWithText(compose.activity.getString(R.string.cancel)).performClick()
        compose.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertThat(tracked.readText()).isEqualTo("modified")
        assertThat(untracked.exists()).isTrue()

        compose.onNodeWithText("Discard 2 files").performClick()
        compose.onNodeWithText("Discard", useUnmergedTree = true).performClick()
        compose.waitUntil(10_000) { vm.changedFiles().isEmpty() }
        assertThat(tracked.readText()).isEqualTo("initial")
        assertThat(untracked.exists()).isFalse()
    }
}
