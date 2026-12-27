package fr.readonlymain.gitclient.data.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class GitCredential(
    val id: String = UUID.randomUUID().toString(),
    val accountName: String,
    val username: String,
    val token: String,
    val providerUrl: String = DEFAULT_PROVIDER_URL
) {
    override fun toString(): String {
        return "GitCredential(id=$id, accountName=$accountName, providerUrl=$providerUrl, username=********, token=********)"
    }
}
const val DEFAULT_PROVIDER_URL = "https://github.com"

/** A server ("https://host") or one repository on it: where a credential may be sent. */
fun isValidProviderUrl(url: String): Boolean {
    val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return false
    return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() &&
        uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null
}
