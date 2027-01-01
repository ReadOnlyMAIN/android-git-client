package fr.readonlymain.gitclient.ui.components

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import fr.readonlymain.gitclient.ui.components.workspace.CommitField
import org.junit.Rule
import org.junit.Test

class CommitFieldTest {

    @get:Rule
    val compose = createComposeRule()

    private fun subject() = compose.onNodeWithContentDescription("Commit message")
    private fun description() = compose.onNodeWithContentDescription("Description (optional)")

    private fun openDescription() {
        compose.setContent {
            MaterialTheme { CommitField(TextFieldState(), TextFieldState(), canCommit = true, { _, _ -> }) }
        }
        subject().performClick()
        subject().performImeAction()
        description().assertIsDisplayed()
    }

    @Test
    fun anEmptyDescriptionFoldsAwayOnceLeft() {
        openDescription()

        subject().performClick()

        description().assertDoesNotExist()
    }

    @Test
    fun aWrittenDescriptionStays() {
        openDescription()
        description().performTextInput("why")

        subject().performClick()

        description().assertIsDisplayed()
    }
}
