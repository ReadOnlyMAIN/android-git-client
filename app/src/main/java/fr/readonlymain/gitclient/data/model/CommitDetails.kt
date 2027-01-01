package fr.readonlymain.gitclient.data.model

data class CommitDetails(
    val hash: String,
    val authorName: String,
    val authorEmail: String,
    val committerName: String,
    val date: String,
    val message: String,
    val parents: List<String>,
    /** Changes since the first parent. */
    val files: Map<String, FileChange>,
    /** Lines added and removed by file. Binary files, and very large commits, have none. */
    val lineStats: Map<String, LineStats> = emptyMap(),
    /** The checked-out branch, when it contains this commit. */
    val branch: String? = null
)

data class LineStats(val added: Int, val removed: Int)
