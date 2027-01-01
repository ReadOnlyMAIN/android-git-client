package fr.readonlymain.gitclient.ui.components.workspace

import fr.readonlymain.gitclient.data.model.Branch
import fr.readonlymain.gitclient.data.model.MergeMethod
import androidx.compose.foundation.lazy.items
import java.time.format.DateTimeFormatter
import java.time.ZoneId
import java.time.LocalDate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import android.text.format.DateFormat
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.R
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.ui.viewmodel.WorkspaceUiState

/** The history of the current branch, headed by the merge in progress if there is one. */
@Composable
fun WorkspaceHistory(
    state: WorkspaceUiState,
    isCompact: Boolean,
    onAbortOperation: () -> Unit,
    onLoadMore: () -> Unit,
    onShowCommit: (String) -> Unit,
    modifier: Modifier = Modifier,
    onExpandMerge: (String) -> Unit = {},
    onCheckoutBranch: (Branch) -> Unit = {},
    onHiddenChange: (Set<String>) -> Unit = {},
    onMerge: (Branch, MergeMethod) -> Unit = { _, _ -> },
    /** The commit whose details are shown beside the history. */
    selectedCommit: String? = null
) {
    Column(modifier, verticalArrangement = spacedBy(2.dp)) {
        if (state.status.operationInProgress) {
            MergeInProgressBanner(state.status.conflicts.size, onAbortOperation)
        }

        val commits = if (state.showAllBranches) state.graph else state.commits

        // Keyed items keep the first visible commit in place, which would hide a new one above it.
        val listState = rememberLazyListState()
        val head = commits.firstOrNull()?.commitHash
        var shownHead by rememberSaveable { mutableStateOf(head) }
        LaunchedEffect(head) {
            if (head != shownHead) {
                shownHead = head
                listState.scrollToItem(0)
            }
        }

        val format = rememberHistoryFormat(state)
        val days = remember(commits, format.zone) { historyDays(commits, format.zone) }
        var expanded by rememberSaveable { mutableStateOf(listOf<String>()) }

        val compact = LocalCompactGraph.current
        var picked by rememberSaveable { mutableStateOf<String?>(null) }
        // A branch that gets hidden or deleted must not keep the others faded.
        val highlighted = picked?.takeIf { name ->
            name == state.branchName || name !in state.hiddenBranches && state.branches.any { it.name == name }
        }
        val remotes = remember(state.branches) {
            state.branches.mapNotNull { it.remoteRef?.removePrefix("refs/remotes/")?.substringBefore('/') }.toSet()
        }
        val rows = remember(state.showAllBranches, commits, state.branchName, remotes) {
            if (state.showAllBranches) graphRows(commits, state.branchName, remotes) else emptyList()
        }
        val names = remember(state.branches) { state.branches.map { it.name }.distinct() }
        val colors = rememberBranchColors(state.branchName, names)
        var merging by rememberSaveable { mutableStateOf<String?>(null) }
        state.branches.find { it.name == merging }?.let { source ->
            MergeDialog(
                source = source.name,
                target = state.branchName,
                onDismiss = { merging = null },
                onConfirm = { method ->
                    merging = null
                    onMerge(source, method)
                }
            )
        }
        if (state.showAllBranches) {
            val shown = names.filter { it == state.branchName || it !in state.hiddenBranches }
                .sortedBy { it != state.branchName }
            BranchChips(
                branches = shown,
                // A deleted branch must not stay counted as hidden.
                hidden = state.hiddenBranches.filterTo(mutableSetOf()) { it in names && it != state.branchName },
                current = state.branchName,
                highlighted = highlighted,
                colors = colors,
                actions = GraphActions(
                    onHighlight = { picked = it },
                    onCheckout = { name -> state.branches.find { it.name == name }?.let(onCheckoutBranch) },
                    onMerge = if (state.status.operationInProgress) null else { name -> merging = name },
                    onHiddenChange = onHiddenChange
                )
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            // Rows of the graph touch, so that their lines join.
            verticalArrangement = spacedBy(if (state.showAllBranches) 0.dp else 2.dp)
        ) {
            items(rows, key = { it.commit.commitHash }) { row ->
                GraphItem(
                    row = row,
                    format = format,
                    colors = colors,
                    highlighted = highlighted,
                    compact = compact,
                    selected = row.commit.commitHash == selectedCommit,
                    onClick = { onShowCommit(row.commit.commitHash) }
                )
            }
            if (!state.showAllBranches) days.forEach { day ->
                item(key = "day-${day.date}") { DayHeader(day.date) }
                itemsIndexed(day.entries, key = { _, entry -> entry.commit.commitHash }) { index, entry ->
                    val hash = entry.commit.commitHash
                    CommitItem(
                        entry = entry,
                        format = format,
                        first = index == 0,
                        last = index == day.entries.lastIndex,
                        expanded = hash in expanded,
                        fileCount = state.mergeFileCounts[hash],
                        onToggle = {
                            if (hash in expanded) expanded = expanded - hash
                            else {
                                expanded = expanded + hash
                                onExpandMerge(hash)
                            }
                        },
                        onShowCommit = onShowCommit,
                        selectedCommit = selectedCommit
                    )
                }
            }
            if (state.hasMoreHistory) {
                item(key = "load-more") {
                    TextButton(onClick = onLoadMore, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.load_more))
                    }
                }
            }
            if (isCompact) {
                item {
                    Spacer(modifier = Modifier.height(96.dp))
                }
            } else {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun DayHeader(date: LocalDate) {
    val skeleton = if (date.year == LocalDate.now().year) "dMMM" else "dMMMy"
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(skeleton, locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    }
    Text(
        formatter.format(date),
        modifier = Modifier.padding(start = 16.dp, top = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun rememberHistoryFormat(state: WorkspaceUiState): HistoryFormat {
    val locale = LocalConfiguration.current.locales[0]
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val hasRemote = state.branches.any { it.isRemote }
    return remember(locale, is24Hour, state.branchName, hasRemote) {
        fun formatter(skeleton: String) =
            DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
        val time = if (is24Hour) "Hm" else "hm"
        HistoryFormat(
            zone = ZoneId.systemDefault(),
            time = formatter(time),
            dayAndTime = formatter("dMMM$time"),
            currentBranch = state.branchName,
            hasRemote = hasRemote
        )
    }
}

@Composable
private fun MergeInProgressBanner(conflictCount: Int, onAbort: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (conflictCount > 0) {
                pluralStringResource(R.plurals.merge_conflicts, conflictCount, conflictCount)
            } else stringResource(R.string.merge_commit_to_finish),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { confirming = true }) { Text(stringResource(R.string.abort)) }
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.abort_merge_title)) },
            text = { Text(stringResource(R.string.abort_merge_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onAbort()
                }) { Text(stringResource(R.string.abort_merge)) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}
