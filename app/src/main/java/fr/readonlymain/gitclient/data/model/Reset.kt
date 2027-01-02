package fr.readonlymain.gitclient.data.model

enum class ResetMode {
    /** Moves the branch; the changes of the removed commits stay staged. */
    SOFT,
    /** Also empties the index; the changes stay in the files. */
    MIXED,
    /** Also overwrites the tracked files. */
    HARD
}

/** What moving the current branch to [targetHash] would do, as read before asking for confirmation. */
data class ResetPreview(
    val targetHash: String,
    val branch: String,
    val headHash: String,
    /** Commits leaving the branch. */
    val removedCommits: Int,
    /** Among them, those that no other branch or tag keeps. */
    val lostCommits: Int,
    /** Tracked files with uncommitted changes. */
    val changedFiles: Int,
    /** Files and directories holding untracked content, ignored or not, that a hard reset would destroy. */
    val overwrittenFiles: List<String>,
    /**
     * Digest of the index and of the uncommitted contents that a hard reset would discard,
     * or null when they could not be verified.
     */
    val hardResetState: String?
)
