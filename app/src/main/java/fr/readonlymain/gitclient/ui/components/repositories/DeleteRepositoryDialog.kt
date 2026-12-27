package fr.readonlymain.gitclient.ui.components.repositories

import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.R
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.data.model.Repository

/** Removing from the list is the default; deleting the files must be asked for explicitly. */
@Composable
fun DeleteRepositoryDialog(
    repository: Repository,
    onDismiss: () -> Unit,
    onConfirm: (deleteFiles: Boolean) -> Unit
) {
    var deleteFiles by rememberSaveable(repository.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_repository_title, repository.name)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = spacedBy(12.dp)
            ) {
                Text(stringResource(R.string.delete_repository_summary))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = deleteFiles, role = Role.Checkbox, onValueChange = { deleteFiles = it })
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = spacedBy(12.dp)
                ) {
                    Checkbox(checked = deleteFiles, onCheckedChange = null)
                    Text(stringResource(R.string.delete_repository_files))
                }
                if (deleteFiles) {
                    Text(
                        stringResource(R.string.delete_repository_files_warning, repository.localPath),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(deleteFiles) }) {
                Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
