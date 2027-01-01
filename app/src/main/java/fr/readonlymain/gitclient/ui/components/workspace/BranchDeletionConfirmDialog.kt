package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.Branch

/** The remote a branch lives on, such as origin. */
private val Branch.remoteName: String
    get() = remoteRef?.removePrefix("refs/remotes/")?.substringBefore('/') ?: "origin"

@Composable
fun BranchDeletionConfirmDialog(
    branch: Branch,
    currentBranch: String,
    onDismiss: () -> Unit,
    onConfirm: (deleteRemote: Boolean, forceDelete: Boolean) -> Unit
) {
    var deleteRemote by remember { mutableStateOf(!branch.isLocal) }
    var forceDelete by remember { mutableStateOf(false) }

    DeleteDialog(
        title = stringResource(R.string.delete_branch_title, branch.name),
        onDismiss = onDismiss,
        onConfirm = { onConfirm(deleteRemote, forceDelete) }
    ) {
        Text(
            if (branch.isLocal) stringResource(R.string.delete_local_branch_text, currentBranch)
            else stringResource(R.string.delete_remote_branch_text, branch.remoteName, currentBranch),
            style = MaterialTheme.typography.bodyMedium
        )
        if (branch.isLocal) {
            if (branch.isRemote) {
                val remote = branch.remoteRef?.removePrefix("refs/remotes/").orEmpty()
                CheckRow(deleteRemote, stringResource(R.string.also_delete_remote, remote), { deleteRemote = it })
            }
            CheckRow(
                forceDelete, stringResource(R.string.force_delete), { forceDelete = it },
                supporting = stringResource(R.string.force_delete_explanation)
            )
        }
    }
}

/** Confirms the branches checked in the menu. Only those that exist nowhere else leave the server. */
@Composable
fun BranchesDeletionConfirmDialog(
    branches: List<Branch>,
    onDismiss: () -> Unit,
    onConfirm: (forceDelete: Boolean) -> Unit
) {
    var forceDelete by remember { mutableStateOf(false) }

    DeleteDialog(
        title = pluralStringResource(R.plurals.delete_branches_title, branches.size, branches.size),
        onDismiss = onDismiss,
        onConfirm = { onConfirm(forceDelete) }
    ) {
        branches.forEach { branch ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(branch.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                BranchLocations(branch)
            }
        }
        if (branches.any { it.isLocal }) {
            CheckRow(
                forceDelete, stringResource(R.string.force_delete), { forceDelete = it },
                supporting = stringResource(R.string.force_delete_many_explanation)
            )
        }
        branches.filterNot { it.isLocal }.forEach {
            Text(
                stringResource(R.string.only_on_remote_warning, it.name, it.remoteName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun DeleteDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = spacedBy(8.dp)) {
                content()
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
