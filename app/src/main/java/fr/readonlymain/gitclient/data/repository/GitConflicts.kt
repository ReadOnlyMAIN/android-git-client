package fr.readonlymain.gitclient.data.repository

import fr.readonlymain.gitclient.data.model.BlockChoice
import fr.readonlymain.gitclient.data.model.ConflictBlock
import fr.readonlymain.gitclient.data.model.ConflictFile
import fr.readonlymain.gitclient.data.model.ConflictSide
import fr.readonlymain.gitclient.data.model.FileConflict
import fr.readonlymain.gitclient.data.model.FileVersion
import fr.readonlymain.gitclient.data.model.MergeState
import fr.readonlymain.gitclient.data.model.Resolution
import fr.readonlymain.gitclient.data.model.ResolvedFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.eclipse.jgit.api.CheckoutCommand
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.diff.RawText
import org.eclipse.jgit.dircache.DirCache
import org.eclipse.jgit.dircache.DirCacheEntry
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.lib.FileMode
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.ObjectInserter
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.lib.Repository.shortenRefName
import org.eclipse.jgit.lib.RepositoryState
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

private const val MAX_TEXT_BYTES = 1_000_000
private const val MAX_PREVIEW_BYTES = 20_000_000

/** What is needed to bring a conflict back after it was settled here. */
@Serializable
private data class Saved(
    val path: String,
    val resolution: Resolution,
    val stages: List<Stage>,
    /** The file as it was before, or null if there was none. */
    val content: String?,
    /** What the resolution left, checked before undoing it; journals of earlier builds lack it. */
    val after: Outcome? = null
)

@Serializable
private data class Stage(val stage: Int, val mode: Int, val id: String)

/** What is at a path of the working tree; nothing when every property has its default. */
@Serializable
private data class FileState(val content: String? = null, val link: String? = null, val directory: Boolean = false)

@Serializable
private data class Outcome(val stages: List<Stage>, val file: FileState)

@Serializable
private data class Journal(val mergeHead: String, val files: List<Saved> = emptyList())

private fun Repository.journalFile() = File(directory, "agit-resolutions.json")

private fun Repository.merging() =
    repositoryState == RepositoryState.MERGING || repositoryState == RepositoryState.MERGING_RESOLVED

private fun Repository.mergeHead(): String = readMergeHeads()?.firstOrNull()?.name.orEmpty()

/** The settled conflicts of the current merge; what is left of an earlier one is ignored. */
private fun Repository.journal(): Journal {
    val head = mergeHead()
    val saved = runCatching { Json.decodeFromString<Journal>(journalFile().readText()) }.getOrNull()
    return saved?.takeIf { it.mergeHead == head } ?: Journal(head)
}

private fun Repository.save(journal: Journal) = journalFile().writeText(Json.encodeToString(journal))

private fun DirCache.entriesOf(path: String) =
    (0 until entryCount).map(::getEntry).filter { it.pathString == path }

private fun Repository.stagesOf(path: String) = readDirCache().entriesOf(path).filter { it.stage != 0 }

private fun DirCacheEntry.toStage() = Stage(stage, fileMode.bits, objectId.name)

/** Describes the file itself: a link is not followed. */
private fun Repository.fileState(path: String): FileState {
    val file = File(workTree, path).toPath()
    return when {
        Files.isSymbolicLink(file) -> FileState(link = Files.readSymbolicLink(file).toString())
        Files.isDirectory(file) -> FileState(directory = true)
        Files.isRegularFile(file) -> FileState(content = contentId(file.toFile()))
        else -> FileState()
    }
}

private fun Repository.sizeOf(id: ObjectId) = newObjectReader().use { it.getObjectSize(id, Constants.OBJ_BLOB) }

private fun Repository.versionOfEntry(entry: DirCacheEntry?): FileVersion? {
    if (entry == null) return null
    val size = sizeOf(entry.objectId)
    val bytes = if (size > MAX_PREVIEW_BYTES) null
    else open(entry.objectId, Constants.OBJ_BLOB).getCachedBytes(MAX_PREVIEW_BYTES)
    return FileVersion(size, bytes)
}

/** Whether a side is missing, is not a small text file, or is not a file at all. */
private fun needsWholeVersion(ours: DirCacheEntry?, theirs: DirCacheEntry?, repo: Repository): Boolean {
    if (ours == null || theirs == null) return true
    return listOf(ours, theirs).any { entry ->
        val regular = entry.fileMode == FileMode.REGULAR_FILE || entry.fileMode == FileMode.EXECUTABLE_FILE
        !regular || repo.sizeOf(entry.objectId) > MAX_TEXT_BYTES ||
            RawText.isBinary(repo.open(entry.objectId, Constants.OBJ_BLOB).getCachedBytes(MAX_TEXT_BYTES))
    }
}

/** The lines of a file, either outside any conflict or forming one of its blocks. */
private sealed interface Chunk {
    class Text(val lines: List<ByteArray>) : Chunk
    class Block(val heading: String?, val ours: List<ByteArray>, val theirs: List<ByteArray>) : Chunk
}

