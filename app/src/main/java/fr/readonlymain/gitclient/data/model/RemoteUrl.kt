package fr.readonlymain.gitclient.data.model

/** Ignores what does not change which repository a URL points to. */
private fun remoteIdentity(url: String): String {
    val trimmed = url.trim().trimEnd('/').removeSuffix(".git")
    parseSshRemote(trimmed)?.let { return identity(it.host.lowercase(), it.path) }
    val scheme = trimmed.substringBefore("://", "")
    if (scheme.isEmpty()) return trimmed
    val rest = trimmed.substringAfter("://")
    val host = rest.substringBefore('/').substringAfterLast('@').lowercase()
        .removeSuffix(if (scheme.equals("https", true)) ":443" else ":80")
    val path = rest.substringAfter('/', "")
    return identity(host, path)
}

/** GitHub ignores case in owner and repository names; other servers may not. */
private fun identity(host: String, path: String) =
    host + "/" + if (host == "github.com") path.lowercase() else path.trimStart('/')

/** The saved repository already cloned from [url], if any. */
fun findRepositoryByRemote(repositories: List<Repository>, url: String): Repository? {
    if (url.isBlank()) return null
    val identity = remoteIdentity(url)
    return repositories.find { remoteIdentity(it.remoteUrl) == identity }
}
