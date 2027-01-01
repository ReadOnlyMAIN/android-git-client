package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.CommitStatus
import fr.readonlymain.gitclient.ui.theme.LocalGitColors

/** Provided at the root of the app, from the user's setting. */
val LocalCompactGraph = compositionLocalOf { false }

/** The color of each branch of the graph: the primary one for the current branch. */
class BranchColors(private val current: String, names: List<String>, private val primary: Color,
                   private val others: List<Color>, private val unknown: Color) {
    private val order = names.filter { it != current }.sorted().withIndex().associate { it.value to it.index }

    operator fun get(name: String?): Color = when {
        name == current -> primary
        name == null -> unknown
        // A merged branch that no longer exists still gets a stable color.
        else -> others[(order[name] ?: name.hashCode()).mod(others.size)]
    }
}

@Composable
fun rememberBranchColors(current: String, names: List<String>): BranchColors {
    val scheme = MaterialTheme.colorScheme
    val others = LocalGitColors.current.branches
    return remember(current, names, scheme.primary, others) {
        BranchColors(current, names, scheme.primary, others, scheme.outline)
    }
}

private val LaneStart = 16.dp
private val LaneWidth = 16.dp
private val TextGap = 22.dp

/** Lanes further right share the last one, so that some room is left for the text. */
private const val LAST_LANE = 8

private fun laneOffset(lane: Int): Dp = LaneStart + LaneWidth * lane.coerceAtMost(LAST_LANE)

