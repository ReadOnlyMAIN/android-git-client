package fr.readonlymain.gitclient.data.model

/** Which two versions of a file are compared. */
sealed interface DiffSource {
    data object Unstaged : DiffSource
    data object Staged : DiffSource
    /** Everything changed since the last commit, staged or not. */
    data object Changes : DiffSource
    data class Commit(val hash: String) : DiffSource
}

enum class DiffLineKind { HUNK, ADDED, REMOVED, CONTEXT }

data class DiffLine(val kind: DiffLineKind, val text: String)

data class FileDiff(
    val lines: List<DiffLine> = emptyList(),
    /** Binary files and very large ones have no line diff. */
    val binary: Boolean = false,
    val truncated: Boolean = false
)
