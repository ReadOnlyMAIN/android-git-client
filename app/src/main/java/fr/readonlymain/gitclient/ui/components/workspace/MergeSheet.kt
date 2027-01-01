package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.MergeMethod
import fr.readonlymain.gitclient.data.model.MergePreview
import fr.readonlymain.gitclient.ui.components.AppSheet
import fr.readonlymain.gitclient.ui.components.SectionTitle
import fr.readonlymain.gitclient.ui.components.SheetButton
import fr.readonlymain.gitclient.ui.theme.LocalGitColors
import fr.readonlymain.gitclient.ui.viewmodel.MergeDraft

/** The method chosen in the settings. */
val LocalDefaultMergeMethod = staticCompositionLocalOf { MergeMethod.FAST_FORWARD }

/** What the settings prefer, or a merge commit when that cannot be done. */
private fun preselected(default: MergeMethod, preview: MergePreview): MergeMethod = when {
    default == MergeMethod.SQUASH && preview.conflicts == 0 -> MergeMethod.SQUASH
    default == MergeMethod.FAST_FORWARD && preview.fastForward -> MergeMethod.FAST_FORWARD_ONLY
    else -> MergeMethod.MERGE_COMMIT
}

/** How to merge the branch of [draft] into [target], the checked-out one. */
@Composable
fun MergeSheet(
    draft: MergeDraft,
    target: String,
    colors: BranchColors,
    onDismiss: () -> Unit,
    onConfirm: (MergeMethod, message: String?, delete: Boolean) -> Unit
) {
    val source = draft.branch
    val preview = draft.preview
    val default = LocalDefaultMergeMethod.current
    var picked by rememberSaveable(source.name) { mutableStateOf<MergeMethod?>(null) }
    val method = picked ?: preview?.let { preselected(default, it) }
    val proposed = if (source.isLocal) "Merge branch '${source.name}' into $target"
    else "Merge remote-tracking branch '${source.name}' into $target"
    var message by rememberSaveable(source.name) { mutableStateOf(proposed) }
    var delete by rememberSaveable(source.name) { mutableStateOf(false) }
    val conflicting = preview != null && preview.conflicts > 0

    AppSheet(
        title = stringResource(R.string.merge_branch),
        onDismiss = onDismiss,
        footer = {
            SheetButton(
                stringResource(R.string.merge_action),
                onClick = {
                    method?.let {
                        onConfirm(
                            it,
                            message.takeIf { _ -> it == MergeMethod.MERGE_COMMIT },
                            delete && source.isLocal && !conflicting
                        )
                    }
                },
                enabled = method != null && preview?.upToDate == false &&
                    (method != MergeMethod.MERGE_COMMIT || message.isNotBlank()),
                icon = R.drawable.ic_outlined_merge
            )
        }
    ) {
        FlowRow(horizontalArrangement = spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            BranchName(source.name, colors[source.name])
            Text("→", style = MaterialTheme.typography.titleMedium)
            BranchName(target, colors[target])
        }
        Forecast(preview)
        if (preview == null || preview.upToDate) return@AppSheet

        SectionTitle(stringResource(R.string.merge_method))
        Column(Modifier.selectableGroup(), verticalArrangement = spacedBy(8.dp)) {
            val branch = colors[source.name]
            val current = colors[target]
            MethodCard(
                MergeMethod.MERGE_COMMIT, method, { picked = it },
                stringResource(R.string.merge_commit),
                stringResource(R.string.merge_commit_detail), current, branch
            )
            MethodCard(
                MergeMethod.SQUASH, method, { picked = it },
                stringResource(R.string.squash),
                stringResource(
                    if (conflicting) R.string.merge_squash_impossible else R.string.merge_squash_detail
                ),
                current, branch, enabled = !conflicting
            )
            MethodCard(
                MergeMethod.FAST_FORWARD_ONLY, method, { picked = it },
                stringResource(R.string.fast_forward),
                stringResource(
                    if (preview.fastForward) R.string.merge_forward_detail else R.string.merge_forward_impossible,
                    target
                ),
                current, branch, enabled = preview.fastForward
            )
        }
        if (method == MergeMethod.MERGE_COMMIT) {
            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                label = { Text(stringResource(R.string.merge_message)) },
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
        }
        // A branch of the server is not deleted from here.
        if (source.isLocal) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(delete && !conflicting, enabled = !conflicting, role = Role.Switch) { delete = it }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = spacedBy(12.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.merge_delete, source.name),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            stringResource(
                                when {
                                    conflicting -> R.string.merge_delete_conflicts
                                    method == MergeMethod.SQUASH -> R.string.merge_delete_squash
                                    else -> R.string.merge_delete_detail
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(checked = delete && !conflicting, onCheckedChange = null, enabled = !conflicting)
                }
            }
        }
    }
}

