package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.CommitInfo
import fr.readonlymain.gitclient.data.model.CommitStatus
import fr.readonlymain.gitclient.ui.theme.LocalGitColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** What the history needs to format its dates and to mark its commits. */
data class HistoryFormat(
    val zone: ZoneId,
    val time: DateTimeFormatter,
    val dayAndTime: DateTimeFormatter,
    val currentBranch: String,
    /** Without a remote, nothing is waiting to be pushed. */
    val hasRemote: Boolean
) {
    fun time(commit: CommitInfo, withDay: Boolean = false): String =
        (if (withDay) dayAndTime else time).format(Instant.ofEpochSecond(commit.commitTime).atZone(zone))
}

private val OuterCorner = 20.dp
private val InnerCorner = 4.dp

/**
 * One commit of a day, as an item of a segmented list. A merge unfolds the commits it brought in.
 * A commit that is not pulled yet is faded inside a dotted outline.
 */
@Composable
fun CommitItem(
    entry: HistoryEntry,
    format: HistoryFormat,
    first: Boolean,
    last: Boolean,
    expanded: Boolean,
    fileCount: Int?,
    onToggle: () -> Unit,
    onShowCommit: (String) -> Unit,
    modifier: Modifier = Modifier,
    selectedCommit: String? = null
) {
    val commit = entry.commit
    val toPull = commit.status == CommitStatus.REMOTE_ONLY
    val colors = MaterialTheme.colorScheme
    val top = if (first) OuterCorner else InnerCorner
    val bottom = if (last) OuterCorner else InnerCorner
    val shape = RoundedCornerShape(top, top, bottom, bottom)

    Surface(
        modifier = modifier.fillMaxWidth().then(if (toPull) Modifier.dotted(shape, colors.outline) else Modifier),
        shape = shape,
        color = when {
            commit.commitHash == selectedCommit -> colors.secondaryContainer
            toPull -> Color.Transparent
            else -> colors.surfaceContainerHigh
        }
    ) {
        Column {
            Row(
                Modifier
                    .clickable(onClickLabel = stringResource(R.string.show_commit)) { onShowCommit(commit.commitHash) }
                    .heightIn(min = 64.dp)
                    .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                horizontalArrangement = spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (entry.isMerge) MergeMark(mergedColor(commit.commitMessage))
                else UserAvatar(commit.authorEmail, commit.authorName, Modifier.size(32.dp))
                Column(Modifier.weight(1f)) {
                    Subject(
                        commit.commitMessage,
                        Modifier.alpha(if (toPull) 0.55f else 1f),
                        color = if (entry.isMerge) colors.onSurfaceVariant else colors.onSurface
                    )
                    // The label moves under the hash rather than cutting it on narrow screens.
                    FlowRow(horizontalArrangement = spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.commit_meta, commit.commitHash.take(7), format.time(commit)),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1
                        )
                        SyncLabel(commit.status, format.hasRemote)
                    }
                }
                BranchLabel(commit.branches, format.currentBranch)
                if (entry.merged.isNotEmpty()) {
                    IconButton(onClick = onToggle) {
                        Icon(
                            painterResource(
                                if (expanded) R.drawable.ic_filled_keyboard_arrow_up
                                else R.drawable.ic_filled_keyboard_arrow_down
                            ),
                            stringResource(if (expanded) R.string.hide_merged else R.string.show_merged)
                        )
                    }
                }
            }
            if (expanded && entry.merged.isNotEmpty()) {
                MergedCommits(entry, format, fileCount, onShowCommit)
            }
        }
    }
}

