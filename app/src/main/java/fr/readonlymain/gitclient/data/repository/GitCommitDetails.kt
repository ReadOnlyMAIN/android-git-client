package fr.readonlymain.gitclient.data.repository

import fr.readonlymain.gitclient.data.model.CommitDetails
import fr.readonlymain.gitclient.data.model.FileChange
import fr.readonlymain.gitclient.data.model.LineStats
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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

internal suspend fun Git.readCommitDetails(
    hash: String,
    includeStats: Boolean,
    onFilesReady: (suspend (CommitDetails) -> Unit)?
): CommitDetails {
    val repo = repository
    val id = requireNotNull(repo.resolve(hash)) { "Commit not found" }
    RevWalk(repo).use { walk ->
        val commit = walk.parseCommit(id)
        DiffFormatter(NullOutputStream.INSTANCE).use { formatter ->
            formatter.setRepository(repo)
            formatter.setBinaryFileThreshold(MAX_STATS_FILE_BYTES)
            val parent = commit.parents.firstOrNull()?.let { walk.parseCommit(it).tree }
            val entries = formatter.scan(parent, commit.tree)
            val files = entries.associate { entry ->
                when (entry.changeType) {
                    DiffEntry.ChangeType.DELETE -> entry.oldPath to FileChange.DELETED
                    DiffEntry.ChangeType.ADD, DiffEntry.ChangeType.COPY -> entry.newPath to FileChange.ADDED
                    else -> entry.newPath to FileChange.MODIFIED
                }
            }
            val author = commit.authorIdent
            val preview = CommitDetails(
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
            onFilesReady?.invoke(preview)
            val context = currentCoroutineContext()
            context.ensureActive()
            val branch = repo.fullBranch?.takeIf { it.startsWith(Constants.R_HEADS) }?.takeIf {
                val head = repo.resolve(Constants.HEAD) ?: return@takeIf false
                id == head || walk.isMergedInto(commit, walk.parseCommit(head))
            }?.removePrefix(Constants.R_HEADS)
            val stats = mutableMapOf<String, LineStats>()
            if (includeStats && entries.size <= MAX_STATS_FILES) entries.forEach { entry ->
                context.ensureActive()
                val header = formatter.toFileHeader(entry)
                if (header.patchType == FileHeader.PatchType.UNIFIED) {
                    val edits = header.toEditList()
                    val path = if (entry.changeType == DiffEntry.ChangeType.DELETE) entry.oldPath else entry.newPath
                    stats[path] = LineStats(edits.sumOf { it.lengthB }, edits.sumOf { it.lengthA })
                }
            }
            return preview.copy(lineStats = stats, branch = branch)
        }
    }
}
