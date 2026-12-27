package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.data.model.FileChange
import fr.readonlymain.gitclient.ui.viewmodel.WorkspaceUiState

@Composable
fun WorkspaceFileLists(
    state: WorkspaceUiState,
    modifier: Modifier,
    onDiscard: () -> Unit,
    onStageSelection: () -> Unit,
    onStageAll: () -> Unit,
    onUnstageSelection: () -> Unit,
    onUnstageAll: () -> Unit,
    onToggleUnstaged: (String) -> Unit,
    onToggleStaged: (String) -> Unit,
    onShowDiff: (String, DiffSource) -> Unit = { _, _ -> }
) {
    Column(
        modifier = modifier,
        verticalArrangement = spacedBy(16.dp)
    ) {
        Card(
            modifier = Modifier
                .weight(1f)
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
                        stringResource(R.string.unstaged),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge
                    )
                    IconButton(
                        onClick = onDiscard,
                        enabled = if (state.selectedUnstaged.isEmpty()) {
                            (state.status.unstaged - state.status.conflicts).isNotEmpty()
                        } else {
                            (state.selectedUnstaged - state.status.conflicts).isNotEmpty()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painterResource(id = R.drawable.ic_outlined_delete),
                            contentDescription = stringResource(R.string.discard_changes_action)
                        )
                    }
                    IconButton(
                        onClick = onStageSelection,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painterResource(id = R.drawable.ic_filled_keyboard_arrow_down),
                            contentDescription = stringResource(R.string.stage_selected)
                        )
                    }
                    IconButton(
                        onClick = onStageAll,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painterResource(id = R.drawable.ic_filled_keyboard_double_arrow_down),
                            contentDescription = stringResource(R.string.stage_all)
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
                    // Conflicted files come first: select them and stage once resolved.
                    val conflicts = state.status.conflicts
                    val unstaged = remember(state.status) { (conflicts + state.status.unstaged).toList() }

                    if (unstaged.isEmpty()) {
                        EmptyFileListPlaceholder(message = stringResource(R.string.no_changes))
                    } else {
                        val selectedFiles = state.selectedUnstaged

                        LazyColumn {
                            items(unstaged, key = { it }) { filePath ->
                                val isSelected = selectedFiles.contains(filePath)
                                val isConflict = filePath in conflicts

                                FileSelectionRow(
                                    label = filePath,
                                    selected = isSelected,
                                    onToggle = { onToggleUnstaged(filePath) },
                                    change = if (isConflict) FileChange.CONFLICTED
                                    else state.status.unstagedChanges[filePath],
                                    onViewDiff = { onShowDiff(filePath, DiffSource.Unstaged) }
                                )
                            }
                        }
                    }
                }
            }
        }
        Card(
            modifier = Modifier
                .weight(1f)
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
                        onClick = onUnstageSelection,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painterResource(id = R.drawable.ic_filled_keyboard_arrow_up),
                            contentDescription = stringResource(R.string.unstage_selected)
                        )
                    }
                    IconButton(
                        onClick = onUnstageAll,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painterResource(id = R.drawable.ic_filled_keyboard_double_arrow_up),
                            contentDescription = stringResource(R.string.unstage_all)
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
                        EmptyFileListPlaceholder(message = stringResource(R.string.no_changes_staged))
                    } else {
                        val selectedFiles = state.selectedStaged

                        LazyColumn {
                            items(staged, key = { it }) { filePath ->
                                val isSelected = selectedFiles.contains(filePath)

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
    }

}

@Composable
private fun EmptyFileListPlaceholder(message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier.size(64.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_rounded_inventory_2),
                    contentDescription = null,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
