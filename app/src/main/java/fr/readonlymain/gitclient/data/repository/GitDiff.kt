package fr.readonlymain.gitclient.data.repository

import fr.readonlymain.gitclient.data.model.BlockSelection
import fr.readonlymain.gitclient.data.model.DiffLine
import fr.readonlymain.gitclient.data.model.DiffLineKind
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.data.model.FileDiff
import fr.readonlymain.gitclient.data.model.FileVersion
import fr.readonlymain.gitclient.data.model.IndexedRows
import fr.readonlymain.gitclient.data.model.LineStats
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.diff.DiffAlgorithm
import org.eclipse.jgit.diff.Edit
import org.eclipse.jgit.diff.RawText
import org.eclipse.jgit.diff.RawTextComparator
import org.eclipse.jgit.dircache.DirCacheEditor
import org.eclipse.jgit.dircache.DirCacheEntry
import org.eclipse.jgit.dircache.DirCacheIterator
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.lib.FileMode
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.ObjectInserter
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.lib.RepositoryState
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.treewalk.AbstractTreeIterator
import org.eclipse.jgit.treewalk.CanonicalTreeParser
import org.eclipse.jgit.treewalk.EmptyTreeIterator
import org.eclipse.jgit.treewalk.FileTreeIterator
import org.eclipse.jgit.treewalk.TreeWalk
import org.eclipse.jgit.treewalk.WorkingTreeIterator
import org.eclipse.jgit.treewalk.filter.PathFilter
import java.io.ByteArrayOutputStream
import java.time.Instant

/** The largest file read as text: diffed line by line or split into blocks of a conflict. */
internal const val MAX_TEXT_BYTES = 1_000_000
/** The largest file whose content is loaded to be shown. This does not limit what can be saved. */
internal const val MAX_PREVIEW_BYTES = 20_000_000
private const val CONTEXT_LINES = 3

/**
 * A file as one side of a comparison holds it. [read] gives it as Git would store it, or null if it
 * holds more bytes than asked for, which can happen to a file changed since [size] was taken.
 */
private class Content(val mode: FileMode, val size: Long, val read: (limit: Int) -> ByteArray?)

internal fun Git.readDiff(path: String, source: DiffSource): FileDiff {
    val (old, new) = repository.sidesOf(path, source)
    if (listOfNotNull(old, new).any { it.size > MAX_TEXT_BYTES }) return preview(old, new)
    val oldBytes = old?.let { it.read(MAX_TEXT_BYTES) ?: return preview(old, new) }
    val newBytes = new?.let { it.read(MAX_TEXT_BYTES) ?: return preview(old, new) }
    if (listOfNotNull(oldBytes, newBytes).any { RawText.isBinary(it) }) return preview(old, new)

    val before = RawText(oldBytes ?: ByteArray(0))
    val after = RawText(newBytes ?: ByteArray(0))
    val edits = edits(before, after)
    val blocks = hunks(edits)
    val version = if (source == DiffSource.Changes && blocks.isNotEmpty() && canSplit(path, old, new)) {
        versionOf(oldBytes!!, newBytes!!)
    } else null
    return FileDiff(
        lines = diffLines(before, after, blocks),
        blockVersion = version,
        blockCount = blocks.size,
        lineStats = LineStats(edits.sumOf { it.lengthB }, edits.sumOf { it.lengthA })
    )
}

private fun preview(old: Content?, new: Content?): FileDiff {
    fun version(content: Content) =
        FileVersion(content.size, if (content.size <= MAX_PREVIEW_BYTES) content.read(MAX_PREVIEW_BYTES) else null)
    return FileDiff(binary = true, before = old?.let(::version), after = new?.let(::version))
}

private fun edits(before: RawText, after: RawText): List<Edit> =
    DiffAlgorithm.getAlgorithm(DiffAlgorithm.SupportedAlgorithm.HISTOGRAM)
        .diff(RawTextComparator.DEFAULT, before, after)

/** Changes close enough to share their context make one block, as `git diff` does. */
private fun hunks(edits: List<Edit>): List<List<Edit>> {
    val result = mutableListOf<MutableList<Edit>>()
    for (edit in edits) {
        val last = result.lastOrNull()
        if (last != null && edit.beginA - last.last().endA <= 2 * CONTEXT_LINES) last.add(edit)
        else result.add(mutableListOf(edit))
    }
    return result
}

