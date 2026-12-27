package fr.readonlymain.gitclient.data.model

import java.net.URI

data class SshRemote(val user: String?, val host: String, val port: Int, val path: String)

private val SCP_LIKE = Regex("""^([A-Za-z0-9._-]+)@([A-Za-z0-9.-]+|\[[0-9A-Fa-f:]+]):(?!//)([^\s?#]+)$""")

/** Reads both "ssh://user@host/path" and the shorter "user@host:path". Null for other remotes. */
fun parseSshRemote(url: String): SshRemote? {
    SCP_LIKE.matchEntire(url)?.let { match ->
        val (user, host, path) = match.destructured
        return SshRemote(user, host.trim('[', ']'), 22, path)
    }
    if (!url.startsWith("ssh://", ignoreCase = true)) return null
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
    // A password in the URL would be stored in clear text.
    if (uri.rawUserInfo?.contains(':') == true || uri.rawQuery != null || uri.rawFragment != null) return null
    val path = uri.path.orEmpty().trimStart('/')
    if (path.isEmpty()) return null
    return SshRemote(uri.userInfo, host.trim('[', ']'), if (uri.port == -1) 22 else uri.port, path)
}
