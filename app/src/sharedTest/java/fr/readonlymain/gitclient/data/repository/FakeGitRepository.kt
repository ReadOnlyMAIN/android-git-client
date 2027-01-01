package fr.readonlymain.gitclient.data.repository

import kotlinx.coroutines.CompletableDeferred
import fr.readonlymain.gitclient.data.model.BlockChoice
import fr.readonlymain.gitclient.data.model.FileConflict
import fr.readonlymain.gitclient.data.model.MergeState
import fr.readonlymain.gitclient.data.model.Resolution
import fr.readonlymain.gitclient.data.model.ResolvedFile
import fr.readonlymain.gitclient.data.model.ResetMode
import fr.readonlymain.gitclient.data.model.ResetPreview
import fr.readonlymain.gitclient.data.model.Branch
import fr.readonlymain.gitclient.data.model.CloneResult
import fr.readonlymain.gitclient.data.model.CommitDetails
import fr.readonlymain.gitclient.data.model.CommitInfo
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.data.model.FileDiff
import fr.readonlymain.gitclient.data.model.GitConfig
import fr.readonlymain.gitclient.data.model.GitCredential
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.RepositoryStatus

class FakeGitRepository : GitRepository {
    var currentBranch = "main"
    /** Keeps a checkout or a push running until completed. */
    var hold: CompletableDeferred<Unit>? = null

    override suspend fun getCurrentBranch(repoPath: String): Result<String> = handleResult(currentBranch)
    val deletions = mutableListOf<Pair<String, Boolean>>()
    var commitsToReturn = listOf<CommitInfo>()
    var branchesToReturn = listOf<String>()
    var statusToReturn = mapOf("unstaged" to emptySet<String>(), "staged" to emptySet<String>())
    var trackingStatusToReturn = Pair(0, 0)
    var shouldFail = false
    var lastError = "Fake Repository Error"

    var lastActionCalled: String? = null

    var detailsToReturn: CommitDetails? = null
    override suspend fun getCommitDetails(
        repoPath: String,
        hash: String,
        includeStats: Boolean,
        onFilesReady: (suspend (CommitDetails) -> Unit)?
    ): CommitDetails {
        lastActionCalled = "getCommitDetails"
        check(!shouldFail) { lastError }
        return requireNotNull(detailsToReturn)
    }

    var previewToReturn: ResetPreview? = null
    override suspend fun getResetPreview(repoPath: String, hash: String): ResetPreview {
        lastActionCalled = "getResetPreview"
        check(!shouldFail) { lastError }
        return requireNotNull(previewToReturn)
    }

    override suspend fun reset(repoPath: String, preview: ResetPreview, mode: ResetMode): Result<Unit> {
        lastActionCalled = "reset"
        return handleResult(Unit)
    }

    var diffToReturn = FileDiff()
    override suspend fun getDiff(repoPath: String, filePath: String, source: DiffSource): FileDiff {
        lastActionCalled = "getDiff"
        check(!shouldFail) { lastError }
        return diffToReturn
    }
    var lastFilePatterns: List<String>? = null

    private fun <T> handleResult(value: T): Result<T> {
        return if (shouldFail) Result.failure(Exception(lastError)) else Result.success(value)
    }

    override suspend fun cloneRepo(
        url: String,
        credentials: List<GitCredential>,
        localPath: String,
        onProgress: (String, Float) -> Unit
    ): Result<CloneResult> {
        lastActionCalled = "cloneRepo"
        onProgress("Cloning...", 0.5f)
        return handleResult(CloneResult(url, "/fake/path", "fake_user"))
    }

    override suspend fun importExistingRepo(localPath: String): Result<CloneResult> {
        lastActionCalled = "importExistingRepo"
        return handleResult(CloneResult("https://fake.url", "/fake/path", ""))
    }

    override suspend fun getBranchesFullRefs(repoPath: String): Result<List<String>> {
        lastActionCalled = "getBranchesFullRefs"
        return handleResult(branchesToReturn)
    }

    override suspend fun checkoutBranch(repoPath: String, branch: Branch): Result<String> {
        lastActionCalled = "checkoutBranch"
        hold?.await()
        if (!shouldFail) currentBranch = branch.name
        return handleResult(branch.name)
    }

