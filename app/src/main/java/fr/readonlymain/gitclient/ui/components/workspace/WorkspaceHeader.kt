package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.Branch

/** The remote operations of the open repository; tapping a running one cancels it. */
data class TransferActions(
    val ahead: Int,
    val behind: Int,
    val isSynchronizing: Boolean,
    val isPulling: Boolean,
    val isPushing: Boolean,
    val onSynchronize: () -> Unit,
    val onPull: () -> Unit,
    val onPush: () -> Unit,
    /** False during a merge, which nothing can be pulled into or pushed from. */
    val canExchange: Boolean = true
)

data class BranchActions(
    val showAllBranches: Boolean,
    val hidden: Set<String>,
    val onShowAllBranches: (Boolean) -> Unit,
    val onHiddenChange: (Set<String>) -> Unit,
    val onSelected: (Branch) -> Unit,
    val onCreated: (String, Branch, Boolean) -> Unit,
    val onDeleted: (Branch, Boolean, Boolean) -> Unit,
    val onDeletedMany: (List<Branch>, Boolean) -> Unit
)

/** The repository name and its branch, on one line. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WorkspaceHeader(
    repositoryName: String,
    branches: List<Branch>,
    selectedBranch: String,
    actions: BranchActions,
    isCompact: Boolean,
    modifier: Modifier = Modifier
) {
    Row(modifier, horizontalArrangement = spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            repositoryName,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        FilledTonalIconToggleButton(
            checked = actions.showAllBranches,
            onCheckedChange = actions.onShowAllBranches,
            shapes = IconButtonDefaults.toggleableShapes(),
            colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                checkedContainerColor = MaterialTheme.colorScheme.primary,
                checkedContentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Icon(
                painterResource(R.drawable.ic_outlined_all_branches),
                stringResource(R.string.show_all_branches),
                Modifier.size(20.dp)
            )
        }
        BranchButton(branches, selectedBranch, actions, isCompact)
    }
}

private sealed interface BranchDialog {
    data object None : BranchDialog
    data object Selection : BranchDialog
    data object Creation : BranchDialog
    data class Deletion(val branch: Branch) : BranchDialog
    data class MultipleDeletion(val branches: List<Branch>) : BranchDialog
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BranchButton(branches: List<Branch>, selectedBranch: String, actions: BranchActions, isCompact: Boolean) {
    var dialog by remember { mutableStateOf<BranchDialog>(BranchDialog.None) }
    val label = stringResource(R.string.select_branch)

    val select = { branch: Branch ->
        dialog = BranchDialog.None
        actions.onSelected(branch)
    }

    // The menu of larger screens is anchored to the button.
    Box {
        FilledTonalButton(
            onClick = { dialog = BranchDialog.Selection },
            shapes = ButtonDefaults.shapes(),
            contentPadding = ButtonDefaults.SmallContentPadding,
            modifier = Modifier.widthIn(max = if (isCompact) 150.dp else 200.dp).semantics { contentDescription = "$label: $selectedBranch" }
        ) {
            Icon(painterResource(R.drawable.ic_outlined_graph_8), null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(selectedBranch, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
            Spacer(Modifier.width(4.dp))
            Icon(painterResource(R.drawable.ic_filled_keyboard_arrow_down), null, Modifier.size(18.dp))
        }
        if (!isCompact) {
            BranchMenu(
                expanded = dialog == BranchDialog.Selection,
                branches = branches,
                selectedBranch = selectedBranch,
                hiddenBranches = actions.hidden,
                onDismiss = { dialog = BranchDialog.None },
                onBranchSelected = select,
                onDeleteBranches = { dialog = BranchDialog.MultipleDeletion(it) },
                onCreateBranch = { dialog = BranchDialog.Creation },
                onHiddenChange = actions.onHiddenChange
            )
        }
    }

    when (val current = dialog) {
        BranchDialog.None -> {}
        BranchDialog.Selection -> if (isCompact) BranchSheet(
            branches = branches,
            selectedBranch = selectedBranch,
            hiddenBranches = actions.hidden,
            onDismiss = { dialog = BranchDialog.None },
            onBranchSelected = select,
            onDeleteBranch = { dialog = BranchDialog.Deletion(it) },
            onCreateBranch = { dialog = BranchDialog.Creation },
            onHiddenChange = actions.onHiddenChange
        )

        BranchDialog.Creation -> BranchCreationConfirmDialog(
            branches = branches,
            initialSourceBranch = branches.find { it.name == selectedBranch },
            onDismiss = { dialog = BranchDialog.Selection },
            onConfirm = { name, source, overwrite ->
                dialog = BranchDialog.Selection
                actions.onCreated(name, source, overwrite)
            }
        )

        is BranchDialog.Deletion -> BranchDeletionConfirmDialog(
            branch = current.branch,
            currentBranch = selectedBranch,
            onDismiss = { dialog = BranchDialog.Selection },
            onConfirm = { deleteRemote, force ->
                dialog = BranchDialog.None
                actions.onDeleted(current.branch, deleteRemote, force)
            }
        )

        is BranchDialog.MultipleDeletion -> BranchesDeletionConfirmDialog(
            branches = current.branches,
            onDismiss = { dialog = BranchDialog.None },
            onConfirm = { force ->
                dialog = BranchDialog.None
                actions.onDeletedMany(current.branches, force)
            }
        )
    }
}

@Composable
private fun TransferIcon(icon: Int, running: Boolean, description: String, count: Int = 0) {
    if (running) {
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(24.dp))
            Icon(
                painterResource(R.drawable.ic_filled_close_small),
                contentDescription = stringResource(R.string.cancel)
            )
        }
    } else {
        BadgedBox(badge = { if (count > 0) Badge { Text(count.toString()) } }) {
            Icon(painterResource(icon), contentDescription = description)
        }
    }
}

/** The floating toolbar of phones, next to the button that opens the commit screen. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PhoneToolbar(actions: TransferActions, canOpenCommit: Boolean, onCommit: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(16.dp), horizontalArrangement = spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        HorizontalFloatingToolbar(expanded = true) {
            IconButton(onClick = actions.onSynchronize) {
                TransferIcon(
                    R.drawable.ic_outlined_sync, actions.isSynchronizing, stringResource(R.string.synchronize)
                )
            }
            IconButton(onClick = actions.onPull, enabled = actions.canExchange) {
                TransferIcon(
                    R.drawable.ic_outlined_download, actions.isPulling,
                    stringResource(R.string.pull), actions.behind
                )
            }
            IconButton(onClick = actions.onPush, enabled = actions.canExchange) {
                TransferIcon(
                    R.drawable.ic_outlined_upload, actions.isPushing, stringResource(R.string.push), actions.ahead
                )
            }
        }
        Button(
            onClick = onCommit,
            shapes = ButtonDefaults.shapes(),
            enabled = canOpenCommit,
            contentPadding = ButtonDefaults.MediumContentPadding,
            modifier = Modifier.heightIn(min = 64.dp)
        ) {
            Icon(painterResource(R.drawable.ic_filled_add_circle), null, Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.commit), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** The labelled buttons of larger screens. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TransferButtons(actions: TransferActions, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = spacedBy(8.dp)) {
        @Composable
        fun action(icon: Int, running: Boolean, text: String, onClick: () -> Unit, enabled: Boolean = true) {
            FilledTonalButton(onClick = onClick, enabled = enabled, shapes = ButtonDefaults.shapes()) {
                TransferIcon(icon, running, text)
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(text)
            }
        }

        @Composable
        fun counted(name: String, count: Int) =
            if (count > 0) stringResource(R.string.action_with_count, name, count) else name

        action(
            R.drawable.ic_outlined_sync, actions.isSynchronizing,
            stringResource(R.string.synchronize), actions.onSynchronize
        )
        action(
            R.drawable.ic_outlined_download, actions.isPulling,
            counted(stringResource(R.string.pull), actions.behind), actions.onPull, actions.canExchange
        )
        action(
            R.drawable.ic_outlined_upload, actions.isPushing,
            counted(stringResource(R.string.push), actions.ahead), actions.onPush, actions.canExchange
        )
    }
}