private fun diffLines(before: RawText, after: RawText, blocks: List<List<Edit>>): List<DiffLine> {
    val rows = IndexedRows<DiffLine>()
    var section: String? = null
    var searchedUntil = 0
    fun range(start: Int, end: Int) = "${if (end > start) start + 1 else start},${end - start}"

    blocks.forEachIndexed { hunk, edits ->
        var a = maxOf(0, edits.first().beginA - CONTEXT_LINES)
        var b = maxOf(0, edits.first().beginB - CONTEXT_LINES)
        val endA = minOf(before.size(), edits.last().endA + CONTEXT_LINES)
        val endB = minOf(after.size(), edits.last().endB + CONTEXT_LINES)
        // Find the nearest section without rescanning lines already covered by earlier hunks.
        for (index in a - 1 downTo searchedUntil) {
            val text = before.getString(index)
            if (text.firstOrNull()?.let { it.isLetter() || it == '_' } == true) {
                section = text.trim().take(60)
                break
            }
        }
        searchedUntil = a
        val header = "@@ -${range(a, endA)} +${range(b, endB)} @@" + section?.let { " $it" }.orEmpty()
        rows.append(1) { DiffLine(DiffLineKind.HUNK, header, hunk = hunk) }

        fun context(untilA: Int) {
            val old = a
            val new = b
            rows.append(untilA - old) { offset ->
                DiffLine(DiffLineKind.CONTEXT, " " + before.getString(old + offset),
                    old + offset + 1, new + offset + 1, hunk)
            }
            b += untilA - a
            a = untilA
        }
        for (edit in edits) {
            context(edit.beginA)
            rows.append(edit.lengthA) { offset ->
                val index = edit.beginA + offset
                DiffLine(DiffLineKind.REMOVED, "-" + before.getString(index), oldNumber = index + 1, hunk = hunk)
            }
            rows.append(edit.lengthB) { offset ->
                val index = edit.beginB + offset
                DiffLine(DiffLineKind.ADDED, "+" + after.getString(index), newNumber = index + 1, hunk = hunk)
            }
            a = edit.endA
            b = edit.endB
        }
        context(endA)
    }
    return rows
}

/** Only a file that exists on both sides, outside a merge, can be committed block by block. */
private fun Git.canSplit(path: String, old: Content?, new: Content?): Boolean {
    fun regular(content: Content?) =
        content?.mode == FileMode.REGULAR_FILE || content?.mode == FileMode.EXECUTABLE_FILE
    return regular(old) && regular(new) && repository.repositoryState == RepositoryState.SAFE &&
        (repository.readDirCache().getEntry(path)?.stage ?: 0) == 0
}

private fun versionOf(old: ByteArray, new: ByteArray): String {
    val formatter = ObjectInserter.Formatter()
    return formatter.idFor(Constants.OBJ_BLOB, old).name + formatter.idFor(Constants.OBJ_BLOB, new).name
}

/** The lines of [bytes], each with its own ending. */
internal fun splitLines(bytes: ByteArray): List<ByteArray> = buildList {
    var start = 0
    for (index in bytes.indices) {
        if (bytes[index] == '\n'.code.toByte()) {
            add(bytes.copyOfRange(start, index + 1))
            start = index + 1
        }
    }
    if (start < bytes.size) add(bytes.copyOfRange(start, bytes.size))
}

/** [old] with only the blocks of [selected] taken from [new]. */
private fun applyBlocks(old: ByteArray, new: ByteArray, selected: Set<Int>): ByteArray {
    val before = splitLines(old)
    val after = splitLines(new)
    val output = ByteArrayOutputStream()
    var open = false
    fun write(line: ByteArray) {
        // A last line without an ending gets one when something follows it.
        if (open) output.write('\n'.code)
        output.write(line)
        open = line.last() != '\n'.code.toByte()
    }
    var a = 0
    hunks(edits(RawText(old), RawText(new))).forEachIndexed { hunk, edits ->
        if (hunk !in selected) return@forEachIndexed
        for (edit in edits) {
            while (a < edit.beginA) write(before[a++])
            for (b in edit.beginB until edit.endB) write(after[b])
            a = edit.endA
        }
    }
    while (a < before.size) write(before[a++])
    return output.toByteArray()
}

/**
 * Puts into the index the chosen blocks of each file, leaving the files as they are. Fails if a
 * file is no longer the one whose blocks were picked.
 */
