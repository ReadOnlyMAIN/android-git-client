package fr.readonlymain.gitclient.data.repository

import java.io.File
import java.nio.file.Files
import java.nio.file.Path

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
