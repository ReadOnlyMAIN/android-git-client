package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.Branch

private val Branch.key: String get() = localRef ?: remoteRef ?: name

/** The branches the user has hidden from the graph; the current one is always part of it. */
private fun hiddenAmong(branches: List<Branch>, current: String, hidden: Set<String>) =
    branches.mapTo(mutableSetOf()) { it.name }.let { names -> hidden.filter { it in names && it != current } }

/** The branch list of phones. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BranchSheet(
    branches: List<Branch>,
    selectedBranch: String,
    hiddenBranches: Set<String>,
    onDismiss: () -> Unit,
    onBranchSelected: (Branch) -> Unit,
    onDeleteBranch: (Branch) -> Unit,
    onCreateBranch: () -> Unit,
    onHiddenChange: (Set<String>) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        ),
        dragHandle = null
    ) {
        Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
            val hidden = hiddenAmong(branches, selectedBranch, hiddenBranches)
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, top = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = spacedBy(4.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.branches),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        if (hidden.isEmpty()) stringResource(R.string.current_branch_label, selectedBranch)
                        else stringResource(R.string.current_branch_hidden, selectedBranch, hidden.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (hidden.isNotEmpty()) {
                    TextButton(onClick = { onHiddenChange(emptySet()) }) { Text(stringResource(R.string.show_all)) }
                }
                FilledTonalIconButton(onClick = onDismiss) {
                    Icon(painterResource(R.drawable.ic_filled_close), stringResource(R.string.close))
                }
            }
            if (branches.isEmpty()) Text(stringResource(R.string.no_branch), modifier = Modifier.padding(8.dp))
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = spacedBy(2.dp)) {
                itemsIndexed(branches, key = { _, branch -> branch.key }) { index, branch ->
                    SheetRow(
                        branch = branch,
                        current = branch.name == selectedBranch,
                        hidden = branch.name in hidden,
                        first = index == 0,
                        last = index == branches.lastIndex,
                        onSelect = { onBranchSelected(branch) },
                        onToggleHidden = {
                            onHiddenChange(
                                if (branch.name in hiddenBranches) hiddenBranches - branch.name
                                else hiddenBranches + branch.name
                            )
                        },
                        onDelete = { onDeleteBranch(branch) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onCreateBranch,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().height(ButtonDefaults.MediumContainerHeight)
            ) {
                Icon(painterResource(R.drawable.ic_filled_add), null, Modifier.size(20.dp))
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.new_branch))
            }
        }
    }
}

@Composable
private fun SheetRow(
    branch: Branch,
    current: Boolean,
    hidden: Boolean,
    first: Boolean,
    last: Boolean,
    onSelect: () -> Unit,
    onToggleHidden: () -> Unit,
    onDelete: () -> Unit
) {
    val top = if (first) 16.dp else 4.dp
    val bottom = if (last) 16.dp else 4.dp
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onSelect,
        modifier = Modifier.fillMaxWidth().semantics { selected = current },
        shape = RoundedCornerShape(top, top, bottom, bottom),
        color = colors.surfaceContainerHigh,
        border = if (current) BorderStroke(1.dp, colors.primary) else null
    ) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = spacedBy(8.dp)
        ) {
            Text(
                branch.name,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Normal
                ),
                modifier = Modifier.weight(1f).basicMarquee(),
                maxLines = 1
            )
            BranchLocations(branch)
            VerticalDivider(Modifier.height(24.dp).padding(start = 4.dp))
            VisibilityButton(branch.name, hidden, enabled = !current, onClick = onToggleHidden)
            IconButton(onClick = onDelete, enabled = !current) {
                Icon(
                    painterResource(R.drawable.ic_outlined_delete),
                    stringResource(R.string.delete_branch_named, branch.name),
                    tint = if (current) colors.onSurface.copy(alpha = 0.38f) else colors.error
                )
            }
        }
    }
}

/** Where a branch exists: on this device, on the server, or both. */
@Composable
internal fun BranchLocations(branch: Branch) {
    val colors = MaterialTheme.colorScheme
    val absent = colors.onSurface.copy(alpha = 0.16f)
    Row(horizontalArrangement = spacedBy(4.dp)) {
        Icon(
            painterResource(R.drawable.ic_outlined_computer),
            contentDescription = if (branch.isLocal) stringResource(R.string.local_branch) else null,
            tint = if (branch.isLocal) colors.primary else absent,
            modifier = Modifier.size(20.dp)
        )
        Icon(
            painterResource(R.drawable.ic_outlined_cloud),
            contentDescription = if (branch.isRemote) stringResource(R.string.remote_branch) else null,
            tint = if (branch.isRemote) colors.primary else absent,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun VisibilityButton(name: String, hidden: Boolean, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            painterResource(
                if (hidden) R.drawable.ic_outlined_visibility_off else R.drawable.ic_outlined_visibility
            ),
            stringResource(if (hidden) R.string.show_branch else R.string.hide_branch, name)
        )
    }
}

/** The branch list of larger screens, anchored to the branch button. */
@Composable
fun BranchMenu(
    expanded: Boolean,
    branches: List<Branch>,
    selectedBranch: String,
    hiddenBranches: Set<String>,
    onDismiss: () -> Unit,
    onBranchSelected: (Branch) -> Unit,
    onDeleteBranches: (List<Branch>) -> Unit,
    onCreateBranch: () -> Unit,
    onHiddenChange: (Set<String>) -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.widthIn(min = 280.dp)) {
        var deleting by remember { mutableStateOf(false) }
        var checked by remember { mutableStateOf(emptySet<String>()) }
        if (deleting) {
            Text(
                stringResource(R.string.delete_branches),
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleSmall
            )
            branches.forEach { branch ->
                val current = branch.name == selectedBranch
                DeletableRow(branch, current, branch.key in checked) { check ->
                    checked = if (check) checked + branch.key else checked - branch.key
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Row(Modifier.align(Alignment.End).padding(horizontal = 8.dp), horizontalArrangement = spacedBy(8.dp)) {
                val picked = branches.filter { it.key in checked && it.name != selectedBranch }
                TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) }
                TextButton(onClick = { onDeleteBranches(picked) }, enabled = picked.isNotEmpty()) {
                    Text(
                        stringResource(R.string.delete_count, picked.size),
                        color = if (picked.isEmpty()) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        else MaterialTheme.colorScheme.error
                    )
                }
            }
        } else {
            val hidden = hiddenAmong(branches, selectedBranch, hiddenBranches)
            if (branches.isEmpty()) Text(stringResource(R.string.no_branch), modifier = Modifier.padding(16.dp))
            branches.forEach { branch ->
                val current = branch.name == selectedBranch
                DropdownMenuItem(
                    text = { Text(branch.name, maxLines = 1, modifier = Modifier.basicMarquee()) },
                    onClick = { onBranchSelected(branch) },
                    modifier = Modifier
                        .semantics { selected = current }
                        .then(
                            if (current) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier
                        ),
                    leadingIcon = {
                        if (current) Icon(painterResource(R.drawable.ic_outlined_check), null)
                        else Spacer(Modifier.size(24.dp))
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacedBy(4.dp)) {
                            BranchLocations(branch)
                            VisibilityButton(branch.name, branch.name in hidden, enabled = !current) {
                                onHiddenChange(
                                    if (branch.name in hiddenBranches) hiddenBranches - branch.name
                                    else hiddenBranches + branch.name
                                )
                            }
                        }
                    }
                )
            }
            HorizontalDivider()
            if (hidden.isNotEmpty()) {
                MenuAction(R.drawable.ic_outlined_visibility, R.string.show_all_in_graph) { onHiddenChange(emptySet()) }
            }
            MenuAction(R.drawable.ic_filled_add, R.string.new_branch, onCreateBranch)
            MenuAction(R.drawable.ic_outlined_delete, R.string.delete_branches_menu) {
                checked = emptySet()
                deleting = true
            }
        }
    }
}

@Composable
private fun MenuAction(icon: Int, text: Int, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(text)) },
        leadingIcon = { Icon(painterResource(icon), null) },
        onClick = onClick
    )
}

@Composable
private fun DeletableRow(branch: Branch, current: Boolean, checked: Boolean, onCheck: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, enabled = !current, role = Role.Checkbox, onValueChange = onCheck)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = spacedBy(12.dp)
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = !current)
        Column(Modifier.weight(1f)) {
            Text(branch.name, style = MaterialTheme.typography.bodyLarge)
            if (current) {
                Text(stringResource(R.string.current_branch), style = MaterialTheme.typography.bodySmall)
            }
        }
        BranchLocations(branch)
    }
}
