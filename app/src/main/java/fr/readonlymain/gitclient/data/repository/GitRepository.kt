package fr.readonlymain.gitclient.data.repository

import fr.readonlymain.gitclient.data.model.RepositorySummary
import fr.readonlymain.gitclient.data.model.ResetMode
import fr.readonlymain.gitclient.data.model.ResetPreview
import fr.readonlymain.gitclient.data.model.CommitDetails
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.data.model.FileDiff
import fr.readonlymain.gitclient.data.model.BlockSelection
import fr.readonlymain.gitclient.data.model.BlockChoice
import fr.readonlymain.gitclient.data.model.ConflictSide
import fr.readonlymain.gitclient.data.model.FileConflict
import fr.readonlymain.gitclient.data.model.MergeState
import fr.readonlymain.gitclient.data.model.MergePreview
import fr.readonlymain.gitclient.data.model.Branch
import fr.readonlymain.gitclient.data.model.CloneResult
import fr.readonlymain.gitclient.data.model.CommitInfo
import fr.readonlymain.gitclient.data.model.GitConfig
import fr.readonlymain.gitclient.data.model.GitCredential
import fr.readonlymain.gitclient.data.model.MergeMethod
import fr.readonlymain.gitclient.data.model.MergeOutcome
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.RepositoryStatus
import fr.readonlymain.gitclient.data.model.WorkspaceSnapshot
import fr.readonlymain.gitclient.data.model.branchesFromRefs
import kotlin.coroutines.cancellation.CancellationException

const val DEFAULT_HISTORY_LIMIT = 200

private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

/**
 * Interface defining the Git operations supported by the application.
 */
interface GitRepository {
    /** A zero history limit skips the branch log when the graph is requested separately. */
    suspend fun readWorkspace(repoPath: String, historyLimit: Int = DEFAULT_HISTORY_LIMIT): WorkspaceSnapshot {
        val branch = getCurrentBranch(repoPath).getOrThrow()
        val branches = getBranches(repoPath).getOrThrow()
        val commits = if (historyLimit > 0) getCommits(repoPath, branch, historyLimit) else emptyList()
        val (ahead, behind) = getTrackingStatus(repoPath, branch).getOrThrow()
        return WorkspaceSnapshot(branch, branches, commits, ahead, behind, getRepoStatus(repoPath))
    }

    /** What the list of repositories shows, without reading the history or the branch list. */
    suspend fun readSummary(repoPath: String): Result<RepositorySummary> = runCatchingCancellable {
        val branch = getCurrentBranch(repoPath).getOrThrow()
        // A branch without a remote has nothing to push or pull.
        val (ahead, behind) = getTrackingStatus(repoPath, branch).getOrDefault(0 to 0)
        RepositorySummary(branch, ahead, behind, getRepoStatus(repoPath).changedFiles.size)
    }

    suspend fun getBranches(repoPath: String): Result<List<Branch>> =
        getBranchesFullRefs(repoPath).map { branchesFromRefs(it) }

    /** Actual symbolic branch, or the object ID when HEAD is detached. */
    suspend fun getCurrentBranch(repoPath: String): Result<String>

    /**
     * Clones a Git repository to a local directory.
     */
    suspend fun cloneRepo(
        url: String,
        credentials: List<GitCredential>,
        localPath: String,
        onProgress: (String, Float) -> Unit
    ): Result<CloneResult>

    /**
     * Imports an existing Git repository from a given local path.
     */
    suspend fun importExistingRepo(localPath: String): Result<CloneResult>

    /**
     * Retrieves the list of all branch references (local and remote).
     */
    suspend fun getBranchesFullRefs(repoPath: String): Result<List<String>>

    /**
     * Switches the working directory to the specified branch.
     */
    suspend fun checkoutBranch(repoPath: String, branch: Branch): Result<String>

    /**
     * Creates a new branch.
     */
    suspend fun createBranch(
        repoPath: String,
        newBranchName: String,
        sourceBranch: Branch,
        force: Boolean = false
    ): Result<Unit>

    /**
     * Deletes the specified branch.
     */
    suspend fun deleteBranch(
        repoPath: String,
        branch: Branch,
        credentials: List<GitCredential>,
        deleteRemote: Boolean = false,
        forceDelete: Boolean = false
    ): Result<Unit>

    /**
     * Merges [branch] into the checked-out one. A merge with conflicts is undone and reported.
     * [identity] signs the merge commit, when there is one.
     */
    suspend fun merge(
        repoPath: String, branch: Branch, method: MergeMethod, identity: GitConfig, message: String? = null
    ): Result<MergeOutcome> =
        Result.failure(UnsupportedOperationException("Merging is not supported"))

    /**
     * Gets the number of commits ahead and behind the remote tracking branch.
     */
    suspend fun getTrackingStatus(repoPath: String, branchName: String): Result<Pair<Int, Int>>

    /**
     * Fetches updates from the remote repository.
     */
    suspend fun fetch(
        repoPath: String,
        credentials: List<GitCredential>,
        onProgress: (String, Float) -> Unit = { _, _ -> }
    ): Result<Unit>

    /**
     * Pulls changes from the remote repository and merges them into the current branch.
     * [identity] signs the commits this creates; without it, only a fast-forward is allowed.
     */
    suspend fun pull(
        repoPath: String,
        credentials: List<GitCredential>,
        identity: GitConfig = GitConfig(),
        onProgress: (String, Float) -> Unit = { _, _ -> }
    ): Result<Unit>

