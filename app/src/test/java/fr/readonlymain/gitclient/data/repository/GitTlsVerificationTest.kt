package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.GitCredential
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.eclipse.jgit.api.Git
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocketFactory

/** A repository configuration must not be able to turn TLS verification off. Loopback only. */
class GitTlsVerificationTest {
    @get:Rule val temporary = TemporaryFolder()
    private val repository = DefaultGitRepository()
    private lateinit var originalFactory: SSLSocketFactory
    private var server: MockWebServer? = null

    @Before fun setup() {
        originalFactory = HttpsURLConnection.getDefaultSSLSocketFactory()
    }

    @After fun cleanup() {
        server?.shutdown()
        HttpsURLConnection.setDefaultSSLSocketFactory(originalFactory)
    }

    /** Serves an empty ref advertisement, with a certificate for [host] that is trusted only if [trusted]. */
    private fun serve(trusted: Boolean, host: String? = null): MockWebServer {
        val certificate = HeldCertificate.Builder().apply {
            if (host != null) addSubjectAlternativeName(host)
            else listOf("localhost", "127.0.0.1", "::1").forEach(::addSubjectAlternativeName)
        }.build()
        if (trusted) HttpsURLConnection.setDefaultSSLSocketFactory(HandshakeCertificates.Builder()
            .addTrustedCertificate(certificate.certificate).build().sslSocketFactory())
        val tls = HandshakeCertificates.Builder().heldCertificate(certificate).build()
        return MockWebServer().also {
            server = it
            it.useHttps(tls.sslSocketFactory(), false)
            it.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) =
                    if (request.requestUrl!!.encodedPath.endsWith("/info/refs")) {
                        MockResponse().setHeader("Content-Type", "text/plain").setBody("")
                    } else MockResponse().setResponseCode(404)
            }
            it.start()
        }
    }

    /** A local repository whose configuration asks to skip TLS verification for [server]. */
    private fun unverifiedWork(server: MockWebServer): String {
        val work = GitTestFixture(temporary.root).repository()
        Git.open(work).use { git ->
            git.repository.config.apply {
                setString("remote", "origin", "url", server.url("/repo.git").toString())
                setString("remote", "origin", "fetch", "+refs/heads/*:refs/remotes/origin/*")
                setBoolean("http", null, "sslVerify", false)
                save()
            }
        }
        return work.path
    }

    private fun credential(server: MockWebServer) = GitCredential(accountName = "loopback", username = "user",
        token = "test-secret", providerUrl = server.url("/").toString())

    private suspend fun fetch(server: MockWebServer) =
        repository.fetch(unverifiedWork(server), listOf(credential(server)))

    @Test fun `cloning refuses an untrusted certificate`() = runBlocking {
        val server = serve(trusted = false)
        val destination = temporary.newFolder("clone")

        val result = repository.cloneRepo(server.url("/repo.git").toString(), listOf(credential(server)),
            destination.path) { _, _ -> }

        assertThat(result.isFailure).isTrue()
        assertThat(server.requestCount).isEqualTo(0)
        assertThat(File(destination, "repo").exists()).isFalse()
    }

    @Test fun `sslVerify=false cannot make an untrusted certificate accepted`() = runBlocking {
        val server = serve(trusted = false)

        assertThat(fetch(server).isFailure).isTrue()
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test fun `sslVerify=false cannot make a certificate for another host accepted`() = runBlocking {
        val server = serve(trusted = true, host = "other.invalid")

        assertThat(fetch(server).isFailure).isTrue()
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test fun `sslVerify=false does not break a valid certificate`() = runBlocking {
        val server = serve(trusted = true)

        fetch(server).getOrThrow()

        assertThat(server.requestCount).isGreaterThan(0)
    }
}
