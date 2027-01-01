package fr.readonlymain.gitclient.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.ui.components.workspace.CommitDetailsPane
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import androidx.compose.material3.SnackbarHost
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import fr.readonlymain.gitclient.ui.components.workspace.ConflictList
import fr.readonlymain.gitclient.ui.components.workspace.MergeSheet
import fr.readonlymain.gitclient.ui.components.workspace.rememberBranchColors
import fr.readonlymain.gitclient.ui.components.workspace.ConflictPane
import fr.readonlymain.gitclient.ui.components.workspace.ConflictSheet
import fr.readonlymain.gitclient.ui.components.workspace.ResolverActions
import fr.readonlymain.gitclient.ui.components.workspace.editInAnotherApp
import fr.readonlymain.gitclient.ui.viewmodel.WorkspaceUiState
import java.io.File
import kotlinx.coroutines.launch
import fr.readonlymain.gitclient.ui.components.workspace.ResetDialog
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import fr.readonlymain.gitclient.R
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.ui.text.style.TextAlign
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.ui.components.workspace.BranchActions
import fr.readonlymain.gitclient.ui.components.workspace.ChangesPanel
import fr.readonlymain.gitclient.ui.components.workspace.CommitField
import fr.readonlymain.gitclient.ui.components.workspace.PhoneToolbar
import fr.readonlymain.gitclient.ui.components.workspace.TransferActions
import fr.readonlymain.gitclient.ui.components.workspace.TransferArea
import fr.readonlymain.gitclient.ui.components.workspace.TransferButtons
import fr.readonlymain.gitclient.ui.components.workspace.WorkspaceHeader
import fr.readonlymain.gitclient.ui.components.workspace.WorkspaceHistory
import fr.readonlymain.gitclient.ui.components.ObserveUiEvents
import fr.readonlymain.gitclient.ui.components.workspace.CommitDetailsDialog
import fr.readonlymain.gitclient.ui.components.workspace.FilePreviewPane
import fr.readonlymain.gitclient.ui.components.workspace.FilePreviewSheet
import fr.readonlymain.gitclient.ui.components.workspace.PreviewActions
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import fr.readonlymain.gitclient.ui.components.workspace.DiscardChangesDialog
import fr.readonlymain.gitclient.ui.viewmodel.WorkspaceViewModel