    /**
     * Pushes local commits to the remote repository.
     */
    suspend fun push(
        repoPath: String,
        credentials: List<GitCredential>,
        onProgress: (String, Float) -> Unit = { _, _ -> }
    ): Result<Unit>

    /**
     * At most [limit] commits reachable from every branch, newest first. Commits only reachable from
     * the branches in [hidden] are left out; the current branch is never hidden.
     */
    suspend fun getGraph(repoPath: String, limit: Int, hidden: Set<String>): List<CommitInfo> =
        getCommits(repoPath, null, limit)

    /**
     * Retrieves the list of commits from a specific branch or the current HEAD.
     */
    suspend fun getCommits(
        repoPath: String,
        branchName: String? = null,
        limit: Int = DEFAULT_HISTORY_LIMIT
    ): List<CommitInfo>

    /**
     * Gets the status of the working directory (staged vs unstaged files).
     */
    suspend fun getRepoStatus(repoPath: String): RepositoryStatus

    /** Delivers the message and changed paths before reachability and optional line statistics. */
    suspend fun getCommitDetails(
        repoPath: String,
        hash: String,
        includeStats: Boolean = true,
        onFilesReady: (suspend (CommitDetails) -> Unit)? = null
    ): CommitDetails

    suspend fun getResetPreview(repoPath: String, hash: String): ResetPreview

    /** Fails if the repository no longer matches [preview]. */
    suspend fun reset(repoPath: String, preview: ResetPreview, mode: ResetMode): Result<Unit>

    suspend fun getDiff(repoPath: String, filePath: String, source: DiffSource): FileDiff

    /**
     * Performs a hard reset and cleans the working directory.
     */
    suspend fun resetRepository(repoPath: String): Result<Unit>

    /** Permanently deletes the working tree and Git data of a repository from storage. */
    suspend fun deleteRepositoryFiles(repoPath: String): Result<Unit>

    /** Aborts the merge or rebase in progress. */
    suspend fun abortOperation(repoPath: String): Result<Unit>

    /**
     * Restores the specified files to the last commit, staged or not. New files are deleted.
     */
    suspend fun discardFiles(repoPath: String, filePatterns: List<String>): Result<Unit>

    /**
     * Stages specific files for the next commit.
     */
    suspend fun stageFiles(repoPath: String, filePatterns: List<String>): Result<Unit>

    /**
     * Stages all changes in the working directory.
     */
    suspend fun stageAll(repoPath: String): Result<Unit>

    /**
     * Unstages specific files (reset from index).
     */
    suspend fun unstageFiles(repoPath: String, filePatterns: List<String>? = null): Result<Unit>

    /**
     * Creates a new commit with the staged changes.
     */
    suspend fun commit(repoPath: String, gitConfig: GitConfig, message: String): Result<Unit>

    suspend fun previewMerge(repoPath: String, branch: Branch): MergePreview =
        throw UnsupportedOperationException("Merging is not supported")

    /** The merge in progress and its conflicts, or null when there is none. */
    suspend fun getMergeState(repoPath: String): MergeState? = null
    suspend fun getConflict(repoPath: String, filePath: String): FileConflict =
        throw UnsupportedOperationException("Conflicts are not supported")
    suspend fun resolveBlocks(
        repoPath: String, filePath: String, version: String, choices: List<BlockChoice>
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Conflicts are not supported"))
    suspend fun resolveWithSide(repoPath: String, filePath: String, side: ConflictSide): Result<Unit> =
        Result.failure(UnsupportedOperationException("Conflicts are not supported"))
    suspend fun markResolved(repoPath: String, filePath: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("Conflicts are not supported"))
    suspend fun undoResolution(repoPath: String, filePath: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("Conflicts are not supported"))

    /**
     * Stages only the chosen blocks of each file, without touching the files themselves.
     */
    suspend fun stageBlocks(repoPath: String, blocks: Map<String, BlockSelection>): Result<Unit> =
        Result.failure(UnsupportedOperationException("Staging blocks is not supported"))

    /**
     * Commits exactly [files] and, while a merge is in progress, what it has already staged. The
     * index is only an implementation detail: it is adjusted to the selection first. The files in
     * [blocks] are committed partially.
     */
    suspend fun commitSelection(
        repoPath: String,
        gitConfig: GitConfig,
        message: String,
        files: Set<String>,
        blocks: Map<String, BlockSelection> = emptyMap()
    ): Result<Unit> = runCatchingCancellable {
        // Checked before the index changes.
        require(gitConfig.name.isNotBlank() && gitConfig.email.isNotBlank()) { "Git author name and email are required" }
        val status = getRepoStatus(repoPath)
        check(files.containsAll(status.conflicts)) { "Resolve and select all conflicts first" }
        if (!status.operationInProgress) {
            val excluded = status.staged - files
            if (excluded.isNotEmpty()) unstageFiles(repoPath, excluded.toList()).getOrThrow()
        }
        val whole = files - blocks.keys
        if (whole.isNotEmpty()) stageFiles(repoPath, whole.toList()).getOrThrow()
        if (blocks.isNotEmpty()) stageBlocks(repoPath, blocks.filterKeys { it in files }).getOrThrow()
        val prepared = getRepoStatus(repoPath)
        check(prepared.operationInProgress || prepared.staged.isNotEmpty()) { "There is nothing to commit" }
        commit(repoPath, gitConfig, message).getOrThrow()
    }

    /**
     * Updates the repository configuration (e.g., remote URL).
     */
    suspend fun editRepository(repo: Repository): Result<Unit>
}
