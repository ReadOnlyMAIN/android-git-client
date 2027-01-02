package fr.readonlymain.gitclient.data.repository

import fr.readonlymain.gitclient.data.model.ResetMode
import fr.readonlymain.gitclient.data.model.ResetPreview
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.api.ResetCommand
import org.eclipse.jgit.api.Status
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.lib.FileMode
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.lib.RepositoryState
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.treewalk.TreeWalk
import java.io.IOException
import java.nio.file.DirectoryIteratorException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest

private fun Repository.currentBranch(): String {
    check(repositoryState == RepositoryState.SAFE) { "Finish or abort the current operation first" }
    val fullBranch = fullBranch
    check(fullBranch != null && fullBranch.startsWith(Constants.R_HEADS)) { "Check out a branch first" }
    return fullBranch.removePrefix(Constants.R_HEADS)
}

private class HardResetRisk(val overwritten: List<String>, val state: String)

private fun Git.readHardResetRisk(target: ObjectId, status: Status): HardResetRisk {
    val index = repository.readDirCache()
    val entries = (0 until index.entryCount).map(index::getEntry)
    val tracked = entries.associateBy { it.pathString }
    val targetPaths = repository.targetPaths(target)
    val obstructions = Obstructions(repository.workTree.toPath(), tracked.keys)
    targetPaths.forEach { (path, isSubmodule) -> obstructions.checkWritten(path, isSubmodule) }
    // A removed submodule keeps its files, so nothing under it is at risk.
    entries.filter { it.fileMode != FileMode.GITLINK && it.pathString !in targetPaths }
        .forEach { obstructions.checkRemoved(it.pathString) }

    val digest = MessageDigest.getInstance("SHA-256")
    entries.forEach { digest.add(it.pathString, it.stage, it.rawMode, it.objectId.name) }
    listOf(status.added, status.changed, status.removed, status.modified, status.missing, status.conflicting)
        .forEach { paths -> digest.add(paths.size, *paths.sorted().toTypedArray()) }
    // Status does not report edits of files marked as unchanged, but a hard reset overwrites them.
    val unreported = entries.filter { it.isAssumeValid || it.isSkipWorkTree }.map { it.pathString }
    (status.added + status.changed + status.modified + status.conflicting + unreported).sorted().forEach {
        digest.add(it, contentState(repository.workTree.toPath().resolve(it)))
    }
    return HardResetRisk(
        obstructions.found.sorted(),
        digest.digest().joinToString("") { "%02x".format(it) }
    )
}

/** Paths of the files and submodules of [commit]; the value tells whether it is a submodule. */
private fun Repository.targetPaths(commit: ObjectId): Map<String, Boolean> = RevWalk(this).use { revisions ->
    TreeWalk(this).use { walk ->
        walk.addTree(revisions.parseCommit(commit).tree)
        walk.isRecursive = true
        buildMap {
            while (walk.next()) put(walk.pathString, walk.getFileMode(0) == FileMode.GITLINK)
        }
    }
}

/**
 * Finds what a hard reset would destroy although the index does not track it. Only the paths that
 * the reset touches are visited, and symbolic links are never followed.
 */
private class Obstructions(private val workTree: Path, private val tracked: Set<String>) {
    val found = mutableSetOf<String>()
    private val directories = mutableSetOf<String>()
    private val trackedByFoldedName by lazy { tracked.associateBy { it.lowercase() } }

    /** The reset writes [path], replacing whatever stands there or in place of its parents. */
    fun checkWritten(path: String, isSubmodule: Boolean) {
        val attributes = reach(path) ?: return
        if (!attributes.isDirectory) {
            if (!isTracked(path)) found += path
        } else if (!isSubmodule && holdsUntracked(path)) {
            found += path
        }
    }

    /** The reset deletes the tracked [path]. */
    fun checkRemoved(path: String) {
        val attributes = reach(path) ?: return
        if (attributes.isDirectory && holdsUntracked(path)) found += path
    }

