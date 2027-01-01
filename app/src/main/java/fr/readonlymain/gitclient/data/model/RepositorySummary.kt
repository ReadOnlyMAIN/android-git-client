package fr.readonlymain.gitclient.data.model

/** What the list of repositories says about one of them. */
data class RepositorySummary(val branch: String, val ahead: Int, val behind: Int, val changedFiles: Int)

/**
 * Where a repository comes from, without its own name: "host/owner" of its remote, or else the
 * folder that holds it, relative to [storageRoot].
 */
fun repositoryLocation(repository: Repository, storageRoot: String): String {
    val url = repository.remoteUrl.trim().trimEnd('/').removeSuffix(".git")
    val ssh = parseSshRemote(url)
    val remote = when {
        ssh != null -> ssh.host + "/" + ssh.path.trim('/')
        url.contains("://") -> url.substringAfter("://").let {
            it.substringBefore('/').substringAfterLast('@') + "/" + it.substringAfter('/', "")
        }
        else -> null
    }
    if (remote != null) return remote.trimEnd('/').substringBeforeLast('/')
    return folderLabel(repository.localPath.trimEnd('/').substringBeforeLast('/'), storageRoot)
}

/** A folder as the user knows it. */
fun folderLabel(path: String, storageRoot: String): String =
    if (path.startsWith("$storageRoot/")) path.removePrefix("$storageRoot/") else path
