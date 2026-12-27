package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.findRepositoryByRemote
import org.junit.Test

class RemoteUrlTest {
    private val saved = listOf(Repository(name = "app", remoteUrl = "https://github.com/Owner/App.git", localPath = "/a"))

    @Test fun `spellings of the same remote are recognised`() {
        listOf("https://github.com/owner/app", "https://user@GitHub.com:443/Owner/App/").forEach {
            assertThat(findRepositoryByRemote(saved, it)?.name).isEqualTo("app")
        }
    }

    @Test fun `other repositories and hosts are not`() {
        listOf("", "https://github.com/owner/other", "https://example.com/Owner/App").forEach {
            assertThat(findRepositoryByRemote(saved, it)).isNull()
        }
    }
}
