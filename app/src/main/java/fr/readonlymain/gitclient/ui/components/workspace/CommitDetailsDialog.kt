package fr.readonlymain.gitclient.ui.components.workspace

import android.content.ClipData
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.CommitDetails
import fr.readonlymain.gitclient.data.model.FileChange
import fr.readonlymain.gitclient.data.model.LineStats
import fr.readonlymain.gitclient.ui.components.FullScreenDialog
import fr.readonlymain.gitclient.ui.viewmodel.CommitViewState
import kotlinx.coroutines.launch

/** The details of a commit over the whole screen of a phone. */
@Composable
fun CommitDetailsDialog(
    view: CommitViewState,
    onShowDiff: (String) -> Unit,
    onDismiss: () -> Unit,
    onReset: () -> Unit
) {
    FullScreenDialog(title = stringResource(R.string.commit_details), onDismiss = onDismiss) { modifier ->
        Details(view, onShowDiff, onReset, modifier, onClose = null)
    }
}

/** The details of a commit in place of the changes, on larger screens. */
@Composable
fun CommitDetailsPane(
    view: CommitViewState,
    onShowDiff: (String) -> Unit,
    onClose: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier, shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
        Details(view, onShowDiff, onReset, Modifier, onClose)
    }
}

/** [onClose] adds the button that closes the pane; a full screen has its back arrow instead. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Details(
    view: CommitViewState,
    onShowDiff: (String) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier,
    onClose: (() -> Unit)?
) {
    val close: (@Composable () -> Unit)? = onClose?.let {
        {
            FilledTonalIconButton(onClick = it) {
                Icon(painterResource(R.drawable.ic_filled_close), stringResource(R.string.close))
            }
        }
    }
    val details = view.details
    if (details == null) {
        Box(modifier.fillMaxSize()) {
            view.summary?.let { summary ->
                Column(Modifier.padding(start = 20.dp, top = 12.dp, end = 68.dp), verticalArrangement = spacedBy(8.dp)) {
                    Text(summary.commitMessage, style = MaterialTheme.typography.titleMedium)
                    Text(summary.authorName, style = MaterialTheme.typography.titleSmall)
                    Text(summary.commitHash.take(7), style = MaterialTheme.typography.bodySmall)
                }
            }
            CircularProgressIndicator(Modifier.align(Alignment.Center))
            close?.let { Box(Modifier.align(Alignment.TopEnd).padding(12.dp)) { it() } }
        }
        return
    }

    val files = remember(details.files) { details.files.keys.sorted() }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
        item {
            Column(Modifier.padding(bottom = 12.dp), verticalArrangement = spacedBy(12.dp)) {
                Row(Modifier.padding(start = 8.dp), horizontalArrangement = spacedBy(8.dp)) {
                    SelectionContainer(Modifier.weight(1f)) {
                        Column(verticalArrangement = spacedBy(8.dp)) {
                            Text(
                                details.message.substringBefore('\n'),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { heading() }
                            )
                            val body = details.message.substringAfter('\n', "").trim()
                            if (body.isNotEmpty()) {
                                Text(
                                    body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    close?.invoke()
                }
                Column(verticalArrangement = spacedBy(2.dp)) {
                    AuthorCard(details)
                    HashCard(details)
                }
                OutlinedButton(
                    onClick = onReset,
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.reset_here)) }
                Text(
                    if (files.isEmpty()) stringResource(R.string.no_changed_files)
                    else pluralStringResource(R.plurals.changed_files_count, files.size, files.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp).semantics { heading() }
                )
            }
        }
        itemsIndexed(files, key = { _, path -> path }) { index, path ->
            val top = if (index == 0) 16.dp else 0.dp
            val bottom = if (index == files.lastIndex) 16.dp else 0.dp
            FileRow(
                path = path,
                change = details.files.getValue(path),
                stats = details.lineStats[path],
                onClick = { onShowDiff(path) },
                modifier = Modifier,
                shape = RoundedCornerShape(top, top, bottom, bottom),
                // The pane groups the files; a full screen lists them on its own surface.
                color = if (onClose == null) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow
            )
        }
    }
}

@Composable
private fun AuthorCard(details: CommitDetails) {
    Card(RoundedCornerShape(16.dp, 16.dp, 4.dp, 4.dp)) {
        UserAvatar(details.authorEmail, details.authorName, Modifier.size(40.dp))
        SelectionContainer(Modifier.weight(1f)) {
            Column {
                Text(details.authorName, style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.commit_date_author, details.date, details.authorEmail),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (details.committerName != details.authorName) {
                    Text(
                        stringResource(R.string.commit_committer, details.committerName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun HashCard(details: CommitDetails) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val parents = details.parents.takeIf { it.isNotEmpty() }
        ?.let { stringResource(R.string.commit_parent_short, it.joinToString { hash -> hash.take(7) }) }
    val context = listOfNotNull(details.branch, parents)
    Card(RoundedCornerShape(4.dp, 4.dp, 16.dp, 16.dp)) {
        Box(Modifier.width(40.dp), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_outlined_commit), contentDescription = null)
        }
        Column(Modifier.weight(1f)) {
            Text(details.hash.take(7), style = MaterialTheme.typography.titleSmall)
            if (context.isNotEmpty()) {
                Text(
                    if (context.size == 2) stringResource(R.string.commit_meta, context[0], context[1])
                    else context.single(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        // The short hash is enough to read; the whole one is copied.
        IconButton(onClick = {
            scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("commit_hash", details.hash))) }
        }) {
            Icon(painterResource(R.drawable.ic_outlined_content_copy), stringResource(R.string.copy_hash))
        }
    }
}

@Composable
private fun Card(shape: RoundedCornerShape, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(
            Modifier.heightIn(min = 72.dp).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
private fun FileRow(
    path: String,
    change: FileChange,
    stats: LineStats?,
    onClick: () -> Unit,
    modifier: Modifier,
    shape: RoundedCornerShape,
    color: Color
) {
    Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = shape, color = color) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = spacedBy(16.dp)
        ) {
            // The state is also written below, so that colour is never the only cue.
            Icon(painterResource(fileIcon(path)), contentDescription = null, tint = change.iconColor())
            Column(Modifier.weight(1f)) {
                Text(
                    path.substringAfterLast('/'),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val folder = path.substringBeforeLast('/', "")
                val state = stringResource(change.label)
                val lines = stats?.let { stringResource(R.string.line_stats, it.added, it.removed) }
                Text(
                    listOfNotNull(folder.ifEmpty { null }, state, lines).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