internal fun Git.stageBlocks(selections: Map<String, BlockSelection>) {
    val repo = repository
    val prepared = selections.map { (path, selection) ->
        val (old, new) = repo.sidesOf(path, DiffSource.Changes)
        // Blocks are only offered for text: a side grown beyond that has changed since.
        val oldBytes = old?.read?.invoke(MAX_TEXT_BYTES)
        val newBytes = new?.read?.invoke(MAX_TEXT_BYTES)
        if (!canSplit(path, old, new) || oldBytes == null || newBytes == null ||
            versionOf(oldBytes, newBytes) != selection.version
        ) {
            throw GitOperationException(
                GitFailureKind.REJECTED, "$path changed since its blocks were picked: review them again"
            )
        }
        Triple(path, new.mode, applyBlocks(oldBytes, newBytes, selection.blocks))
    }
    val blobs = repo.newObjectInserter().use { inserter ->
        prepared.map { (path, mode, bytes) -> Triple(path, mode, inserter.insert(Constants.OBJ_BLOB, bytes)) }
            .also { inserter.flush() }
    }
    val cache = repo.lockDirCache()
    try {
        val editor = cache.editor()
        blobs.forEach { (path, mode, id) ->
            editor.add(object : DirCacheEditor.PathEdit(path) {
                override fun apply(entry: DirCacheEntry) {
                    entry.fileMode = mode
                    entry.setObjectId(id)
                    // Unknown size and date: the file is compared by content, and seen as modified.
                    entry.setLength(0)
                    entry.setLastModified(Instant.EPOCH)
                }
            })
        }
        check(editor.commit()) { "Cannot write the index" }
    } finally {
        cache.unlock()
    }
}

private fun Repository.sidesOf(path: String, source: DiffSource): Pair<Content?, Content?> =
    when (source) {
        DiffSource.Unstaged -> {
            // A conflicted file has no single staged version: compare it with the last commit.
            val conflicted = (readDirCache().getEntry(path)?.stage ?: 0) != 0
            val old = if (conflicted) inTree(resolve(Constants.HEAD), path) else inIndex(path)
            old to inWorkTree(path)
        }
        DiffSource.Changes -> inTree(resolve(Constants.HEAD), path) to inWorkTree(path)
        DiffSource.Staged -> inTree(resolve(Constants.HEAD), path) to inIndex(path)
        is DiffSource.Commit -> {
            val id = requireNotNull(resolve(source.hash)) { "Commit not found" }
            val parent = RevWalk(this).use { walk -> walk.parseCommit(id).parents.firstOrNull()?.copy() }
            inTree(parent, path) to inTree(id, path)
        }
    }

private fun Repository.stored(mode: FileMode, id: ObjectId): Content {
    // A submodule is recorded as the commit it points to, which is not in this repository.
    if (mode == FileMode.GITLINK) {
        val text = "Subproject commit ${id.name}\n".toByteArray()
        return Content(mode, text.size.toLong()) { limit -> text.takeIf { it.size <= limit } }
    }
    val size = newObjectReader().use { it.getObjectSize(id, Constants.OBJ_BLOB) }
    // A stored object does not change, so its size is enough to honour the limit.
    return Content(mode, size) { limit -> if (size > limit) null else open(id, Constants.OBJ_BLOB).getCachedBytes(limit) }
}

private fun Repository.inTree(commit: ObjectId?, path: String): Content? {
    if (commit == null) return null
    val tree = RevWalk(this).use { it.parseCommit(commit).tree.copy() }
    return TreeWalk.forPath(this, path, tree)?.use { stored(it.getFileMode(0), it.getObjectId(0)) }
}

private fun Repository.inIndex(path: String): Content? =
    readDirCache().getEntry(path)?.let { stored(it.fileMode, it.objectId) }

/** Read through the filters of a check-in, such as line endings; links are not followed. */
private fun Repository.inWorkTree(path: String): Content? {
    fun <T> visit(read: (FileMode, WorkingTreeIterator) -> T): T? = TreeWalk(this).use { walk ->
        walk.operationType = TreeWalk.OperationType.CHECKIN_OP
        walk.addTree(DirCacheIterator(readDirCache()))
        val files = FileTreeIterator(this)
        walk.addTree(files)
        files.setDirCacheIterator(walk, 0)
        walk.filter = PathFilter.create(path)
        walk.isRecursive = true
        while (walk.next()) {
            if (walk.pathString != path) continue
            val file = walk.getTree(1, WorkingTreeIterator::class.java) ?: return@use null
            return@use read(walk.getFileMode(1), file)
        }
        null
    }
    val (mode, size) = visit { mode, file -> mode to file.entryContentLength } ?: return null
    return Content(mode, size) { limit ->
        val bytes = checkNotNull(visit { _, file -> file.openEntryStream().use { it.readNBytes(limit + 1) } })
        bytes.takeIf { it.size <= limit }
    }
}

/** The tree of a commit, or an empty one before the first commit. */
internal fun Repository.treeOf(commit: ObjectId?): AbstractTreeIterator {
    if (commit == null) return EmptyTreeIterator()
    val tree = RevWalk(this).use { it.parseCommit(commit).tree.copy() }
    return newObjectReader().use { reader -> CanonicalTreeParser(null, reader, tree) }
}
