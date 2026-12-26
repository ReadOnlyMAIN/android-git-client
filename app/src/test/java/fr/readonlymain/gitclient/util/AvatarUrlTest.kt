package fr.readonlymain.gitclient.util

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.ui.components.workspace.avatarUrl
import org.junit.Test

class AvatarUrlTest {
    @Test
    fun `GitHub no-reply addresses use the account picture`() {
        assertThat(avatarUrl("1234+Octocat@users.noreply.github.com"))
            .isEqualTo("https://github.com/octocat.png?size=128")
    }

    @Test
    fun `other addresses use a normalized Gravatar hash`() {
        assertThat(avatarUrl(" Someone@Example.com "))
            .isEqualTo(avatarUrl("someone@example.com"))
        assertThat(avatarUrl("someone@example.com"))
            .matches("https://www\\.gravatar\\.com/avatar/[0-9a-f]{32}\\?d=404&s=128")
    }
}
