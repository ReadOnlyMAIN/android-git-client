package fr.readonlymain.gitclient.ui.components.workspace

import android.content.ClipData
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.CommitDetails
import fr.readonlymain.gitclient.ui.components.FullScreenDialog
import fr.readonlymain.gitclient.ui.viewmodel.CommitViewState
import kotlinx.coroutines.launch

@Composable
fun CommitDetailsDialog(
    view: CommitViewState,
    onShowDiff: (String) -> Unit,
    onDismiss: () -> Unit,
    onReset: () -> Unit
) {
    FullScreenDialog(
        title = stringResource(R.string.commit_title, view.hash.take(7)),
        onDismiss = onDismiss
    ) { modifier ->
        val details = view.details
        if (details == null) {
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            Details(details, onShowDiff, onReset, modifier)
        }
    }
}

@Composable
private fun Details(
    details: CommitDetails,
    onShowDiff: (String) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    LazyColumn(modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = spacedBy(8.dp)) {
                SelectionContainer {
                    Text(details.message, style = MaterialTheme.typography.bodyLarge)
                }
                Text(
                    stringResource(R.string.commit_author, details.authorName, details.authorEmail),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (details.committerName != details.authorName) {
                    Text(
                        stringResource(R.string.commit_committer, details.committerName),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Text(details.date, style = MaterialTheme.typography.bodyMedium)
                SelectionContainer {
                    Text(details.hash, style = MaterialTheme.typography.labelMedium)
                }
                if (details.parents.isNotEmpty()) {
                    Text(
                        stringResource(R.string.commit_parents, details.parents.joinToString { it.take(7) }),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Row {
                    TextButton(onClick = {
                        scope.launch {
                            clipboard.setClipEntry(
                                ClipEntry(ClipData.newPlainText("commit_hash", details.hash))
                            )
                        }
                    }) { Text(stringResource(R.string.copy_hash)) }
                    TextButton(onClick = onReset) { Text(stringResource(R.string.reset_here)) }
                }
            }
            HorizontalDivider()
        }
        items(details.files.keys.sorted()) { path ->
            val change = details.files.getValue(path)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onShowDiff(path) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = spacedBy(12.dp)
            ) {
                Text(path, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                FileChangeLabel(change)
            }
        }
    }
}
