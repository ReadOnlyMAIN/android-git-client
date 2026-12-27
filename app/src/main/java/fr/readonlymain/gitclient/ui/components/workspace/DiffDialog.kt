package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.DiffLineKind
import fr.readonlymain.gitclient.data.model.FileDiff
import fr.readonlymain.gitclient.ui.components.FullScreenDialog
import fr.readonlymain.gitclient.ui.viewmodel.DiffViewState

@Composable
fun DiffDialog(view: DiffViewState, onDismiss: () -> Unit) {
    FullScreenDialog(title = view.filePath, onDismiss = onDismiss) { modifier ->
        val diff = view.diff
        when {
            diff == null -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            diff.binary -> Message(stringResource(R.string.diff_binary), modifier)
            diff.lines.isEmpty() -> Message(stringResource(R.string.diff_empty), modifier)
            else -> DiffLines(diff, modifier)
        }
    }
}

@Composable
private fun Message(text: String, modifier: Modifier) {
    Text(text, modifier = modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun DiffLines(diff: FileDiff, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    SelectionContainer(modifier) {
        LazyColumn(Modifier.fillMaxSize()) {
            items(diff.lines) { line ->
                // The leading +, - or @@ is kept, so that colour is never the only cue.
                val (background, content) = when (line.kind) {
                    DiffLineKind.ADDED -> colors.primaryContainer to colors.onPrimaryContainer
                    DiffLineKind.REMOVED -> colors.errorContainer to colors.onErrorContainer
                    DiffLineKind.HUNK -> colors.surfaceContainerHighest to colors.onSurfaceVariant
                    DiffLineKind.CONTEXT -> Color.Transparent to colors.onSurface
                }
                Text(
                    text = line.text,
                    color = content,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().background(background).padding(horizontal = 12.dp)
                )
            }
            if (diff.truncated) item { Message(stringResource(R.string.diff_truncated), Modifier) }
        }
    }
}
