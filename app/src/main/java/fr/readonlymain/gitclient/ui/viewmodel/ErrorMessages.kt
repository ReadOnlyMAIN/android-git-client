package fr.readonlymain.gitclient.ui.viewmodel

import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.UiText
import fr.readonlymain.gitclient.data.repository.GitFailureKind
import fr.readonlymain.gitclient.data.repository.GitOperationException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** JGit prefixes transport messages with the remote URL, which pushes the cause out of sight. */
private val URL_PREFIX = Regex("""^[a-z]+://\S+: """)

/** What went wrong, in words short enough for a snackbar. */
internal fun userMessage(error: Throwable): UiText {
    val causes = generateSequence(error) { it.cause }.take(10)
    val kind = (error as? GitOperationException)?.kind
    return when {
        causes.any { it.message.orEmpty().contains("no SSH key is saved") } ->
            UiText.Raw(error.localizedMessage.orEmpty().substringAfter("auth fail: "))
        kind == GitFailureKind.AUTHENTICATION -> UiText.Res(R.string.error_authentication)
        // Whatever wraps them: refused, reset and aborted connections are socket exceptions.
        causes.any {
            it is SocketException || it is SocketTimeoutException || it is UnknownHostException
        } -> UiText.Res(R.string.error_network)
        else -> error.localizedMessage?.let { UiText.Raw(it.replaceFirst(URL_PREFIX, "")) }
            ?: UiText.Res(R.string.error_unknown)
    }
}

/** The full chain, for the "Copy" action. */
internal fun errorDetail(error: Throwable): String =
    generateSequence(error) { it.cause }.take(10)
        .mapNotNull { it.localizedMessage }
        .distinct()
        .joinToString("\nCaused by: ")
