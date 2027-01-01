package fr.readonlymain.gitclient.data.model

/** [OURS] is what this device had, [THEIRS] what is coming in. */
enum class ConflictSide { OURS, THEIRS }

/** What to keep of one block of conflicting lines. */
enum class BlockChoice { OURS, THEIRS, BOTH }

/** How a conflict was settled in the app. */
enum class Resolution { BLOCKS, OURS, THEIRS, EXTERNAL }

/** A file still in conflict; [blocks] is zero when only a whole version can be chosen. */
data class ConflictFile(
    val path: String,
    val blocks: Int,
    val binary: Boolean,
    /** One side deleted it: the choice is between the file and its deletion. */
    val deleted: Boolean = false
)

data class ResolvedFile(val path: String, val resolution: Resolution)

/** A merge stopped by conflicts, or one whose conflicts were settled here. */
data class MergeState(
    val unresolved: List<ConflictFile> = emptyList(),
    val resolved: List<ResolvedFile> = emptyList(),
    /** The names of the two sides: the checked-out branch and the one merged into it. */
    val current: String = "",
    val incoming: String = "",
    /** The message Git proposes for the merge commit. */
    val message: String = ""
)

data class ConflictBlock(val heading: String?, val ours: List<String>, val theirs: List<String>)

data class FileConflict(
    val path: String,
    /** A side has no bytes when the file is huge, and is null when that side deleted it. */
    val ours: FileVersion?,
    val theirs: FileVersion?,
    /** Text with conflict markers can be settled block by block. */
    val blocks: List<ConflictBlock>,
    /** One whole version must be chosen: binary files, or a side deleted the file. */
    val wholeVersion: Boolean,
    /** Identifies the content the blocks were read from. */
    val version: String
)
