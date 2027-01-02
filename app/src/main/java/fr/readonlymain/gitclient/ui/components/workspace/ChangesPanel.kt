package fr.readonlymain.gitclient.ui.components.workspace

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.data.model.FileChange
import fr.readonlymain.gitclient.ui.theme.LocalGitColors
import fr.readonlymain.gitclient.ui.components.SectionTitle
import fr.readonlymain.gitclient.ui.viewmodel.WorkspaceUiState

/**
 * The changed files, filtered and grouped by folder. A checked file goes into the next commit, or,
 * in the discard mode, is about to be discarded.
 *
 * [standalone] adds the controls of the discard mode that the phone screen puts in its own bars.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChangesPanel(
    state: WorkspaceUiState,
    onFilesChecked: (Collection<String>, Boolean) -> Unit,
    onShowDiff: (String, DiffSource) -> Unit,
    onStartDiscard: (String?) -> Unit,
    onCancelDiscard: () -> Unit,
    onRequestDiscard: () -> Unit,
    standalone: Boolean,
    modifier: Modifier = Modifier
) = key(state.repositoryPath) {
    val query = rememberSaveable(saver = TextFieldState.Saver) { TextFieldState() }
    // Bits of FileChange ordinals, which saved state can hold as is.
    var kindMask by rememberSaveable { mutableIntStateOf(0) }
    var selectedOnly by rememberSaveable { mutableStateOf(false) }
    var collapsed by rememberSaveable { mutableStateOf(emptyList<String>()) }

    val motion = MaterialTheme.motionScheme
    val status = state.status
    val picking = state.discardSelection
    val checked = picking ?: state.selected
    val all = status.changedFiles
    val kinds = remember(kindMask) {
        FileChange.entries.filterTo(mutableSetOf()) { kindMask and (1 shl it.ordinal) != 0 }
    }
    val counts = remember(status) { all.groupingBy(status::changeOf).eachCount() }
    val text = query.text.toString()
    val filtering = text.isNotBlank() || kinds.isNotEmpty() || selectedOnly
    val selection = checked.takeIf { selectedOnly }
    val visible = remember(status, text, kinds, selection) {
        if (filtering) filterChanges(all, text, kinds, status::changeOf, selection) else all.toList()
    }
    val merged = if (state.merge == null) emptySet() else state.lockedFiles
    val trees = remember(visible, merged) {
        if (merged.isEmpty()) listOf(R.string.other_changes to ChangesTree(visible))
        else {
            val (locked, other) = visible.partition { it in merged }
            buildList {
                if (locked.isNotEmpty()) add(R.string.from_the_merge to ChangesTree(locked))
                if (other.isNotEmpty()) add(R.string.other_changes to ChangesTree(other))
            }
        }
    }
    val groups = remember(trees, collapsed) {
        val hidden = collapsed.toSet()
        trees.map { (title, tree) -> title to tree.rows(hidden) }
    }

    Column(modifier, verticalArrangement = spacedBy(8.dp)) {
        if (all.isNotEmpty()) {
            SearchField(query, all.size)
            FilterChips(
                wrap = standalone,
                selectedCount = checked.size,
                selectedOnly = selectedOnly,
                onSelectedOnly = { selectedOnly = it },
                counts = counts,
                kinds = kinds,
                onKind = { kindMask = kindMask xor (1 shl it.ordinal) }
            )
        }
        Surface(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(Modifier.padding(8.dp)) {
                Crossfade(picking == null, animationSpec = motion.defaultEffectsSpec(), label = "header") {
                    if (it) CommitHeader(state, visible, onFilesChecked, onStartDiscard)
                    else DiscardHeader(standalone, picking?.size ?: 0, onCancelDiscard)
                }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    when {
                        all.isEmpty() -> EmptyState(
                            R.drawable.ic_outlined_inventory_2, stringResource(R.string.no_changes)
                        )

                        visible.isEmpty() && filtering -> EmptyState(
                            R.drawable.ic_outlined_folder,
                            stringResource(R.string.no_matching_file),
                            onClear = {
                                query.clearText()
                                kindMask = 0
                                selectedOnly = false
                            }
                        )

                        else -> LazyColumn(Modifier.fillMaxSize()) {
                            groups.forEach { (title, rows) ->
                                if (merged.isNotEmpty()) {
                                    item(key = "group:$title") {
                                        SectionTitle(stringResource(title), Modifier.padding(8.dp))
                                    }
                                }
                                items(
                                    rows,
                                    contentType = { it is ChangeRow.Folder },
                                    key = {
                                        when (it) {
                                            is ChangeRow.Folder -> "folder:$title:${it.path}"
                                            is ChangeRow.File -> "file:${it.path}"
                                        }
                                    }
                                ) { row ->
                                    when (row) {
                                        is ChangeRow.Folder -> FolderRow(row, checked, state, onFilesChecked) {
                                            collapsed =
                                                if (row.expanded) collapsed + row.path else collapsed - row.path
                                        }

                                        is ChangeRow.File -> FileRow(
                                            row, state, checked, onFilesChecked, onShowDiff, onStartDiscard
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (standalone) {
            AnimatedVisibility(
                picking != null,
                enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
                exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.defaultSpatialSpec())
            ) { DiscardButton(picking?.size ?: 0, onRequestDiscard) }
        }
    }
}

@Composable
fun DiscardButton(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        enabled = count > 0,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError
        ),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp)
    ) {
        Icon(painterResource(R.drawable.ic_outlined_delete), contentDescription = null)
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(pluralStringResource(R.plurals.discard_files, count, count))
    }
}

@Composable
private fun SearchField(query: TextFieldState, fileCount: Int) {
    val label = pluralStringResource(R.plurals.filter_files, fileCount, fileCount)
    TextField(
        state = query,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        placeholder = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_outlined_search), contentDescription = null) },
        trailingIcon = if (query.text.isEmpty()) null else {
            {
                IconButton(onClick = { query.clearText() }) {
                    Icon(
                        painterResource(R.drawable.ic_filled_close),
                        contentDescription = stringResource(R.string.clear_filter)
                    )
                }
            }
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        )
    )
}

@Composable
private fun FilterChips(
    wrap: Boolean,
    selectedCount: Int,
    selectedOnly: Boolean,
    onSelectedOnly: (Boolean) -> Unit,
    counts: Map<FileChange, Int>,
    kinds: Set<FileChange>,
    onKind: (FileChange) -> Unit
) {
    val chips = @Composable {
        Chip(stringResource(R.string.filter_selected, selectedCount), selectedOnly, null) {
            onSelectedOnly(!selectedOnly)
        }
        listOf(FileChange.MODIFIED, FileChange.ADDED, FileChange.DELETED, FileChange.CONFLICTED).forEach { kind ->
            val count = counts[kind] ?: 0
            // A kind that no longer exists keeps its chip while it filters, to be turned off.
            if (count > 0 || kind in kinds) {
                Chip(
                    stringResource(R.string.filter_kind, stringResource(kind.label), count),
                    kind in kinds,
                    kind.iconColor()
                ) { onKind(kind) }
            }
        }
    }
    if (wrap) {
        FlowRow(horizontalArrangement = spacedBy(8.dp)) { chips() }
    } else {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = spacedBy(8.dp)) { chips() }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, dot: Color?, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = when {
            selected -> {
                { Icon(painterResource(R.drawable.ic_outlined_check), null, Modifier.size(18.dp)) }
            }

            dot != null -> {
                { Box(Modifier.size(8.dp).background(dot, CircleShape)) }
            }

            else -> null
        }
    )
}

@Composable
private fun CommitHeader(
    state: WorkspaceUiState,
    visible: List<String>,
    onFilesChecked: (Collection<String>, Boolean) -> Unit,
    onStartDiscard: (String?) -> Unit
) {
    val total = state.status.changedFiles.size
    val toggle = toggleState(visible, state.selected, state)
    val selectAll = stringResource(R.string.select_all_changes)
    Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TriStateCheckbox(
            state = toggle,
            onClick = { onFilesChecked(visible, toggle != ToggleableState.On) },
            enabled = visible.isNotEmpty(),
            modifier = Modifier.semantics { contentDescription = selectAll }
        )
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(stringResource(R.string.changes), style = MaterialTheme.typography.titleMedium)
            Text(
                if (total == 0) stringResource(R.string.no_files)
                else if (state.merge != null) pluralStringResource(
                    R.plurals.files_selected_merge, total, state.selected.size, total, state.lockedFiles.size
                ) else stringResource(R.string.files_selected_of, state.selected.size, total),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = { onStartDiscard(null) }, enabled = state.discardableFiles.isNotEmpty()) {
            Icon(
                painterResource(R.drawable.ic_outlined_delete),
                contentDescription = stringResource(R.string.discard_changes_action),
                tint = if (state.discardableFiles.isNotEmpty()) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            )
        }
    }
}

@Composable
private fun DiscardHeader(closable: Boolean, count: Int, onCancel: () -> Unit) {
    Row(Modifier.heightIn(min = 56.dp).padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        // Phones show the count and the way out in their top bar.
        if (closable) {
            IconButton(onClick = onCancel) {
                Icon(painterResource(R.drawable.ic_filled_close), stringResource(R.string.cancel))
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = if (closable) 4.dp else 12.dp)) {
            if (closable) {
                Text(stringResource(R.string.selected_count, count), style = MaterialTheme.typography.titleMedium)
            }
            Text(
                stringResource(R.string.discard_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun toggleState(files: Collection<String>, checked: Set<String>, state: WorkspaceUiState): ToggleableState {
    if (checked.isEmpty()) return ToggleableState.Off
    val count = files.count { it in checked }
    return when {
        count == 0 -> ToggleableState.Off
        count == files.size && files.none { state.isPartial(it) } -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
}

@Composable
private fun checkboxColors(state: WorkspaceUiState) =
    if (state.discardSelection == null) CheckboxDefaults.colors()
    else CheckboxDefaults.colors(
        checkedColor = MaterialTheme.colorScheme.error,
        checkmarkColor = MaterialTheme.colorScheme.onError
    )

/** Whether only some blocks of [path] go into the commit. */
private fun WorkspaceUiState.isPartial(path: String) = discardSelection == null && path in blocks

