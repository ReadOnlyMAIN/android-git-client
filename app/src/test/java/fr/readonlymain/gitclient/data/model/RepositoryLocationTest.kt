package fr.readonlymain.gitclient.data.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RepositoryLocationTest {
    private val storage = "/storage/emulated/0"

    private fun location(url: String, path: String = "$storage/Documents/Projects/game") =
        repositoryLocation(Repository(remoteUrl = url, localPath = path), storage)

    @Test fun `a remote is named by its server and owner, without credentials`() {
        assertThat(location("https://user:secret@github.com/owner/game.git")).isEqualTo("github.com/owner")
        assertThat(location("git@gitlab.example.com:group/sub/game.git")).isEqualTo("gitlab.example.com/group/sub")
        assertThat(location("ssh://git@github.com/owner/game")).isEqualTo("github.com/owner")
    }

    @Test fun `a repository without a remote is named by its folder`() {
        assertThat(location("No remote URL")).isEqualTo("Documents/Projects")
        assertThat(location("", "/sdcard/other/game")).isEqualTo("/sdcard/other")
    }
}
