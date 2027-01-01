package fr.readonlymain.gitclient.data.repository

import fr.readonlymain.gitclient.data.model.DiffLine
import fr.readonlymain.gitclient.data.model.DiffLineKind
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.data.model.FileDiff
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.diff.DiffFormatter
import org.eclipse.jgit.dircache.DirCacheIterator
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.treewalk.AbstractTreeIterator
import org.eclipse.jgit.treewalk.CanonicalTreeParser
import org.eclipse.jgit.treewalk.EmptyTreeIterator
import org.eclipse.jgit.treewalk.FileTreeIterator
import org.eclipse.jgit.treewalk.filter.PathFilter
import java.io.ByteArrayOutputStream

internal const val MAX_DIFF_LINES = 2_000
private const val MAX_DIFF_FILE_BYTES = 1_000_000

internal fun Git.readDiff(path: String, source: DiffSource): FileDiff {
    val (old, new) = repository.sidesOf(path, source)
    val patch = ByteArrayOutputStream()
    DiffFormatter(patch).use { formatter ->
        formatter.setRepository(repository)
        formatter.setBinaryFileThreshold(MAX_DIFF_FILE_BYTES)
        formatter.pathFilter = PathFilter.create(path)
        formatter.format(old, new)
        formatter.flush()
    }
    return parsePatch(patch.toString(Charsets.UTF_8.name()))
}

private fun Repository.sidesOf(path: String, source: DiffSource): Pair<AbstractTreeIterator, AbstractTreeIterator> =
    when (source) {
        DiffSource.Unstaged -> {
            val index = readDirCache()
            // A conflicted file has no single staged version: compare it with the last commit.
            val conflicted = (index.getEntry(path)?.stage ?: 0) != 0
            val old = if (conflicted) treeOf(resolve(Constants.HEAD)) else DirCacheIterator(index)
            old to FileTreeIterator(this)
        }
        DiffSource.Changes -> treeOf(resolve(Constants.HEAD)) to FileTreeIterator(this)
        DiffSource.Staged -> treeOf(resolve(Constants.HEAD)) to DirCacheIterator(readDirCache())
        is DiffSource.Commit -> {
            val id = requireNotNull(resolve(source.hash)) { "Commit not found" }
            val parent = RevWalk(this).use { walk -> walk.parseCommit(id).parents.firstOrNull()?.copy() }
            treeOf(parent) to treeOf(id)
        }
    }

/** The tree of a commit, or an empty one before the first commit. */
internal fun Repository.treeOf(commit: ObjectId?): AbstractTreeIterator {
    if (commit == null) return EmptyTreeIterator()
    val tree = RevWalk(this).use { it.parseCommit(commit).tree.copy() }
    return newObjectReader().use { reader -> CanonicalTreeParser(null, reader, tree) }
}

private fun parsePatch(patch: String): FileDiff {
    val lines = mutableListOf<DiffLine>()
    var binary = false
    var inHunk = false
    for (line in patch.lineSequence()) {
        val kind = when {
            line.startsWith("@@") -> DiffLineKind.HUNK.also { inHunk = true }
            line.startsWith("diff --git") -> { inHunk = false; continue }
            !inHunk -> {
                if (line.startsWith("Binary files")) binary = true
                continue
            }
            line.startsWith("+") -> DiffLineKind.ADDED
            line.startsWith("-") -> DiffLineKind.REMOVED
            line.startsWith(" ") -> DiffLineKind.CONTEXT
            else -> continue
        }
        if (lines.size == MAX_DIFF_LINES) return FileDiff(lines, truncated = true)
        lines.add(DiffLine(kind, line))
    }
    return FileDiff(lines, binary)
}
