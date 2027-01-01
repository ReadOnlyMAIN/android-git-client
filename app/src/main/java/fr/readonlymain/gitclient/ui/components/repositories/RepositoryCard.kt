package fr.readonlymain.gitclient.ui.components.repositories

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.Repository

/**
 * A repository of the list. A tap opens it in the workspace; its menu edits or removes it. The one
 * currently open is outlined.
 */
@Composable
fun RepositoryCard(
    modifier: Modifier = Modifier,
    repositoryData: Repository,
    isOpen: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val openState = stringResource(R.string.repository_open)
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = if (isOpen) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        ListItem(
            modifier = Modifier
                .clickable(onClick = onOpen)
                .semantics { if (isOpen) stateDescription = openState },
            colors = ListItemDefaults.colors(
                containerColor = Color.Transparent
            ),
            supportingContent = {
                Text(
                    repositoryData.remoteUrl,
                    style = MaterialTheme.typography.bodySmall
                )
            },
            leadingContent = {
                Icon(
                    painter = painterResource(id = R.drawable.ic_filled_inventory_2),
                    contentDescription = null
                )
            },
            trailingContent = {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(
                            painterResource(R.drawable.ic_outlined_more_vert),
                            contentDescription = stringResource(R.string.repository_menu, repositoryData.name)
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit)) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_outlined_edit), null) },
                            onClick = {
                                menuOpen = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete)) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_outlined_delete), null) },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        ) { Text(repositoryData.name) }
    }
}
