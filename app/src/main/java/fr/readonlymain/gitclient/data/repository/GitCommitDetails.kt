package fr.readonlymain.gitclient.data.repository

import fr.readonlymain.gitclient.data.model.CommitDetails
import fr.readonlymain.gitclient.data.model.FileChange
import fr.readonlymain.gitclient.data.model.LineStats
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.diff.DiffEntry
import org.eclipse.jgit.diff.DiffFormatter
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.patch.FileHeader
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.util.io.NullOutputStream
import java.text.DateFormat
import java.util.Date

private const val MAX_STATS_FILES = 200
private const val MAX_STATS_FILE_BYTES = 1_000_000

internal fun Git.readCommitDetails(hash: String): CommitDetails {
    val repo = repository
    val id = requireNotNull(repo.resolve(hash)) { "Commit not found" }
    RevWalk(repo).use { walk ->
        val commit = walk.parseCommit(id)
        val stats = mutableMapOf<String, LineStats>()
        val entries = DiffFormatter(NullOutputStream.INSTANCE).use { formatter ->
            formatter.setRepository(repo)
            formatter.setBinaryFileThreshold(MAX_STATS_FILE_BYTES)
            val entries = formatter.scan(repo.treeOf(commit.parents.firstOrNull()), repo.treeOf(commit))
            if (entries.size <= MAX_STATS_FILES) entries.forEach { entry ->
                val header = formatter.toFileHeader(entry)
                if (header.patchType == FileHeader.PatchType.UNIFIED) {
                    val edits = header.toEditList()
                    val path = if (entry.changeType == DiffEntry.ChangeType.DELETE) entry.oldPath else entry.newPath
                    stats[path] = LineStats(edits.sumOf { it.lengthB }, edits.sumOf { it.lengthA })
                }
            }
            entries
        }
        val branch = repo.fullBranch?.takeIf { it.startsWith(Constants.R_HEADS) }?.takeIf {
            val head = repo.resolve(Constants.HEAD) ?: return@takeIf false
            RevWalk(repo).use { other -> other.isMergedInto(other.parseCommit(id), other.parseCommit(head)) }
        }?.removePrefix(Constants.R_HEADS)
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
            files = files,
            lineStats = stats,
            branch = branch
        )
    }
}
