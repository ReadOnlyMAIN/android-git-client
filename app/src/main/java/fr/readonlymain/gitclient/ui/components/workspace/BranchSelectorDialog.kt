package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.Branch


@Composable
fun BranchSelectorDialog(
    branches: List<Branch>,
    selectedBranch: String,
    onDismiss: () -> Unit,
    onBranchSelected: (Branch) -> Unit,
    onDeleteBranch: (Branch) -> Unit,
    onCreateBranch: () -> Unit,
    isCompact: Boolean = false,
    hiddenBranches: Set<String> = emptySet(),
    onHiddenChange: (Set<String>) -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.switch_branch)) },
        text = {
            Column {
                LazyColumn(verticalArrangement = spacedBy(8.dp)) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onCreateBranch() },
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            onClick = { onCreateBranch() }
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painterResource(id = R.drawable.ic_filled_add),
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.create_new_branch),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                    items(branches, key = { it.localRef ?: it.remoteRef ?: it.name }) { branch ->
                        val isSelected = branch.name == selectedBranch
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = if (isSelected) BorderStroke(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary
                            ) else null,
                            onClick = { onBranchSelected(branch) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(16.dp, 8.dp, 8.dp, 8.dp)
                                    .height(IntrinsicSize.Min),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isCompact) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(0.dp, 4.dp),
                                        verticalArrangement = spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = branch.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier.basicMarquee(),
                                            maxLines = 1
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                painterResource(id = R.drawable.ic_outlined_computer),
                                                contentDescription = if (branch.isLocal) stringResource(R.string.local_branch) else null,
                                                tint = if (branch.isLocal) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceVariant
                                                }
                                            )
                                            Icon(
                                                painterResource(id = R.drawable.ic_outlined_cloud),
                                                contentDescription = if (branch.isRemote) stringResource(R.string.remote_branch) else null,
                                                tint = if (branch.isRemote) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceVariant
                                                }
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = branch.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier
                                            .weight(1f)
                                            .basicMarquee(),
                                        maxLines = 1
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        painterResource(id = R.drawable.ic_outlined_computer),
                                        contentDescription = if (branch.isLocal) stringResource(R.string.local_branch) else null,
                                        tint = if (branch.isLocal) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        painterResource(id = R.drawable.ic_outlined_cloud),
                                        contentDescription = if (branch.isRemote) stringResource(R.string.remote_branch) else null,
                                        tint = if (branch.isRemote) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    )
                                }
                                VerticalDivider(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(16.dp, 4.dp, 8.dp, 4.dp),
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                                // The current branch is always part of the graph.
                                val hidden = !isSelected && branch.name in hiddenBranches
                                IconButton(
                                    onClick = {
                                        onHiddenChange(
                                            if (hidden) hiddenBranches - branch.name else hiddenBranches + branch.name
                                        )
                                    },
                                    enabled = !isSelected
                                ) {
                                    Icon(
                                        painterResource(
                                            if (hidden) R.drawable.ic_outlined_visibility_off
                                            else R.drawable.ic_outlined_visibility
                                        ),
                                        contentDescription = stringResource(
                                            if (hidden) R.string.show_branch else R.string.hide_branch, branch.name
                                        )
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteBranch(branch) },
                                    enabled = !isSelected
                                ) {
                                    Icon(
                                        painterResource(id = R.drawable.ic_outlined_delete),
                                        contentDescription = stringResource(R.string.delete_branch_named, branch.name),
                                        tint = if (isSelected) {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                if (branches.isEmpty()) {
                    Text(stringResource(R.string.no_branch), modifier = Modifier.padding(16.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
