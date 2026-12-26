package fr.readonlymain.gitclient.util

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.ui.components.workspace.avatarImageUrl
import org.junit.Test

class AvatarUrlTest {
    @Test
    fun `GitHub no-reply addresses use the account picture`() {
        assertThat(avatarImageUrl("1234+Octocat@users.noreply.github.com", 128))
            .isEqualTo("https://github.com/octocat.png?size=128")
    }

    @Test
    fun `other addresses use a normalized Gravatar hash`() {
        assertThat(avatarImageUrl(" Someone@Example.com ", 128))
            .isEqualTo(avatarImageUrl("someone@example.com", 128))
        assertThat(avatarImageUrl("someone@example.com", 128))
            .matches("https://www\\.gravatar\\.com/avatar/[0-9a-f]{32}\\?d=404&s=128")
    }
}
