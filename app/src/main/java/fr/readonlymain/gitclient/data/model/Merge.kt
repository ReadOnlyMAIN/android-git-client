package fr.readonlymain.gitclient.data.model

enum class MergeMethod {
    /** A merge commit only when the current branch cannot simply move forward. */
    FAST_FORWARD,
    /** Always a merge commit, so that the branch stays visible in the history. */
    MERGE_COMMIT,
    /** Nothing happens if a merge commit would be needed. */
    FAST_FORWARD_ONLY,
    /** Brings the changes in without committing them. */
    SQUASH
}

enum class MergeOutcome { UP_TO_DATE, FAST_FORWARDED, MERGED, SQUASHED, CONFLICTS }

/** What merging a branch would do, worked out without touching any file. */
data class MergePreview(
    val commits: Int,
    val files: Int,
    /** The number of files that would conflict. */
    val conflicts: Int,
    val fastForward: Boolean,
    val upToDate: Boolean
)
