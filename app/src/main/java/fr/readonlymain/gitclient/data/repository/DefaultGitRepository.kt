package fr.readonlymain.gitclient.data.repository

import fr.readonlymain.gitclient.data.model.RepositorySummary
import java.util.concurrent.ConcurrentHashMap
import fr.readonlymain.gitclient.data.ssh.SshAccess
import fr.readonlymain.gitclient.data.ssh.SavedSshAccess
import org.eclipse.jgit.api.TransportConfigCallback
import fr.readonlymain.gitclient.data.model.ResetMode
import fr.readonlymain.gitclient.data.model.ResetPreview
import fr.readonlymain.gitclient.data.model.BlockSelection
import fr.readonlymain.gitclient.data.model.BlockChoice
import fr.readonlymain.gitclient.data.model.ConflictSide
import fr.readonlymain.gitclient.data.model.FileConflict
import fr.readonlymain.gitclient.data.model.MergeState
import fr.readonlymain.gitclient.data.model.MergePreview
import fr.readonlymain.gitclient.data.model.Branch
import fr.readonlymain.gitclient.data.model.CloneResult
import fr.readonlymain.gitclient.data.model.CommitDetails
import fr.readonlymain.gitclient.data.model.CommitInfo
import fr.readonlymain.gitclient.data.model.CommitStatus
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.data.model.FileDiff
import fr.readonlymain.gitclient.data.model.FileChange
import fr.readonlymain.gitclient.data.model.GitConfig
import fr.readonlymain.gitclient.data.model.GitCredential
import fr.readonlymain.gitclient.data.model.MergeMethod
import fr.readonlymain.gitclient.data.model.MergeOutcome
import fr.readonlymain.gitclient.data.model.Repository as SavedRepository
import fr.readonlymain.gitclient.data.model.RepositoryStatus
import fr.readonlymain.gitclient.data.model.WorkspaceSnapshot
import fr.readonlymain.gitclient.data.model.branchesFromRefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.eclipse.jgit.api.CreateBranchCommand
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.api.ListBranchCommand
import org.eclipse.jgit.api.MergeCommand
import org.eclipse.jgit.api.MergeResult
import org.eclipse.jgit.api.PullResult
import org.eclipse.jgit.api.RebaseCommand
import org.eclipse.jgit.api.RebaseResult
import org.eclipse.jgit.api.ResetCommand
import org.eclipse.jgit.lib.BranchConfig
import org.eclipse.jgit.lib.BranchTrackingStatus
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.ProgressMonitor
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.lib.RepositoryState
import org.eclipse.jgit.revwalk.DateRevQueue
import org.eclipse.jgit.revwalk.RevCommit
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.transport.RefSpec
import org.eclipse.jgit.transport.RemoteConfig
import org.eclipse.jgit.transport.RemoteRefUpdate
import org.eclipse.jgit.treewalk.TreeWalk
import java.io.File
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manager class responsible for handling Git operations such as cloning remote repositories
 * and importing existing local repositories.
 *
 * This class leverages the JGit library to perform git actions and provides integration
 * resolution by resolving paths. It supports both public
 * anonymous access and authenticated access using [GitCredential].
 *
 */
