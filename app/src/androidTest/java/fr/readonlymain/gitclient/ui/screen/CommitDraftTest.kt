package fr.readonlymain.gitclient.ui.screen

import androidx.activity.ComponentActivity
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.CommitDraft
import fr.readonlymain.gitclient.data.model.GitConfig
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.preferences.DataStoreRepositoriesPreferences
import fr.readonlymain.gitclient.data.preferences.FakeCredentialsPreferences
import fr.readonlymain.gitclient.data.preferences.FakeGitConfigPreferences
import fr.readonlymain.gitclient.data.preferences.FakeRepositoriesPreferences
import fr.readonlymain.gitclient.data.repository.FakeGitRepository
import fr.readonlymain.gitclient.transfer.TransferManager
import fr.readonlymain.gitclient.ui.theme.GitClientTheme
import fr.readonlymain.gitclient.ui.theme.ThemeMode
import fr.readonlymain.gitclient.ui.viewmodel.WorkspaceViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class CommitDraftTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun drafts_survive_switching_and_only_a_successful_commit_clears_them() {
        val first = Repository(name = "work", localPath = "/first/work")
        val second = Repository(name = "work", localPath = "/second/work")
        val preferences = FakeRepositoriesPreferences()
        val git = FakeGitRepository().apply { statusToReturn = mapOf("staged" to setOf("file.txt")) }
        val config = FakeGitConfigPreferences()
        runBlocking {
            preferences.addRepository(first)
            preferences.addRepository(second)
            preferences.saveSelectedRepo(first.localPath)
            config.setGitConfig(GitConfig(name = "Test", email = "test@example.invalid"))
        }
        val vm = compose.runOnUiThread {
            WorkspaceViewModel(git, preferences, FakeCredentialsPreferences(), config, TransferManager())
        }
        compose.setContent {
            GitClientTheme(ThemeMode.LIGHT) {
                WorkspaceScreen(remember { SnackbarHostState() }, isCompact = false, viewModel = vm)
            }
        }
        val fields = CommitDraft("First subject", "Details\nSecond line")
        compose.runOnIdle {
            val editor = requireNotNull(vm.commitDraft.value)
            editor.subject.setTextAndPlaceCursorAtEnd(fields.subject)
        }
        compose.waitUntil(5_000) {
            runBlocking { preferences.readCommitDraft(first.id).subject == fields.subject }
        }
        compose.runOnIdle {
            val editor = requireNotNull(vm.commitDraft.value)
            editor.description.setTextAndPlaceCursorAtEnd(fields.description)
            vm.onRepositorySelected(second.localPath)
        }
        compose.waitUntil(5_000) { vm.commitDraft.value?.path == second.localPath }
        compose.runOnIdle {
            val editor = requireNotNull(vm.commitDraft.value)
            assertThat(editor.content()).isEqualTo(CommitDraft())
            editor.propose("Merge branch 'topic'")
            editor.description.setTextAndPlaceCursorAtEnd("Second draft")
            vm.onRepositorySelected(first.localPath)
        }
        compose.waitUntil(5_000) { vm.commitDraft.value?.path == first.localPath }
        compose.onNodeWithText(fields.subject).assertExists()
        compose.runOnIdle {
            assertThat(vm.commitDraft.value?.content()).isEqualTo(fields)
            vm.onFilesChecked(listOf("file.txt"), true)
            git.shouldFail = true
            vm.onCommit(fields.subject) { error("Commit should fail") }
        }
        compose.runOnIdle {
            assertThat(vm.commitDraft.value?.content()).isEqualTo(fields)
            git.shouldFail = false
            vm.onCommit(fields.subject) {}
        }
        compose.waitUntil(5_000) { vm.commitDraft.value?.content() == CommitDraft() }
        runBlocking {
            assertThat(preferences.readCommitDraft(first.id)).isEqualTo(CommitDraft())
            assertThat(preferences.readCommitDraft(second.id)).isEqualTo(CommitDraft("", "Second draft"))
        }
    }

    @Test fun saved_drafts_survive_reopening_and_are_removed_with_the_repository() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = DataStoreRepositoriesPreferences(context)
        val repo = Repository(name = "work", localPath = "${context.cacheDir}/${UUID.randomUUID()}")
        val fields = CommitDraft("Work in progress", "  Body\n\n")
        preferences.addRepository(repo)
        try {
            preferences.saveCommitDraft(repo.id, fields)
            val reopened = DataStoreRepositoriesPreferences(context)
            assertThat(reopened.readCommitDraft(repo.id)).isEqualTo(fields)
        } finally {
            preferences.deleteRepository(repo.id)
        }
        preferences.saveCommitDraft(repo.id, fields)
        assertThat(preferences.readCommitDraft(repo.id)).isEqualTo(CommitDraft())
    }
}
