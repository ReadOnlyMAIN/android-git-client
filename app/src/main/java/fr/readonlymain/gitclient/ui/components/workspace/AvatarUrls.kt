package fr.readonlymain.gitclient.ui.components.workspace

import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

private const val GITHUB_NO_REPLY = "@users.noreply.github.com"

/** [sizePx] avoids downloading pictures larger than they are drawn. */
internal fun avatarImageUrl(email: String, sizePx: Int): String {
    val address = email.trim().lowercase()
    if (address.endsWith(GITHUB_NO_REPLY)) {
        val login = address.substringBefore("@").substringAfter("+")
        return "https://github.com/$login.png?size=$sizePx"
    }
    val hash = MessageDigest.getInstance("MD5").digest(address.toByteArray())
        .joinToString("") { "%02x".format(it) }
    return "https://www.gravatar.com/avatar/$hash?d=404&s=$sizePx"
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
