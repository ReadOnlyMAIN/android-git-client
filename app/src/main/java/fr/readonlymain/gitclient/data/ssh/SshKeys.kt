package fr.readonlymain.gitclient.data.ssh

import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import fr.readonlymain.gitclient.data.model.SshKey
import java.io.ByteArrayOutputStream

private fun KeyPair.publicLine(comment: String): String =
    ByteArrayOutputStream().also { writePublicKey(it, comment) }.toString(Charsets.UTF_8.name()).trim()

/** An empty passphrase is refused without being tried. The encoded copy is wiped afterwards. */
private fun KeyPair.decrypts(passphrase: String): Boolean {
    if (passphrase.isEmpty()) return false
    val bytes = passphrase.toByteArray(Charsets.UTF_8)
    return try {
        decrypt(bytes)
    } finally {
        bytes.fill(0)
    }
}

/** ECDSA, which every supported Android version provides without an extra library. */
fun generateSshKey(name: String, host: String): SshKey {
    val pair = KeyPair.genKeyPair(JSch(), KeyPair.ECDSA, 256)
    try {
        val private = ByteArrayOutputStream().also { pair.writePrivateKey(it) }
        return SshKey(
            name = name, host = host,
            privateKey = private.toString(Charsets.UTF_8.name()),
            publicKey = pair.publicLine(name)
        )
    } finally {
        pair.dispose()
    }
}

/** Reads an existing RSA or ECDSA private key, checking its passphrase. */
fun importSshKey(name: String, host: String, privateKey: String, passphrase: String): SshKey {
    val text = privateKey.trim() + "\n"
    val pair = KeyPair.load(JSch(), text.toByteArray(), null)
    try {
        val encrypted = pair.isEncrypted
        if (encrypted) require(pair.decrypts(passphrase)) { "Wrong passphrase" }
        require(pair.keyType == KeyPair.RSA || pair.keyType == KeyPair.ECDSA) {
            "Unsupported key type: use an RSA or ECDSA key"
        }
        return SshKey(
            name = name, host = host, privateKey = text,
            publicKey = pair.publicLine(name), passphrase = passphrase.takeIf { encrypted }
        )
    } finally {
        pair.dispose()
    }
}
