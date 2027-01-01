package fr.readonlymain.gitclient.ui.viewmodel

import fr.readonlymain.gitclient.data.model.UiText
import fr.readonlymain.gitclient.data.model.ResetPreview
import fr.readonlymain.gitclient.data.model.BlockSelection
import fr.readonlymain.gitclient.data.model.BlockChoice
import fr.readonlymain.gitclient.data.model.ConflictSide
import fr.readonlymain.gitclient.data.model.FileConflict
import fr.readonlymain.gitclient.data.model.MergeState
import fr.readonlymain.gitclient.data.model.MergePreview
import fr.readonlymain.gitclient.data.model.Branch
import fr.readonlymain.gitclient.transfer.Transfer
import fr.readonlymain.gitclient.transfer.TransferKind
import fr.readonlymain.gitclient.data.model.CommitDetails
import fr.readonlymain.gitclient.data.model.CommitInfo
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.data.model.FileDiff
import fr.readonlymain.gitclient.data.model.RepositoryStatus

data class WorkspaceUiState(
    val repositoryPath: String? = null,
    val repositoryName: String = "",
    val branchName: String = "",
    val branches: List<Branch> = emptyList(),
    val commits: List<CommitInfo> = emptyList(),
    val showAllBranches: Boolean = false,
    /** The log of every shown branch, read only while [showAllBranches]. */
    val graph: List<CommitInfo> = emptyList(),
    val hiddenBranches: Set<String> = emptySet(),
    /** Files changed by the merges that were expanded, by commit hash. */
    val mergeFileCounts: Map<String, Int> = emptyMap(),
    val status: RepositoryStatus = RepositoryStatus(),
    /** The files that go into the next commit. */
    val selected: Set<String> = emptySet(),
    /** The branch about to be merged, while the way to do it is chosen. */
    val mergeDraft: MergeDraft? = null,
    /** The merge in progress; null outside one. */
    val merge: MergeState? = null,
    /** The settled conflicts were reviewed: what is left is to commit the merge. */
    val conflictsReviewed: Boolean = false,
    /** The conflicted file being settled. */
    val conflict: ConflictViewState? = null,
    /** The fetch, pull or push running on this repository. */
    val transfer: Transfer? = null,
    /** The transfer that just succeeded, shown for a moment where its progress was. */
    val transferResult: TransferResult? = null,
    /** What a long action such as a checkout is doing. */
    val working: UiText? = null,
    /** The files of [selected] of which only some blocks go into the commit. */
    val blocks: Map<String, BlockSelection> = emptyMap(),
    /** The files picked to be discarded; null outside the discard mode. */
    val discardSelection: Set<String>? = null,
    val ahead: Int = 0,
    val behind: Int = 0,
    val isLoading: Boolean = false,
    val isPushing: Boolean = false,
    val isPulling: Boolean = false,
    val isSynchronizing: Boolean = false,
    val hasMoreHistory: Boolean = false,
    val branchColors: Map<String, Int> = emptyMap(),
    val loadingHistory: Boolean = false,
    val discardRequest: DiscardRequest? = null,
    val diff: DiffViewState? = null,
    val commitView: CommitViewState? = null,
    val resetRequest: ResetPreview? = null
) {
    val needPull: Boolean get() = behind > 0
    val needPush: Boolean get() = ahead > 0

    /** A merge commits what it has staged: those files cannot be left out. */
    /** Conflicts take the place of the workspace until they are settled and reviewed. */
    val showConflicts: Boolean
        get() = merge != null &&
            (merge.unresolved.isNotEmpty() || merge.resolved.isNotEmpty() && !conflictsReviewed)

    val lockedFiles: Set<String> get() = if (status.operationInProgress) status.staged else emptySet()

    /** A resolved merge can have nothing selected and still needs its commit. */
    val canCommit: Boolean get() = selected.isNotEmpty() || status.operationInProgress

    /** Conflicts are resolved or aborted, never discarded one by one. */
    val discardableFiles: Set<String> get() = status.discardableFiles
}

/** The file whose changes are displayed; [diff] is null while it is being read. */
data class DiffViewState(val filePath: String, val source: DiffSource, val diff: FileDiff? = null)

data class DiscardRequest(val files: List<String>)

/** The commit whose details are displayed; [details] is null while they are being read. */
data class CommitViewState(
    val hash: String,
    val details: CommitDetails? = null,
    val summary: CommitInfo? = null
)

/** [content] is null while it is being read. */
data class ConflictViewState(
    val path: String,
    val content: FileConflict? = null,
    /** What is picked for each block, by position. */
    val choices: Map<Int, BlockChoice> = emptyMap(),
    /** The picked version of a file that is taken whole. */
    val side: ConflictSide? = null
)

/** [remote] is the remote branch exchanged with, such as origin/main, when it is known. */
data class TransferResult(val kind: TransferKind, val remote: String?)

/** [preview] is null while it is being worked out. */
data class MergeDraft(val branch: Branch, val preview: MergePreview? = null)
