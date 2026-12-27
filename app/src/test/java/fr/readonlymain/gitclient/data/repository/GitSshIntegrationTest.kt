package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.HostKey
import fr.readonlymain.gitclient.data.model.SshKey
import fr.readonlymain.gitclient.data.ssh.JschSessionFactory
import fr.readonlymain.gitclient.data.ssh.SshAccess
import fr.readonlymain.gitclient.data.ssh.generateSshKey
import kotlinx.coroutines.test.runTest
import org.apache.sshd.common.config.keys.PublicKeyEntry
import org.apache.sshd.server.Environment
import org.apache.sshd.server.ExitCallback
import org.apache.sshd.server.SshServer
import org.apache.sshd.server.channel.ChannelSession
import org.apache.sshd.server.command.Command
import org.apache.sshd.server.command.CommandFactory
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.transport.ReceivePack
import org.eclipse.jgit.transport.UploadPack
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.concurrent.thread

/** A loopback SSH server serving one temporary bare repository. */
class GitSshIntegrationTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var server: SshServer
    private lateinit var remote: File
    private val key = generateSshKey("test", "127.0.0.1")
    private val trusted = mutableListOf<HostKey>()
    private val unknown = mutableListOf<HostKey>()
    private val repository by lazy {
        DefaultGitRepository(LocalNetworkGate.Open, SshAccess { JschSessionFactory(listOf(key), trusted.toList()) { unknown.add(it) } })
    }
    private val url get() = "ssh://git@127.0.0.1:${server.port}/repo.git"

    @Before fun start() {
        remote = GitTestFixture(temporary.root).remoteWithSeed().first
        server = SshServer.setUpDefaultServer()
        server.host = "127.0.0.1"
        server.keyPairProvider = SimpleGeneratorHostKeyProvider(temporary.newFile("host.ser").also { it.delete() }.toPath())
        server.setPublickeyAuthenticator { _, presented, _ ->
            PublicKeyEntry.toString(presented).substringAfter(' ').take(100) ==
                key.publicKey.split(' ')[1].take(100)
        }
        server.commandFactory = CommandFactory { _, line -> GitCommand(line) }
        server.start()
    }

    @After fun stop() = server.stop(true)

    private inner class GitCommand(private val line: String) : Command {
        private lateinit var input: InputStream
        private lateinit var output: OutputStream
        private lateinit var error: OutputStream
        private lateinit var exit: ExitCallback
        override fun setInputStream(stream: InputStream) { input = stream }
        override fun setOutputStream(stream: OutputStream) { output = stream }
        override fun setErrorStream(stream: OutputStream) { error = stream }
        override fun setExitCallback(callback: ExitCallback) { exit = callback }
        override fun destroy(channel: ChannelSession) = Unit
        override fun start(channel: ChannelSession, env: Environment) {
            thread {
                Git.open(remote).use { git ->
                    if (line.startsWith("git-upload-pack")) UploadPack(git.repository).upload(input, output, error)
                    else ReceivePack(git.repository).receive(input, output, error)
                }
                output.flush()
                exit.onExit(0)
            }
        }
    }

    private suspend fun clone() = repository.cloneRepo(url, emptyList(), temporary.newFolder().path) { _, _ -> }

    @Test fun `an unknown server is refused and reported, then cloned from and pushed to once trusted`() = runTest {
        assertThat(clone().exceptionOrNull()?.message).contains("Unknown SSH server")
        trusted += unknown.single()

        val cloned = clone().getOrThrow().folderPath
        Git.open(File(cloned)).use { git ->
            File(cloned, "file.txt").writeText("over ssh\n")
            GitTestFixture(temporary.root).commit(git, "over ssh")
        }
        repository.push(cloned, emptyList()).getOrThrow()
        repository.fetch(cloned, emptyList()).getOrThrow()

        Git.open(remote).use { assertThat(it.log().call().first().shortMessage).isEqualTo("over ssh") }
    }

    @Test fun `a changed server key is refused`() = runTest {
        clone()
        val presented = unknown.single()
        trusted += presented.copy(key = generateSshKey("other", "x").publicKey.split(' ')[1])

        assertThat(clone().exceptionOrNull()?.message).contains("has changed")
    }

    @Test fun `a key saved for another host is never offered`() = runTest {
        val other = DefaultGitRepository(LocalNetworkGate.Open, SshAccess { JschSessionFactory(listOf(key.copy(host = "example.invalid")), emptyList()) {} })

        val failure = other.cloneRepo(url, emptyList(), temporary.newFolder().path) { _, _ -> }.exceptionOrNull()

        assertThat((failure as GitOperationException).kind).isEqualTo(GitFailureKind.AUTHENTICATION)
    }
}
