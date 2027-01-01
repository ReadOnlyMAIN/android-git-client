package fr.readonlymain.gitclient.data.model

/** What happened to a file, on one side of the index. */
enum class FileChange { ADDED, MODIFIED, DELETED, CONFLICTED }

/** Conflicts remain distinct from ordinary staged and unstaged changes. */
data class RepositoryStatus(
    val unstaged: Set<String> = emptySet(),
    val staged: Set<String> = emptySet(),
    val conflicts: Set<String> = emptySet(),
    /** A merge or rebase is waiting to be completed or aborted. */
    val operationInProgress: Boolean = false,
    val unstagedChanges: Map<String, FileChange> = emptyMap(),
    val stagedChanges: Map<String, FileChange> = emptyMap()
) {
    /** Every file that differs from the last commit. */
    val changedFiles: Set<String> = when {
        conflicts.isEmpty() && staged.isEmpty() -> unstaged
        conflicts.isEmpty() && unstaged.isEmpty() -> staged
        else -> conflicts + unstaged + staged
    }

    val discardableFiles: Set<String> = when {
        operationInProgress -> unstaged - staged - conflicts
        conflicts.isEmpty() -> changedFiles
        else -> changedFiles - conflicts
    }

    /** What committing [path] would record. */
    fun changeOf(path: String): FileChange = when {
        path in conflicts -> FileChange.CONFLICTED
        stagedChanges[path] == FileChange.ADDED && unstagedChanges[path] != FileChange.DELETED -> FileChange.ADDED
        else -> unstagedChanges[path] ?: stagedChanges[path] ?: FileChange.MODIFIED
    }

    companion object {
        fun fromMap(status: Map<String, Set<String>>) = RepositoryStatus(
            status["unstaged"].orEmpty(), status["staged"].orEmpty(), status["conflicts"].orEmpty()
        )
    }
}
