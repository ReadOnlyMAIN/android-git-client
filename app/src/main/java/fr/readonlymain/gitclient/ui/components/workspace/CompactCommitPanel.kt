package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.data.model.commitMessage
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.ui.viewmodel.WorkspaceUiState

@Composable
fun CompactCommitPanel(
    modifier: Modifier,
    state: WorkspaceUiState,
    onCommit: (String, () -> Unit) -> Unit,
    onToggleStaged: (String) -> Unit,
    commitMessageState: TextFieldState,
    onManageFiles: () -> Unit,
    onShowDiff: (String, DiffSource) -> Unit = { _, _ -> },
    commitDescriptionState: TextFieldState = rememberTextFieldState()
) {
    BoxWithConstraints(modifier) {
        // The files keep the space the fields leave; with the keyboard open, everything scrolls.
        val cardHeight = (maxHeight - 260.dp).coerceAtLeast(140.dp)
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = spacedBy(16.dp)
        ) {
            Card(
                modifier = Modifier
                    .height(cardHeight)
                    .fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceBright
                )
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = spacedBy(16.dp)
                ) {
                    Row(
                        horizontalArrangement = spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.staged),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge
                        )
                        IconButton(
                            onClick = { onManageFiles() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                painterResource(id = R.drawable.ic_outlined_edit),
                                contentDescription = stringResource(R.string.edit_staged)
                            )
                        }
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxSize(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        )
                    ) {
                        val staged = remember(state.status.staged) { state.status.staged.toList() }

                        if (staged.isEmpty()) {
                            Text(stringResource(R.string.no_changes_staged), modifier = Modifier.padding(16.dp))
                        } else {
                            LazyColumn {
                                items(staged, key = { it }) { filePath ->
                                    val isSelected = filePath in state.selectedStaged
                                    FileSelectionRow(
                                        filePath, isSelected, onToggle = { onToggleStaged(filePath) },
                                        change = state.status.stagedChanges[filePath],
                                        onViewDiff = { onShowDiff(filePath, DiffSource.Staged) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            OutlinedTextField(
                modifier = Modifier
                    .fillMaxWidth(),
                state = commitMessageState,
                label = { Text(stringResource(R.string.commit_message)) },
            )
            OutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                state = commitDescriptionState,
                label = { Text(stringResource(R.string.commit_description)) },
                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4)
            )
            Button(
                modifier = Modifier
                    .fillMaxWidth(),
                onClick = {
                    val message = commitMessage(
                        commitMessageState.text.toString(), commitDescriptionState.text.toString()
                    )
                    onCommit(message) {
                        commitMessageState.edit { delete(0, length) }
                        commitDescriptionState.edit { delete(0, length) }
                    }
                }
            ) {
                Text(
                    stringResource(R.string.commit),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}
