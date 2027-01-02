package fr.readonlymain.gitclient.ui.viewmodel

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineDispatcher
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.CommitDraft
import fr.readonlymain.gitclient.data.model.UiText
import fr.readonlymain.gitclient.data.model.ResetMode
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.readonlymain.gitclient.data.model.BlockSelection
import fr.readonlymain.gitclient.data.model.BlockChoice
import fr.readonlymain.gitclient.data.model.ConflictSide
import fr.readonlymain.gitclient.data.model.Branch
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.data.model.MergeMethod
import fr.readonlymain.gitclient.data.model.MergeOutcome
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.RepositoryStatus
import fr.readonlymain.gitclient.data.model.UiEvent
import fr.readonlymain.gitclient.data.model.canonicalRepositoryPath
import fr.readonlymain.gitclient.data.model.assignBranchColors
import fr.readonlymain.gitclient.data.preferences.CredentialsPreferences
import fr.readonlymain.gitclient.data.preferences.GitConfigPreferences
import fr.readonlymain.gitclient.data.preferences.RepositoriesPreferences
import fr.readonlymain.gitclient.data.repository.GitRepository
import fr.readonlymain.gitclient.transfer.Transfer
import fr.readonlymain.gitclient.transfer.TransferKey
import fr.readonlymain.gitclient.transfer.TransferKind
import fr.readonlymain.gitclient.transfer.TransferManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val HISTORY_PAGE_SIZE = 24
private const val RESULT_SHOWN_MILLIS = 2_000L

