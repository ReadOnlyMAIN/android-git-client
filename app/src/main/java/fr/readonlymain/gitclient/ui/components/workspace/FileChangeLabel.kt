package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.FileChange
import fr.readonlymain.gitclient.ui.theme.LocalGitColors

/** Named in text, so that colour is never the only cue. */
@Composable
internal fun FileChangeLabel(change: FileChange) {
    Text(
        text = stringResource(change.label),
        style = MaterialTheme.typography.labelMedium,
        color = change.textColor()
    )
}

internal val FileChange.label: Int
    get() = when (this) {
        FileChange.ADDED -> R.string.file_added
        FileChange.MODIFIED -> R.string.file_modified
        FileChange.DELETED -> R.string.file_deleted
        FileChange.CONFLICTED -> R.string.file_conflicted
    }

@Composable
internal fun FileChange.iconColor(): Color = when (this) {
    FileChange.ADDED -> LocalGitColors.current.added.icon
    FileChange.MODIFIED -> LocalGitColors.current.modified.icon
    FileChange.DELETED, FileChange.CONFLICTED -> MaterialTheme.colorScheme.error
}

@Composable
private fun FileChange.textColor(): Color = when (this) {
    FileChange.ADDED -> LocalGitColors.current.added.text
    FileChange.MODIFIED -> LocalGitColors.current.modified.text
    FileChange.DELETED, FileChange.CONFLICTED -> MaterialTheme.colorScheme.error
}
