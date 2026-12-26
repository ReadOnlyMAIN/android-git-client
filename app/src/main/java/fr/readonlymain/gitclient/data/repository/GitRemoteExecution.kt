package fr.readonlymain.gitclient.data.repository

import fr.readonlymain.gitclient.data.model.GitCredential
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.eclipse.jgit.lib.ProgressMonitor
import org.eclipse.jgit.transport.CredentialsProvider

internal suspend fun <T> withRemoteCredentials(
    url: String,
    credentials: List<GitCredential>,
    onProgress: (String, Float) -> Unit = { _, _ -> },
    operation: (CredentialsProvider?, ProgressMonitor) -> T
): T {
    val context = currentCoroutineContext()
    var failure: Exception? = null
    for (credential in credentialAttempts(url, credentials)) {
        context.ensureActive()
        try {
            return operation(credential?.let(::scopedCredentials), TransferProgressMonitor(context, onProgress))
        } catch (e: Exception) {
            e.preserveCancellation()
            val classified = classifyGitFailure(e)
            if (classified.kind != GitFailureKind.AUTHENTICATION) throw classified
            failure = classified
        }
    }
    throw failure ?: GitOperationException(GitFailureKind.AUTHENTICATION, "Authentication failed")
}
