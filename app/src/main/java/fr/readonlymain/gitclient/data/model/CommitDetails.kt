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
    val files: Map<String, FileChange>
)
