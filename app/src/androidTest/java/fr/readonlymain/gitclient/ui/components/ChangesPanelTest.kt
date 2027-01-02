package fr.readonlymain.gitclient.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import fr.readonlymain.gitclient.data.model.RepositoryStatus
import fr.readonlymain.gitclient.ui.components.workspace.ChangesPanel
import fr.readonlymain.gitclient.ui.viewmodel.WorkspaceUiState
import org.junit.Rule
import org.junit.Test

class ChangesPanelTest {

    @get:Rule
    val compose = createComposeRule()

    private val restoration = StateRestorationTester(compose)
    private val state = mutableStateOf(repository("/first"))

    private fun repository(path: String) = WorkspaceUiState(
        repositoryPath = path,
        status = RepositoryStatus(unstaged = setOf("scripts/player.gd", "readme.md"))
    )

    private fun show() {
        restoration.setContent {
            MaterialTheme {
                ChangesPanel(state.value, { _, _ -> }, { _, _ -> }, {}, {}, {}, standalone = false)
            }
        }
    }

    private fun folder() = compose.onNodeWithText("scripts")
    private fun nestedFile() = compose.onNodeWithText("player.gd")
    private fun kindChip() = compose.onNodeWithText("Modified 2")

    @Test
    fun aFolderCanBeCollapsedAndExpandedAgain() {
        show()

        folder().performClick()
        nestedFile().assertDoesNotExist()

        folder().performClick()
        nestedFile().assertIsDisplayed()
    }

    @Test
    fun collapsedFoldersAndFiltersSurviveStateRestoration() {
        show()
        folder().performClick()
        kindChip().performClick()

        restoration.emulateSavedInstanceStateRestore()

        kindChip().assertIsSelected()
        folder().assertIsDisplayed()
        nestedFile().assertDoesNotExist()
    }

    @Test
    fun anotherRepositoryStartsWithoutFiltersOrCollapsedFolders() {
        show()
        folder().performClick()
        kindChip().performClick()

        compose.runOnIdle { state.value = repository("/second") }

        kindChip().assertIsNotSelected()
        nestedFile().assertIsDisplayed()
    }
}
