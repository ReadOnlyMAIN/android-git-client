package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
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
    onToggleStaged: (String) -> Unit
) {
    var confirmDiscard by remember { mutableStateOf(false) }
    val discardable = state.selectedUnstaged.intersect(state.status.unstaged)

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
                        "Unstaged",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge
                    )
                    IconButton(
                        onClick = { confirmDiscard = true },
                        enabled = if (state.selectedUnstaged.isEmpty()) state.status.unstaged.isNotEmpty()
                        else discardable.isNotEmpty(),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painterResource(id = R.drawable.ic_outlined_delete),
                            contentDescription = "Discard"
                        )
                    }
                    IconButton(
                        onClick = onStageSelection,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painterResource(id = R.drawable.ic_filled_keyboard_arrow_down),
                            contentDescription = "Stage selected files"
                        )
                    }
                    IconButton(
                        onClick = onStageAll,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painterResource(id = R.drawable.ic_filled_keyboard_double_arrow_down),
                            contentDescription = "Stage all files"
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
                        Text("No changes detected", modifier = Modifier.padding(16.dp))
                    } else {
                        val selectedFiles = state.selectedUnstaged

                        LazyColumn {
                            items(unstaged, key = { it }) { filePath ->
                                val isSelected = selectedFiles.contains(filePath)
                                val isConflict = filePath in conflicts

                                Text(
                                    text = if (isConflict) "Conflict: $filePath" else filePath,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onToggleUnstaged(
                                                filePath
                                            )
                                        }
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                            else Color.Transparent
                                        )
                                        .padding(8.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                        isConflict -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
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
                        "Staged",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge
                    )
                    IconButton(
                        onClick = onUnstageSelection,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painterResource(id = R.drawable.ic_filled_keyboard_arrow_up),
                            contentDescription = "Unstage selected files"
                        )
                    }
                    IconButton(
                        onClick = onUnstageAll,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painterResource(id = R.drawable.ic_filled_keyboard_double_arrow_up),
                            contentDescription = "Unstage all files"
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
                        Text("No changes staged", modifier = Modifier.padding(16.dp))
                    } else {
                        val selectedFiles = state.selectedStaged

                        LazyColumn {
                            items(staged, key = { it }) { filePath ->
                                val isSelected = selectedFiles.contains(filePath)

                                Text(
                                    text = filePath,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onToggleStaged(
                                                filePath
                                            )
                                        }
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                            else Color.Transparent
                                        )
                                        .padding(8.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDiscard) {
        val count = discardable.size.takeIf { it > 0 } ?: state.status.unstaged.size
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(if (discardable.isEmpty()) "Discard all changes?" else "Discard selected changes?") },
            text = { Text("$count file(s) will be restored or deleted. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onDiscard()
                }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Cancel") } }
        )
    }
}
