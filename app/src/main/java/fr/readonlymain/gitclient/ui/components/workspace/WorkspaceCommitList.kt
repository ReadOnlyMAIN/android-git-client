package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.ui.viewmodel.WorkspaceUiState

@Composable
fun WorkspaceCommitLists(
    state: WorkspaceUiState,
    onCommit: (String, () -> Unit) -> Unit,
    modifier: Modifier,
    commitMessageState: TextFieldState,
    isCompact: Boolean,
    onManageFiles: () -> Unit,
    onNewCommit: () -> Unit,
    onAbortOperation: () -> Unit = {},
    onLoadMore: () -> Unit = {},
    onShowCommit: (String) -> Unit = {},
    commitDescriptionState: TextFieldState = rememberTextFieldState()
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceBright
        )
    ) {
        Column(
            Modifier
                .padding(top = 16.dp, bottom = 0.dp, start = 16.dp, end = 16.dp),
            verticalArrangement = spacedBy(2.dp)
        ) {
            val repoName = state.repositoryName
            val branchName = state.branchName

            if (repoName.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = "Select a repository to see the history",
                        modifier = Modifier
                            .align(Alignment.Center),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                return@Column
            }

            Text(
                "$repoName ($branchName)",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            CommitAction(
                onCommit,
                commitMessageState,
                isCompact = isCompact,
                onManageFiles = onManageFiles,
                onNewCommit = onNewCommit,
                commitDescriptionState = commitDescriptionState
            )

            if (state.status.operationInProgress) {
                MergeInProgressBanner(state.status.conflicts.size, onAbortOperation)
            }

            val commits = state.commits

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = spacedBy(4.dp)
            ) {
                items(commits, key = { it.commitHash }) { commit ->
                    CommitItem(
                        commit = commit,
                        isCompact = isCompact,
                        onClick = { onShowCommit(commit.commitHash) }
                    )
                }
                if (state.hasMoreHistory) {
                    item(key = "load-more") {
                        TextButton(onClick = onLoadMore, modifier = Modifier.fillMaxWidth()) {
                            Text("Load more commits")
                        }
                    }
                }
                if (isCompact) {
                    item {
                        Spacer(modifier = Modifier.height(80.dp))
                    }
                } else {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MergeInProgressBanner(conflictCount: Int, onAbort: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (conflictCount > 0) "Merge in progress: $conflictCount conflicted file(s)"
            else "Merge in progress: commit to finish",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { confirming = true }) { Text("Abort") }
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Abort merge?") },
            text = { Text("Conflict resolutions and merged changes will be discarded.") },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onAbort()
                }) { Text("Abort merge") }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } }
        )
    }
}
