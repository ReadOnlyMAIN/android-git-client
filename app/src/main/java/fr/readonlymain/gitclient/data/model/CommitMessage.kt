package fr.readonlymain.gitclient.data.model

/** Git separates the summary line from the description with an empty line. */
fun commitMessage(summary: String, description: String): String = when {
    summary.isBlank() -> ""
    description.isBlank() -> summary.trim()
    else -> "${summary.trim()}\n\n${description.trim()}"
}
