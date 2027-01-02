package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.data.model.FileChange
import fr.readonlymain.gitclient.data.model.FileDiff
import fr.readonlymain.gitclient.ui.viewmodel.DiffViewState
import fr.readonlymain.gitclient.ui.viewmodel.WorkspaceUiState

private val ImageExtensions = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
private val AudioExtensions = setOf("wav", "ogg", "mp3", "flac", "m4a")

/** What can be done to a file of the next commit from its preview. */
data class PreviewActions(
    val onToggleBlock: (Int) -> Unit,
    val onInclude: (Boolean) -> Unit,
    val onDiscard: () -> Unit
)

/** The preview over the whole screen of a phone, closed by its cross or Back only. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilePreviewSheet(view: DiffViewState, state: WorkspaceUiState, actions: PreviewActions, onClose: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        ),
        // The content scrolls; a swipe must not close the sheet.
        sheetGesturesEnabled = false,
        dragHandle = null
    ) {
        Preview(view, state, actions, onClose, wide = false, Modifier.fillMaxSize())
    }
}

/** The preview in place of the branch, on larger screens. */
@Composable
fun FilePreviewPane(
    view: DiffViewState,
    state: WorkspaceUiState,
    actions: PreviewActions,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier, shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
        Preview(view, state, actions, onClose, wide = true, Modifier.fillMaxSize())
    }
}

@Composable
private fun Preview(
    view: DiffViewState,
    state: WorkspaceUiState,
    actions: PreviewActions,
    onClose: () -> Unit,
    wide: Boolean,
    modifier: Modifier
) {
    val path = view.filePath
    // The files of a commit are only read; those of the next commit can be chosen.
    val working = view.source == DiffSource.Changes
    val change = if (working) {
        state.status.changeOf(path).takeIf { path in state.status.changedFiles }
    } else {
        state.commitView?.details?.files?.get(path)
    }
    val diff = view.diff
    val included = path in state.selected
    val blocks = diff?.blockVersion?.let { version -> state.blocks[path]?.takeIf { it.version == version }?.blocks }
    val choosing = working && change != null

    Column(modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = spacedBy(8.dp)) {
        Header(view, change, diff, onClose)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val extension = path.substringAfterLast('.', "").lowercase()
            when {
                diff == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                diff.binary && extension in ImageExtensions -> ImagePreview(diff)
                diff.binary && extension in AudioExtensions -> AudioPreview(diff)
                diff.binary -> BinaryPreview(path, diff, change)
                diff.lines.isEmpty() -> Text(
                    stringResource(R.string.diff_empty),
                    Modifier.align(Alignment.Center),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )

                else -> TextDiff(
                    diff = diff,
                    wide = wide,
                    // Blocks are picked only where the file can be committed in part.
                    picked = if (choosing && diff.blockVersion != null) {
                        blocks ?: if (included) (0 until diff.blockCount).toSet() else emptySet()
                    } else null,
                    onToggle = actions.onToggleBlock
                )
            }
        }
        if (choosing) {
            val total = diff?.blockCount ?: 0
            if (diff?.blockVersion != null && total > 1) {
                Text(
                    pluralStringResource(
                        R.plurals.blocks_in_commit, total, blocks?.size ?: if (included) total else 0, total
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
            Footer(
                included = included,
                partial = blocks != null,
                locked = path in state.lockedFiles,
                discardable = path in state.discardableFiles,
                added = change == FileChange.ADDED,
                actions = actions
            )
        }
    }
}

@Composable
private fun Header(view: DiffViewState, change: FileChange?, diff: FileDiff?, onClose: () -> Unit) {
    val path = view.filePath
    val folder = path.substringBeforeLast('/', "")
    val commit = view.source as? DiffSource.Commit
    val added = diff?.lineStats?.added ?: 0
    val removed = diff?.lineStats?.removed ?: 0
    val details = listOfNotNull(
        commit?.hash?.take(7),
        folder.ifEmpty { null }.takeIf { commit == null },
        change?.let { stringResource(it.label) }.takeIf { commit == null },
        stringResource(R.string.line_stats, added, removed).takeIf { added + removed > 0 },
        stringResource(R.string.read_only).takeIf { commit != null }
    ).joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp, start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = spacedBy(16.dp)
    ) {
        Icon(
            painterResource(fileIcon(path)),
            contentDescription = null,
            tint = change?.iconColor() ?: MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(Modifier.weight(1f)) {
            Text(
                path.substringAfterLast('/'),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        FilledTonalIconButton(onClick = onClose) {
            Icon(painterResource(R.drawable.ic_filled_close), stringResource(R.string.close))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Footer(
    included: Boolean,
    partial: Boolean,
    locked: Boolean,
    discardable: Boolean,
    added: Boolean,
    actions: PreviewActions
) {
    val size = ButtonDefaults.MediumContainerHeight
    Row(horizontalArrangement = spacedBy(8.dp)) {
        if (discardable) {
            FilledTonalButton(
                onClick = actions.onDiscard,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.filledTonalButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.height(size)
            ) {
                Icon(painterResource(R.drawable.ic_outlined_delete), null, Modifier.size(20.dp))
                Box(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(if (added) R.string.delete else R.string.discard))
            }
        }
        val main = Modifier.weight(1f).height(size)
        when {
            // A merge commits everything it has staged.
            locked -> FilledTonalButton(onClick = {}, enabled = false, modifier = main) {
                Text(stringResource(R.string.included_in_commit))
            }

            included && !partial -> FilledTonalButton(
                onClick = { actions.onInclude(false) },
                shapes = ButtonDefaults.shapes(),
                modifier = main
            ) {
                Icon(painterResource(R.drawable.ic_outlined_check), null, Modifier.size(20.dp))
                Box(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.included_in_commit))
            }

            else -> Button(onClick = { actions.onInclude(true) }, shapes = ButtonDefaults.shapes(), modifier = main) {
                Text(stringResource(if (partial) R.string.include_whole_file else R.string.include_in_commit))
            }
        }
    }
}
