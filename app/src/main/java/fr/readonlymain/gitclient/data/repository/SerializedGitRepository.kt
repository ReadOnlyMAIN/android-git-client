package fr.readonlymain.gitclient.data.repository

import fr.readonlymain.gitclient.data.model.BlockChoice
import fr.readonlymain.gitclient.data.model.ConflictSide

import fr.readonlymain.gitclient.data.model.*
import javax.inject.Inject
import javax.inject.Singleton

/** Serialize reads as well as writes so snapshots never observe a half-written index. */
@Singleton
class SerializedGitRepository @Inject constructor(
    private val delegate: DefaultGitRepository,
    private val coordinator: RepositoryOperationCoordinator
) : GitRepository {
    override suspend fun readSummary(repoPath: String) = locked(repoPath) { delegate.readSummary(repoPath) }
    override suspend fun readWorkspace(repoPath: String, historyLimit: Int) =
        locked(repoPath) { delegate.readWorkspace(repoPath, historyLimit) }
    override suspend fun getBranches(repoPath: String) = locked(repoPath) { delegate.getBranches(repoPath) }
    override suspend fun getCurrentBranch(repoPath: String) = locked(repoPath) { delegate.getCurrentBranch(repoPath) }
    override suspend fun cloneRepo(url: String, credentials: List<GitCredential>, localPath: String, onProgress: (String, Float) -> Unit) =
        locked(localPath) { delegate.cloneRepo(url, credentials, localPath, onProgress) }
    override suspend fun importExistingRepo(localPath: String) = locked(localPath) { delegate.importExistingRepo(localPath) }
    override suspend fun getBranchesFullRefs(repoPath: String) = locked(repoPath) { delegate.getBranchesFullRefs(repoPath) }
    override suspend fun checkoutBranch(repoPath: String, branch: Branch) = locked(repoPath) { delegate.checkoutBranch(repoPath, branch) }
    override suspend fun createBranch(repoPath: String, newBranchName: String, sourceBranch: Branch, force: Boolean) =
        locked(repoPath) { delegate.createBranch(repoPath, newBranchName, sourceBranch, force) }
    override suspend fun deleteBranch(repoPath: String, branch: Branch, credentials: List<GitCredential>, deleteRemote: Boolean, forceDelete: Boolean) =
        locked(repoPath) { delegate.deleteBranch(repoPath, branch, credentials, deleteRemote, forceDelete) }
    override suspend fun merge(
        repoPath: String, branch: Branch, method: MergeMethod, identity: GitConfig, message: String?
    ) = locked(repoPath) { delegate.merge(repoPath, branch, method, identity, message) }
    override suspend fun previewMerge(repoPath: String, branch: Branch) =
        locked(repoPath) { delegate.previewMerge(repoPath, branch) }
    override suspend fun getTrackingStatus(repoPath: String, branchName: String) = locked(repoPath) { delegate.getTrackingStatus(repoPath, branchName) }
    override suspend fun fetch(repoPath: String, credentials: List<GitCredential>, onProgress: (String, Float) -> Unit) =
        locked(repoPath) { delegate.fetch(repoPath, credentials, onProgress) }
    override suspend fun pull(repoPath: String, credentials: List<GitCredential>, identity: GitConfig, onProgress: (String, Float) -> Unit) =
        locked(repoPath) { delegate.pull(repoPath, credentials, identity, onProgress) }
    override suspend fun push(repoPath: String, credentials: List<GitCredential>, onProgress: (String, Float) -> Unit) =
        locked(repoPath) { delegate.push(repoPath, credentials, onProgress) }
    override suspend fun getGraph(repoPath: String, limit: Int, hidden: Set<String>) =
        locked(repoPath) { delegate.getGraph(repoPath, limit, hidden) }
    override suspend fun getCommits(repoPath: String, branchName: String?, limit: Int) =
        locked(repoPath) { delegate.getCommits(repoPath, branchName, limit) }
    override suspend fun deleteRepositoryFiles(repoPath: String) =
        locked(repoPath) { delegate.deleteRepositoryFiles(repoPath) }
    override suspend fun abortOperation(repoPath: String) = locked(repoPath) { delegate.abortOperation(repoPath) }
    override suspend fun getCommitDetails(
        repoPath: String,
        hash: String,
        includeStats: Boolean,
        onFilesReady: (suspend (CommitDetails) -> Unit)?
    ) =
        locked(repoPath) { delegate.getCommitDetails(repoPath, hash, includeStats, onFilesReady) }
    override suspend fun getResetPreview(repoPath: String, hash: String) =
        locked(repoPath) { delegate.getResetPreview(repoPath, hash) }
    override suspend fun reset(repoPath: String, preview: ResetPreview, mode: ResetMode) =
        locked(repoPath) { delegate.reset(repoPath, preview, mode) }
    override suspend fun getDiff(repoPath: String, filePath: String, source: DiffSource) =
        locked(repoPath) { delegate.getDiff(repoPath, filePath, source) }
    override suspend fun getRepoStatus(repoPath: String) = locked(repoPath) { delegate.getRepoStatus(repoPath) }
    override suspend fun resetRepository(repoPath: String) = locked(repoPath) { delegate.resetRepository(repoPath) }
    override suspend fun discardFiles(repoPath: String, filePatterns: List<String>) = locked(repoPath) { delegate.discardFiles(repoPath, filePatterns) }
    override suspend fun stageFiles(repoPath: String, filePatterns: List<String>) = locked(repoPath) { delegate.stageFiles(repoPath, filePatterns) }
    override suspend fun stageAll(repoPath: String) = locked(repoPath) { delegate.stageAll(repoPath) }
    override suspend fun unstageFiles(repoPath: String, filePatterns: List<String>?) = locked(repoPath) { delegate.unstageFiles(repoPath, filePatterns) }
    override suspend fun commit(repoPath: String, gitConfig: GitConfig, message: String) = locked(repoPath) { delegate.commit(repoPath, gitConfig, message) }
    override suspend fun commitSelection(repoPath: String, gitConfig: GitConfig, message: String, files: Set<String>, blocks: Map<String, BlockSelection>) =
        locked(repoPath) { delegate.commitSelection(repoPath, gitConfig, message, files, blocks) }
    override suspend fun getMergeState(repoPath: String) = locked(repoPath) { delegate.getMergeState(repoPath) }
    override suspend fun getConflict(repoPath: String, filePath: String) =
        locked(repoPath) { delegate.getConflict(repoPath, filePath) }
    override suspend fun resolveBlocks(repoPath: String, filePath: String, version: String, choices: List<BlockChoice>) =
        locked(repoPath) { delegate.resolveBlocks(repoPath, filePath, version, choices) }
    override suspend fun resolveWithSide(repoPath: String, filePath: String, side: ConflictSide) =
        locked(repoPath) { delegate.resolveWithSide(repoPath, filePath, side) }
    override suspend fun markResolved(repoPath: String, filePath: String) =
        locked(repoPath) { delegate.markResolved(repoPath, filePath) }
    override suspend fun undoResolution(repoPath: String, filePath: String) =
        locked(repoPath) { delegate.undoResolution(repoPath, filePath) }
    override suspend fun stageBlocks(repoPath: String, blocks: Map<String, BlockSelection>) =
        locked(repoPath) { delegate.stageBlocks(repoPath, blocks) }
    override suspend fun editRepository(repo: Repository) = locked(repo.localPath) { delegate.editRepository(repo) }

    private suspend fun <T> locked(path: String, operation: suspend () -> T): T = coordinator.withRepository(path, operation)
}
