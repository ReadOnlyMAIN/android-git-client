package fr.readonlymain.gitclient.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.ui.components.workspace.CommitDetailsPane
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import fr.readonlymain.gitclient.ui.components.workspace.ResetDialog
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
import fr.readonlymain.gitclient.ui.components.workspace.TransferBar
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
        isSynchronizing = state.isSynchronizing,
        isPulling = state.isPulling,
        isPushing = state.isPushing,
        onSynchronize = viewModel::onSynchronize,
        onPull = viewModel::onPull,
        onPush = viewModel::onPush
    )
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
            onMerge = viewModel::onMerge,
            selectedCommit = state.commitView?.hash.takeIf { !isCompact },
            modifier = modifier
        )
    }

    if (!hasRepository) {
        NoRepositoryOpen(onOpenRepositories)
    } else if (isCompact) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                WorkspaceHeader(
                    state.repositoryName, state.branches, state.branchName, branchActions,
                    isCompact = true, modifier = Modifier.padding(top = 16.dp, bottom = 12.dp)
                )
                history(Modifier.fillMaxSize())
            }
            val transfer = state.transfer
            if (transfer != null) {
                TransferBar(transfer, transferActions, Modifier.align(Alignment.BottomCenter).padding(16.dp))
            } else {
                PhoneToolbar(
                    actions = transferActions,
                    canOpenCommit = state.status.changedFiles.isNotEmpty() || state.status.operationInProgress,
                    onCommit = { showCommitScreen = true },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    } else {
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
                    val transfer = state.transfer
                    if (transfer != null) TransferBar(transfer, transferActions)
                    else TransferButtons(transferActions)
                    CommitField(
                        commitMessageState, commitDescriptionState, state.canCommit, viewModel::onCommit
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

    if (isCompact && showCommitScreen && hasRepository) {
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
            onRequestDiscard = viewModel::onRequestDiscard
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
