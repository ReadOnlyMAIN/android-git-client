package fr.readonlymain.gitclient.data.repository

import org.eclipse.jgit.transport.SshSessionFactory
import org.eclipse.jgit.transport.SshTransport
import org.eclipse.jgit.api.TransportConfigCallback
import org.eclipse.jgit.transport.TransportHttp
import org.eclipse.jgit.transport.http.HttpConnection
import org.eclipse.jgit.transport.http.HttpConnectionFactory
import java.io.IOException
import java.net.Proxy
import java.net.URL
import java.security.SecureRandom
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.KeyManager
import javax.net.ssl.TrustManager

/** Validate rewritten URLs too, and never forward an authenticated HTTP request across origins. */
internal fun safeGitTransport(ssh: SshSessionFactory) = TransportConfigCallback { transport ->
    validateRemoteUrl(transport.uri.toPrivateString())
    transport.timeout = 60
    if (transport is SshTransport) transport.sshSessionFactory = ssh
    if (transport is TransportHttp) {
        val origin = URL(transport.uri.toString())
        val delegate = transport.httpConnectionFactory
        transport.httpConnectionFactory = object : HttpConnectionFactory {
            private fun check(url: URL) {
                if (!sameOrigin(origin, url) || url.userInfo != null) {
                    throw IOException("Refusing cross-origin Git HTTP redirect")
                }
            }
            override fun create(url: URL): HttpConnection {
                check(url)
                return VerifiedHttpConnection(delegate.create(url))
            }
            override fun create(url: URL, proxy: Proxy): HttpConnection {
                check(url)
                return VerifiedHttpConnection(delegate.create(url, proxy))
            }
        }
    }
}

/**
 * JGit replaces the platform TLS checks when a Git configuration sets `http.sslVerify=false`.
 * Ignoring those two calls keeps the certificate and the host name verified.
 */
private class VerifiedHttpConnection(delegate: HttpConnection) : HttpConnection by delegate {
    override fun configure(km: Array<KeyManager>?, tm: Array<TrustManager>?, random: SecureRandom?) = Unit
    override fun setHostnameVerifier(hostnameverifier: HostnameVerifier?) = Unit
}

internal fun sameOrigin(first: URL, second: URL): Boolean =
    first.protocol.equals(second.protocol, true) && first.host.equals(second.host, true) &&
        (if (first.port == -1) first.defaultPort else first.port) ==
        (if (second.port == -1) second.defaultPort else second.port)
