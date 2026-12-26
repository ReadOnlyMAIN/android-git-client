package fr.readonlymain.gitclient.ui.components.workspace

import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/** Large enough for a 40 dp avatar on a dense screen, without downloading full-size pictures. */
private const val AVATAR_PIXELS = 128

private const val GITHUB_NO_REPLY = "@users.noreply.github.com"

internal fun avatarUrl(email: String): String {
    val address = email.trim().lowercase()
    if (address.endsWith(GITHUB_NO_REPLY)) {
        val login = address.substringBefore("@").substringAfter("+")
        return "https://github.com/$login.png?size=$AVATAR_PIXELS"
    }
    val hash = MessageDigest.getInstance("MD5").digest(address.toByteArray())
        .joinToString("") { "%02x".format(it) }
    return "https://www.gravatar.com/avatar/$hash?d=404&s=$AVATAR_PIXELS"
}

/**
 * Authors known to have no picture, for the life of the process. The HTTP cache does not keep
 * "not found" answers, so every reappearance of a commit would otherwise ask again.
 */
internal object MissingAvatars {
    private val urls: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun add(url: String) {
        urls.add(url)
    }

    operator fun contains(url: String) = url in urls
}
