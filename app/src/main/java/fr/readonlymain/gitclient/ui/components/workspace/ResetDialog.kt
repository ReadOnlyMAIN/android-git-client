package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.ResetMode
import fr.readonlymain.gitclient.data.model.ResetPreview

/** States the branch, the target and what will be lost before moving the branch. */
@Composable
fun ResetDialog(preview: ResetPreview, onDismiss: () -> Unit, onConfirm: (ResetMode) -> Unit) {
    var mode by rememberSaveable { mutableStateOf(ResetMode.MIXED) }
    var acknowledged by rememberSaveable(mode) { mutableStateOf(false) }
    val blocked = mode == ResetMode.HARD && preview.overwrittenFiles.isNotEmpty()
    // Whatever cannot be found again from another branch needs a second step.
    val destructive = preview.lostCommits > 0 || mode == ResetMode.HARD && preview.changedFiles > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reset_title, preview.branch, preview.targetHash.take(7))) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = spacedBy(8.dp)) {
                ResetMode.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(mode == option, role = Role.RadioButton) { mode = option }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = spacedBy(12.dp)
                    ) {
                        RadioButton(selected = mode == option, onClick = null)
                        Column {
                            Text(stringResource(option.title), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(option.explanation), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (preview.removedCommits > 0) {
                    Text(
                        pluralStringResource(
                            R.plurals.reset_removed_commits, preview.removedCommits, preview.removedCommits
                        )
                    )
                }
                if (preview.lostCommits > 0) {
                    Warning(
                        pluralStringResource(R.plurals.reset_lost_commits, preview.lostCommits, preview.lostCommits)
                    )
                }
                if (mode == ResetMode.HARD && preview.changedFiles > 0) {
                    Warning(
                        pluralStringResource(
                            R.plurals.reset_changed_files, preview.changedFiles, preview.changedFiles
                        )
                    )
                }
                if (blocked) {
                    Warning(stringResource(R.string.reset_blocked, preview.overwrittenFiles.joinToString()))
                } else if (destructive) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(acknowledged, role = Role.Checkbox) { acknowledged = it }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = spacedBy(12.dp)
                    ) {
                        Checkbox(checked = acknowledged, onCheckedChange = null)
                        Text(stringResource(R.string.reset_acknowledge))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(mode) },
                enabled = !blocked && (!destructive || acknowledged)
            ) { Text(stringResource(R.string.reset_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } }
    )
}

@Composable
private fun Warning(text: String) {
    Text(text, color = MaterialTheme.colorScheme.error)
}

private val ResetMode.title: Int
    get() = when (this) {
        ResetMode.SOFT -> R.string.reset_soft
        ResetMode.MIXED -> R.string.reset_mixed
        ResetMode.HARD -> R.string.reset_hard
    }

private val ResetMode.explanation: Int
    get() = when (this) {
        ResetMode.SOFT -> R.string.reset_soft_explanation
        ResetMode.MIXED -> R.string.reset_mixed_explanation
        ResetMode.HARD -> R.string.reset_hard_explanation
    }
