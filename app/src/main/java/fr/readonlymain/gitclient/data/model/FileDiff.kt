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

/** [text] starts with the usual +, - or space. [hunk] is the block the line belongs to. */
data class DiffLine(
    val kind: DiffLineKind,
    val text: String,
    val oldNumber: Int? = null,
    val newNumber: Int? = null,
    val hunk: Int = 0
)

/** One side of a comparison that has no line diff. Very large files have no [bytes]. */
class FileVersion(val size: Long, val bytes: ByteArray?)

data class FileDiff(
    val lines: List<DiffLine> = emptyList(),
    /** Binary files and very large ones have no line diff. */
    val binary: Boolean = false,
    /** For [binary] files only; null on the side where the file does not exist. */
    val before: FileVersion? = null,
    val after: FileVersion? = null,
    /** Set when blocks of this file can be committed separately: identifies what was compared. */
    val blockVersion: String? = null,
    val blockCount: Int = lines.count { it.kind == DiffLineKind.HUNK },
    val lineStats: LineStats = LineStats(
        lines.count { it.kind == DiffLineKind.ADDED },
        lines.count { it.kind == DiffLineKind.REMOVED }
    )
)

/** The blocks of a file that go into the next commit, out of the compared [version]. */
data class BlockSelection(val version: String, val blocks: Set<Int>)
