package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.R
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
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
                        text = stringResource(R.string.history_no_repository),
                        modifier = Modifier
                            .align(Alignment.Center),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                return@Column
            }

            Text(
                stringResource(R.string.history_title, repoName, branchName),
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

            // Keyed items keep the first visible commit in place, which would hide a new one above it.
            val listState = rememberLazyListState()
            val head = commits.firstOrNull()?.commitHash
            var shownHead by rememberSaveable { mutableStateOf(head) }
            LaunchedEffect(head) {
                if (head != shownHead) {
                    shownHead = head
                    listState.scrollToItem(0)
                }
            }

            LazyColumn(
                state = listState,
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
                            Text(stringResource(R.string.load_more))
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
            text = if (conflictCount > 0) {
                pluralStringResource(R.plurals.merge_conflicts, conflictCount, conflictCount)
            } else stringResource(R.string.merge_commit_to_finish),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { confirming = true }) { Text(stringResource(R.string.abort)) }
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.abort_merge_title)) },
            text = { Text(stringResource(R.string.abort_merge_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onAbort()
                }) { Text(stringResource(R.string.abort_merge)) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}