@Singleton
class DefaultGitRepository(
    private val network: LocalNetworkGate,
    private val ssh: SshAccess = SshAccess.None
) : GitRepository {
    @Inject
    constructor(gate: AndroidLocalNetworkGate, sshAccess: SavedSshAccess) : this(gate as LocalNetworkGate, sshAccess)

    /** Without any consent to ask for, as on the JVM. */
    constructor() : this(LocalNetworkGate.Open)

    private companion object {
        const val NO_REMOTE_URL = "Unknown distant URL."
        const val CLOCK_SKEW_SECONDS = 86_400
        val ABANDONED_PACK = Regex("incoming_.*\\.(pack|idx)")
    }

    override suspend fun getCurrentBranch(repoPath: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                Git.open(File(repoPath)).use { Result.success(it.repository.branch) }
            } catch (e: Exception) {
                e.preserveCancellation()
                Result.failure(e)
            }
        }

    override suspend fun readSummary(repoPath: String): Result<RepositorySummary> =
        withContext(Dispatchers.IO) {
            try {
                Git.open(File(repoPath)).use { git ->
                    val branch = git.repository.branch
                    val (ahead, behind) = try {
                        trackingOf(git.repository, branch)
                    } catch (e: Exception) {
                        e.preserveCancellation()
                        0 to 0
                    }
                    ensureActive()
                    Result.success(RepositorySummary(branch, ahead, behind, statusOf(git).changedFiles.size))
                }
            } catch (e: Exception) {
                e.preserveCancellation()
                Result.failure(e)
            }
        }

    override suspend fun readWorkspace(repoPath: String, historyLimit: Int): WorkspaceSnapshot =
        withContext(Dispatchers.IO) {
            Git.open(File(repoPath)).use { git ->
                val branch = git.repository.branch
                val (ahead, behind) = trackingOf(git.repository, branch)
                WorkspaceSnapshot(
                    branch = branch,
                    branches = branchesOf(git),
                    commits = historyOf(git.repository, branch, historyLimit),
                    ahead = ahead,
                    behind = behind,
                    status = statusOf(git)
                )
            }
        }

    //region Repo Management
    /**
     * Clones a Git repository to a local directory.
     *
     * This function attempts to clone a repository using a list of potential credentials,
     * starting with an anonymous (public) attempt. It creates an owned subfolder
     * inside the validated local destination.
     *
     * @param url The remote Git repository URL to clone.
     * @param credentials A list of [GitCredential] to attempt for authentication if public access fails.
     * @param localPath The local filesystem directory where the repository should be cloned.
     * @param onProgress A callback invoked during the cloning process, providing a status message (String)
     * and the progress ratio (Float, ranging from 0.0 to 1.0, or -1.0 if progress is indeterminate).
     * @return A [CloneResult] indicating the success or failure of the operation, including the local path or an error message.
     */
    override suspend fun cloneRepo(
        url: String,
        credentials: List<GitCredential>,
        localPath: String,
        onProgress: (String, Float) -> Unit
    ): Result<CloneResult> = withContext(Dispatchers.IO) {
        val attempts = try {
            requireLocalDirectory(localPath, writable = true)
            credentialAttempts(url, credentials)
        } catch (e: Exception) {
            e.preserveCancellation()
            return@withContext Result.failure(e)
        }
        val folderName = url.trimEnd('/').substringAfterLast('/').substringAfterLast(':').removeSuffix(".git")
        if (!folderName.matches(Regex("[A-Za-z0-9._-]+")) || folderName in setOf(".", "..", ".git")) {
            return@withContext Result.failure(IllegalArgumentException("Invalid repository folder name"))
        }
        val localFolder = File(localPath, folderName)

        // Atomic ownership reservation: never clean a pre-existing directory.
        if (!localFolder.mkdir()) {
            return@withContext Result.failure(Exception("Folder already exists."))
        }

        try {
            network.awaitAccess(url)
            val transport = safeGitTransport(ssh.sessionFactory())
            var lastFailure: Exception? = null
            for ((index, cred) in attempts.withIndex()) {
                coroutineContext.ensureActive()
                try {
                    if (index > 0 && localFolder.exists()) {
                        deleteOwnedCloneDirectory(localFolder)
                        check(localFolder.mkdir()) { "Cannot recreate clone directory" }
                    }

                    val statusText = if (cred == null) "Public access attempt..."
                        else "Trying with ${cred.accountName}..."
                    onProgress(statusText, -1f)

                    val cloneCommand = Git.cloneRepository()
                        .setURI(url)
                        .setDirectory(localFolder)
                        .setTransportConfigCallback(transport)

                    if (cred != null) {
                        cloneCommand.setCredentialsProvider(scopedCredentials(cred))
                    }

                    cloneCommand.setProgressMonitor(TransferProgressMonitor(coroutineContext, onProgress))

                    cloneCommand.call().use { }
                    coroutineContext.ensureActive()
                    return@withContext Result.success(
                        CloneResult(url, localFolder.canonicalPath, cred?.username ?: "")
                    )
                } catch (e: Exception) {
                    e.preserveCancellation()
                    val failure = classifyGitFailure(e)
                    if (failure.kind != GitFailureKind.AUTHENTICATION) throw failure
                    lastFailure = failure
                }
            }
            throw lastFailure ?: GitOperationException(GitFailureKind.AUTHENTICATION, "Authentication failed")
        } catch (e: Exception) {
            try {
                if (localFolder.exists()) deleteOwnedCloneDirectory(localFolder)
            } catch (cleanup: Exception) {
                e.addSuppressed(cleanup)
            }
            e.preserveCancellation()
            Result.failure(classifyGitFailure(e))
        }
    }

    /**
     * Imports an existing Git repository from a given directory URI.
     *
     * This function verifies if the selected directory contains a valid `.git` folder,
     * opens the repository to extract the remote "origin" URL, and returns the result.
     *
     * @param localPath The local directory to be imported as a repository.
     * @return A [CloneResult] containing the success status, the remote URL (as the message),
     * and the absolute path to the local folder.
     */
    override suspend fun importExistingRepo(
        localPath: String
    ): Result<CloneResult> = withContext(Dispatchers.IO) {
        val folder = try {
            requireLocalDirectory(localPath)
        } catch (e: Exception) {
            e.preserveCancellation()
            return@withContext Result.failure(e)
        }
        val gitDir = File(folder, ".git")

        if (!gitDir.exists()) {
            return@withContext Result.failure(
                Exception(
                    "Selected folder isn't a valid Git repository (no .git folder found)."
                )
            )
        }

        try {
            Git.open(folder).use { git ->
                val remoteUrl = git.repository.config.getString("remote", "origin", "url") ?: NO_REMOTE_URL
                Result.success(CloneResult(remoteUrl, folder.canonicalPath, ""))
            }
        } catch (e: Exception) {
            e.preserveCancellation()
            Result.failure(Exception("Can't open repository: ${e.localizedMessage}"))
        }
    }
    //endregion

    override suspend fun deleteRepositoryFiles(repoPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            deleteRepositoryDirectory(File(repoPath))
            Result.success(Unit)
        } catch (e: Exception) {
            e.preserveCancellation()
            Result.failure(e)
        }
    }

    //region Branch Management
    override suspend fun getBranches(repoPath: String): Result<List<Branch>> = withContext(Dispatchers.IO) {
        try {
            Git.open(File(repoPath)).use { git -> Result.success(branchesOf(git)) }
        } catch (e: Exception) {
            e.preserveCancellation()
            Result.failure(classifyGitFailure(e))
        }
    }

    private fun branchesOf(git: Git): List<Branch> {
        val refs = git.branchList().setListMode(ListBranchCommand.ListMode.ALL).call().map { it.name }
        val upstreams = refs.filter { it.startsWith(Constants.R_HEADS) }.associate { ref ->
            val name = ref.removePrefix(Constants.R_HEADS)
            name to BranchConfig(git.repository.config, name).remoteTrackingBranch
        }
        return branchesFromRefs(refs, upstreams)
    }

    override suspend fun getBranchesFullRefs(repoPath: String): Result<List<String>> =
        withContext(Dispatchers.IO) {
            try {
                Git.open(File(repoPath)).use { git ->
                    Result.success(
                        git.branchList().setListMode(ListBranchCommand.ListMode.ALL)
                            .call()
                            .map { ref ->
                                ref.name
                            }
                    )
                }
            } catch (e: Exception) {
                e.preserveCancellation()
                Result.failure(e)
            }
        }

    override suspend fun checkoutBranch(repoPath: String, branch: Branch): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                Git.open(File(repoPath)).use { git ->
                    val remoteRef = branch.remoteRef
                    if (branch.isLocal || remoteRef == null) {
                        git.checkout().setName(branch.name).call()
                    } else {
                        checkoutRemoteBranch(git, remoteRef)
                    }
                    Result.success(git.repository.branch)
                }
            } catch (e: Exception) {
                e.preserveCancellation()
                Result.failure(Exception("Error while checkout on ${branch.name}: ${e.localizedMessage}", e))
            }
        }

    private fun checkoutRemoteBranch(git: Git, remoteRef: String) {
        val localName = remoteRef.removePrefix(Constants.R_REMOTES).substringAfter('/')
        val localRef = Constants.R_HEADS + localName
        if (git.repository.exactRef(localRef) != null) {
            val upstream = BranchConfig(git.repository.config, localName).remoteTrackingBranch
            check(upstream == null || upstream == remoteRef) {
                "Local branch $localName already exists and tracks ${upstream?.removePrefix(Constants.R_REMOTES)}"
            }
            git.checkout().setName(localName).call()
            return
        }
        try {
            git.checkout().setName(localName).setCreateBranch(true).setStartPoint(remoteRef)
                .setUpstreamMode(CreateBranchCommand.SetupUpstreamMode.TRACK).call()
        } catch (e: Exception) {
            // JGit creates the branch before touching the working tree: undo it if the switch failed.
            try {
                if (git.repository.fullBranch != localRef && git.repository.exactRef(localRef) != null) {
                    git.branchDelete().setBranchNames(localName).setForce(true).call()
                }
            } catch (cleanup: Exception) {
                e.addSuppressed(cleanup)
            }
            throw e
        }
    }

    override suspend fun createBranch(
        repoPath: String,
        newBranchName: String,
        sourceBranch: Branch,
        force: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val name = newBranchName.trim()
            require(Repository.isValidRefName(Constants.R_HEADS + name)) { "Invalid branch name: $name" }
            Git.open(File(repoPath)).use { git ->
                // Moving the checked-out branch would leave the index and files behind.
                require(git.repository.fullBranch != Constants.R_HEADS + name) {
                    "Cannot overwrite the checked-out branch"
                }
                val startPoint = sourceBranch.localRef ?: sourceBranch.remoteRef ?: sourceBranch.name
                val command = git.branchCreate().setName(name).setStartPoint(startPoint).setForce(force)
                if (startPoint.startsWith(Constants.R_REMOTES)) {
                    // Track only the branch of the same name, never e.g. main from a feature branch.
                    val sameName = startPoint.removePrefix(Constants.R_REMOTES).substringAfter('/') == name
                    command.setUpstreamMode(
                        if (sameName) CreateBranchCommand.SetupUpstreamMode.TRACK
                        else CreateBranchCommand.SetupUpstreamMode.NOTRACK
                    )
                }
                command.call()
                Result.success(Unit)
            }
        } catch (e: Exception) {
            e.preserveCancellation()
            Result.failure(e)
        }
    }

    override suspend fun deleteBranch(
        repoPath: String,
        branch: Branch,
        credentials: List<GitCredential>,
        deleteRemote: Boolean,
        forceDelete: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        var localDeleted = false
        try {
            Git.open(File(repoPath)).use { git ->
                // Delete local branch if it exists
                if (branch.isLocal) {
                    git.branchDelete()
                        .setBranchNames(branch.name)
                        .setForce(forceDelete)
                        .call()
                    localDeleted = true
                }

                if (deleteRemote && branch.isRemote) {
                    val remote = branch.remoteRef?.removePrefix("refs/remotes/")?.substringBefore("/") ?: "origin"
                    val url = remoteUrl(git.repository, remote, true)
                    network.awaitAccess(url)
                    val sessions = ssh.sessionFactory()
                    withRemoteCredentials(url, credentials) { provider, monitor ->
                        validatePushResults(git.push().setRemote(remote)
                            .setTransportConfigCallback(safeGitTransport(sessions))
                            .setRefSpecs(RefSpec(":refs/heads/${branch.remoteRef?.removePrefix("refs/remotes/")?.substringAfter('/') ?: branch.name}"))
                            .setCredentialsProvider(provider).setProgressMonitor(monitor).call())
                    }
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            e.preserveCancellation()
            Result.failure(if (localDeleted) PartialBranchDeletionException(true, e) else e)
        }
    }

    override suspend fun merge(
        repoPath: String,
        branch: Branch,
        method: MergeMethod,
        identity: GitConfig,
        message: String?
    ): Result<MergeOutcome> = withContext(Dispatchers.IO) {
        try {
            Git.open(File(repoPath)).use { git ->
                Result.success(
                    git.mergeBranch(branch, method, identity, abort = {
                        abortMerge(it)
                        it.repository.writeSquashCommitMsg(null)
                    }, message = message)
                )
            }
        } catch (e: Exception) {
            e.preserveCancellation()
            Result.failure(e)
        }
    }

    override suspend fun getTrackingStatus(
        repoPath: String,
        branchName: String
    ): Result<Pair<Int, Int>> =
        withContext(Dispatchers.IO) {
            try {
                Git.open(File(repoPath)).use { git -> Result.success(trackingOf(git.repository, branchName)) }
            } catch (e: Exception) {
                e.preserveCancellation()
                Result.failure(e)
            }
        }

    /** Without an upstream, "ahead" counts the commits that no remote branch contains yet. */
    private fun trackingOf(repo: Repository, branchName: String): Pair<Int, Int> {
        BranchTrackingStatus.of(repo, branchName)?.let { return it.aheadCount to it.behindCount }
        val head = repo.resolve(Constants.R_HEADS + branchName) ?: return 0 to 0
        val published = repo.refDatabase.getRefsByPrefix(Constants.R_REMOTES)
        if (published.isEmpty()) return 0 to 0
        RevWalk(repo).use { walk ->
            walk.markStart(walk.parseCommit(head))
            published.forEach { walk.markUninteresting(walk.parseCommit(it.objectId)) }
            return walk.count() to 0
        }
    }
    //endregion

    //region Remote Operations
    private fun remoteName(repo: Repository, push: Boolean = false): String {
        val config = repo.config
        val configured = (if (push) config.getString("branch", repo.branch, "pushRemote")
            ?: config.getString("remote", null, "pushDefault") else null)
            ?: config.getString("branch", repo.branch, "remote")
        if (configured != null) return configured
        val remotes = config.getSubsections("remote")
        return if ("origin" in remotes) "origin" else remotes.singleOrNull() ?: "origin"
    }

    private fun remoteUrl(repo: Repository, remote: String, push: Boolean = false): String {
        val remoteConfig = RemoteConfig(repo.config, remote)
        val urls = if (push && remoteConfig.pushURIs.isNotEmpty()) remoteConfig.pushURIs else remoteConfig.urIs
        require(urls.isNotEmpty()) { "Remote has no URL: $remote" }
        urls.forEach { validateRemoteUrl(it.toPrivateString()) }
        return urls.first().toPrivateString()
    }

    private fun validatePushResults(results: Iterable<org.eclipse.jgit.transport.PushResult>) {
        results.forEach { result ->
            result.remoteUpdates.forEach { update ->
                if (update.status != RemoteRefUpdate.Status.OK &&
                    update.status != RemoteRefUpdate.Status.UP_TO_DATE) {
                    throw GitOperationException(GitFailureKind.REJECTED,
                        "Push failed for ${update.remoteName}: ${update.status}")
                }
            }
        }
    }
    override suspend fun fetch(
        repoPath: String,
        credentials: List<GitCredential>,
        onProgress: (String, Float) -> Unit
    ): Result<Unit> =
        remoteOperation(repoPath, credentials, onProgress) { git, remote, transport, provider, monitor ->
            git.fetch().setRemote(remote).setRemoveDeletedRefs(true).setTransportConfigCallback(transport)
                .setCredentialsProvider(provider).setProgressMonitor(monitor).call()
        }

    override suspend fun pull(
        repoPath: String,
        credentials: List<GitCredential>,
        identity: GitConfig,
        onProgress: (String, Float) -> Unit
    ): Result<Unit> =
        remoteOperation(repoPath, credentials, onProgress) { git, remote, transport, provider, monitor ->
            check(git.repository.repositoryState == RepositoryState.SAFE) {
                "Finish or abort the current merge before pulling"
            }
            val command = git.pull().setRemote(remote).setTransportConfigCallback(transport)
                .setCredentialsProvider(provider).setProgressMonitor(monitor)
            if (identity.name.isNotBlank() && identity.email.isNotBlank()) {
                // JGit takes the identity of a merge from the configuration: set it in memory only.
                git.repository.config.setString("user", null, "name", identity.name)
                git.repository.config.setString("user", null, "email", identity.email)
            } else {
                command.setFastForward(MergeCommand.FastForwardMode.FF_ONLY)
            }
            val result = command.call()
            if (!result.isSuccessful) throw pullFailure(result)
        }

    private fun pullFailure(result: PullResult): GitOperationException {
        val merge = result.mergeResult
        val rebase = result.rebaseResult
        if (!merge?.conflicts.isNullOrEmpty() || rebase?.status == RebaseResult.Status.STOPPED) {
            return GitOperationException(GitFailureKind.CONFLICT,
                "Pull stopped on conflicts: resolve the conflicted files, stage them, then commit")
        }
        if (merge?.mergeStatus == MergeResult.MergeStatus.ABORTED) {
            return GitOperationException(GitFailureKind.REJECTED,
                "Set your name and email in Settings to merge the remote changes")
        }
        val blocking = merge?.failingPaths?.keys?.joinToString().orEmpty()
        val detail = if (blocking.isNotEmpty()) "local changes would be overwritten: $blocking"
            else "${merge?.mergeStatus ?: rebase?.status ?: "Unknown"}"
        return GitOperationException(GitFailureKind.REJECTED, "Pull failed: $detail")
    }

    override suspend fun push(
        repoPath: String,
        credentials: List<GitCredential>,
        onProgress: (String, Float) -> Unit
    ): Result<Unit> =
        remoteOperation(repoPath, credentials, onProgress, push = true) { git, remote, transport, provider, monitor ->
            val repo = git.repository
            val fullBranch = repo.fullBranch
            check(fullBranch != null && fullBranch.startsWith(Constants.R_HEADS)) {
                "Check out a branch before pushing"
            }
            val branch = repo.branch
            val publish = repo.config.getString("branch", branch, "merge") == null
            val command = git.push().setRemote(remote).setTransportConfigCallback(transport)
                .setCredentialsProvider(provider).setProgressMonitor(monitor)
            if (publish) command.setRefSpecs(RefSpec("$fullBranch:$fullBranch"))
            validatePushResults(command.call())
            if (publish) {
                repo.config.setString("branch", branch, "remote", remote)
                repo.config.setString("branch", branch, "merge", fullBranch)
                repo.config.save()
            }
        }

    private suspend fun remoteOperation(
        repoPath: String,
        credentials: List<GitCredential>,
        onProgress: (String, Float) -> Unit,
        push: Boolean = false,
        operation: (Git, String, TransportConfigCallback, org.eclipse.jgit.transport.CredentialsProvider?, ProgressMonitor) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            Git.open(File(repoPath)).use { git ->
                removeAbandonedPacks(git.repository)
                val remote = remoteName(git.repository, push)
                val url = remoteUrl(git.repository, remote, push)
                network.awaitAccess(url)
                val transport = safeGitTransport(ssh.sessionFactory())
                withRemoteCredentials(url, credentials, onProgress) { provider, monitor ->
                    operation(git, remote, transport, provider, monitor)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            e.preserveCancellation()
            Result.failure(classifyGitFailure(e))
        }
    }

    /**
     * JGit deletes its incoming pack when a transfer fails, but not when the process is killed.
     * The caller holds the repository lock, so no transfer of this app is writing one.
     */
    private fun removeAbandonedPacks(repo: Repository) {
        File(repo.directory, "objects")
            .listFiles { file -> file.isFile && ABANDONED_PACK.matches(file.name) }
            ?.forEach { it.delete() }
    }
    //endregion

    //region Commit Management
    private data class HistoryKey(
        val gitDirectory: String,
        val branch: String,
        val head: ObjectId?,
        val localRefs: Map<String, ObjectId>,
        val remoteRefs: Map<String, ObjectId>,
        val shallowCommits: Set<ObjectId>,
        val hidden: Set<String>?,
        val locale: Locale,
        val timeZone: TimeZone
    )

    private data class CachedHistory(
        val key: HistoryKey,
        val commits: List<CommitInfo>,
        val pending: List<ObjectId>
    )

    // Keep only the last branch history and the last graph, to bound retention across repositories.
    private val cachedHistory = ConcurrentHashMap<Boolean, CachedHistory>()

    /**
     * Returns at most [limit] commits of the branch and of the remote branches with the same name,
     * newest first. An unborn repository has no history; other failures propagate to the caller.
     */
    override suspend fun getCommits(
        repoPath: String,
        branchName: String?,
        limit: Int
    ): List<CommitInfo> =
        withContext(Dispatchers.IO) {
            try {
                Git.open(File(repoPath)).use { git ->
                    val target = if (branchName.isNullOrBlank()) git.repository.branch else branchName
                    historyOf(git.repository, target, limit)
                }
            } catch (e: Exception) {
                e.preserveCancellation()
                throw classifyGitFailure(e)
            }
        }

    override suspend fun getGraph(repoPath: String, limit: Int, hidden: Set<String>): List<CommitInfo> =
        withContext(Dispatchers.IO) {
            try {
                Git.open(File(repoPath)).use { git ->
                    historyOf(git.repository, git.repository.branch, limit, hidden)
                }
            } catch (e: Exception) {
                e.preserveCancellation()
                throw classifyGitFailure(e)
            }
        }

    /** With [hidden] null, only [branch] is logged; otherwise every branch but the hidden ones. */
    private suspend fun historyOf(
        repo: Repository,
        branch: String,
        limit: Int,
        hidden: Set<String>? = null
    ): List<CommitInfo> {
        if (limit <= 0) return emptyList()
        val context = currentCoroutineContext()
        val locale = Locale.getDefault()
        val formatter = SimpleDateFormat("dd/MM/yyyy HH:mm", locale)

        fun refs(prefix: String): Map<String, ObjectId> =
            repo.refDatabase.getRefsByPrefix(prefix).mapNotNull { ref ->
                ref.objectId?.let { ref.name to it }
            }.toMap()

        // Every local and remote tip can affect commit badges, even on other branches.
        val key = HistoryKey(
            gitDirectory = repo.directory.canonicalPath,
            branch = branch,
            head = repo.resolve(Constants.HEAD),
            localRefs = refs(Constants.R_HEADS),
            remoteRefs = refs(Constants.R_REMOTES),
            shallowCommits = repo.objectDatabase.shallowCommits.toSet(),
            hidden = hidden,
            locale = locale,
            timeZone = formatter.timeZone
        )
        val cached = cachedHistory[hidden != null]?.takeIf { it.key == key }
        val prefix = cached?.commits.orEmpty()
        if (prefix.size > limit) return prefix.subList(0, limit)
        if (prefix.size == limit || cached?.pending?.isEmpty() == true) return prefix

        fun shown(name: String) =
            if (hidden == null) name == branch else name == branch || name !in hidden
        val tips = buildList {
            key.localRefs.filterKeys { shown(it.removePrefix(Constants.R_HEADS)) }.values.forEach { add(it) }
            key.remoteRefs.filterKeys {
                !it.endsWith("/" + Constants.HEAD) &&
                    shown(it.removePrefix(Constants.R_REMOTES).substringAfter('/'))
            }.values.forEach { add(it) }
            if (isEmpty()) key.head?.let { add(it) }
        }
        // Save only the IDs at the page boundary. Never hold an open reader between scrolls.
        val pending = mutableListOf<ObjectId>()
        val page = RevWalk(repo).use { walk ->
            val queue = DateRevQueue()
            val seen = prefix.mapTo(HashSet()) { it.commitHash }
            fun enqueue(id: ObjectId) {
                if (seen.add(id.name)) queue.add(walk.parseCommit(id))
            }
            (cached?.pending ?: tips).forEach(::enqueue)
            val result = mutableListOf<RevCommit>()
            while (prefix.size + result.size < limit) {
                context.ensureActive()
                val commit = queue.next() ?: break
                result.add(commit)
                commit.parents.forEach(::enqueue)
            }
            while (true) pending.add(queue.next()?.copy() ?: break)
            result
        }
        if (page.isEmpty()) return prefix

        // If every starting point has the same known reachability, so do all its parents.
        val locals = key.localRefs.values.toSet()
        val remotes = key.remoteRefs.values.toSet()
        val commonStatus = when {
            tips.all { it in locals && it in remotes } -> CommitStatus.SYNCED
            remotes.isEmpty() && tips.all { it in locals } -> CommitStatus.LOCAL_ONLY
            locals.isEmpty() && tips.all { it in remotes } -> CommitStatus.REMOTE_ONLY
            inheritsSynced(prefix, page) -> CommitStatus.SYNCED
            else -> null
        }
        RevWalk(repo).use { walk ->
            val local = walk.newFlag("local")
            val remote = walk.newFlag("remote")
            if (commonStatus == null) {
                walk.isRetainBody = false
                walk.carry(local)
                walk.carry(remote)
                for ((ids, flag) in listOf(locals to local, remotes to remote)) {
                    ids.forEach { id ->
                        val commit = walk.parseCommit(id)
                        commit.add(flag)
                        walk.markStart(commit)
                    }
                }
                // Allow for skewed clocks on other branches.
                val oldest = page.minOf { it.commitTime } - CLOCK_SKEW_SECONDS
                for (commit in walk) {
                    context.ensureActive()
                    if (commit.commitTime < oldest) break
                }
            }

            val branchTips = (key.localRefs.map { it.key.removePrefix(Constants.R_HEADS) to it.value } +
                key.remoteRefs.filterKeys { !it.endsWith("/" + Constants.HEAD) }
                    .map { it.key.removePrefix(Constants.R_REMOTES) to it.value })
                .groupBy({ it.second.name }, { it.first })
            val commits = page.map { rev ->
                val status = commonStatus ?: walk.lookupCommit(rev).let { flagged ->
                    when {
                        flagged.has(local) && flagged.has(remote) -> CommitStatus.SYNCED
                        flagged.has(local) -> CommitStatus.LOCAL_ONLY
                        flagged.has(remote) -> CommitStatus.REMOTE_ONLY
                        else -> CommitStatus.UNKNOWN
                    }
                }
                val author = rev.authorIdent
                CommitInfo(
                    commitHash = rev.name,
                    authorName = author.name ?: "Unknown",
                    authorEmail = author.emailAddress ?: "",
                    commitMessage = rev.shortMessage,
                    commitDate = formatter.format(Date(rev.commitTime.toLong() * 1000)),
                    status = status,
                    commitTime = rev.commitTime.toLong(),
                    parents = rev.parents.map { it.name },
                    branches = branchTips[rev.name].orEmpty()
                )
            }
            context.ensureActive()
            return Collections.unmodifiableList(prefix + commits)
                .also { cachedHistory[hidden != null] = CachedHistory(key, it, pending) }
        }
    }

    /**
     * A parent of a synced commit is synced too. True when this alone settles the whole [page],
     * which spares deeper pages another walk from every ref. [page] lists children before parents.
     */
    private fun inheritsSynced(emitted: List<CommitInfo>, page: List<RevCommit>): Boolean {
        val synced = HashSet<String>()
        emitted.forEach { if (it.status == CommitStatus.SYNCED) synced.addAll(it.parents) }
        return page.all { commit ->
            (commit.name in synced).also { inherited ->
                if (inherited) commit.parents.forEach { synced.add(it.name) }
            }
        }
    }
    //endregion

    //region Status & Working Directory
    override suspend fun getRepoStatus(repoPath: String): RepositoryStatus =
        withContext(Dispatchers.IO) {
            Git.open(File(repoPath)).use { git -> statusOf(git) }
        }

    private fun changes(
        added: Set<String>,
        modified: Set<String>,
        deleted: Set<String>,
        conflicts: Set<String>
    ): Map<String, FileChange> = buildMap {
        added.forEach { put(it, FileChange.ADDED) }
        modified.forEach { put(it, FileChange.MODIFIED) }
        deleted.forEach { put(it, FileChange.DELETED) }
        conflicts.forEach { remove(it) }
    }

    private fun statusOf(git: Git): RepositoryStatus {
        val status = git.status().call()
        val conflicts = status.conflicting
        return RepositoryStatus(
            unstaged = status.modified + status.untracked + status.missing - conflicts,
            staged = status.added + status.changed + status.removed - conflicts,
            conflicts = conflicts,
            operationInProgress = git.repository.repositoryState != RepositoryState.SAFE,
            unstagedChanges = changes(status.untracked, status.modified, status.missing, conflicts),
            stagedChanges = changes(status.added, status.changed, status.removed, conflicts)
        )
    }

    override suspend fun getCommitDetails(
        repoPath: String,
        hash: String,
        includeStats: Boolean,
        onFilesReady: (suspend (CommitDetails) -> Unit)?
    ): CommitDetails =
        withContext(Dispatchers.IO) {
            Git.open(File(repoPath)).use { git -> git.readCommitDetails(hash, includeStats, onFilesReady) }
        }

    override suspend fun getResetPreview(repoPath: String, hash: String): ResetPreview =
        withContext(Dispatchers.IO) {
            Git.open(File(repoPath)).use { git -> git.readResetPreview(hash) }
        }

    override suspend fun reset(repoPath: String, preview: ResetPreview, mode: ResetMode): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                Git.open(File(repoPath)).use { git -> git.applyReset(preview, mode) }
                Result.success(Unit)
            } catch (e: Exception) {
                e.preserveCancellation()
                Result.failure(e)
            }
        }

    override suspend fun getDiff(repoPath: String, filePath: String, source: DiffSource): FileDiff =
        withContext(Dispatchers.IO) {
            Git.open(File(repoPath)).use { git -> git.readDiff(filePath, source) }
        }

    override suspend fun stageBlocks(repoPath: String, blocks: Map<String, BlockSelection>): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                Git.open(File(repoPath)).use { git -> Result.success(git.stageBlocks(blocks)) }
            } catch (e: Exception) {
                e.preserveCancellation()
                Result.failure(e)
            }
        }

    private suspend fun <T> withGit(repoPath: String, block: Git.() -> T): T =
        withContext(Dispatchers.IO) { Git.open(File(repoPath)).use(block) }

    private suspend fun change(repoPath: String, block: Git.() -> Unit): Result<Unit> = try {
        Result.success(withGit(repoPath, block))
    } catch (e: Exception) {
        e.preserveCancellation()
        Result.failure(e)
    }

    override suspend fun previewMerge(repoPath: String, branch: Branch): MergePreview =
        withGit(repoPath) { previewMerge(branch) }

    override suspend fun getMergeState(repoPath: String): MergeState? = withGit(repoPath) { readMergeState() }

    override suspend fun getConflict(repoPath: String, filePath: String): FileConflict =
        withGit(repoPath) { readConflict(filePath) }

    override suspend fun resolveBlocks(
        repoPath: String, filePath: String, version: String, choices: List<BlockChoice>
    ) = change(repoPath) { resolveBlocks(filePath, version, choices) }

    override suspend fun resolveWithSide(repoPath: String, filePath: String, side: ConflictSide) =
        change(repoPath) { resolveWithSide(filePath, side) }

    override suspend fun markResolved(repoPath: String, filePath: String) =
        change(repoPath) { markResolved(filePath) }

    override suspend fun undoResolution(repoPath: String, filePath: String) =
        change(repoPath) { undoResolution(filePath) }

    override suspend fun abortOperation(repoPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            Git.open(File(repoPath)).use { git ->
                val state = git.repository.repositoryState
                when {
                    state.isRebasing -> git.rebase().setOperation(RebaseCommand.Operation.ABORT).call()
                    state == RepositoryState.MERGING || state == RepositoryState.MERGING_RESOLVED -> abortMerge(git)
                    else -> error("There is no merge or rebase to abort")
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            e.preserveCancellation()
            Result.failure(e)
        }
    }

    private fun abortMerge(git: Git) {
        val repo = git.repository
        val status = git.status().call()
        val touched = status.added + status.changed + status.removed + status.conflicting
        if (touched.isNotEmpty()) {
            val reset = git.reset()
            touched.forEach { reset.addPath(it) }
            reset.call()
            val inHead = RevWalk(repo).use { walk ->
                val tree = walk.parseCommit(repo.resolve(Constants.HEAD)).tree
                touched.filter { path -> TreeWalk.forPath(repo, path, tree)?.use { true } == true }.toSet()
            }
            if (inHead.isNotEmpty()) {
                val checkout = git.checkout()
                inHead.forEach { checkout.addPath(it) }
                checkout.call()
            }
            (touched - inHead).forEach { path ->
                val file = checkedRepositoryFile(repo.workTree.path, path)
                check(file.delete() || !file.exists()) { "Cannot delete merged file: $path" }
            }
        }
        repo.writeMergeHeads(null)
        repo.writeMergeCommitMsg(null)
    }

    override suspend fun resetRepository(repoPath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                Git.open(File(repoPath)).use { git ->
                    git.reset().setMode(ResetCommand.ResetType.HARD).call()
                    git.clean().setCleanDirectories(true).setIgnore(true).call()
                    Result.success(Unit)
                }
            } catch (e: Exception) {
                e.preserveCancellation()
                Result.failure(e)
            }
        }

    override suspend fun discardFiles(repoPath: String, filePatterns: List<String>): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                Git.open(File(repoPath)).use { git ->
                    var status = git.status().call()
                    // While a merge is in progress, what it staged is part of the merge.
                    val merging = git.repository.repositoryState != RepositoryState.SAFE
                    val staged = if (merging) emptySet() else status.added + status.changed + status.removed
                    val trackedToCheckout = mutableListOf<String>()
                    val untrackedToDelete = mutableListOf<String>()

                    // Validate every path before making any mutation.
                    val allowed = status.modified + status.missing + status.untracked + staged - status.conflicting
                    filePatterns.forEach { path ->
                        checkedRepositoryFile(repoPath, path)
                        require(path in allowed) { "File has no change to discard: $path" }
                    }
                    val toUnstage = filePatterns.filter { it in staged }
                    if (toUnstage.isNotEmpty()) {
                        unstageFiles(repoPath, toUnstage).getOrThrow()
                        status = git.status().call()
                    }
                    filePatterns.forEach { path ->
                        if (status.untracked.contains(path)) {
                            untrackedToDelete.add(path)
                        } else if (path in status.modified || path in status.missing) {
                            trackedToCheckout.add(path)
                        }
                    }

                    if (trackedToCheckout.isNotEmpty()) {
                        val checkout = git.checkout()
                        trackedToCheckout.forEach { checkout.addPath(it) }
                        checkout.call()
                    }

                    untrackedToDelete.forEach { path ->
                        val file = checkedRepositoryFile(repoPath, path)
                        check(file.delete() || !file.exists()) { "Cannot delete untracked file: $path" }
                    }

                    Result.success(Unit)
                }
            } catch (e: Exception) {
                e.preserveCancellation()
                Result.failure(e)
            }
        }
    //endregion

    //region Index & Staging Management
    override suspend fun stageFiles(repoPath: String, filePatterns: List<String>): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                filePatterns.forEach { checkedRepositoryFile(repoPath, it) }
                Git.open(File(repoPath)).use { git ->
                    val status = git.status().call()
                    val addCommand = git.add()
                    val rmCommand = git.rm()
                    var hasAdd = false
                    var hasRm = false

                    filePatterns.forEach { pattern ->
                        val deleted = pattern in status.missing ||
                            pattern in status.conflicting && !File(repoPath, pattern).exists()
                        if (deleted) {
                            rmCommand.addFilepattern(pattern)
                            hasRm = true
                        } else {
                            addCommand.addFilepattern(pattern)
                            hasAdd = true
                        }
                    }

                    if (hasAdd) addCommand.call()
                    if (hasRm) rmCommand.call()
                    Result.success(Unit)
                }
            } catch (e: Exception) {
                e.preserveCancellation()
                Result.failure(e)
            }
        }

    override suspend fun stageAll(repoPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            Git.open(File(repoPath)).use { git ->
                val before = git.status().call()
                // "add ." would silently mark conflicted files, markers included, as resolved.
                if (before.conflicting.isEmpty()) {
                    git.add().addFilepattern(".").call()
                } else {
                    val changed = before.modified + before.untracked - before.conflicting
                    if (changed.isNotEmpty()) {
                        val add = git.add()
                        changed.forEach { add.addFilepattern(it) }
                        add.call()
                    }
                }
                val missing = git.status().call().missing - before.conflicting
                if (missing.isNotEmpty()) {
                    val rm = git.rm()
                    missing.forEach { rm.addFilepattern(it) }
                    rm.call()
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            e.preserveCancellation()
            Result.failure(e)
        }
    }

    override suspend fun unstageFiles(
        repoPath: String,
        filePatterns: List<String>?
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                if (filePatterns?.isEmpty() == true) return@withContext Result.success(Unit)
                filePatterns?.forEach { checkedRepositoryFile(repoPath, it) }
                Git.open(File(repoPath)).use { git ->
                    if (git.repository.resolve("HEAD") == null) {
                        // There is no tree to reset to before the initial commit.
                        val staged = git.status().call().added
                        val paths = filePatterns ?: staged.toList()
                        if (paths.isNotEmpty()) {
                            val remove = git.rm().setCached(true)
                            paths.filter { it in staged }.forEach { remove.addFilepattern(it) }
                            if (paths.any { it in staged }) remove.call()
                        }
                        return@withContext Result.success(Unit)
                    }
                    // A reset without paths would also drop the merge state.
                    val paths = filePatterns ?: if (git.repository.repositoryState == RepositoryState.SAFE) null
                        else statusOf(git).staged.toList()
                    if (paths?.isEmpty() == true) return@withContext Result.success(Unit)
                    val reset = git.reset()

                    paths?.forEach { reset.addPath(it) }

                    reset.call()
                    Result.success(Unit)
                }
            } catch (e: Exception) {
                e.preserveCancellation()
                Result.failure(e)
            }
        }

    //endregion
    override suspend fun commit(
        repoPath: String,
        gitConfig: GitConfig,
        message: String
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                require(gitConfig.name.isNotBlank() && gitConfig.email.isNotBlank()) { "Git author name and email are required" }
                require(message.isNotBlank()) { "Commit message is required" }
                Git.open(File(repoPath)).use { git ->
                    check(git.status().call().conflicting.isEmpty()) { "Resolve and stage all conflicts first" }
                    if (git.repository.repositoryState.isRebasing) {
                        val result = git.rebase().setOperation(RebaseCommand.Operation.CONTINUE).call()
                        check(result.status.isSuccessful || result.status == RebaseResult.Status.STOPPED) {
                            "Cannot continue rebase: ${result.status}"
                        }
                    } else {
                        git.commit()
                            .setMessage(message)
                            .setAuthor(gitConfig.name, gitConfig.email)
                            .setCommitter(gitConfig.name, gitConfig.email)
                            .call()
                    }
                    Result.success(Unit)
                }
            } catch (e: Exception) {
                e.preserveCancellation()
                Result.failure(e)
            }
        }

    override suspend fun editRepository(repo: SavedRepository): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                Git.open(File(repo.localPath)).use { git ->
                    val config = git.repository.config
                    val current = config.getString("remote", "origin", "url")
                    val unchanged = repo.remoteUrl == current ||
                        current == null && repo.remoteUrl == NO_REMOTE_URL
                    if (!unchanged) {
                        validateRemoteUrl(repo.remoteUrl)
                        config.setString("remote", "origin", "url", repo.remoteUrl)
                        config.save()
                    }
                }

                Result.success(Unit)
            } catch (e: Exception) {
                e.preserveCancellation()
                Result.failure(e)
            }
        }
}
