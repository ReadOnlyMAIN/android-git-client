package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.FileChange
import fr.readonlymain.gitclient.ui.theme.LocalGitColors

/** A selectable file: the whole row is one checkbox with a 48 dp minimum touch target. */
@Composable
internal fun FileSelectionRow(
    label: String,
    selected: Boolean,
    onToggle: () -> Unit,
    change: FileChange? = null,
    onViewDiff: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggle() })
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = spacedBy(12.dp)
        ) {
            Checkbox(checked = selected, onCheckedChange = null)
            val textColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
            else MaterialTheme.colorScheme.onSurface
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor,
                modifier = Modifier.weight(1f)
            )
            if (change != null) {
                FileChangeLabel(change, if (selected) textColor else null)
            }
        }
        if (onViewDiff != null) {
            IconButton(onClick = onViewDiff, modifier = Modifier.size(48.dp)) {
                Icon(
                    painterResource(R.drawable.ic_outlined_difference),
                    contentDescription = stringResource(R.string.view_changes_of, label)
                )
            }
        }
    }
}

/** Named in text, so that colour is never the only cue. */
@Composable
internal fun FileChangeLabel(change: FileChange, color: Color? = null) {
    Text(
        text = stringResource(change.label),
        style = MaterialTheme.typography.labelMedium,
        color = color ?: change.color()
    )
}

private val FileChange.label: Int
    get() = when (this) {
        FileChange.ADDED -> R.string.file_added
        FileChange.MODIFIED -> R.string.file_modified
        FileChange.DELETED -> R.string.file_deleted
        FileChange.CONFLICTED -> R.string.file_conflicted
    }

@Composable
private fun FileChange.color(): Color = when (this) {
    FileChange.ADDED -> LocalGitColors.current.added.text
    FileChange.MODIFIED -> LocalGitColors.current.modified.text
    FileChange.DELETED, FileChange.CONFLICTED -> MaterialTheme.colorScheme.error
}
