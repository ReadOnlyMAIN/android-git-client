package fr.readonlymain.gitclient.ui.components.repositories

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.RepositorySummary
import fr.readonlymain.gitclient.ui.theme.LocalGitColors

/**
 * A repository of the list. A tap opens it in the workspace; its menu edits or removes it. The one
 * currently open is outlined.
 */
@Composable
fun RepositoryCard(
    repository: Repository,
    location: String,
    summary: RepositorySummary?,
    isOpen: Boolean,
    shape: Shape,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    val openState = stringResource(R.string.repository_open)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (isOpen) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            Modifier
                .clickable(onClick = onOpen)
                .semantics { if (isOpen) stateDescription = openState }
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = spacedBy(14.dp)
        ) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
                Icon(painterResource(R.drawable.ic_outlined_inventory_2), null, Modifier.padding(10.dp).size(24.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    repository.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // A long location is cut short so that the branch stays readable.
                Row {
                    Text(
                        location,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (summary != null) {
                        Text(" · ${summary.branch}", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                }
                if (summary != null) Status(summary)
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        painterResource(R.drawable.ic_outlined_more_vert),
                        contentDescription = stringResource(R.string.repository_menu, repository.name)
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
                        colors = MenuDefaults.itemColors(
                            textColor = MaterialTheme.colorScheme.error,
                            leadingIconColor = MaterialTheme.colorScheme.error
                        ),
                        onClick = {
                            menuOpen = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

/** What is waiting in the repository: commits to exchange first, then uncommitted files. */
@Composable
private fun Status(summary: RepositorySummary) {
    val exchange = listOfNotNull(
        stringResource(R.string.count_to_push, summary.ahead).takeIf { summary.ahead > 0 },
        stringResource(R.string.count_to_pull, summary.behind).takeIf { summary.behind > 0 }
    ).joinToString(" · ")
    val (text, color) = when {
        exchange.isNotEmpty() -> exchange to MaterialTheme.colorScheme.tertiary
        summary.changedFiles > 0 -> pluralStringResource(
            R.plurals.files_changed, summary.changedFiles, summary.changedFiles
        ) to LocalGitColors.current.modified.text

        else -> stringResource(R.string.up_to_date) to MaterialTheme.colorScheme.primary
    }
    Text(text, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = color)
}

/** The repository being cloned, in the place it will take. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CloneCard(name: String, task: String, progress: Float, shape: Shape, onCancel: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(
            Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = spacedBy(14.dp)
        ) {
            val ring = Modifier.size(44.dp)
            if (progress >= 0f) CircularWavyProgressIndicator({ progress }, ring)
            else CircularWavyProgressIndicator(ring)
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(
                    listOfNotNull(
                        task.ifEmpty { stringResource(R.string.cloning) },
                        stringResource(R.string.percent, (progress * 100).toInt()).takeIf { progress >= 0f }
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            IconButton(onClick = onCancel) {
                Icon(painterResource(R.drawable.ic_filled_close), stringResource(R.string.cancel_clone))
            }
        }
    }
}
