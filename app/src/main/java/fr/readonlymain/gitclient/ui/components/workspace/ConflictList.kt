package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.MergeState
import fr.readonlymain.gitclient.data.model.Resolution
import fr.readonlymain.gitclient.ui.theme.LocalGitColors

private data class Entry(val path: String, val detail: String, val resolved: Boolean)

/** Every conflict of the merge, settled or not, and the two ways out: abandon or continue. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConflictList(
    merge: MergeState,
    selected: String?,
    onOpen: (String) -> Unit,
    onUndo: (String) -> Unit,
    onAbort: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    var aborting by remember { mutableStateOf(false) }
    val unresolved = merge.unresolved.map { file ->
        Entry(
            file.path,
            when {
                file.deleted -> stringResource(R.string.deleted_conflict)
                file.binary -> stringResource(R.string.binary_conflict)
                file.blocks == 0 -> stringResource(R.string.edited_conflict)
                else -> pluralStringResource(R.plurals.conflicts_count, file.blocks, file.blocks)
            },
            resolved = false
        )
    }
    val resolved = merge.resolved.map { file ->
        Entry(
            file.path,
            stringResource(
                when (file.resolution) {
                    Resolution.BLOCKS -> R.string.resolved_blocks
                    Resolution.OURS -> R.string.resolved_ours
                    Resolution.THEIRS -> R.string.resolved_theirs
                    Resolution.EXTERNAL -> R.string.resolved_external
                }
            ),
            resolved = true
        )
    }
    val total = unresolved.size + resolved.size

    Column(modifier, verticalArrangement = spacedBy(8.dp)) {
        Text(
            stringResource(R.string.resolve_conflicts),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() }
        )
        Surface(
            Modifier.weight(1f).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(Modifier.padding(8.dp), verticalArrangement = spacedBy(8.dp)) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = spacedBy(6.dp)) {
                    Text(stringResource(R.string.conflicts), style = MaterialTheme.typography.titleMedium)
                    Text(
                        pluralStringResource(R.plurals.conflicts_resolved, total, resolved.size, total),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    LinearProgressIndicator(
                        { if (total == 0) 1f else resolved.size.toFloat() / total },
                        Modifier.fillMaxWidth()
                    )
                    if (merge.incoming.isNotEmpty()) {
                        Text(
                            stringResource(R.string.merge_into, merge.incoming, merge.current),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Surface(
                    Modifier.fillMaxSize(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    LazyColumn(Modifier.padding(4.dp)) {
                        items(unresolved + resolved, key = { it.path }) { entry ->
                            ConflictRow(entry, entry.path == selected, onOpen, onUndo)
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = spacedBy(8.dp)) {
            val height = Modifier.heightIn(min = ButtonDefaults.MediumContainerHeight)
            FilledTonalButton(
                onClick = { aborting = true },
                shapes = ButtonDefaults.shapes(),
                modifier = height,
                colors = ButtonDefaults.filledTonalButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) { Text(stringResource(R.string.abort_merge)) }
            Button(
                onClick = onContinue,
                enabled = unresolved.isEmpty(),
                shapes = ButtonDefaults.shapes(),
                modifier = height.weight(1f)
            ) { Text(stringResource(R.string.continue_action)) }
        }
    }

    if (aborting) AbortMergeDialog(onDismiss = { aborting = false }, onAbort = onAbort)
}

@Composable
private fun ConflictRow(entry: Entry, selected: Boolean, onOpen: (String) -> Unit, onUndo: (String) -> Unit) {
    val name = entry.path.substringAfterLast('/')
    val folder = entry.path.substringBeforeLast('/', "")
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                // A settled file is only brought back, not opened.
                .clickable(enabled = !entry.resolved) { onOpen(entry.path) }
                .heightIn(min = 56.dp)
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = spacedBy(14.dp)
        ) {
            Icon(
                painterResource(fileIcon(entry.path)),
                contentDescription = null,
                tint = if (entry.resolved) LocalGitColors.current.modified.icon else MaterialTheme.colorScheme.error
            )
            Column(Modifier.weight(1f)) {
                Text(
                    name, style = MaterialTheme.typography.titleSmall,
                    maxLines = 1, overflow = TextOverflow.MiddleEllipsis
                )
                Text(
                    listOf(folder, entry.detail).filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (entry.resolved) {
                TextButton(onClick = { onUndo(entry.path) }) { Text(stringResource(R.string.undo)) }
            }
        }
    }
}
