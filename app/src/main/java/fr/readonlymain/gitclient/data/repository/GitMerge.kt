package fr.readonlymain.gitclient.data.repository

import fr.readonlymain.gitclient.data.model.Branch
import fr.readonlymain.gitclient.data.model.GitConfig
import fr.readonlymain.gitclient.data.model.MergeMethod
import fr.readonlymain.gitclient.data.model.MergeOutcome
import org.eclipse.jgit.api.Git
import fr.readonlymain.gitclient.data.model.MergePreview
import org.eclipse.jgit.diff.DiffFormatter
import org.eclipse.jgit.lib.Ref
import org.eclipse.jgit.merge.MergeStrategy
import org.eclipse.jgit.merge.ResolveMerger
import org.eclipse.jgit.revwalk.filter.RevFilter
import org.eclipse.jgit.treewalk.CanonicalTreeParser
import org.eclipse.jgit.treewalk.EmptyTreeIterator
import org.eclipse.jgit.util.io.NullOutputStream
import org.eclipse.jgit.api.MergeCommand.FastForwardMode
import org.eclipse.jgit.api.MergeResult.MergeStatus
import org.eclipse.jgit.api.errors.CheckoutConflictException
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.lib.RepositoryState
import org.eclipse.jgit.revwalk.RevWalk

private fun Git.refOf(branch: Branch): Ref {
    val source = branch.localRef ?: branch.remoteRef ?: (Constants.R_HEADS + branch.name)
    return requireNotNull(repository.exactRef(source)) { "Branch not found: ${branch.name}" }
}

/** Merges in memory only, to tell what would happen. */
internal fun Git.previewMerge(branch: Branch): MergePreview {
    val repo = repository
    val ref = refOf(branch)
    val head = requireNotNull(repo.resolve(Constants.HEAD)) { "Nothing to merge into yet" }
    RevWalk(repo).use { walk ->
        val current = walk.parseCommit(head)
        val other = walk.parseCommit(ref.objectId)
        val upToDate = walk.isMergedInto(other, current)
        walk.reset()
        val forward = walk.isMergedInto(current, other)
        walk.reset()
        walk.revFilter = RevFilter.MERGE_BASE
        walk.markStart(current)
        walk.markStart(other)
        val base = walk.next()?.also { walk.parseHeaders(it) }
        val files = repo.newObjectReader().use { reader ->
            DiffFormatter(NullOutputStream.INSTANCE).use { formatter ->
                formatter.setRepository(repo)
                val before = base?.let { CanonicalTreeParser(null, reader, it.tree) } ?: EmptyTreeIterator()
                formatter.scan(before, CanonicalTreeParser(null, reader, other.tree)).size
            }
        }
        val conflicts = if (upToDate || forward) 0 else {
            val merger = MergeStrategy.RECURSIVE.newMerger(repo, true) as ResolveMerger
            if (merger.merge(current, other)) 0 else merger.unmergedPaths.size.coerceAtLeast(1)
        }
        val commits = log().addRange(head, other).call().count()
        return MergePreview(commits, files, conflicts, forward, upToDate)
    }
}

private fun blocked(paths: Iterable<String>) = GitOperationException(
    GitFailureKind.REJECTED, "Local changes would be overwritten: ${paths.sorted().joinToString()}"
)

/**
 * Merges [branch] into the checked-out one. Conflicts leave the merge in progress, to be resolved;
 * a squash has no merge to keep, so its conflicts undo it. [abort] restores what it touched.
 */
internal fun Git.mergeBranch(
    branch: Branch,
    method: MergeMethod,
    identity: GitConfig,
    abort: (Git) -> Unit,
    message: String? = null
): MergeOutcome {
    val repo = repository
    check(repo.repositoryState == RepositoryState.SAFE) { "Finish or abort the current operation first" }
    check(repo.fullBranch?.startsWith(Constants.R_HEADS) == true) { "Check out a branch first" }
    val ref = refOf(branch)
    val head = requireNotNull(repo.resolve(Constants.HEAD)) { "Nothing to merge into yet" }
    val (upToDate, forward) = RevWalk(repo).use { walk ->
        val current = walk.parseCommit(head)
        val other = walk.parseCommit(ref.objectId)
        val merged = walk.isMergedInto(other, current)
        walk.reset()
        merged to walk.isMergedInto(current, other)
    }
    if (upToDate) return MergeOutcome.UP_TO_DATE
    if (method == MergeMethod.FAST_FORWARD_ONLY && !forward) {
        throw GitOperationException(GitFailureKind.REJECTED, "A fast-forward is not possible: a merge commit is needed")
    }
    val commits = method == MergeMethod.MERGE_COMMIT || method == MergeMethod.FAST_FORWARD && !forward
    val signed = identity.name.isNotBlank() && identity.email.isNotBlank()
    if (commits && !signed) {
        throw GitOperationException(GitFailureKind.REJECTED, "Set your name and email in Settings to merge")
    }

    // What is staged would be mixed into the merge, and lost if it had to be undone. The app has no
    // staging area, so unstaging changes nothing for the user.
    val before = status().call()
    check(before.conflicting.isEmpty()) { "Resolve the conflicts first" }
    if (before.added.isNotEmpty() || before.changed.isNotEmpty() || before.removed.isNotEmpty()) {
        reset().call()
    }
    // JGit takes the identity of a merge from the configuration: set it in memory only.
    if (signed) {
        repo.config.setString("user", null, "name", identity.name)
        repo.config.setString("user", null, "email", identity.email)
    }

    val command = merge().include(ref)
    if (!message.isNullOrBlank() && method != MergeMethod.SQUASH) command.setMessage(message)
    when (method) {
        MergeMethod.FAST_FORWARD -> command.setFastForward(FastForwardMode.FF)
        MergeMethod.MERGE_COMMIT -> command.setFastForward(FastForwardMode.NO_FF)
        MergeMethod.FAST_FORWARD_ONLY -> command.setFastForward(FastForwardMode.FF_ONLY)
        MergeMethod.SQUASH -> command.setSquash(true)
    }
    val result = try {
        command.call()
    } catch (e: CheckoutConflictException) {
        throw blocked(e.conflictingPaths)
    }
    return when (result.mergeStatus) {
        MergeStatus.ALREADY_UP_TO_DATE -> MergeOutcome.UP_TO_DATE
        MergeStatus.FAST_FORWARD -> MergeOutcome.FAST_FORWARDED
        MergeStatus.MERGED -> MergeOutcome.MERGED
        MergeStatus.FAST_FORWARD_SQUASHED, MergeStatus.MERGED_SQUASHED,
        MergeStatus.MERGED_SQUASHED_NOT_COMMITTED -> MergeOutcome.SQUASHED
        MergeStatus.CONFLICTING -> if (method != MergeMethod.SQUASH) MergeOutcome.CONFLICTS else {
            val conflicts = result.conflicts.orEmpty().keys
            abort(this)
            throw GitOperationException(
                GitFailureKind.CONFLICT,
                "Squash cancelled, use a merge commit to resolve these conflicts: ${conflicts.sorted().joinToString()}"
            )
        }

        MergeStatus.FAILED -> throw blocked(result.failingPaths.orEmpty().keys)
        MergeStatus.CHECKOUT_CONFLICT -> throw blocked(result.checkoutConflicts.orEmpty())
        else -> throw GitOperationException(GitFailureKind.LOCAL, "Merge failed: ${result.mergeStatus}")
    }
}
