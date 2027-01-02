package fr.readonlymain.gitclient.ui.components.workspace

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.BlockChoice
import fr.readonlymain.gitclient.data.model.ConflictBlock
import fr.readonlymain.gitclient.data.model.ConflictSide
import fr.readonlymain.gitclient.data.model.FileConflict
import fr.readonlymain.gitclient.data.model.FileVersion
import fr.readonlymain.gitclient.data.model.MergeState
import fr.readonlymain.gitclient.ui.viewmodel.ConflictViewState
import java.io.File

private val ImageExtensions = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
private val AudioExtensions = setOf("wav", "ogg", "mp3", "flac", "m4a")

data class ResolverActions(
    val onChooseBlock: (Int, BlockChoice) -> Unit,
    val onChooseAll: (BlockChoice) -> Unit,
    val onChooseSide: (ConflictSide) -> Unit,
    val onResolve: () -> Unit,
    val onEdit: (String) -> Unit
)

/** Hands [file] to an application the user picks; false if it cannot be handed over. */
fun editInAnotherApp(context: Context, file: File): Boolean = try {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val intent = Intent(Intent.ACTION_EDIT)
        .setDataAndType(uri, "text/plain")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    intent.clipData = ClipData.newRawUri(file.name, uri)
    context.startActivity(Intent.createChooser(intent, file.name))
    true
} catch (_: IllegalArgumentException) {
    false
} catch (_: ActivityNotFoundException) {
    false
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConflictSheet(view: ConflictViewState, merge: MergeState, actions: ResolverActions, onClose: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        ),
        sheetGesturesEnabled = false,
        dragHandle = null
    ) {
        Resolver(view, merge, actions, onClose, Modifier.fillMaxSize())
    }
}

@Composable
fun ConflictPane(view: ConflictViewState?, merge: MergeState, actions: ResolverActions, modifier: Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
        if (view != null) Resolver(view, merge, actions, null, Modifier.fillMaxSize())
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Resolver(
    view: ConflictViewState,
    merge: MergeState,
    actions: ResolverActions,
    onClose: (() -> Unit)?,
    modifier: Modifier
) {
    val content = view.content
    Column(modifier.padding(12.dp), verticalArrangement = spacedBy(8.dp)) {
        Header(view, onClose)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                content == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                content.wholeVersion -> Versions(view, content, merge, actions.onChooseSide)
                content.blocks.isEmpty() -> Text(
                    stringResource(R.string.no_markers), Modifier.align(Alignment.Center)
                )

                else -> Blocks(view, content.blocks, merge, actions)
            }
        }
        if (content == null) return@Column
        val height = Modifier.heightIn(min = ButtonDefaults.MediumContainerHeight)
        if (content.wholeVersion) {
            Button(
                onClick = actions.onResolve,
                enabled = view.side != null,
                shapes = ButtonDefaults.shapes(),
                modifier = height.fillMaxWidth()
            ) { Text(stringResource(R.string.use_selected_version)) }
        } else {
            val total = content.blocks.size
            if (total > 0) {
                Text(
                    pluralStringResource(R.plurals.conflicts_in_file, total, view.choices.size, total),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
            Row(horizontalArrangement = spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = { actions.onEdit(view.path) }, shapes = ButtonDefaults.shapes(), modifier = height
                ) { Text(stringResource(R.string.edit_in_app)) }
                Button(
                    onClick = actions.onResolve,
                    enabled = view.choices.size == total,
                    shapes = ButtonDefaults.shapes(),
                    modifier = height.weight(1f)
                ) { Text(stringResource(R.string.mark_resolved)) }
            }
        }
    }
}

