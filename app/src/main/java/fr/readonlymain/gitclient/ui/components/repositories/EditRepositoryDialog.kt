package fr.readonlymain.gitclient.ui.components.repositories

import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.R
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement.spacedBy
import fr.readonlymain.gitclient.data.model.Repository

/**
 * A dialog to edit the properties of an existing repository.
 *
 * @param repository The repository to edit.
 * @param onConfirm Callback with the updated repository.
 * @param onDismiss Callback when the dialog is dismissed.
 */
@Composable
fun EditRepositoryDialog(
    repository: Repository,
    onConfirm: (Repository) -> Unit,
    onDismiss: () -> Unit
) {
    var repoUrl by remember { mutableStateOf(repository.remoteUrl) }
    var repoName by remember { mutableStateOf(repository.name) }

    AlertDialog(
        modifier = Modifier.imePadding(),
        properties = DialogProperties(decorFitsSystemWindows = false),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_repository)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = spacedBy(12.dp)) {
                OutlinedTextField(
                    value = repoName,
                    onValueChange = { repoName = it },
                    label = { Text(stringResource(R.string.repository_name)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = repoUrl,
                    onValueChange = { repoUrl = it.replace("\n", "") },
                    label = { Text(stringResource(R.string.remote_url)) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(repository.copy(remoteUrl = repoUrl, name = repoName))
                }
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