/** Whether the checkbox of [path] can change in the current mode. */
private fun WorkspaceUiState.canCheck(path: String) =
    if (discardSelection == null) path !in lockedFiles else path in discardableFiles

@Composable
private fun FolderRow(
    row: ChangeRow.Folder,
    checked: Set<String>,
    state: WorkspaceUiState,
    onFilesChecked: (Collection<String>, Boolean) -> Unit,
    onExpand: () -> Unit
) {
    val toggle = toggleState(row.files, checked, state)
    val expandedState = stringResource(if (row.expanded) R.string.state_expanded else R.string.state_collapsed)
    val select = stringResource(R.string.select_folder, row.path)
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onExpand)
            .semantics { stateDescription = expandedState }
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = spacedBy(8.dp)
    ) {
        TriStateCheckbox(
            state = toggle,
            onClick = { onFilesChecked(row.files, toggle != ToggleableState.On) },
            enabled = row.files.any { state.canCheck(it) },
            colors = checkboxColors(state),
            modifier = Modifier.semantics { contentDescription = select }
        )
        Icon(painterResource(R.drawable.ic_outlined_folder), contentDescription = null)
        Text(
            row.path,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.StartEllipsis,
            modifier = Modifier.weight(1f)
        )
        Text(row.files.size.toString(), style = MaterialTheme.typography.labelMedium)
        Icon(
            painterResource(
                if (row.expanded) R.drawable.ic_filled_keyboard_arrow_up
                else R.drawable.ic_filled_keyboard_arrow_down
            ),
            contentDescription = null,
            modifier = Modifier.padding(end = 8.dp)
        )
    }
}

