package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.R
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import fr.readonlymain.gitclient.data.model.Branch

@Composable
fun BranchDeletionConfirmDialog(
    branch: Branch,
    onDismiss: () -> Unit,
    onConfirm: (Boolean, Boolean) -> Unit
) {
    var deleteRemote by remember { mutableStateOf<Boolean>(!branch.isLocal) }
    var forceDelete by remember { mutableStateOf<Boolean>(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (branch.isLocal) R.string.delete_local_branch_title else R.string.delete_remote_branch_title,
                    branch.name
                )
            )
        },
        text = {
            if (branch.isLocal) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = forceDelete, role = Role.Checkbox) { forceDelete = it }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Checkbox(checked = forceDelete, onCheckedChange = null)
                        Text(stringResource(R.string.force_delete))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = deleteRemote, enabled = branch.isRemote, role = Role.Checkbox) { deleteRemote = it }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Checkbox(enabled = branch.isRemote, checked = deleteRemote, onCheckedChange = null)
                        Text(stringResource(R.string.delete_remote_too), color = if (branch.isRemote) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(deleteRemote, forceDelete) }
            ) {
                Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}