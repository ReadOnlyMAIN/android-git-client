package fr.readonlymain.gitclient.ui.screen

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import fr.readonlymain.gitclient.ui.components.workspace.ResetDialog
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.SheetValue
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.ui.components.ObserveUiEvents
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.ui.components.workspace.CommitDetailsDialog
import fr.readonlymain.gitclient.ui.components.workspace.CompactCommitPanel
import fr.readonlymain.gitclient.ui.components.workspace.DiffDialog
import fr.readonlymain.gitclient.ui.components.workspace.DiscardChangesDialog
import fr.readonlymain.gitclient.ui.components.workspace.WorkspaceCommitLists
import fr.readonlymain.gitclient.ui.components.workspace.WorkspaceFileLists
import fr.readonlymain.gitclient.ui.components.workspace.WorkspaceToolbar
import fr.readonlymain.gitclient.ui.viewmodel.WorkspaceViewModel

val LocalFetchedRepositories = staticCompositionLocalOf<Flow<String>> { emptyFlow() }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WorkspaceScreen(
    snackbarHostState: SnackbarHostState,
    isCompact: Boolean = false,
    viewModel: WorkspaceViewModel = hiltViewModel()
) {
    val state = viewModel.uiState.value
    val repositories by viewModel.repositories.collectAsStateWithLifecycle()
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

    var showFileSheet by remember { mutableStateOf(false) }
    var showCommitSheet by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxSize(),
            horizontalArrangement = spacedBy(16.dp)
        ) {
            if (isCompact) {
                if (showFileSheet) {
                    ModalBottomSheet(
                        onDismissRequest = { showFileSheet = false },
                        sheetState = rememberBottomSheetState(
                            initialValue = SheetValue.Hidden,
                            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
                        )
                    ) {
                        WorkspaceFileLists(
                            state = state,
                            onDiscard = viewModel::discardSelection,
                            onStageSelection = viewModel::stageSelection,
                            onStageAll = viewModel::stageAll,
                            onUnstageSelection = viewModel::unstageSelection,
                            onUnstageAll = viewModel::unstageAll,
                            onToggleUnstaged = viewModel::toggleUnstagedFileSelection,
                            onToggleStaged = viewModel::toggleStagedFileSelection,
                            onShowDiff = viewModel::onShowDiff,
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .fillMaxSize()
                        )
                    }
                }
            } else {
                WorkspaceToolbar(
                    modifier = Modifier,
                    isCompact = false,
                    repositories = repositories,
                    selectedRepository = viewModel.repoName.value,
                    branches = viewModel.branches.value,
                    selectedBranch = viewModel.branchName.value,
                    onRepositorySelected = { path ->
                        viewModel.onRepositorySelected(path)
                    },
                    onBranchSelected = { branch ->
                        viewModel.onBranchSelected(branch)
                    },
                    onBranchCreated = { branchName, sourceBranch, overwriteExisting ->
                        viewModel.onBranchCreated(branchName, sourceBranch, overwriteExisting)
                    },
                    onBranchDeleted = { branch, deleteRemote, forceDelete ->
                        viewModel.onBranchDeleted(branch, deleteRemote, forceDelete)
                    },
                    isSynchronizing = viewModel.isSynchronizing.value,
                    onSynchronize = { viewModel.onSynchronize() },
                    needPull = viewModel.needPull.value,
                    isPulling = viewModel.isPulling.value,
                    onPull = { viewModel.onPull() },
                    needPush = viewModel.needPush.value,
                    isPushing = viewModel.isPushing.value,
                    onPush = { viewModel.onPush() }
                )

                WorkspaceFileLists(
                    state = state,
                    onDiscard = viewModel::discardSelection,
                    onStageSelection = viewModel::stageSelection,
                    onStageAll = viewModel::stageAll,
                    onUnstageSelection = viewModel::unstageSelection,
                    onUnstageAll = viewModel::unstageAll,
                    onToggleUnstaged = viewModel::toggleUnstagedFileSelection,
                    onToggleStaged = viewModel::toggleStagedFileSelection,
                    onShowDiff = viewModel::onShowDiff,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }

            WorkspaceCommitLists(
                state = state,
                onCommit = viewModel::onCommit,
                modifier = Modifier
                    .weight(2f)
                    .fillMaxHeight(),
                commitMessageState = commitMessageState,
                isCompact = isCompact,
                onManageFiles = { showFileSheet = true },
                onNewCommit = { showCommitSheet = true },
                onAbortOperation = viewModel::onAbortOperation,
                onLoadMore = viewModel::onLoadMoreHistory,
                onShowCommit = viewModel::onShowCommit,
                commitDescriptionState = commitDescriptionState
            )
        }

        if (isCompact) {
            WorkspaceToolbar(
                modifier = Modifier
                    .align(Alignment.BottomCenter),
                isCompact = true,
                repositories = repositories,
                selectedRepository = viewModel.repoName.value,
                branches = viewModel.branches.value,
                selectedBranch = viewModel.branchName.value,
                onRepositorySelected = { path ->
                    viewModel.onRepositorySelected(path)
                },
                onBranchSelected = { branch ->
                    viewModel.onBranchSelected(branch)
                },
                onBranchCreated = { branchName, sourceBranch, overwriteExisting ->
                    viewModel.onBranchCreated(branchName, sourceBranch, overwriteExisting)
                },
                onBranchDeleted = { branch, deleteRemote, forceDelete ->
                    viewModel.onBranchDeleted(branch, deleteRemote, forceDelete)
                },
                isSynchronizing = viewModel.isSynchronizing.value,
                onSynchronize = { viewModel.onSynchronize() },
                needPull = viewModel.needPull.value,
                isPulling = viewModel.isPulling.value,
                onPull = { viewModel.onPull() },
                needPush = viewModel.needPush.value,
                isPushing = viewModel.isPushing.value,
                onPush = { viewModel.onPush() }
            )
        }
    }

    if (isCompact && showCommitSheet) {
        BasicAlertDialog(
            onDismissRequest = { showCommitSheet = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                topBar = {
                    TopAppBar(
                        title = { Text(stringResource(R.string.review_commit)) },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                        ),
                        navigationIcon = {
                            IconButton(onClick = { showCommitSheet = false }) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_filled_arrow_back),
                                    contentDescription = stringResource(R.string.back)
                                )
                            }
                        }
                    )
                }
            ) { innerPadding ->
                CompactCommitPanel(
                    modifier = Modifier
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .imePadding()
                        .padding(horizontal = 16.dp)
                        .fillMaxSize(),
                    state = state,
                    onCommit = { message, onSuccess ->
                        viewModel.onCommit(message) {
                            onSuccess()
                            showCommitSheet = false
                        }
                    },
                    onToggleStaged = viewModel::toggleStagedFileSelection,
                    commitMessageState = commitMessageState,
                    onManageFiles = {
                        showFileSheet = true
                    },
                    onShowDiff = viewModel::onShowDiff,
                    commitDescriptionState = commitDescriptionState
                )
            }
        }
    }

    state.commitView?.let { view ->
        CommitDetailsDialog(
            view = view,
            onShowDiff = { viewModel.onShowDiff(it, DiffSource.Commit(view.hash)) },
            onDismiss = viewModel::onCloseCommit,
            onReset = { viewModel.onRequestReset(view.hash) }
        )
    }

    // Declared after the commit details, to open above them.
    state.diff?.let { DiffDialog(it, viewModel::onCloseDiff) }

    state.resetRequest?.let { ResetDialog(it, viewModel::onDismissReset, viewModel::onConfirmReset) }

    state.discardRequest?.let { request ->
        DiscardChangesDialog(
            request = request,
            onDismiss = viewModel::dismissDiscard,
            onConfirm = viewModel::confirmDiscard
        )
    }
}