@HiltViewModel
class WorkspaceViewModel internal constructor(
    private val gitRepository: GitRepository,
    private val repositoriesPreferences: RepositoriesPreferences,
    private val credentialsPreferences: CredentialsPreferences,
    private val gitConfigPreferences: GitConfigPreferences,
    private val transfers: TransferManager,
    private val io: CoroutineDispatcher
) : ViewModel() {
    @Inject
    constructor(
        gitRepository: GitRepository,
        repositoriesPreferences: RepositoriesPreferences,
        credentialsPreferences: CredentialsPreferences,
        gitConfigPreferences: GitConfigPreferences,
        transfers: TransferManager
    ) : this(
        gitRepository, repositoriesPreferences, credentialsPreferences, gitConfigPreferences, transfers,
        Dispatchers.IO
    )

    private val state = mutableStateOf(WorkspaceUiState())
    val uiState: State<WorkspaceUiState> = state
    private val draft = mutableStateOf<CommitDraftEditor?>(null)
    internal val commitDraft: State<CommitDraftEditor?> = draft
    private fun <T> select(read: (WorkspaceUiState) -> T): State<T> = derivedStateOf { read(state.value) }

    // Compatibility projections keep all existing composables unchanged and read-only.
    val repoName = select { it.repositoryName }
    val branchName = select { it.branchName }
    val branches = select { it.branches }
    val needPull = select { it.needPull }
    val needPush = select { it.needPush }
    val selectedFiles = select { it.selected }
    val commitsByRepo = select { if (it.showAllBranches) it.graph else it.commits }
    val isLoadingCommits = select { it.isLoading }
    val isPushing = select { it.isPushing }
    val isPulling = select { it.isPulling }
    val isSynchronizing = select { it.isSynchronizing }

    private val events = Channel<UiEvent>(Channel.BUFFERED)
    val uiEvent = events.receiveAsFlow()
    val repositories: StateFlow<List<Repository>> = repositoriesPreferences.repositoriesFlow.catch { error ->
        if (error is CancellationException) throw error
        events.send(UiEvent.Error(UiText.Res(R.string.error_read_repositories)))
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList()
    )
    private val actions = Mutex()
    private val refreshes = Mutex()
    private var version = 0L
    /** Remote actions of this screen, including those still waiting for their turn. */
    private val remoteJobs = mutableMapOf<TransferKey, Job>()
    private var selectionJob: Job? = null
    /** Long actions of this screen, oldest first, as they are named while they run. */
    private val operations = linkedMapOf<Job, UiText>()
    private var resumeJob: Job? = null
    private var diffJob: Job? = null
    private var commitViewJob: Job? = null
    private var historyLimit = HISTORY_PAGE_SIZE

    init {
        viewModelScope.launch {
            repositoriesPreferences.selectedRepoFlow.catch { error ->
                if (error is CancellationException) throw error
                events.send(UiEvent.Error(UiText.Res(R.string.error_read_selection)))
            }.distinctUntilChanged().collectLatest { saved ->
                // A selection made here is canonical already; one read from storage may not be.
                val before = version
                val path = if (saved == null || saved == state.value.repositoryPath) saved
                else withContext(io) { canonicalRepositoryPath(saved) }
                // Another repository was picked in the meantime.
                if (before != version && state.value.repositoryPath != path) return@collectLatest
                val generation = ++version
                operations.clear()
                draft.value = null
                historyLimit = HISTORY_PAGE_SIZE
                state.value = WorkspaceUiState(
                    repositoryPath = path,
                    showAllBranches = state.value.showAllBranches
                )
                updateBusy()
                safely {
                    val all = repositoriesPreferences.showAllBranchesFlow.first()
                    if (generation != version) return@safely
                    state.value = state.value.copy(showAllBranches = all)
                    if (path != null) {
                        val repository = repositoriesPreferences.repositoriesFlow.first().at(path)
                        if (generation != version) return@safely
                        state.value = state.value.copy(
                            repositoryName = repository?.name ?: java.io.File(path).name
                        )
                        var initial = CommitDraft()
                        if (repository != null) safely {
                            initial = repositoriesPreferences.readCommitDraft(repository.id)
                        }
                        if (generation != version) return@safely
                        val editor = CommitDraftEditor(path, initial) { fields ->
                            if (repository != null) repositoriesPreferences.saveCommitDraft(repository.id, fields)
                        }
                        draft.value = editor
                        coroutineScope {
                            launch { editor.observe { safely { editor.flush() } } }
                            safely { refresh(path, generation) }
                        }
                    }
                }
            }
        }
        viewModelScope.launch { transfers.transfers.collect { updateBusy() } }
        // Keep the title in sync when the selected repository is renamed.
        viewModelScope.launch {
            repositoriesPreferences.repositoriesFlow.catch { error ->
                // The other subscriber of this flow reports read failures.
                if (error is CancellationException) throw error
            }.collect { saved ->
                val path = state.value.repositoryPath ?: return@collect
                val name = saved.at(path)?.name ?: return@collect
                if (state.value.repositoryPath == path && name != state.value.repositoryName) {
                    state.value = state.value.copy(repositoryName = name)
                }
            }
        }
    }

    /** The repository in [path], which is canonical. Saved paths are only resolved if none reads the same. */
    private suspend fun List<Repository>.at(path: String): Repository? =
        find { it.localPath == path }
            ?: if (isEmpty()) null else withContext(io) { find { canonicalRepositoryPath(it.localPath) == path } }

    /** Files may have been edited by another app while this one was in the background. */
    fun onResume() {
        if (state.value.branchName.isEmpty() || state.value.isLoading || resumeJob?.isActive == true) return
        resumeJob = action { path, generation ->
            refresh(path, generation)
            state.value.diff?.takeIf { it.source == DiffSource.Changes }?.let { onShowDiff(it.filePath, it.source) }
            // Another application may have edited the conflicted file.
            state.value.conflict?.let { onOpenConflict(it.path) }
        }
    }

    fun onLoadMoreHistory() {
        val previous = state.value
        if (!previous.hasMoreHistory || previous.isLoading || previous.loadingHistory) return
        state.value = previous.copy(loadingHistory = true)
        action { path, generation ->
            try {
                refreshes.withLock {
                    if (!current(path, generation) || !state.value.loadingHistory) return@withLock
                    val limit = historyLimit + HISTORY_PAGE_SIZE
                    val page = if (previous.showAllBranches) {
                        gitRepository.getGraph(path, limit + 1, previous.hiddenBranches)
                    } else {
                        gitRepository.getCommits(path, previous.branchName, limit + 1)
                    }
                    if (!current(path, generation) || !state.value.loadingHistory) return@withLock
                    historyLimit = limit
                    val visible = page.subList(0, minOf(limit, page.size))
                    state.value = state.value.copy(
                        commits = if (previous.showAllBranches) emptyList() else visible,
                        graph = if (previous.showAllBranches) visible else emptyList(),
                        hasMoreHistory = page.size > limit
                    )
                }
            } finally {
                if (current(path, generation)) state.value = state.value.copy(loadingHistory = false)
            }
        }
    }

    fun onShowAllBranches(show: Boolean) {
        historyLimit = HISTORY_PAGE_SIZE
        state.value = state.value.copy(showAllBranches = show, loadingHistory = false, hasMoreHistory = false)
        // Saved at once: waiting for a running operation would lose the choice if the app closed.
        viewModelScope.launch { safely { repositoriesPreferences.saveShowAllBranches(show) } }
        action { path, generation -> refresh(path, generation) }
    }

    fun onHiddenBranchesChange(branches: Set<String>) {
        historyLimit = HISTORY_PAGE_SIZE
        state.value = state.value.copy(hiddenBranches = branches, loadingHistory = false, hasMoreHistory = false)
        action { path, generation ->
            repositoriesPreferences.saveHiddenBranches(path, branches)
            refresh(path, generation)
        }
    }

    fun onOpenConflict(file: String) {
        val path = state.value.repositoryPath ?: return
        val generation = version
        val kept = state.value.conflict?.takeIf { it.path == file }
        state.value = state.value.copy(conflict = kept ?: ConflictViewState(file))
        viewModelScope.launch {
            try {
                val content = gitRepository.getConflict(path, file)
                val open = state.value.conflict?.takeIf { it.path == file }
                if (current(path, generation) && open != null) {
                    // What was picked means nothing once the file has changed.
                    val unchanged = open.content?.version == content.version
                    state.value = state.value.copy(
                        conflict = if (unchanged) open.copy(content = content)
                        else ConflictViewState(file, content)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (current(path, generation)) {
                    onCloseConflict()
                    events.send(UiEvent.Error(UiText.Res(R.string.error_generic, userMessage(e)), errorDetail(e)))
                }
            }
        }
    }

    fun onCloseConflict() {
        state.value = state.value.copy(conflict = null)
    }

    fun onChooseBlock(block: Int, choice: BlockChoice) = updateConflict {
        it.copy(choices = it.choices + (block to choice))
    }

    fun onChooseAllBlocks(choice: BlockChoice) = updateConflict { view ->
        view.copy(choices = view.content?.blocks?.indices?.associateWith { choice }.orEmpty())
    }

    fun onChooseSide(side: ConflictSide) = updateConflict { it.copy(side = side) }

    private fun updateConflict(update: (ConflictViewState) -> ConflictViewState) {
        state.value.conflict?.let { state.value = state.value.copy(conflict = update(it)) }
    }

    /** Settles the open conflict with what was picked, or as another application left the file. */
    fun onResolveConflict() {
        val view = state.value.conflict ?: return
        val content = view.content ?: return
        val choices = content.blocks.indices.mapNotNull { view.choices[it] }
        if (choices.size != content.blocks.size || content.wholeVersion && view.side == null) return
        settle {
            when {
                content.wholeVersion -> gitRepository.resolveWithSide(it, view.path, view.side!!)
                content.blocks.isEmpty() -> gitRepository.markResolved(it, view.path)
                else -> gitRepository.resolveBlocks(it, view.path, content.version, choices)
            }
        }
    }

    fun onUndoResolution(file: String) = settle { gitRepository.undoResolution(it, file) }

    private fun settle(change: suspend (String) -> Result<Unit>) {
        action { path, generation ->
            val result = change(path)
            refreshAfterOperation(result) { refresh(path, generation) }
            if (current(path, generation)) {
                state.value = state.value.copy(conflict = null, conflictsReviewed = false)
            }
        }
    }

    fun onConflictsReviewed() {
        state.value = state.value.copy(conflictsReviewed = true, conflict = null)
    }

    fun onAbortOperation() {
        action { path, generation ->
            val result = gitRepository.abortOperation(path)
            refreshAfterOperation(result) { refresh(path, generation) }
            events.send(UiEvent.Success(UiText.Res(R.string.merge_aborted)))
        }
    }

    /** Counts the files of an expanded merge. A failure only leaves the count out. */
    fun onExpandMerge(hash: String) {
        val path = state.value.repositoryPath ?: return
        if (hash in state.value.mergeFileCounts) return
        viewModelScope.launch {
            val count = try {
                gitRepository.getCommitDetails(path, hash, includeStats = false).files.size
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch
            }
            if (state.value.repositoryPath == path) {
                state.value = state.value.copy(mergeFileCounts = state.value.mergeFileCounts + (hash to count))
            }
        }
    }

    fun onShowCommit(hash: String) {
        val path = state.value.repositoryPath ?: return
        val generation = version
        commitViewJob?.cancel()
        val summary = commitsByRepo.value.find { it.commitHash == hash }
        state.value = state.value.copy(commitView = CommitViewState(hash, summary = summary))
        commitViewJob = viewModelScope.launch {
            try {
                val uiContext = coroutineContext.minusKey(Job)
                val details = gitRepository.getCommitDetails(path, hash) { preview ->
                    withContext(uiContext) {
                        if (isActive && current(path, generation)) {
                            state.value = state.value.copy(commitView = CommitViewState(hash, preview))
                        }
                    }
                }
                if (isActive && current(path, generation)) {
                    state.value = state.value.copy(commitView = CommitViewState(hash, details))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || !current(path, generation)) return@launch
                if (state.value.commitView?.details == null) state.value = state.value.copy(commitView = null)
                events.send(UiEvent.Error(UiText.Res(R.string.error_generic, userMessage(e)), errorDetail(e)))
            }
        }
    }

    fun onCloseCommit() {
        commitViewJob?.cancel()
        state.value = state.value.copy(commitView = null)
    }

    fun onRequestReset(hash: String) {
        action { path, generation ->
            val preview = gitRepository.getResetPreview(path, hash)
            if (current(path, generation)) state.value = state.value.copy(resetRequest = preview)
        }
    }

    fun onDismissReset() {
        state.value = state.value.copy(resetRequest = null)
    }

    fun onConfirmReset(mode: ResetMode) {
        val preview = state.value.resetRequest ?: return
        onDismissReset()
        onCloseCommit()
        action { path, generation ->
            val result = gitRepository.reset(path, preview, mode)
            refreshAfterOperation(result) { refresh(path, generation) }
            events.send(UiEvent.Success(UiText.Res(R.string.branch_reset, preview.branch, preview.targetHash.take(7))))
        }
    }

    fun onShowDiff(filePath: String, source: DiffSource) {
        val path = state.value.repositoryPath ?: return
        val generation = version
        diffJob?.cancel()
        // Reading the same file again keeps what is shown until the new comparison is ready.
        val shown = state.value.diff?.takeIf { it.filePath == filePath && it.source == source }?.diff
        val request = DiffViewState(filePath, source, shown)
        state.value = state.value.copy(diff = request)
        diffJob = viewModelScope.launch {
            try {
                val diff = gitRepository.getDiff(path, filePath, source)
                if (current(path, generation)) {
                    state.value = state.value.copy(diff = request.copy(diff = diff))
                    if (source == DiffSource.Changes) forgetOutdatedBlocks(filePath, diff.blockVersion)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!current(path, generation)) return@launch
                state.value = state.value.copy(diff = null)
                events.send(UiEvent.Error(UiText.Res(R.string.error_generic, userMessage(e)), errorDetail(e)))
            }
        }
    }

    fun onCloseDiff() {
        diffJob?.cancel()
        state.value = state.value.copy(diff = null)
    }

    /** A file that changed since its blocks were picked is taken out of the commit. */
    private fun forgetOutdatedBlocks(filePath: String, version: String?) {
        val picked = state.value.blocks[filePath] ?: return
        if (picked.version == version) return
        state.value = state.value.copy(
            selected = state.value.selected - filePath, blocks = state.value.blocks - filePath
        )
        events.trySend(UiEvent.Info(UiText.Res(R.string.blocks_outdated, filePath.substringAfterLast('/'))))
    }

    /** Takes one block of the displayed file into, or out of, the next commit. */
    fun onToggleBlock(block: Int) {
        val workspace = state.value
        val view = workspace.diff ?: return
        val diff = view.diff ?: return
        val version = diff.blockVersion ?: return
        val path = view.filePath
        if (path !in workspace.status.changedFiles) return
        val all = (0 until diff.blockCount).toSet()
        val picked = workspace.blocks[path]?.takeIf { it.version == version }?.blocks
            ?: if (path in workspace.selected) all else emptySet()
        val next = if (block in picked) picked - block else picked + block
        state.value = workspace.copy(
            selected = if (next.isEmpty()) workspace.selected - path else workspace.selected + path,
            blocks = if (next.isEmpty() || next == all) workspace.blocks - path
            else workspace.blocks + (path to BlockSelection(version, next))
        )
    }

    fun onRepositorySelected(repoPath: String) {
        if (state.value.repositoryPath == repoPath) return
        val path = canonicalRepositoryPath(repoPath)
        if (state.value.repositoryPath == path) return
        val previous = state.value
        selectionJob?.cancel()
        // Invalidate in-flight loads immediately, not after the next DataStore emission.
        version++
        val generation = version
        historyLimit = HISTORY_PAGE_SIZE
        state.value = WorkspaceUiState(repositoryPath = path)
        updateBusy()
        selectionJob = viewModelScope.launch {
            try {
                repositoriesPreferences.resetSelectedBranch()
                repositoriesPreferences.saveSelectedRepo(path)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (version == generation) {
                    version++
                    state.value = previous
                }
                events.send(UiEvent.Error(UiText.Res(R.string.error_save_selection)))
            }
        }
    }

    fun onBranchSelected(newBranch: Branch) {
        if (branchName.value == newBranch.name) return
        val job = action { path, generation ->
            val result = gitRepository.checkoutBranch(path, newBranch)
            if (result.isFailure) {
                // A failed checkout can still have changed the repository.
                refreshAfterOperation(result.map { }) { refresh(path, generation) }
            }
            val actualBranch = result.getOrThrow()
            if (!current(path, generation)) return@action
            historyLimit = HISTORY_PAGE_SIZE
            val nextGeneration = ++version
            state.value = state.value.copy(
                branchName = actualBranch,
                selected = emptySet(),
                blocks = emptyMap(),
                merge = null,
                conflictsReviewed = false,
                conflict = null,
                mergeDraft = null,
                transferResult = null,
                discardSelection = null,
                discardRequest = null
            )
            val preferenceError = try {
                repositoriesPreferences.saveSelectedBranch(actualBranch)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e
            }
            refreshAfterOperation(Result.success(Unit)) { refresh(path, nextGeneration) }
            if (preferenceError != null && current(path, nextGeneration)) {
                events.send(UiEvent.Error(UiText.Res(R.string.error_save_branch, userMessage(preferenceError))))
            }
        }
        track(job, UiText.Res(R.string.switching_to, newBranch.name))
    }

    fun onBranchCreated(branchName: String, sourceBranch: Branch, overwriteExisting: Boolean) {
        action { path, generation ->
            val result = gitRepository.createBranch(path, branchName, sourceBranch, overwriteExisting)
            refreshAfterOperation(result) { refresh(path, generation) }
            events.send(UiEvent.Success(UiText.Res(R.string.branch_created, branchName, sourceBranch.name)))
        }
    }

    fun onBranchDeleted(branch: Branch, deleteRemote: Boolean, forceDelete: Boolean) {
        val job = action { path, generation ->
            val result = gitRepository.deleteBranch(path, branch, credentialsPreferences.credentialsFlow.first(), deleteRemote, forceDelete)
            refreshAfterOperation(result) { refresh(path, generation) }
            events.send(UiEvent.Success(UiText.Res(R.string.branch_deleted, branch.name)))
        }
        track(job, UiText.Res(R.string.deleting_branch, branch.name))
    }

    fun onPrepareMerge(branch: Branch) {
        val path = state.value.repositoryPath ?: return
        val generation = version
        state.value = state.value.copy(mergeDraft = MergeDraft(branch))
        viewModelScope.launch {
            try {
                val preview = gitRepository.previewMerge(path, branch)
                if (current(path, generation) && state.value.mergeDraft?.branch == branch) {
                    state.value = state.value.copy(mergeDraft = MergeDraft(branch, preview))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onDismissMerge()
                events.send(UiEvent.Error(UiText.Res(R.string.error_generic, userMessage(e)), errorDetail(e)))
            }
        }
    }

    fun onDismissMerge() {
        state.value = state.value.copy(mergeDraft = null)
    }

    /** [deleteSource] deletes the merged local branch, by force after a squash, which links nothing. */
    fun onMerge(branch: Branch, method: MergeMethod, message: String? = null, deleteSource: Boolean = false) {
        onDismissMerge()
        val job = action { path, generation ->
            val result = gitRepository.merge(
                path, branch, method, gitConfigPreferences.gitConfigurationFlow.first(), message
            )
            // A merge that was undone can still have left the index changed.
            refreshAfterOperation(result.map { }) { refresh(path, generation) }
            val current = state.value.branchName
            events.send(
                when (result.getOrThrow()) {
                    MergeOutcome.UP_TO_DATE -> UiEvent.Info(UiText.Res(R.string.merge_up_to_date, branch.name))
                    MergeOutcome.CONFLICTS -> UiEvent.Info(UiText.Res(R.string.merge_has_conflicts))
                    MergeOutcome.SQUASHED -> UiEvent.Success(UiText.Res(R.string.merge_squashed, branch.name))
                    else -> UiEvent.Success(UiText.Res(R.string.merged, branch.name, current))
                }
            )
            val outcome = result.getOrThrow()
            if (deleteSource && branch.isLocal && outcome != MergeOutcome.CONFLICTS) {
                val deleted = gitRepository.deleteBranch(
                    path, branch, emptyList(), false, outcome == MergeOutcome.SQUASHED
                )
                refreshAfterOperation(deleted) { refresh(path, generation) }
            }
        }
        track(job, UiText.Res(R.string.merging, branch.name))
    }

    /** Deletes local branches, and from the server those that only exist there. */
    fun onBranchesDeleted(branches: List<Branch>, forceDelete: Boolean) {
        val job = action { path, generation ->
            val credentials = credentialsPreferences.credentialsFlow.first()
            val failures = branches.mapNotNull { branch ->
                gitRepository.deleteBranch(path, branch, credentials, !branch.isLocal, forceDelete)
                    .exceptionOrNull()?.let { branch.name to it }
            }
            val result = failures.firstOrNull()?.let { (name, error) ->
                Result.failure(Exception("$name: ${error.localizedMessage}", error))
            } ?: Result.success(Unit)
            refreshAfterOperation(result) { refresh(path, generation) }
            events.send(UiEvent.Success(UiText.Plural(R.plurals.branches_deleted, branches.size)))
        }
        track(
            job,
            branches.singleOrNull()?.let { UiText.Res(R.string.deleting_branch, it.name) }
                ?: UiText.Plural(R.plurals.deleting_branches, branches.size)
        )
    }

    fun onSynchronize() = toggleRemote(TransferKind.FETCH)

    fun onPull() = toggleRemote(TransferKind.PULL)

    fun onPush() = toggleRemote(TransferKind.PUSH)

    /** Starts a remote operation, or cancels the one of this kind already running. */
    private fun toggleRemote(kind: TransferKind) {
        val path = state.value.repositoryPath ?: return
        val key = TransferKey(kind, path)
        val pending = remoteJobs[key]?.takeIf { !it.isCompleted }
        if (pending != null || transfers.isRunning(key)) {
            transfers.cancel(key)
            pending?.cancel()
            return
        }
        val label = state.value.repositoryName
        state.value = state.value.copy(transferResult = null)
        val job = action { repository, generation ->
            try {
                val result = transfers.start(key, label) { onProgress ->
                    val credentials = credentialsPreferences.credentialsFlow.first()
                    when (kind) {
                        TransferKind.FETCH -> gitRepository.fetch(repository, credentials, onProgress)
                        TransferKind.PULL -> gitRepository.pull(
                            repository, credentials, gitConfigPreferences.gitConfigurationFlow.first(), onProgress
                        )
                        TransferKind.PUSH -> gitRepository.push(repository, credentials, onProgress)
                        TransferKind.CLONE -> error("Cloning is not a workspace operation")
                    }
                }.await()
                // A failed pull can still change the worktree or enter a conflicted state.
                refreshAfterOperation(result) { refresh(repository, generation) }
                if (current(repository, generation)) {
                    // The result takes the place of the bar, without the buttons in between.
                    showTransferResult(kind)
                    remoteJobs.remove(key)
                    updateBusy()
                }
            } catch (e: CancellationException) {
                refreshAfterCancellation(kind, repository, generation)
                throw e
            }
        }
        remoteJobs[key] = job
        // Show the cancel control at once, even while waiting behind another operation.
        updateBusy()
        job.invokeOnCompletion { updateBusy() }
    }

    private fun showTransferResult(kind: TransferKind) {
        val branch = state.value.branches.find { it.name == state.value.branchName }
        val result = TransferResult(kind, branch?.remoteRef?.removePrefix("refs/remotes/"))
        state.value = state.value.copy(transferResult = result)
        viewModelScope.launch {
            delay(RESULT_SHOWN_MILLIS)
            if (state.value.transferResult === result) state.value = state.value.copy(transferResult = null)
        }
    }

    /** A cancelled operation may already have changed the repository. */
    private suspend fun refreshAfterCancellation(kind: TransferKind, path: String, generation: Long) {
        if (!viewModelScope.isActive || !current(path, generation)) return
        // Keep the action lock until the snapshot has caught up with any Git changes.
        withContext(NonCancellable) {
            val refreshed = try {
                refresh(path, generation)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (!viewModelScope.isActive || !current(path, generation)) return@withContext
            if (kind == TransferKind.PULL) events.trySend(UiEvent.Info(UiText.Res(R.string.pull_cancelled)))
            if (!refreshed) {
                events.trySend(UiEvent.Error(UiText.Res(R.string.error_refresh_cancelled)))
            }
        }
    }

    private fun updateBusy() {
        val path = state.value.repositoryPath
        fun busy(kind: TransferKind): Boolean {
            val key = TransferKey(kind, path ?: return false)
            return remoteJobs[key]?.isCompleted == false || transfers.isRunning(key)
        }
        state.value = state.value.copy(
            isSynchronizing = busy(TransferKind.FETCH),
            isPulling = busy(TransferKind.PULL),
            isPushing = busy(TransferKind.PUSH),
            transfer = transfers.transfers.value.find {
                it.key.repositoryPath == path && it.key.kind != TransferKind.CLONE
            } ?: pendingTransfer(path)
        )
    }

    /** Stands for an action of this screen that waits for its turn or refreshes after its transfer. */
    private fun pendingTransfer(path: String?): Transfer? {
        val key = remoteJobs.entries.find { it.key.repositoryPath == path && !it.value.isCompleted }?.key
            ?: return null
        return Transfer(key, state.value.repositoryName)
    }

    /** In the discard mode this picks the files to discard, otherwise the files to commit. */
    fun onFilesChecked(files: Collection<String>, checked: Boolean) {
        val workspace = state.value
        val picking = workspace.discardSelection
        state.value = if (picking != null) {
            val changed = files.filterTo(mutableSetOf()) { it in workspace.discardableFiles }
            workspace.copy(discardSelection = if (checked) picking + changed else picking - changed)
        } else {
            val changed = files.filterTo(mutableSetOf()) { it in workspace.status.changedFiles }
            workspace.copy(
                selected = if (checked) workspace.selected + changed
                else workspace.selected - changed + workspace.lockedFiles,
                blocks = workspace.blocks - changed
            )
        }
    }

    fun onStartDiscard(file: String? = null) {
        val workspace = state.value
        if (workspace.discardableFiles.isEmpty()) return
        state.value = workspace.copy(
            discardSelection = setOfNotNull(file?.takeIf { it in workspace.discardableFiles })
        )
    }

    fun onCancelDiscard() {
        state.value = state.value.copy(discardSelection = null, discardRequest = null)
    }

    fun onRequestDiscard() {
        val files = state.value.discardSelection.orEmpty().sorted()
        if (files.isNotEmpty()) state.value = state.value.copy(discardRequest = DiscardRequest(files))
    }

    /** Discards one file, from its preview. */
    fun onDiscardFile(file: String) {
        if (file in state.value.discardableFiles) {
            state.value = state.value.copy(discardRequest = DiscardRequest(listOf(file)))
        }
    }

    fun dismissDiscard() {
        state.value = state.value.copy(discardRequest = null)
    }

    fun confirmDiscard() {
        val request = state.value.discardRequest ?: return
        onCancelDiscard()
        if (state.value.diff?.filePath in request.files) onCloseDiff()
        val job = action { path, generation ->
            val result = gitRepository.discardFiles(path, request.files)
            refreshAfterOperation(result) { refreshStatus(path, generation) }
            events.send(UiEvent.Success(UiText.Res(R.string.changes_discarded)))
        }
        track(
            job,
            request.files.singleOrNull()?.let { UiText.Res(R.string.discarding_file, it.substringAfterLast('/')) }
                ?: UiText.Plural(R.plurals.discarding_files, request.files.size)
        )
    }

    fun onPause() {
        val editor = draft.value ?: return
        viewModelScope.launch { safely { editor.flush() } }
    }

    fun onCommit(message: String, onCommitSuccess: () -> Unit) {
        if (message.isBlank() || !state.value.canCommit) return
        // What the screen shows now, not what a queued operation leaves behind.
        val files = state.value.selected
        val blocks = state.value.blocks.filterKeys { it in files }
        val editor = draft.value?.takeIf { it.path == state.value.repositoryPath }
        val submitted = editor?.content()
        action { path, generation ->
            val result = gitRepository.commitSelection(
                path, gitConfigPreferences.gitConfigurationFlow.first(), message, files, blocks
            )
            if (result.isSuccess && editor != null && submitted != null) {
                safely { editor.committed(submitted) }
            }
            // What was left out of a partial commit stays out of the next one.
            if (result.isSuccess && current(path, generation)) {
                state.value = state.value.copy(
                    selected = state.value.selected - blocks.keys, blocks = state.value.blocks - blocks.keys
                )
            }
            // A failed commit can still have changed the index.
            refreshAfterOperation(result) { refresh(path, generation) }
            events.send(UiEvent.Success(UiText.Res(R.string.committed)))
            if (current(path, generation)) onCommitSuccess()
        }
    }

    private fun track(job: Job, label: UiText) {
        operations[job] = label
        showOperation()
        job.invokeOnCompletion {
            operations.remove(job)
            showOperation()
        }
    }

    private fun showOperation() {
        val label = operations.values.firstOrNull()
        state.value = state.value.copy(
            working = label,
            transferResult = state.value.transferResult.takeIf { label == null }
        )
    }

    /** Capture the context at invocation, before waiting for a previous mutation. */
    private fun action(block: suspend (String, Long) -> Unit): Job {
        val path = state.value.repositoryPath
        val generation = version
        return viewModelScope.launch {
            safely {
                if (path == null) return@safely
                actions.withLock {
                    if (current(path, generation)) block(path, generation)
                }
            }
        }
    }

    private suspend fun safely(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            events.send(UiEvent.Error(UiText.Res(R.string.error_generic, userMessage(e)), errorDetail(e)))
        }
    }

    /** [path] was captured from the state, so it is canonical already. */
    private fun current(path: String, generation: Long) =
        generation == version && state.value.repositoryPath == path

    private suspend fun refresh(path: String, generation: Long) = refreshes.withLock {
        if (!current(path, generation)) return@withLock
        state.value = state.value.copy(isLoading = true)
        try {
            val limit = historyLimit
            val all = state.value.showAllBranches
            val snapshot = gitRepository.readWorkspace(path, if (all) 0 else limit + 1)
            val status = snapshot.status
            val hidden = repositoriesPreferences.hiddenBranchesFlow(path).first()
            val savedColors = repositoriesPreferences.branchColorsFlow(path).first()
            val colors = assignBranchColors(savedColors, snapshot.branches.map { it.name })
            if (colors != savedColors) repositoriesPreferences.saveBranchColors(path, colors)
            val page = if (all) gitRepository.getGraph(path, limit + 1, hidden) else snapshot.commits
            val visible = page.subList(0, minOf(limit, page.size))
            val merge = gitRepository.getMergeState(path)
            if (current(path, generation)) {
                state.value = state.value.copy(
                    branchName = snapshot.branch,
                    branches = snapshot.branches, commits = if (all) emptyList() else visible,
                    ahead = snapshot.ahead, behind = snapshot.behind,
                    graph = if (all) visible else emptyList(), hiddenBranches = hidden,
                    branchColors = colors,
                    merge = merge,
                    conflictsReviewed = state.value.conflictsReviewed && merge != null,
                    conflict = state.value.conflict?.takeIf { view ->
                        merge?.unresolved.orEmpty().any { it.path == view.path }
                    },
                    hasMoreHistory = page.size > limit,
                    loadingHistory = false,
                    discardRequest = state.value.discardRequest.takeIf { state.value.branchName == snapshot.branch }
                ).withStatus(status)
            }
        } finally {
            if (current(path, generation)) state.value = state.value.copy(isLoading = false)
        }
    }

    private suspend fun refreshStatus(path: String, generation: Long) = refreshes.withLock {
        val status = gitRepository.getRepoStatus(path)
        val merge = gitRepository.getMergeState(path)
        if (current(path, generation)) state.value = state.value.copy(merge = merge).withStatus(status)
    }

    /**
     * Keeps the choices made for files that still have changes. What was staged elsewhere, by
     * another app or before this screen opened, arrives selected.
     */
    private fun WorkspaceUiState.withStatus(new: RepositoryStatus): WorkspaceUiState {
        val updated = copy(status = new)
        return updated.copy(
            selected = selected.intersect(new.changedFiles) + (new.staged - status.staged) + updated.lockedFiles,
            blocks = blocks.filterKeys { it in new.changedFiles && it !in updated.lockedFiles },
            discardSelection = discardSelection?.intersect(updated.discardableFiles)
        )
    }

    /** A refresh failure must never turn a completed Git mutation into a reported Git failure. */
    private suspend fun refreshAfterOperation(result: Result<Unit>, refresh: suspend () -> Unit) {
        try {
            refresh()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val original = result.exceptionOrNull()
            if (original != null) original.addSuppressed(e)
            else events.send(UiEvent.Error(UiText.Res(R.string.error_refresh_completed)))
        }
        result.getOrThrow()
    }

}
