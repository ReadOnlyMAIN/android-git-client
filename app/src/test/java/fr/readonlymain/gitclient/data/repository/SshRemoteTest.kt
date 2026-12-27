package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.SshRemote
import fr.readonlymain.gitclient.data.model.parseSshRemote
import fr.readonlymain.gitclient.data.ssh.generateSshKey
import fr.readonlymain.gitclient.data.ssh.importSshKey
import org.junit.Test

class SshRemoteTest {
    @Test fun `both SSH spellings are read and others are not`() {
        assertThat(parseSshRemote("git@github.com:owner/repo.git"))
            .isEqualTo(SshRemote("git", "github.com", 22, "owner/repo.git"))
        assertThat(parseSshRemote("ssh://git@host:2222/repo.git")).isEqualTo(SshRemote("git", "host", 2222, "repo.git"))
        listOf("https://github.com/o/r", "/local/path", "ssh://git:secret@host/repo", "ssh://host").forEach {
            assertThat(parseSshRemote(it)).isNull()
        }
    }

    @Test fun `a generated key can be imported again`() {
        val generated = generateSshKey("key", "github.com")
        assertThat(generated.publicKey).startsWith("ecdsa-sha2-nistp256 ")

        val imported = importSshKey("copy", "github.com", generated.privateKey, "")

        assertThat(imported.publicKey.split(' ')[1]).isEqualTo(generated.publicKey.split(' ')[1])
        assertThat(runCatching { importSshKey("bad", "h", "not a key", "") }.isFailure).isTrue()
    }
}