private fun ByteArray.text() = String(this).trimEnd('\n', '\r')

private val Declaration = Regex("""^(?:static\s+)?(?:func|fun|def|function|class)\s+(\w+)""")

private fun headingOf(lines: List<ByteArray>): String? = lines.asReversed().asSequence()
    .map { it.text() }
    .firstOrNull { it.firstOrNull()?.let { first -> first.isLetter() || first == '_' } == true }
    ?.let { Declaration.find(it)?.groupValues?.get(1) ?: it.trim().take(40) }

/** Splits a file at its conflict markers; an incomplete set of markers is ordinary text. */
private fun chunks(bytes: ByteArray): List<Chunk> {
    val lines = splitLines(bytes)
    fun marker(index: Int, mark: String) = lines[index].text().let { it == mark || it.startsWith("$mark ") }
    val result = mutableListOf<Chunk>()
    var plain = 0
    var index = 0
    while (index < lines.size) {
        if (marker(index, "<<<<<<<")) {
            var base = -1
            var middle = -1
            var end = -1
            var next = index + 1
            while (next < lines.size && end < 0 && !marker(next, "<<<<<<<")) {
                when {
                    middle < 0 && marker(next, "|||||||") -> base = next
                    middle < 0 && lines[next].text() == "=======" -> middle = next
                    middle >= 0 && marker(next, ">>>>>>>") -> end = next
                }
                next++
            }
            if (end >= 0) {
                result.add(Chunk.Text(lines.subList(plain, index)))
                result.add(
                    Chunk.Block(
                        headingOf(lines.subList(0, index)),
                        lines.subList(index + 1, if (base >= 0) base else middle),
                        lines.subList(middle + 1, end)
                    )
                )
                index = end + 1
                plain = index
                continue
            }
        }
        index++
    }
    result.add(Chunk.Text(lines.subList(plain, lines.size)))
    return result
}

private fun blockCount(file: File) =
    if (file.isFile && file.length() <= MAX_PREVIEW_BYTES) chunks(file.readBytes()).count { it is Chunk.Block } else 0

private val QuotedName = Regex("'([^']+)'")

private fun Repository.branchAt(commit: String): String =
    (refDatabase.getRefsByPrefix(Constants.R_HEADS) + refDatabase.getRefsByPrefix(Constants.R_REMOTES))
        .firstOrNull { it.objectId?.name == commit }?.let { shortenRefName(it.name) }.orEmpty()

/** Null unless a merge is in progress. */
internal fun Git.readMergeState(): MergeState? {
    val repo = repository
    if (!repo.merging()) {
        repo.journalFile().delete()
        return null
    }
    val message = repo.readMergeCommitMsg().orEmpty().lines()
        .takeWhile { !it.startsWith("Conflicts:") }
        .filterNot { it.startsWith("#") }
        .joinToString("\n").trim()
    val unresolved = status().call().conflicting.sorted().map { path ->
        val stages = repo.stagesOf(path)
        val ours = stages.find { it.stage == 2 }
        val theirs = stages.find { it.stage == 3 }
        val whole = needsWholeVersion(ours, theirs, repo)
        ConflictFile(path, if (whole) 0 else blockCount(File(repo.workTree, path)), whole, ours == null || theirs == null)
    }
    val open = unresolved.map { it.path }.toSet()
    return MergeState(
        unresolved = unresolved,
        resolved = repo.journal().files.filter { it.path !in open }.map { ResolvedFile(it.path, it.resolution) },
        current = repo.branch.orEmpty(),
        incoming = QuotedName.find(message.substringBefore('\n'))?.groupValues?.get(1)
            ?: repo.branchAt(repo.mergeHead()),
        message = message
    )
}

private fun contentId(bytes: ByteArray) = ObjectInserter.Formatter().idFor(Constants.OBJ_BLOB, bytes).name

private fun contentId(file: File) = file.inputStream().use {
    ObjectInserter.Formatter().idFor(Constants.OBJ_BLOB, file.length(), it).name
}

internal fun Git.readConflict(path: String): FileConflict {
    val repo = repository
    val stages = repo.stagesOf(path)
    check(stages.isNotEmpty()) { "$path is no longer in conflict" }
    val ours = stages.find { it.stage == 2 }
    val theirs = stages.find { it.stage == 3 }
    val whole = needsWholeVersion(ours, theirs, repo)
    val file = File(repo.workTree, path)
    val bytes = if (!whole && file.isFile) checkedRepositoryFile(repo.workTree.path, path).readBytes() else ByteArray(0)
    val blocks = if (whole) emptyList() else chunks(bytes).filterIsInstance<Chunk.Block>().map { block ->
        ConflictBlock(block.heading, block.ours.map { it.text() }, block.theirs.map { it.text() })
    }
    return FileConflict(
        path, repo.versionOfEntry(ours), repo.versionOfEntry(theirs), blocks, whole, contentId(bytes)
    )
}

