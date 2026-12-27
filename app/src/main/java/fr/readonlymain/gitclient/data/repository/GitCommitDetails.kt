package fr.readonlymain.gitclient.data.repository

import fr.readonlymain.gitclient.data.model.CommitDetails
import fr.readonlymain.gitclient.data.model.FileChange
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.diff.DiffEntry
import org.eclipse.jgit.diff.DiffFormatter
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.util.io.NullOutputStream
import java.text.DateFormat
import java.util.Date

internal fun Git.readCommitDetails(hash: String): CommitDetails {
    val repo = repository
    val id = requireNotNull(repo.resolve(hash)) { "Commit not found" }
    RevWalk(repo).use { walk ->
        val commit = walk.parseCommit(id)
        val entries = DiffFormatter(NullOutputStream.INSTANCE).use { formatter ->
            formatter.setRepository(repo)
            formatter.scan(repo.treeOf(commit.parents.firstOrNull()), repo.treeOf(commit))
        }
        val files = entries.associate { entry ->
            when (entry.changeType) {
                DiffEntry.ChangeType.DELETE -> entry.oldPath to FileChange.DELETED
                DiffEntry.ChangeType.ADD, DiffEntry.ChangeType.COPY -> entry.newPath to FileChange.ADDED
                else -> entry.newPath to FileChange.MODIFIED
            }
        }
        val author = commit.authorIdent
        return CommitDetails(
            hash = commit.name,
            authorName = author.name,
            authorEmail = author.emailAddress,
            committerName = commit.committerIdent.name,
            date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(commit.commitTime * 1000L)),
            message = commit.fullMessage.trim(),
            parents = commit.parents.map { it.name },
            files = files
        )
    }
}
