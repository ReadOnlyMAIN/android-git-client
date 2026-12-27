package fr.readonlymain.gitclient.ui.components.repositories

import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.findRepositoryByRemote
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R

/**
 * A composable dialog that facilitates cloning a Git repository by allowing the user to
 * input a repository URL and select a local destination directory.
 *
 * @param onConfirm Callback invoked when the user confirms the action. It provides the
 * entered repository URL as a [String] and the selected destination directory as a [Uri].
 * @param onDismiss Callback invoked when the dialog is dismissed or the user cancels the action.
 */
@Composable
fun CloneRepositoryDialog(
    onConfirm: (url: String, directory: Uri?, useAsDefault: Boolean) -> Unit,
    onDismiss: () -> Unit,
    repositories: List<Repository> = emptyList(),
    defaultDirectory: String? = null
) {
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    val directoryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        selectedUri = uri
    }

    var repoUrl by remember { mutableStateOf("") }
    // Null until ticked or unticked: the default folder is ticked while it is the one in use.
    var defaultChoice by remember { mutableStateOf<Boolean?>(null) }
    val useAsDefault = defaultChoice ?: (selectedUri == null && defaultDirectory != null)
    val existing = findRepositoryByRemote(repositories, repoUrl)

    AlertDialog(
        modifier = Modifier.imePadding(),
        properties = DialogProperties(decorFitsSystemWindows = false),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.clone_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = repoUrl,
                    onValueChange = { repoUrl = it },
                    label = { Text(stringResource(R.string.clone_url)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Button(
                    onClick = { directoryPickerLauncher.launch(null) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_filled_folder),
                        contentDescription = null
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.directory))
                }

                val folder = selectedUri?.path?.split(":")?.lastOrNull() ?: defaultDirectory
                if (folder != null) {
                    Text(
                        text = stringResource(R.string.clone_selected_folder, folder),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(useAsDefault, role = Role.Checkbox) { defaultChoice = it }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Checkbox(checked = useAsDefault, onCheckedChange = null)
                        Text(stringResource(R.string.clone_use_as_default))
                    }
                }

                if (existing != null) {
                    Text(
                        text = stringResource(R.string.clone_duplicate, existing.name, existing.localPath),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = repoUrl.isNotBlank() && (selectedUri != null || defaultDirectory != null),
                onClick = { onConfirm(repoUrl, selectedUri, useAsDefault) }
            ) {
                Text(if (existing == null) stringResource(R.string.action_clone) else stringResource(R.string.clone_anyway))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}