/** A tap shows the changes of the file; a long press starts picking files to discard. */
@Composable
private fun FileRow(
    row: ChangeRow.File,
    state: WorkspaceUiState,
    checked: Set<String>,
    onFilesChecked: (Collection<String>, Boolean) -> Unit,
    onShowDiff: (String, DiffSource) -> Unit,
    onStartDiscard: (String?) -> Unit
) {
    val path = row.path
    val change = state.status.changeOf(path)
    val isChecked = path in checked
    val enabled = state.canCheck(path)
    val discarding = state.discardSelection != null
    val previewed = state.diff?.let { it.filePath == path && it.source == DiffSource.Changes } == true
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                when {
                    discarding && isChecked -> LocalGitColors.current.deletedContainer
                    // The file whose preview is beside the list.
                    previewed -> MaterialTheme.colorScheme.secondaryContainer
                    else -> Color.Transparent
                },
                MaterialTheme.shapes.medium
            )
            .combinedClickable(
                onClickLabel = if (discarding) null else stringResource(R.string.view_changes_of, path),
                onLongClickLabel = stringResource(R.string.discard_changes_action),
                onLongClick = { if (!discarding) onStartDiscard(path) },
                onClick = {
                    if (!discarding) onShowDiff(path, DiffSource.Changes)
                    else if (enabled) onFilesChecked(listOf(path), !isChecked)
                }
            )
            .heightIn(min = 48.dp)
            .padding(start = if (row.nested) 32.dp else 4.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = spacedBy(8.dp)
    ) {
        val partial = state.isPartial(path)
        TriStateCheckbox(
            state = when {
                partial -> ToggleableState.Indeterminate
                isChecked -> ToggleableState.On
                else -> ToggleableState.Off
            },
            // Checking a file in part takes the rest of it.
            onClick = { onFilesChecked(listOf(path), partial || !isChecked) },
            enabled = enabled,
            colors = checkboxColors(state),
            modifier = Modifier.semantics { contentDescription = path }
        )
        // The shape tells the kind of file, and a conflict; the description repeats the colour.
        Icon(
            painterResource(if (change == FileChange.CONFLICTED) R.drawable.ic_outlined_warning else fileIcon(path)),
            contentDescription = stringResource(change.label),
            tint = change.iconColor()
        )
        Text(
            row.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@DrawableRes
internal fun fileIcon(path: String): Int = when (path.substringAfterLast('.', "").lowercase()) {
    "png", "jpg", "jpeg", "webp", "gif", "svg", "bmp" -> R.drawable.ic_outlined_image
    "wav", "ogg", "mp3", "flac", "m4a" -> R.drawable.ic_outlined_music_note
    "tscn", "scn", "mp4", "webm", "ogv" -> R.drawable.ic_outlined_movie
    "gd", "cs", "kt", "kts", "java", "c", "h", "cpp", "py", "js", "ts", "rs", "go", "sh", "xml", "html", "css",
    "json", "toml", "yaml", "yml", "gradle", "gdshader" -> R.drawable.ic_outlined_code

    else -> R.drawable.ic_outlined_description
}

@Composable
private fun EmptyState(@DrawableRes icon: Int, message: String, onClear: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp)
        )
        Text(message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (onClear != null) {
            FilledTonalButton(onClick = onClear) { Text(stringResource(R.string.clear_filter)) }
        }
    }
}
