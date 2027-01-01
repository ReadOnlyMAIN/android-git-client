package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.data.model.DiffLine
import fr.readonlymain.gitclient.data.model.DiffLineKind
import fr.readonlymain.gitclient.data.model.FileDiff
import fr.readonlymain.gitclient.ui.theme.LocalGitColors

/**
 * The lines of a diff. [picked] holds the blocks that go into the commit, or is null when they
 * cannot be chosen. A [wide] diff numbers both sides.
 */
@Composable
internal fun TextDiff(diff: FileDiff, wide: Boolean, picked: Set<Int>?, onToggle: (Int) -> Unit) {
    Surface(
        Modifier.fillMaxSize(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        SelectionContainer {
            LazyColumn(Modifier.fillMaxSize()) {
                items(diff.lines) { line ->
                    // The blocks left out are faded; their unchecked box says it too.
                    val left = picked != null && line.hunk !in picked
                    if (line.kind == DiffLineKind.HUNK) {
                        DisableSelection { HunkHeader(line, picked, onToggle) }
                    } else {
                        Line(line, wide, Modifier.alpha(if (left) 0.45f else 1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun HunkHeader(line: DiffLine, picked: Set<Int>?, onToggle: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surfaceContainerHighest)
            .then(
                if (picked == null) Modifier
                else Modifier.toggleable(line.hunk in picked, role = Role.Checkbox) { onToggle(line.hunk) }
            )
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (picked != null) {
            Checkbox(checked = line.hunk in picked, onCheckedChange = null, Modifier.padding(end = 12.dp))
        }
        Text(
            line.text,
            color = colors.primary,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun Line(line: DiffLine, wide: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val background = when (line.kind) {
        DiffLineKind.ADDED -> LocalGitColors.current.added.icon.copy(alpha = 0.18f)
        DiffLineKind.REMOVED -> colors.error.copy(alpha = 0.18f)
        else -> Color.Transparent
    }
    Row(modifier.fillMaxWidth().background(background).padding(horizontal = 8.dp, vertical = 1.dp)) {
        DisableSelection {
            if (wide) Number(line.oldNumber)
            Number(line.newNumber)
        }
        // The sign is kept, so that colour is never the only cue.
        Text(
            line.text.take(1),
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(20.dp)
        )
        Text(
            line.text.drop(1),
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun Number(number: Int?) {
    Text(
        number?.toString().orEmpty(),
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.End,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.width(36.dp)
    )
}
