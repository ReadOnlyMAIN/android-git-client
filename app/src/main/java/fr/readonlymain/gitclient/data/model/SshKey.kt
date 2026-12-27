package fr.readonlymain.gitclient.data.model

import kotlinx.serialization.Serializable
import java.util.UUID

/** A private key, only ever offered to [host]. */
@Serializable
data class SshKey(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val host: String,
    val privateKey: String,
    val publicKey: String,
    val passphrase: String? = null
) {
    override fun toString(): String = "SshKey(id=$id, name=$name, host=$host, privateKey=********)"
}

/** The identity a server presented, as trusted or awaiting trust. */
@Serializable
data class HostKey(val host: String, val type: String, val key: String, val fingerprint: String)