@Composable
private fun BranchName(name: String, color: Color) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = spacedBy(8.dp)
        ) {
            Box(Modifier.size(8.dp).background(color, CircleShape))
            Text(name, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun Forecast(preview: MergePreview?) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = colors.surfaceContainerHighest) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = spacedBy(16.dp)
        ) {
            when {
                preview == null -> CircularProgressIndicator(Modifier.size(24.dp))
                preview.conflicts > 0 -> Icon(painterResource(R.drawable.ic_outlined_merge), null, tint = colors.error)
                else -> Icon(
                    painterResource(R.drawable.ic_outlined_check_circle), null,
                    tint = LocalGitColors.current.added.icon
                )
            }
            Column {
                Text(
                    when {
                        preview == null -> stringResource(R.string.merge_checking)
                        preview.upToDate -> stringResource(R.string.merge_already)
                        preview.conflicts > 0 -> pluralStringResource(
                            R.plurals.merge_conflicts_expected, preview.conflicts, preview.conflicts
                        )
                        else -> stringResource(R.string.merge_no_conflicts)
                    },
                    style = MaterialTheme.typography.titleSmall
                )
                if (preview != null && !preview.upToDate) {
                    Text(
                        listOf(
                            pluralStringResource(R.plurals.merged_commits, preview.commits, preview.commits),
                            pluralStringResource(R.plurals.files_count, preview.files, preview.files),
                            stringResource(
                                if (preview.fastForward) R.string.merge_moves_forward
                                else R.string.merge_creates_commit
                            )
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun MethodCard(
    method: MergeMethod,
    selected: MergeMethod?,
    onSelect: (MergeMethod) -> Unit,
    title: String,
    detail: String,
    current: Color,
    branch: Color,
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    val isSelected = method == selected
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerHighest,
        border = if (isSelected) BorderStroke(2.dp, colors.primary) else null
    ) {
        Row(
            Modifier
                .selectable(isSelected, enabled = enabled, role = Role.RadioButton) { onSelect(method) }
                .alpha(if (enabled) 1f else 0.38f)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = spacedBy(16.dp)
        ) {
            History(method, current, branch)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(detail, style = MaterialTheme.typography.bodySmall)
            }
            if (isSelected) Icon(painterResource(R.drawable.ic_outlined_check_circle), null, tint = colors.primary)
        }
    }
}

/** The history a method leaves, as three commits. */
@Composable
private fun History(method: MergeMethod, current: Color, branch: Color) {
    Canvas(Modifier.size(width = 80.dp, height = 36.dp)) {
        val radius = 5.dp.toPx()
        val stroke = 2.dp.toPx()
        val bottom = size.height - radius - stroke
        val top = radius + stroke
        val first = Offset(radius, bottom)
        val middle = Offset(size.width / 2, bottom)
        val last = Offset(size.width - radius - stroke, bottom)
        val above = Offset(size.width / 2, top)
        fun dot(at: Offset, color: Color) = drawCircle(color, radius, at)

        drawLine(current, first, last, stroke, StrokeCap.Round)
        when (method) {
            MergeMethod.MERGE_COMMIT -> {
                val path = Path().apply {
                    moveTo(first.x, first.y)
                    cubicTo(size.width * 0.25f, bottom, size.width * 0.25f, top, above.x, above.y)
                    cubicTo(size.width * 0.75f, top, size.width * 0.75f, bottom, last.x, last.y)
                }
                drawPath(path, branch, style = Stroke(stroke))
                dot(first, current)
                dot(middle, current)
                dot(above, branch)
                drawCircle(current, radius, last, style = Stroke(stroke))
            }

            MergeMethod.SQUASH -> {
                val path = Path().apply {
                    moveTo(first.x, first.y)
                    quadraticTo(size.width * 0.2f, top, above.x, above.y)
                }
                val dashes = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
                drawPath(path, branch, style = Stroke(stroke, pathEffect = dashes))
                dot(first, current)
                dot(middle, current)
                dot(above, branch)
                dot(last, branch)
            }

            else -> {
                drawLine(branch, middle, last, stroke, StrokeCap.Round)
                dot(first, current)
                dot(middle, branch)
                dot(last, branch)
            }
        }
    }
}
