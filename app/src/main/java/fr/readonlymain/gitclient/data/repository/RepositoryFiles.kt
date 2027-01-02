package fr.readonlymain.gitclient.data.repository

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE

internal fun checkedRepositoryFile(repoPath: String, relativePath: String): File {
    require(relativePath.isNotBlank() && !File(relativePath).isAbsolute) { "Expected a relative file path" }
    val root = File(repoPath).canonicalFile.toPath()
    val path = root.resolve(relativePath).normalize()
    require(path.startsWith(root) && path != root && !path.startsWith(root.resolve(".git"))) {
        "Path is outside the repository working tree"
    }
    var current = path
    while (current != root) {
        require(!Files.isSymbolicLink(current)) { "Symbolic links are not supported for this operation" }
        current = current.parent
    }
    require(path.toFile().canonicalFile.toPath().startsWith(root)) { "Path escapes repository" }
    return path.toFile()
}

/** Like [checkedRepositoryFile], except that the file itself may be a link, which is not followed. */
internal fun checkedRepositoryEntry(repoPath: String, relativePath: String): File {
    val relative = File(relativePath)
    require(!relative.isAbsolute && relative.name.isNotBlank() && relative.name !in setOf(".", "..", ".git")) {
        "Expected a relative file path"
    }
    val parent = relative.parent?.let { checkedRepositoryFile(repoPath, it) } ?: File(repoPath).canonicalFile
    return File(parent, relative.name)
}

/** Null if the file holds more than [limit] bytes, even if it grew after its size was checked. */
internal fun File.readAtMost(limit: Int): ByteArray? =
    inputStream().use { it.readNBytes(limit + 1) }.takeIf { it.size <= limit }

/** A new path in [directory] for a file to be prepared before it is moved into place. */
internal fun temporaryPath(directory: File): Path =
    // Unlike Files.createTempFile, this applies the usual permissions of a new file.
    File.createTempFile("agit-", ".tmp", directory).also { check(it.delete()) }.toPath()

/** A change of one file that can still be taken back. Call [keep] once it is meant to stay. */
internal class FileSwap private constructor(private val target: Path, private val previous: Path?) {
    fun revert() {
        Files.deleteIfExists(target)
        previous?.let { Files.move(it, target, ATOMIC_MOVE) }
    }

    fun keep() {
        previous?.let(Files::deleteIfExists)
    }

    companion object {
        /**
         * Moves [prepared] to [target], or only removes [target] if null. The former file waits in
         * [holding], on the same volume. A directory is never removed.
         */
        fun apply(target: Path, prepared: Path?, holding: File): FileSwap {
            val previous = if (Files.isDirectory(target, NOFOLLOW_LINKS) || !Files.exists(target, NOFOLLOW_LINKS)) {
                null
            } else temporaryPath(holding).also { aside ->
                if (prepared != null && Files.isRegularFile(target, NOFOLLOW_LINKS) &&
                    Files.isRegularFile(prepared, NOFOLLOW_LINKS)
                ) {
                    try {
                        Files.setPosixFilePermissions(prepared, Files.getPosixFilePermissions(target))
                    } catch (_: IOException) {
                        // Shared storage may not support permissions.
                    } catch (_: UnsupportedOperationException) {
                    }
                }
                Files.move(target, aside, ATOMIC_MOVE)
            }
            val swap = FileSwap(target, previous)
            if (prepared != null) {
                try {
                    Files.createDirectories(target.parent)
                    Files.move(prepared, target, ATOMIC_MOVE)
                } catch (e: Exception) {
                    previous?.let { Files.move(it, target, ATOMIC_MOVE) }
                    throw e
                }
            }
            return swap
        }
    }
}

/** Never follows symbolic links, including links introduced during a failed clone. */
internal fun deleteOwnedCloneDirectory(directory: File) {
    Files.walk(directory.toPath()).use { paths ->
        paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
    }
}

/**
 * Deletes a repository chosen by the user. Refuses anything that is not a Git working tree or that
 * is as broad as a storage volume. Git data goes last, so a partial failure can be retried.
 */
internal fun deleteRepositoryDirectory(directory: File) {
    if (!directory.exists()) return
    val root = directory.canonicalFile
    val gitDirectory = File(root, ".git")
    require(gitDirectory.isDirectory) { "Not a Git repository: ${root.path}" }
    require(!isStorageRoot(root.toPath())) { "Refusing to delete a whole storage volume" }
    val children = checkNotNull(root.listFiles()) { "Cannot read ${root.path}" }
    children.filter { it.name != gitDirectory.name }.forEach { deleteOwnedCloneDirectory(it) }
    deleteOwnedCloneDirectory(gitDirectory)
    check(root.delete()) { "Cannot delete ${root.path}" }
}

/** "/", "/storage/<volume>" and "/storage/emulated/<user>". */
internal fun isStorageRoot(path: Path): Boolean {
    val names = path.map { it.toString() }
    return names.size < 2 || names[0] == "storage" &&
        (names.size == 2 || names.size == 3 && names[1] == "emulated")
}