    override suspend fun createBranch(
        repoPath: String,
        newBranchName: String,
        sourceBranch: Branch,
        force: Boolean
    ): Result<Unit> {
        lastActionCalled = "createBranch"
        return handleResult(Unit)
    }

    override suspend fun deleteBranch(
        repoPath: String,
        branch: Branch,
        credentials: List<GitCredential>,
        deleteRemote: Boolean,
        forceDelete: Boolean
    ): Result<Unit> {
        lastActionCalled = "deleteBranch"
        hold?.await()
        deletions += branch.name to deleteRemote
        return handleResult(Unit)
    }

    override suspend fun getTrackingStatus(
        repoPath: String,
        branchName: String
    ): Result<Pair<Int, Int>> {
        lastActionCalled = "getTrackingStatus"
        return handleResult(trackingStatusToReturn)
    }

    override suspend fun fetch(repoPath: String, credentials: List<GitCredential>, onProgress: (String, Float) -> Unit): Result<Unit> {
        lastActionCalled = "fetch"
        return handleResult(Unit)
    }

    override suspend fun pull(repoPath: String, credentials: List<GitCredential>, identity: GitConfig, onProgress: (String, Float) -> Unit): Result<Unit> {
        lastActionCalled = "pull"
        return handleResult(Unit)
    }

    override suspend fun push(repoPath: String, credentials: List<GitCredential>, onProgress: (String, Float) -> Unit): Result<Unit> {
        lastActionCalled = "push"
        hold?.await()
        return handleResult(Unit)
    }

    override suspend fun deleteRepositoryFiles(repoPath: String): Result<Unit> {
        lastActionCalled = "deleteRepositoryFiles"
        return handleResult(Unit)
    }

    override suspend fun abortOperation(repoPath: String): Result<Unit> {
        lastActionCalled = "abortOperation"
        return handleResult(Unit)
    }

    override suspend fun getCommits(repoPath: String, branchName: String?, limit: Int): List<CommitInfo> {
        lastActionCalled = "getCommits"
        return commitsToReturn
    }

    var mergeState: MergeState? = null
    var conflictToReturn: FileConflict? = null
    var lastBlockChoices: List<BlockChoice>? = null

    override suspend fun getMergeState(repoPath: String) = mergeState

    override suspend fun getConflict(repoPath: String, filePath: String) = conflictToReturn!!

    override suspend fun resolveBlocks(
        repoPath: String, filePath: String, version: String, choices: List<BlockChoice>
    ): Result<Unit> {
        lastBlockChoices = choices
        mergeState = mergeState?.copy(
            unresolved = emptyList(), resolved = listOf(ResolvedFile(filePath, Resolution.BLOCKS))
        )
        return Result.success(Unit)
    }

    override suspend fun getRepoStatus(repoPath: String): RepositoryStatus {
        lastActionCalled = "getRepoStatus"
        return RepositoryStatus.fromMap(statusToReturn)
    }

    override suspend fun resetRepository(repoPath: String): Result<Unit> {
        lastActionCalled = "resetRepository"
        return handleResult(Unit)
    }

    override suspend fun discardFiles(repoPath: String, filePatterns: List<String>): Result<Unit> {
        lastActionCalled = "discardFiles"
        hold?.await()
        lastFilePatterns = filePatterns
        return handleResult(Unit)
    }

    override suspend fun stageFiles(repoPath: String, filePatterns: List<String>): Result<Unit> {
        lastActionCalled = "stageFiles"
        lastFilePatterns = filePatterns
        return handleResult(Unit)
    }

    override suspend fun stageAll(repoPath: String): Result<Unit> {
        lastActionCalled = "stageAll"
        return handleResult(Unit)
    }

    override suspend fun unstageFiles(repoPath: String, filePatterns: List<String>?): Result<Unit> {
        lastActionCalled = "unstageFiles"
        lastFilePatterns = filePatterns
        return handleResult(Unit)
    }

    override suspend fun commit(
        repoPath: String,
        gitConfig: GitConfig,
        message: String
    ): Result<Unit> {
        lastActionCalled = "commit"
        return handleResult(Unit)
    }

    override suspend fun editRepository(repo: Repository): Result<Unit> {
        lastActionCalled = "editRepository"
        return handleResult(Unit)
    }
}
