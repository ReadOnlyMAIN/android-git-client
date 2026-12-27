package fr.readonlymain.gitclient.ui.viewmodel

import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.UiText
import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.repository.classifyGitFailure
import org.eclipse.jgit.api.errors.JGitInternalException
import org.eclipse.jgit.api.errors.TransportException
import org.junit.Test
import java.net.SocketException

class ErrorMessagesTest {
    private val url = "https://example.invalid/owner/repository.git"

    @Test fun `authentication failures name the credential and keep the URL in the detail`() {
        val error = classifyGitFailure(TransportException("$url: not authorized"))
        assertThat(userMessage(error)).isEqualTo(UiText.Res(R.string.error_authentication))
        assertThat(errorDetail(error)).contains("$url: not authorized")
    }

    @Test fun `a dropped connection is reported as a network failure`() {
        val error = classifyGitFailure(
            TransportException("Software caused connection abort", SocketException("Software caused connection abort"))
        )
        assertThat(userMessage(error)).isEqualTo(UiText.Res(R.string.error_network))
        assertThat(errorDetail(error)).contains("Software caused connection abort")
    }

    @Test fun `a socket failure wrapped outside the transport layer is still a network failure`() {
        val error = classifyGitFailure(JGitInternalException("Fetch failed", SocketException("Connection reset")))
        assertThat(userMessage(error)).isEqualTo(UiText.Res(R.string.error_network))
    }

    @Test fun `other transport failures show their cause without the URL`() {
        val error = classifyGitFailure(TransportException("$url: 503 Service Unavailable"))
        assertThat(userMessage(error)).isEqualTo(UiText.Raw("503 Service Unavailable"))
    }

    @Test fun `local failures keep their message`() {
        assertThat(userMessage(IllegalStateException("Check out a branch before pushing")))
            .isEqualTo(UiText.Raw("Check out a branch before pushing"))
    }
}