@Composable
private fun MergedCommits(
    entry: HistoryEntry,
    format: HistoryFormat,
    fileCount: Int?,
    onShowCommit: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(bottom = 8.dp)) {
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            mergedBranchName(entry.commit.commitMessage)?.let { name ->
                val color = mergedColor(entry.commit.commitMessage)
                Label(name, color.copy(alpha = 0.18f), color)
            }
            val count = entry.merged.size
            val commits = pluralStringResource(R.plurals.merged_commits, count, count)
            Text(
                if (fileCount == null) commits else stringResource(
                    R.string.commit_meta, commits,
                    pluralStringResource(R.plurals.files_changed, fileCount, fileCount)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        entry.merged.forEach { commit ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = stringResource(R.string.show_commit)) { onShowCommit(commit.commitHash) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
                    UserAvatar(commit.authorEmail, commit.authorName, Modifier.size(24.dp), small = true)
                }
                Column(Modifier.weight(1f)) {
                    Subject(commit.commitMessage, style = MaterialTheme.typography.labelLarge)
                    Text(
                        stringResource(
                            R.string.commit_meta, commit.commitHash.take(7), format.time(commit, withDay = true)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** The subject on one line, its Conventional Commits prefix in bold. */
@Composable
internal fun Subject(
    message: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleSmall,
    color: Color = Color.Unspecified
) {
    Text(
        buildAnnotatedString {
            append(message)
            val prefix = conventionalPrefixLength(message)
            if (prefix > 0) addStyle(SpanStyle(fontWeight = FontWeight.Bold), 0, prefix)
        },
        modifier = modifier,
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** A stable color per merged branch, among those of the graph lines. */
@Composable
private fun mergedColor(message: String): Color {
    val branches = LocalGitColors.current.branches
    return branches[(mergedBranchName(message) ?: message).hashCode().mod(branches.size)]
}

@Composable
private fun MergeMark(color: Color) {
    Box(
        Modifier.size(32.dp).background(color.copy(alpha = 0.18f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(R.drawable.ic_outlined_merge), stringResource(R.string.merge_commit),
            Modifier.size(20.dp), tint = color
        )
    }
}

@Composable
internal fun SyncLabel(status: CommitStatus, hasRemote: Boolean) {
    val colors = MaterialTheme.colorScheme
    when {
        status == CommitStatus.REMOTE_ONLY -> Label(
            stringResource(R.string.to_pull), colors.tertiary, colors.onTertiary, R.drawable.ic_outlined_arrow_downward
        )
        status == CommitStatus.LOCAL_ONLY && hasRemote -> Label(
            stringResource(R.string.to_push), colors.primary, colors.onPrimary, R.drawable.ic_outlined_arrow_upward
        )
    }
}

/** The branch whose tip this is: the current one first, marked with a check. */
@Composable
internal fun BranchLabel(branches: List<String>, current: String, color: Color = MaterialTheme.colorScheme.primary) {
    val name = branches.find { it == current } ?: branches.firstOrNull() ?: return
    Label(
        name, color.copy(alpha = 0.18f), color,
        icon = if (name == current) R.drawable.ic_outlined_check else null,
        maxWidth = 120.dp,
        description = if (name == current) stringResource(R.string.current_branch_label, name) else null
    )
}

@Composable
private fun Label(
    text: String,
    container: Color,
    content: Color,
    icon: Int? = null,
    maxWidth: Dp = Dp.Unspecified,
    description: String? = null
) {
    Row(
        Modifier
            .background(container, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .then(if (description == null) Modifier else Modifier.semantics { contentDescription = description }),
        horizontalArrangement = spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) Icon(painterResource(icon), contentDescription = null, Modifier.size(12.dp), tint = content)
        Text(
            text,
            Modifier.widthIn(max = maxWidth),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun Modifier.dotted(shape: Shape, color: Color) = drawWithContent {
    drawContent()
    val stroke = 2.dp.toPx()
    // Drawn inside the bounds, so that the outlines of two neighbours stay apart.
    inset(stroke / 2) {
        drawOutline(
            shape.createOutline(size, layoutDirection, this),
            color,
            style = Stroke(
                width = stroke,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 5.dp.toPx()))
            )
        )
    }
}
