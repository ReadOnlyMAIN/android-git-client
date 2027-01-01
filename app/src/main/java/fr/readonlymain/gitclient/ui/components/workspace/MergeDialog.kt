package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.MergeMethod

/** The method chosen in the settings. */
val LocalDefaultMergeMethod = staticCompositionLocalOf { MergeMethod.FAST_FORWARD }

/** How to merge [source] into [target], the checked-out branch. */
@Composable
fun MergeDialog(source: String, target: String, onDismiss: () -> Unit, onConfirm: (MergeMethod) -> Unit) {
    val default = LocalDefaultMergeMethod.current
    var method by rememberSaveable { mutableStateOf(default) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.merge_title, source, target)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                MergeMethod.entries.forEach { option ->
                    RadioRow(
                        selected = method == option,
                        title = stringResource(option.title),
                        explanation = stringResource(option.explanation),
                        onSelect = { method = option }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(method) }) { Text(stringResource(R.string.merge_action)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

private val MergeMethod.title: Int
    get() = when (this) {
        MergeMethod.FAST_FORWARD -> R.string.merge_fast_forward
        MergeMethod.MERGE_COMMIT -> R.string.merge_commit_always
        MergeMethod.FAST_FORWARD_ONLY -> R.string.merge_fast_forward_only
        MergeMethod.SQUASH -> R.string.merge_squash
    }

private val MergeMethod.explanation: Int
    get() = when (this) {
        MergeMethod.FAST_FORWARD -> R.string.merge_fast_forward_explanation
        MergeMethod.MERGE_COMMIT -> R.string.merge_commit_always_explanation
        MergeMethod.FAST_FORWARD_ONLY -> R.string.merge_fast_forward_only_explanation
        MergeMethod.SQUASH -> R.string.merge_squash_explanation
    }
