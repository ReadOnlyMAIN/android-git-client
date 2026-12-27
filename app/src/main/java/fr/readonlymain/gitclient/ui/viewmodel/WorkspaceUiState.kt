package fr.readonlymain.gitclient.ui.viewmodel

import fr.readonlymain.gitclient.data.model.ResetPreview
import fr.readonlymain.gitclient.data.model.Branch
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
    val status: RepositoryStatus = RepositoryStatus(),
    val selectedUnstaged: Set<String> = emptySet(),
    val selectedStaged: Set<String> = emptySet(),
    val needPull: Boolean = false,
    val needPush: Boolean = false,
    val isLoading: Boolean = false,
    val isPushing: Boolean = false,
    val isPulling: Boolean = false,
    val isSynchronizing: Boolean = false,
    val hasMoreHistory: Boolean = false,
    val discardRequest: DiscardRequest? = null,
    val diff: DiffViewState? = null,
    val commitView: CommitViewState? = null,
    val resetRequest: ResetPreview? = null
)

/** The file whose changes are displayed; [diff] is null while it is being read. */
data class DiffViewState(val filePath: String, val source: DiffSource, val diff: FileDiff? = null)

data class DiscardRequest(val files: List<String>, val allUnstaged: Boolean)

/** The commit whose details are displayed; [details] is null while they are being read. */
data class CommitViewState(val hash: String, val details: CommitDetails? = null)