    /** What stands at [path], unless something that is not a directory stands at one of its parents. */
    private fun reach(path: String): BasicFileAttributes? {
        var end = path.indexOf('/')
        while (end >= 0) {
            val parent = path.substring(0, end)
            if (parent !in directories) {
                val attributes = attributesOf(workTree.resolve(parent)) ?: return null
                if (!attributes.isDirectory) {
                    // The reset replaces a tracked entry on purpose; an untracked one would be lost.
                    if (!isTracked(parent)) found += parent
                    return null
                }
                directories += parent
            }
            end = path.indexOf('/', end + 1)
        }
        return attributesOf(workTree.resolve(path))
    }

    private fun holdsUntracked(directory: String): Boolean =
        Files.newDirectoryStream(workTree.resolve(directory)).use { children ->
            children.any { child ->
                val path = "$directory/${child.fileName}"
                val attributes = attributesOf(child)
                when {
                    attributes == null -> false
                    // A submodule is tracked as a whole.
                    isTracked(path) -> false
                    attributes.isDirectory -> holdsUntracked(path)
                    else -> true
                }
            }
        }

    /** On a case-insensitive file system, a tracked file also answers to other spellings of its path. */
    private fun isTracked(path: String): Boolean {
        if (path in tracked) return true
        val other = trackedByFoldedName[path.lowercase()] ?: return false
        val file = workTree.resolve(other)
        return Files.exists(file, LinkOption.NOFOLLOW_LINKS) && Files.isSameFile(file, workTree.resolve(path))
    }
}

/** Attributes of the entry itself, not of a link target; null when there is nothing there. */
private fun attributesOf(file: Path): BasicFileAttributes? = try {
    Files.readAttributes(file, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
} catch (_: NoSuchFileException) {
    null
}

/** Kind and content of a file of the work tree, read in chunks whatever its size. */
private fun contentState(file: Path): String {
    val attributes = attributesOf(file) ?: return "missing"
    return when {
        attributes.isSymbolicLink -> "link ${Files.readSymbolicLink(file)}"
        attributes.isDirectory -> "directory"
        attributes.isRegularFile -> {
            val digest = MessageDigest.getInstance("SHA-256")
            Files.newInputStream(file).use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            val executable = if (Files.isExecutable(file)) "executable" else "file"
            "$executable ${digest.digest().joinToString("") { "%02x".format(it) }}"
        }
        // Opening a pipe or a device could block.
        else -> throw IOException("Unsupported file type: $file")
    }
}

/** Adds the values with a separator that no path can contain. */
private fun MessageDigest.add(vararg values: Any) = values.forEach {
    update(it.toString().toByteArray())
    update(0)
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
    // Only a hard reset needs these, so failing to read them does not prevent the other modes.
    val hardReset = try {
        readHardResetRisk(target, status)
    } catch (_: IOException) {
        null
    } catch (_: DirectoryIteratorException) {
        null
    } catch (_: InvalidPathException) {
        null
    }
    return ResetPreview(
        targetHash = target.name,
        branch = branch,
        headHash = head.name,
        removedCommits = repo.countCommits(head, listOf(target)),
        lostCommits = repo.countCommits(head, otherTips + target),
        changedFiles = changed.size,
        overwrittenFiles = hardReset?.overwritten.orEmpty(),
        hardResetState = hardReset?.state
    )
}

/**
 * Moves the branch if the repository still is as [preview] described it. A hard reset also requires
 * the index and the uncommitted contents to be unchanged.
 *
 * The repository is read again right before the mutation, but nothing locks the files: a write made
 * by another application between this check and the end of the reset cannot be detected.
 */
internal fun Git.applyReset(preview: ResetPreview, mode: ResetMode) {
    // What was confirmed must still be what happens.
    val current = readResetPreview(preview.targetHash)
    if (mode == ResetMode.HARD) {
        check(current.hardResetState != null) { "Cannot verify which files a hard reset would overwrite" }
    }
    // Soft and mixed resets leave the files alone, so their contents may keep changing.
    val expected = if (mode == ResetMode.HARD) preview else preview.copy(hardResetState = current.hardResetState)
    check(current == expected) { "The repository changed, review the reset again" }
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