@Composable
fun GraphItem(
    row: GraphRow,
    format: HistoryFormat,
    colors: BranchColors,
    highlighted: String?,
    compact: Boolean,
    onClick: () -> Unit,
    selected: Boolean = false
) {
    val commit = row.commit
    val scheme = MaterialTheme.colorScheme
    val height = if (compact) 44.dp else 64.dp
    val toPull = commit.status == CommitStatus.REMOTE_ONLY
    val isCurrentTip = format.currentBranch in commit.branches
    val faded = highlighted != null && row.branch != highlighted
    val textStart = laneOffset(row.lastLane) + TextGap

    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clickable(onClickLabel = stringResource(R.string.show_commit), onClick = onClick)
            .drawBehind {
                fun draw(segment: GraphSegment, startY: Float, endY: Float) {
                    val from = Offset(laneOffset(segment.from).toPx(), startY)
                    val to = Offset(laneOffset(segment.to).toPx(), endY)
                    val strong = segment.branch == (highlighted ?: format.currentBranch)
                    val path = Path().apply {
                        moveTo(from.x, from.y)
                        if (from.x == to.x) lineTo(to.x, to.y)
                        else cubicTo(from.x, (from.y + to.y) / 2, to.x, (from.y + to.y) / 2, to.x, to.y)
                    }
                    drawPath(
                        path,
                        colors[segment.branch],
                        alpha = if (highlighted != null && !strong) 0.35f else 1f,
                        style = Stroke(
                            width = (if (strong) 3.5.dp else 1.5.dp).toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = if (!segment.dotted) null
                            else PathEffect.dashPathEffect(floatArrayOf(0.1f, 6.dp.toPx()))
                        )
                    )
                }
                row.top.forEach { draw(it, 0f, size.height / 2) }
                row.bottom.forEach { draw(it, size.height / 2, size.height) }
            }
    ) {
        Column(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = textStart - 8.dp, end = 4.dp)
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(
                    when {
                        selected -> scheme.secondaryContainer
                        isCurrentTip -> scheme.surfaceContainerHigh
                        else -> Color.Transparent
                    }
                )
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .alpha(if (faded) 0.45f else 1f)
        ) {
            Subject(
                commit.commitMessage,
                Modifier.alpha(if (toPull) 0.55f else 1f),
                style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
                color = if (commit.parents.size > 1) scheme.onSurfaceVariant else scheme.onSurface
            )
            Row(horizontalArrangement = spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                val tip = commit.branches.find { it == format.currentBranch } ?: commit.branches.firstOrNull()
                if (tip != null) BranchLabel(commit.branches, format.currentBranch, colors[row.branch])
                // In the compact graph, the arrow of the node says it already.
                if (!compact) SyncLabel(commit.status, format.hasRemote)
                Text(
                    if (tip != null) format.time(commit, withDay = true) else stringResource(
                        R.string.commit_meta, commit.commitHash.take(7), format.time(commit, withDay = true)
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        val ring = colors[row.branch]
        val size = if (!compact) { if (isCurrentTip) 30.dp else 28.dp } else { if (commit.needsSync(format)) 18.dp else 10.dp }
        val node = Modifier
            .align(Alignment.CenterStart)
            .offset(x = laneOffset(row.lane) - size / 2)
            .size(size)
            .alpha(if (faded) 0.45f else 1f)
        when {
            !compact -> UserAvatar(
                commit.authorEmail, commit.authorName,
                node.border(if (isCurrentTip) 3.dp else 1.5.dp, ring, CircleShape), small = true
            )
            // An arrow stands for a commit still to push or to pull.
            commit.needsSync(format) -> Box(
                node.background(if (toPull) scheme.tertiary else scheme.primary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painterResource(
                        if (toPull) R.drawable.ic_outlined_arrow_downward else R.drawable.ic_outlined_arrow_upward
                    ),
                    stringResource(if (toPull) R.string.to_pull else R.string.to_push),
                    Modifier.size(14.dp),
                    tint = if (toPull) scheme.onTertiary else scheme.onPrimary
                )
            }
            commit.parents.size > 1 -> Box(node.background(scheme.surface, CircleShape).border(2.dp, ring, CircleShape))
            else -> Box(node.background(ring, CircleShape))
        }
    }
}

private fun fr.readonlymain.gitclient.data.model.CommitInfo.needsSync(format: HistoryFormat) =
    status == CommitStatus.REMOTE_ONLY || status == CommitStatus.LOCAL_ONLY && format.hasRemote

/** What the chips above the graph do. */
data class GraphActions(
    val onHighlight: (String?) -> Unit,
    val onCheckout: (String) -> Unit,
    /** Null while a merge or a rebase is already in progress. */
    val onMerge: ((String) -> Unit)?,
    val onHiddenChange: (Set<String>) -> Unit
)

/** One chip per drawn branch, with its color; the hidden ones are gathered in a leading chip. */
@Composable
fun BranchChips(
    branches: List<String>,
    hidden: Set<String>,
    current: String,
    highlighted: String?,
    colors: BranchColors,
    actions: GraphActions,
    modifier: Modifier = Modifier
) {
    val list = rememberLazyListState()
    // Keyed chips keep their place, which would leave the new "hidden" chip out of sight.
    LaunchedEffect(hidden) { list.scrollToItem(0) }

    LazyRow(modifier, state = list, horizontalArrangement = spacedBy(8.dp)) {
        if (hidden.isNotEmpty()) {
            item(key = "hidden") {
                var menu by remember { mutableStateOf(false) }
                Box {
                    AssistChip(
                        onClick = { menu = true },
                        label = { Text(pluralStringResource(R.plurals.hidden_branches, hidden.size, hidden.size)) },
                        leadingIcon = {
                            Icon(painterResource(R.drawable.ic_outlined_visibility_off), null, Modifier.size(18.dp))
                        }
                    )
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.show_all)) },
                            onClick = { menu = false; actions.onHiddenChange(emptySet()) }
                        )
                        hidden.sorted().forEach { name ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.show_branch, name)) },
                                onClick = { menu = false; actions.onHiddenChange(hidden - name) }
                            )
                        }
                    }
                }
            }
        }
        items(branches, key = { "branch-$it" }) { name ->
            var menu by remember { mutableStateOf(false) }
            val selected = name == highlighted
            Box {
                FilterChip(
                    selected = selected,
                    onClick = { menu = true },
                    label = { Text(name, maxLines = 1) },
                    leadingIcon = { Box(Modifier.size(10.dp).background(colors[name], CircleShape)) },
                    trailingIcon = if (!selected) null else {
                        {
                            Icon(
                                painterResource(R.drawable.ic_filled_close_small),
                                stringResource(R.string.remove_highlight),
                                Modifier.size(18.dp).clickable { actions.onHighlight(null) }
                            )
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors[name].copy(alpha = 0.18f)
                    )
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (selected) stringResource(R.string.remove_highlight)
                                else stringResource(R.string.highlight_branch, name)
                            )
                        },
                        leadingIcon = { Box(Modifier.padding(horizontal = 6.dp).size(12.dp).background(colors[name], CircleShape)) },
                        onClick = { menu = false; actions.onHighlight(name.takeIf { !selected }) }
                    )
                    if (name != current) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.check_out_branch, name)) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_outlined_graph_8), null) },
                            onClick = { menu = false; actions.onCheckout(name) }
                        )
                        actions.onMerge?.let { merge ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.merge_into_current)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_outlined_merge), null) },
                                onClick = { menu = false; merge(name) }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.hide_branch, name)) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_outlined_visibility_off), null) },
                            onClick = { menu = false; actions.onHiddenChange(hidden + name) }
                        )
                    }
                }
            }
        }
    }
}