val LocalFetchedRepositories = staticCompositionLocalOf<Flow<String>> { emptyFlow() }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WorkspaceScreen(
    snackbarHostState: SnackbarHostState,
    isCompact: Boolean = false,
    viewModel: WorkspaceViewModel = hiltViewModel(),
    onOpenRepositories: () -> Unit = {}
) {
    val state = viewModel.uiState.value
    // A draft belongs to one repository.
    val commitMessageState = rememberSaveable(state.repositoryPath, saver = TextFieldState.Saver) {
        TextFieldState()
    }
    val commitDescriptionState = rememberSaveable(state.repositoryPath, saver = TextFieldState.Saver) {
        TextFieldState()
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose { }
    }

    ObserveUiEvents(viewModel.uiEvent, snackbarHostState)

    // An automatic fetch changes what the history should show.
    val fetched = LocalFetchedRepositories.current
    LaunchedEffect(fetched, viewModel) {
        fetched.collect { viewModel.onResume() }
    }

    var showCommitScreen by rememberSaveable { mutableStateOf(false) }

    val hasRepository = state.repositoryPath != null
    val previewActions = PreviewActions(
        onToggleBlock = viewModel::onToggleBlock,
        onInclude = { include ->
            state.diff?.let { viewModel.onFilesChecked(listOf(it.filePath), include) }
        },
        onDiscard = { state.diff?.let { viewModel.onDiscardFile(it.filePath) } }
    )
    // Keeps the history where it was while a preview covers it.
    val panes = rememberSaveableStateHolder()
    val branchActions = BranchActions(
        showAllBranches = state.showAllBranches,
        hidden = state.hiddenBranches,
        onShowAllBranches = viewModel::onShowAllBranches,
        onHiddenChange = viewModel::onHiddenBranchesChange,
        onSelected = viewModel::onBranchSelected,
        onCreated = viewModel::onBranchCreated,
        onDeleted = viewModel::onBranchDeleted,
        onDeletedMany = viewModel::onBranchesDeleted
    )
    val transferActions = TransferActions(
        ahead = state.ahead,
        behind = state.behind,
        onSynchronize = viewModel::onSynchronize,
        onPull = viewModel::onPull,
        onPush = viewModel::onPush,
        canExchange = state.merge == null
    )
    // Git proposes a message for the merge commit; what was already typed is kept. The proposal
    // goes away with the merge, so that it does not name another commit.
    val mergeMessage = state.merge?.message?.substringBefore('\n')
    var proposed by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(state.repositoryPath, mergeMessage) {
        if (proposed != null && proposed != mergeMessage && commitMessageState.text.toString() == proposed) {
            commitMessageState.edit { delete(0, length) }
        }
        proposed = null
        if (!mergeMessage.isNullOrBlank() && commitMessageState.text.isEmpty()) {
            commitMessageState.edit { append(mergeMessage) }
            proposed = mergeMessage
        } else if (commitMessageState.text.toString() == mergeMessage) {
            proposed = mergeMessage
        }
    }
    val history = @Composable { modifier: Modifier ->
        WorkspaceHistory(
            state = state,
            isCompact = isCompact,
            onAbortOperation = viewModel::onAbortOperation,
            onLoadMore = viewModel::onLoadMoreHistory,
            onShowCommit = viewModel::onShowCommit,
            onCheckoutBranch = viewModel::onBranchSelected,
            onHiddenChange = viewModel::onHiddenBranchesChange,
            onExpandMerge = viewModel::onExpandMerge,
            onMerge = viewModel::onPrepareMerge,
            selectedCommit = state.commitView?.hash.takeIf { !isCompact },
            modifier = modifier
        )
    }

    state.mergeDraft?.let { draft ->
        MergeSheet(
            draft = draft,
            target = state.branchName,
            colors = rememberBranchColors(state.branchName, state.branches.map { it.name }.distinct()),
            onDismiss = viewModel::onDismissMerge,
            onConfirm = { method, message, delete -> viewModel.onMerge(draft.branch, method, message, delete) }
        )
    }

    if (!hasRepository) {
        NoRepositoryOpen(onOpenRepositories)
    } else if (state.showConflicts) {
        // Back leaves for the repositories; the merge stays in progress.
        BackHandler(onBack = onOpenRepositories)
        Conflicts(state, viewModel, isCompact)
    } else if (isCompact) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                WorkspaceHeader(
                    state.repositoryName, state.branches, state.branchName, branchActions,
                    isCompact = true, modifier = Modifier.padding(top = 16.dp, bottom = 12.dp)
                )
                history(Modifier.fillMaxSize())
            }
            TransferArea(
                state.transfer, state.transferResult, transferActions,
                Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                alignment = Alignment.BottomCenter,
                barModifier = Modifier.padding(16.dp),
                switchingTo = state.switchingTo
            ) {
                PhoneToolbar(
                    actions = transferActions,
                    canOpenCommit = state.status.changedFiles.isNotEmpty() || state.status.operationInProgress,
                    onCommit = { showCommitScreen = true }
                )
            }
        }
    } else {
        // Back leaves the discard mode before anything else.
        BackHandler(state.discardSelection != null, viewModel::onCancelDiscard)
        val changes = @Composable { modifier: Modifier ->
            ChangesPanel(
                state = state,
                onFilesChecked = viewModel::onFilesChecked,
                onShowDiff = viewModel::onShowDiff,
                onStartDiscard = viewModel::onStartDiscard,
                onCancelDiscard = viewModel::onCancelDiscard,
                onRequestDiscard = viewModel::onRequestDiscard,
                standalone = true,
                modifier = modifier
            )
        }
        val branchPane = @Composable { modifier: Modifier ->
            Surface(
                modifier = modifier,
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalArrangement = spacedBy(12.dp)) {
                    WorkspaceHeader(
                        state.repositoryName, state.branches, state.branchName, branchActions, isCompact = false
                    )
                    TransferArea(
                        state.transfer, state.transferResult, transferActions, Modifier.fillMaxWidth(),
                        switchingTo = state.switchingTo
                    ) { TransferButtons(transferActions) }
                    CommitField(
                        commitMessageState, commitDescriptionState,
                        state.canCommit && state.transfer == null && state.switchingTo == null, viewModel::onCommit,
                        onAbortMerge = viewModel::onAbortOperation.takeIf { state.merge != null }
                    )
                    history(Modifier.fillMaxSize())
                }
            }
        }
        // The preview of a file takes the place of the branch until it is closed.
        val right = @Composable { modifier: Modifier ->
            val view = state.diff
            if (view == null) {
                panes.SaveableStateProvider("branch") { branchPane(modifier) }
            } else {
                BackHandler(onBack = viewModel::onCloseDiff)
                FilePreviewPane(view, state, previewActions, viewModel::onCloseDiff, modifier)
            }
        }
        // The details of a commit take the place of the changes until they are closed.
        val side = @Composable { modifier: Modifier ->
            val view = state.commitView
            if (view == null) changes(modifier) else {
                BackHandler(onBack = viewModel::onCloseCommit)
                CommitDetailsPane(
                    view = view,
                    onShowDiff = { viewModel.onShowDiff(it, DiffSource.Commit(view.hash)) },
                    onClose = viewModel::onCloseCommit,
                    onReset = { viewModel.onRequestReset(view.hash) },
                    modifier = modifier
                )
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().padding(end = 12.dp, top = 12.dp, bottom = 12.dp)) {
            // Wide windows put the changes beside the branch, tall ones below it.
            if (maxWidth > maxHeight) {
                Row(horizontalArrangement = spacedBy(12.dp)) {
                    side(Modifier.weight(1f).fillMaxHeight())
                    right(Modifier.weight(2f).fillMaxHeight())
                }
            } else {
                Column(Modifier.padding(start = 12.dp), verticalArrangement = spacedBy(12.dp)) {
                    right(Modifier.weight(1.3f).fillMaxWidth())
                    side(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }

    if (isCompact && showCommitScreen && hasRepository && !state.showConflicts) {
        CommitScreen(
            state = state,
            subject = commitMessageState,
            description = commitDescriptionState,
            onDismiss = {
                viewModel.onCancelDiscard()
                showCommitScreen = false
            },
            onCommit = { message, onSuccess ->
                viewModel.onCommit(message) {
                    onSuccess()
                    showCommitScreen = false
                }
            },
            onFilesChecked = viewModel::onFilesChecked,
            onShowDiff = viewModel::onShowDiff,
            onStartDiscard = viewModel::onStartDiscard,
            onCancelDiscard = viewModel::onCancelDiscard,
            onRequestDiscard = viewModel::onRequestDiscard,
            onAbortMerge = {
                showCommitScreen = false
                viewModel.onAbortOperation()
            }
        )
    }

    state.commitView?.takeIf { isCompact }?.let { view ->
        CommitDetailsDialog(
            view = view,
            onShowDiff = { viewModel.onShowDiff(it, DiffSource.Commit(view.hash)) },
            onDismiss = viewModel::onCloseCommit,
            onReset = { viewModel.onRequestReset(view.hash) }
        )
    }

    // Declared after the commit screens, to open above them.
    state.diff?.takeIf { isCompact }?.let {
        FilePreviewSheet(it, state, previewActions, viewModel::onCloseDiff)
    }

    state.resetRequest?.let { ResetDialog(it, viewModel::onDismissReset, viewModel::onConfirmReset) }

    state.discardRequest?.let { request ->
        DiscardChangesDialog(
            request = request,
            onDismiss = viewModel::dismissDiscard,
            onConfirm = viewModel::confirmDiscard
        )
    }
}

/** The conflicted files and the one being settled: over each other on phones, side by side else. */
@Composable
private fun Conflicts(state: WorkspaceUiState, viewModel: WorkspaceViewModel, isCompact: Boolean) {
    val merge = state.merge ?: return
    val open = state.conflict
    val context = LocalContext.current
    val repository = state.repositoryPath.orEmpty()
    val unavailable = stringResource(R.string.cannot_open_file)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val actions = ResolverActions(
        onChooseBlock = viewModel::onChooseBlock,
        onChooseAll = viewModel::onChooseAllBlocks,
        onChooseSide = viewModel::onChooseSide,
        onResolve = viewModel::onResolveConflict,
        onEdit = { path ->
            if (!editInAnotherApp(context, File(repository, path))) scope.launch { snackbar.showSnackbar(unavailable) }
        }
    )
    val list = @Composable { modifier: Modifier ->
        ConflictList(
            merge = merge,
            selected = open?.path.takeIf { !isCompact },
            onOpen = viewModel::onOpenConflict,
            onUndo = viewModel::onUndoResolution,
            onAbort = viewModel::onAbortOperation,
            onContinue = viewModel::onConflictsReviewed,
            modifier = modifier
        )
    }
    // Where there is room, a conflict is always open.
    val first = merge.unresolved.firstOrNull()?.path
    LaunchedEffect(isCompact, open == null, first) {
        if (!isCompact && open == null && first != null) viewModel.onOpenConflict(first)
    }

    Box(Modifier.fillMaxSize()) {
        if (isCompact) {
            list(Modifier.fillMaxSize().padding(16.dp))
            if (open != null) ConflictSheet(open, merge, actions, viewModel::onCloseConflict)
        } else {
            BoxWithConstraints(Modifier.fillMaxSize().padding(end = 12.dp, top = 12.dp, bottom = 12.dp)) {
                val resolver = @Composable { modifier: Modifier ->
                    ConflictPane(open, merge, actions, modifier)
                }
                if (maxWidth > maxHeight) {
                    Row(horizontalArrangement = spacedBy(12.dp)) {
                        list(Modifier.weight(1f).fillMaxHeight())
                        resolver(Modifier.weight(2f).fillMaxHeight())
                    }
                } else {
                    Column(Modifier.padding(start = 12.dp), verticalArrangement = spacedBy(12.dp)) {
                        resolver(Modifier.weight(1.3f).fillMaxWidth())
                        list(Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NoRepositoryOpen(onOpenRepositories: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Icon(
                painterResource(R.drawable.ic_filled_folder_open),
                contentDescription = null,
                modifier = Modifier.padding(20.dp).size(32.dp)
            )
        }
        Text(stringResource(R.string.no_repository_open), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.no_repository_open_hint),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Button(onClick = onOpenRepositories, shapes = ButtonDefaults.shapes()) {
            Text(stringResource(R.string.open_repositories))
        }
    }
}