/** Keeps what is needed to undo the resolution of [path] before it is changed. */
private fun Repository.remember(path: String, resolution: Resolution) {
    val stages = stagesOf(path).map { it.toStage() }
    check(stages.isNotEmpty()) { "$path is no longer in conflict" }
    val file = File(workTree, path)
    val content = if (!file.isFile) null else newObjectInserter().use { inserter ->
        inserter.insert(Constants.OBJ_BLOB, file.readBytes()).also { inserter.flush() }.name
    }
    val journal = journal()
    save(journal.copy(files = journal.files.filter { it.path != path } + Saved(path, resolution, stages, content)))
}

/** Records what resolving [path] left, without which it is not undone. */
private fun Repository.rememberOutcome(path: String, file: FileState = fileState(path)) {
    val outcome = Outcome(readDirCache().entriesOf(path).map { it.toStage() }, file)
    val journal = journal()
    save(journal.copy(files = journal.files.map { if (it.path == path) it.copy(after = outcome) else it }))
}

/** Writes the chosen lines of every block and marks the file as resolved. */
internal fun Git.resolveBlocks(path: String, version: String, choices: List<BlockChoice>) {
    val file = checkedRepositoryFile(repository.workTree.path, path)
    val bytes = file.readBytes()
    val chunks = chunks(bytes)
    if (contentId(bytes) != version || chunks.count { it is Chunk.Block } != choices.size) {
        throw GitOperationException(GitFailureKind.REJECTED, "$path changed since it was read: choose again")
    }
    val output = ByteArrayOutputStream()
    var block = 0
    chunks.forEach { chunk ->
        when (chunk) {
            is Chunk.Text -> chunk.lines.forEach(output::write)
            is Chunk.Block -> {
                val choice = choices[block++]
                if (choice != BlockChoice.THEIRS) chunk.ours.forEach(output::write)
                if (choice != BlockChoice.OURS) chunk.theirs.forEach(output::write)
            }
        }
    }
    val result = output.toByteArray()
    repository.remember(path, Resolution.BLOCKS)
    file.writeBytes(result)
    add().addFilepattern(path).call()
    repository.rememberOutcome(path, FileState(content = contentId(result)))
}

/** Takes the whole file of one side, which removes it if that side had deleted it. */
internal fun Git.resolveWithSide(path: String, side: ConflictSide) {
    val stage = if (side == ConflictSide.OURS) 2 else 3
    val exists = repository.stagesOf(path).any { it.stage == stage }
    repository.remember(path, if (side == ConflictSide.OURS) Resolution.OURS else Resolution.THEIRS)
    if (exists) {
        checkout()
            .setStage(if (side == ConflictSide.OURS) CheckoutCommand.Stage.OURS else CheckoutCommand.Stage.THEIRS)
            .addPath(path).call()
        add().addFilepattern(path).call()
    } else {
        rm().addFilepattern(path).call()
    }
    repository.rememberOutcome(path)
}

/** Accepts the file as another application left it. */
internal fun Git.markResolved(path: String) {
    repository.remember(path, Resolution.EXTERNAL)
    val accepted = repository.fileState(path)
    if (File(repository.workTree, path).exists()) add().addFilepattern(path).call()
    else rm().addFilepattern(path).call()
    // The state accepted above, so that an edit made while it was being added is not lost.
    repository.rememberOutcome(path, accepted)
}

/** Puts the conflict and the file back as they were before being settled here. */
internal fun Git.undoResolution(path: String) {
    val repo = repository
    check(repo.merging()) { "There is no merge in progress" }
    val journal = repo.journal()
    val saved = requireNotNull(journal.files.find { it.path == path }) { "Nothing to undo for $path" }
    val cache = repo.lockDirCache()
    try {
        val after = saved.after
        if (after == null || cache.entriesOf(path).map { it.toStage() } != after.stages ||
            repo.fileState(path) != after.file
        ) {
            throw GitOperationException(
                GitFailureKind.REJECTED,
                "$path may have changed since it was resolved: undoing it could lose those changes"
            )
        }
        val builder = cache.builder()
        (0 until cache.entryCount).map(cache::getEntry).filter { it.pathString != path }.forEach(builder::add)
        saved.stages.forEach { stage ->
            builder.add(DirCacheEntry(path, stage.stage).apply {
                fileMode = FileMode.fromBits(stage.mode)
                setObjectId(ObjectId.fromString(stage.id))
            })
        }
        check(builder.commit()) { "Cannot write the index" }
    } finally {
        cache.unlock()
    }
    val file = File(repo.workTree, path)
    if (saved.content == null) {
        file.delete()
    } else {
        file.parentFile?.mkdirs()
        file.writeBytes(repo.open(ObjectId.fromString(saved.content)).getBytes(MAX_PREVIEW_BYTES))
    }
    repo.save(journal.copy(files = journal.files - saved))
}
