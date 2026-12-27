package fr.readonlymain.gitclient.data.ssh

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo
import fr.readonlymain.gitclient.data.model.HostKey
import fr.readonlymain.gitclient.data.model.SshKey
import org.eclipse.jgit.errors.TransportException
import org.eclipse.jgit.transport.CredentialsProvider
import org.eclipse.jgit.transport.RemoteSession
import org.eclipse.jgit.transport.SshSessionFactory
import org.eclipse.jgit.transport.URIish
import org.eclipse.jgit.util.FS
import java.security.MessageDigest
import java.util.Base64

private const val CONNECT_TIMEOUT_MS = 30_000

/** The name under which a server is trusted: the port matters when it is not the usual one. */
private fun knownName(host: String, port: Int) = if (port == 22) host.lowercase() else "[${host.lowercase()}]:$port"

internal fun hostKeyOf(host: String, blob: ByteArray): HostKey {
    // A public key blob starts with its type, prefixed by its length.
    val length = java.nio.ByteBuffer.wrap(blob).int
    val digest = MessageDigest.getInstance("SHA-256").digest(blob)
    return HostKey(
        host = host,
        type = String(blob, 4, length, Charsets.US_ASCII),
        key = Base64.getEncoder().encodeToString(blob),
        fingerprint = "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
    )
}

/**
 * Opens SSH connections with the saved keys, and only to trusted servers.
 * An unknown server is reported through [onUnknownHost] and refused.
 */
internal class JschSessionFactory(
    private val keys: List<SshKey>,
    private val trusted: List<HostKey>,
    private val onUnknownHost: (HostKey) -> Unit
) : SshSessionFactory() {

    override fun getType() = "jsch"

    override fun getSession(uri: URIish, credentialsProvider: CredentialsProvider?, fs: FS?, tms: Int): RemoteSession {
        val host = uri.host
        val port = if (uri.port > 0) uri.port else 22
        val name = knownName(host, port)
        val usable = keys.filter { it.host.equals(host, ignoreCase = true) }
        if (usable.isEmpty()) throw TransportException(uri, "auth fail: no SSH key is saved for $host")

        val jsch = JSch()
        usable.forEach { key ->
            jsch.addIdentity(
                key.name, key.privateKey.toByteArray(), key.publicKey.toByteArray(),
                key.passphrase?.toByteArray()
            )
        }
        val hosts = TrustedHosts(name)
        jsch.hostKeyRepository = hosts
        val session = jsch.getSession(uri.user ?: "git", host, port)
        session.setConfig("StrictHostKeyChecking", "yes")
        session.setConfig("PreferredAuthentications", "publickey")
        session.hostKeyAlias = name
        try {
            session.connect(if (tms > 0) tms else CONNECT_TIMEOUT_MS)
        } catch (e: JSchException) {
            val reason = when (hosts.result) {
                HostKeyRepository.NOT_INCLUDED ->
                    "Unknown SSH server $name. Check its fingerprint, then try again."
                HostKeyRepository.CHANGED ->
                    "The key of $name has changed: connection refused. Forget it in Settings only if expected."
                else -> e.message.orEmpty()
            }
            throw TransportException(uri, reason, e)
        }
        return JschSession(session)
    }

    private inner class TrustedHosts(private val name: String) : HostKeyRepository {
        var result = HostKeyRepository.OK
        private val known get() = trusted.filter { it.host == name }

        override fun check(host: String, key: ByteArray): Int {
            val presented = hostKeyOf(name, key)
            val sameType = known.filter { it.type == presented.type }
            result = when {
                sameType.any { it.key == presented.key } -> HostKeyRepository.OK
                // A trusted server that suddenly has another kind of key is not a new server.
                known.isNotEmpty() -> HostKeyRepository.CHANGED
                else -> HostKeyRepository.NOT_INCLUDED.also { onUnknownHost(presented) }
            }
            return result
        }

        // Also makes the key type already trusted the preferred one in the negotiation.
        override fun getHostKey() = getHostKey(null, null)

        override fun getHostKey(host: String?, type: String?) =
            known.filter { type == null || it.type == type }
                .map { com.jcraft.jsch.HostKey(name, Base64.getDecoder().decode(it.key)) }
                .toTypedArray()

        override fun add(hostkey: com.jcraft.jsch.HostKey, ui: UserInfo?) = Unit
        override fun remove(host: String?, type: String?) = Unit
        override fun remove(host: String?, type: String?, key: ByteArray?) = Unit
        override fun getKnownHostsRepositoryID() = "saved"
    }
}

private class JschSession(private val session: Session) : RemoteSession {
    override fun exec(commandName: String, timeout: Int): Process {
        val channel = session.openChannel("exec") as ChannelExec
        channel.setCommand(commandName)
        val input = channel.outputStream
        val output = channel.inputStream
        val error = channel.errStream
        channel.connect(if (timeout > 0) timeout * 1000 else CONNECT_TIMEOUT_MS)
        return object : Process() {
            override fun getOutputStream() = input
            override fun getInputStream() = output
            override fun getErrorStream() = error
            override fun waitFor(): Int {
                while (!channel.isClosed) Thread.sleep(50)
                return exitValue()
            }
            override fun exitValue(): Int {
                if (!channel.isClosed) throw IllegalThreadStateException()
                return channel.exitStatus
            }
            override fun destroy() = channel.disconnect()
        }
    }

    override fun disconnect() = session.disconnect()
}