@Composable
private fun Header(view: ConflictViewState, onClose: (() -> Unit)?) {
    val folder = view.path.substringBeforeLast('/', "")
    val content = view.content
    val kind = when {
        content == null -> null
        content.ours == null || content.theirs == null -> stringResource(R.string.deleted_conflict)
        content.wholeVersion -> stringResource(R.string.binary_conflict)
        else -> pluralStringResource(R.plurals.conflicts_count, content.blocks.size, content.blocks.size)
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = spacedBy(16.dp)
    ) {
        Icon(painterResource(fileIcon(view.path)), null, tint = MaterialTheme.colorScheme.error)
        Column(Modifier.weight(1f)) {
            Text(
                view.path.substringAfterLast('/'),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                listOfNotNull(folder.ifEmpty { null }, kind).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (onClose != null) {
            FilledTonalIconButton(onClick = onClose) {
                Icon(painterResource(R.drawable.ic_filled_close), stringResource(R.string.close))
            }
        }
    }
}

@Composable
private fun sideName(side: ConflictSide, merge: MergeState): String {
    val title = stringResource(if (side == ConflictSide.OURS) R.string.this_device else R.string.incoming)
    val name = if (side == ConflictSide.OURS) merge.current else merge.incoming
    return if (name.isEmpty()) title else stringResource(R.string.side_of, title, name)
}

private val BlockChoice.label: Int
    get() = when (this) {
        BlockChoice.OURS -> R.string.this_device
        BlockChoice.THEIRS -> R.string.incoming
        BlockChoice.BOTH -> R.string.both
    }

/** A connected group of the choices offered for one block, or for all of them. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Choices(
    options: List<BlockChoice>,
    selected: BlockChoice?,
    onChoose: (BlockChoice) -> Unit,
    modifier: Modifier = Modifier,
    fill: Boolean = true
) {
    Row(modifier.selectableGroup(), horizontalArrangement = spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { index, choice ->
            ToggleButton(
                checked = choice == selected,
                onCheckedChange = { onChoose(choice) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                ),
                modifier = if (fill) Modifier.weight(1f) else Modifier
            ) { Text(stringResource(choice.label), maxLines = 1) }
        }
    }
}

@Composable
private fun Blocks(view: ConflictViewState, blocks: List<ConflictBlock>, merge: MergeState, actions: ResolverActions) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.all_conflicts),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f).padding(start = 8.dp)
            )
            val common = view.choices.values.toSet().singleOrNull().takeIf { view.choices.size == blocks.size }
            Choices(listOf(BlockChoice.OURS, BlockChoice.THEIRS), common, actions.onChooseAll, fill = false)
        }
        Surface(Modifier.fillMaxSize(), shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLowest) {
            LazyColumn {
                itemsIndexed(blocks) { index, block ->
                    val choice = view.choices[index]
                    Column {
                        Text(
                            listOfNotNull(
                                stringResource(R.string.conflict_title, index + 1), block.heading
                            ).joinToString(" · "),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceContainerHighest)
                                .padding(12.dp)
                        )
                        // Only what is kept stays once a side is picked.
                        if (choice != BlockChoice.THEIRS) {
                            SideLines(
                                sideName(ConflictSide.OURS, merge), block.ours,
                                colors.primary, colors.primaryContainer
                            )
                        }
                        if (choice != BlockChoice.OURS) {
                            SideLines(
                                sideName(ConflictSide.THEIRS, merge), block.theirs,
                                colors.tertiary, colors.tertiaryContainer
                            )
                        }
                        Choices(
                            BlockChoice.entries, choice, { actions.onChooseBlock(index, it) },
                            Modifier.fillMaxWidth().padding(8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SideLines(title: String, lines: List<String>, accent: Color, container: Color) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(container.copy(alpha = 0.35f))) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(accent))
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = accent)
            SelectionContainer {
                Text(
                    lines.joinToString("\n"),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

/** The two versions of a file that is taken whole. */
@Composable
private fun Versions(
    view: ConflictViewState,
    content: FileConflict,
    merge: MergeState,
    onChoose: (ConflictSide) -> Unit
) {
    val extension = view.path.substringAfterLast('.', "").lowercase()
    val image = extension in ImageExtensions
    Column(
        (if (image) Modifier.fillMaxSize() else Modifier.verticalScroll(rememberScrollState())).selectableGroup(),
        verticalArrangement = spacedBy(8.dp)
    ) {
        listOf(ConflictSide.OURS to content.ours, ConflictSide.THEIRS to content.theirs).forEach { (side, version) ->
            VersionCard(
                title = sideName(side, merge),
                version = version,
                extension = extension,
                selected = view.side == side,
                onSelect = { onChoose(side) },
                modifier = if (image) Modifier.weight(1f) else Modifier
            )
        }
    }
}

@Composable
private fun VersionCard(
    title: String,
    version: FileVersion?,
    extension: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerHigh,
        border = if (selected) BorderStroke(2.dp, colors.primary) else null
    ) {
        Column(Modifier.padding(8.dp)) {
            Row(
                Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = spacedBy(12.dp)
            ) {
                RadioButton(selected = selected, onClick = null)
                Column {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        version?.let { byteCount(it.size) } ?: stringResource(R.string.deleted_side),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (version != null) {
                when (extension) {
                    in ImageExtensions -> ImageVersion(null, version, Modifier.weight(1f))
                    in AudioExtensions -> AudioVersion(version)
                }
            }
        }
    }
}
