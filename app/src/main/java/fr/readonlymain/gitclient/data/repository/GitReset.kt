package fr.readonlymain.gitclient.data.repository

import fr.readonlymain.gitclient.data.model.ResetMode
import fr.readonlymain.gitclient.data.model.ResetPreview
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.api.ResetCommand
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.lib.RepositoryState
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.treewalk.TreeWalk

private fun Repository.currentBranch(): String {
    check(repositoryState == RepositoryState.SAFE) { "Finish or abort the current operation first" }
    val fullBranch = fullBranch
    check(fullBranch != null && fullBranch.startsWith(Constants.R_HEADS)) { "Check out a branch first" }
    return fullBranch.removePrefix(Constants.R_HEADS)
}

private fun Repository.countCommits(from: ObjectId, excluding: List<ObjectId>): Int =
    RevWalk(this).use { walk ->
        walk.markStart(walk.parseCommit(from))
        excluding.forEach { id ->
            // Tags can point to trees or blobs.
            (walk.peel(walk.parseAny(id)) as? org.eclipse.jgit.revwalk.RevCommit)?.let {
                walk.markUninteresting(walk.parseCommit(it))
            }
        }
        walk.count()
    }

internal fun Git.readResetPreview(hash: String): ResetPreview {
    val repo = repository
    val branch = repo.currentBranch()
    val head = requireNotNull(repo.resolve(Constants.HEAD)) { "Nothing to reset yet" }
    val target = requireNotNull(repo.resolve(hash)) { "Commit not found" }
    val otherTips = repo.refDatabase.refs
        .filter { it.name != Constants.HEAD && it.name != Constants.R_HEADS + branch }
        .mapNotNull { it.objectId }
    val status = status().call()
    val changed = status.added + status.changed + status.removed + status.modified + status.missing +
        status.conflicting
    val overwritten = RevWalk(repo).use { walk ->
        val tree = walk.parseCommit(target).tree
        status.untracked.filter { path -> TreeWalk.forPath(repo, path, tree)?.use { true } ?: false }.sorted()
    }
    return ResetPreview(
        targetHash = target.name,
        branch = branch,
        headHash = head.name,
        removedCommits = repo.countCommits(head, listOf(target)),
        lostCommits = repo.countCommits(head, otherTips + target),
        changedFiles = changed.size,
        overwrittenFiles = overwritten
    )
}

internal fun Git.applyReset(preview: ResetPreview, mode: ResetMode) {
    // What was confirmed must still be what happens.
    val current = readResetPreview(preview.targetHash)
    check(current == preview) { "The repository changed, review the reset again" }
    check(mode != ResetMode.HARD || current.overwrittenFiles.isEmpty()) {
        "A hard reset would overwrite untracked files"
    }
    reset()
        .setMode(
            when (mode) {
                ResetMode.SOFT -> ResetCommand.ResetType.SOFT
                ResetMode.MIXED -> ResetCommand.ResetType.MIXED
                ResetMode.HARD -> ResetCommand.ResetType.HARD
            }
        )
        .setRef(preview.targetHash)
        .call()
}
