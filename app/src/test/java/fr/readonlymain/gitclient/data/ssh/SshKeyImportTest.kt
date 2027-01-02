package fr.readonlymain.gitclient.data.ssh

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import org.apache.sshd.common.config.keys.writer.openssh.OpenSSHKeyEncryptionContext
import org.apache.sshd.common.config.keys.writer.openssh.OpenSSHKeyPairResourceWriter
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.AlgorithmParameters
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.EncryptedPrivateKeyInfo
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private const val UNICODE_PASSPHRASE = "pâsse-phrase ключ 鍵 🔑"

/** Every key is generated for the test: no file of the machine is read. */
class SshKeyImportTest {
    private class Fixture(val format: String, val passphrase: String, val text: String)

    private fun jdkPair(algorithm: String) = KeyPairGenerator.getInstance(algorithm).run {
        if (algorithm == "EC") initialize(ECGenParameterSpec("secp256r1")) else initialize(2048)
        generateKeyPair()
    }

    private fun pem(type: Int, size: Int, passphrase: String?): String {
        val pair = KeyPair.genKeyPair(JSch(), type, size)
        try {
            val out = ByteArrayOutputStream()
            if (passphrase == null) pair.writePrivateKey(out)
            else pair.writePrivateKey(out, passphrase.toByteArray(Charsets.UTF_8))
            return out.toString(Charsets.UTF_8.name())
        } finally {
            pair.dispose()
        }
    }

    private fun openSsh(algorithm: String, passphrase: String?): String {
        val out = ByteArrayOutputStream()
        val encryption = passphrase?.let { OpenSSHKeyEncryptionContext().apply { password = it; cipherType = "256" } }
        OpenSSHKeyPairResourceWriter.INSTANCE.writePrivateKey(jdkPair(algorithm), "test", encryption, out)
        return out.toString(Charsets.UTF_8.name())
    }

    private fun encryptedPkcs8(passphrase: String): String {
        val name = "PBEWithHmacSHA256AndAES_256"
        val secret = SecretKeyFactory.getInstance(name).generateSecret(PBEKeySpec(passphrase.toCharArray()))
        val cipher = Cipher.getInstance(name).apply { init(Cipher.ENCRYPT_MODE, secret) }
        val encrypted = cipher.doFinal(jdkPair("RSA").private.encoded)
        val parameters = AlgorithmParameters.getInstance("PBES2").apply { init(cipher.parameters.encoded) }
        val body = Base64.getMimeEncoder(64, "\n".toByteArray())
            .encodeToString(EncryptedPrivateKeyInfo(parameters, encrypted).encoded)
        return "-----BEGIN ENCRYPTED PRIVATE KEY-----\n$body\n-----END ENCRYPTED PRIVATE KEY-----\n"
    }

    private fun encryptedKeys() = listOf(
        Fixture("RSA PEM", UNICODE_PASSPHRASE, pem(KeyPair.RSA, 2048, UNICODE_PASSPHRASE)),
        Fixture("ECDSA PEM", UNICODE_PASSPHRASE, pem(KeyPair.ECDSA, 256, UNICODE_PASSPHRASE)),
        Fixture("RSA OpenSSH", UNICODE_PASSPHRASE, openSsh("RSA", UNICODE_PASSPHRASE)),
        Fixture("ECDSA OpenSSH", UNICODE_PASSPHRASE, openSsh("EC", UNICODE_PASSPHRASE)),
        // The JDK only encrypts PKCS#8 with an ASCII password.
        Fixture("RSA PKCS#8", "ascii passphrase", encryptedPkcs8("ascii passphrase"))
    )

    private fun import(text: String, passphrase: String) = importSshKey("name", "host", text, passphrase)

    @Test fun `encrypted keys are imported with their passphrase`() {
        encryptedKeys().forEach { fixture ->
            val key = runCatching { import(fixture.text, fixture.passphrase) }

            assertWithMessage("${fixture.format}: ${key.exceptionOrNull()}").that(key.isSuccess).isTrue()
            assertThat(key.getOrThrow().passphrase).isEqualTo(fixture.passphrase)
            assertThat(key.getOrThrow().publicKey).matches("(ssh-rsa|ecdsa-sha2-nistp256) \\S+ name")
        }
    }

    @Test fun `a wrong or missing passphrase is reported`() {
        encryptedKeys().forEach { fixture ->
            listOf("wrong", "").forEach { passphrase ->
                val failure = runCatching { import(fixture.text, passphrase) }.exceptionOrNull()

                assertWithMessage("${fixture.format} '$passphrase'").that(failure?.message)
                    .isEqualTo("Wrong passphrase")
            }
        }
    }

    @Test fun `unencrypted keys keep no passphrase`() {
        listOf(pem(KeyPair.RSA, 2048, null), pem(KeyPair.ECDSA, 256, null), openSsh("RSA", null), openSsh("EC", null))
            .forEach { text ->
                assertThat(import(text, "").passphrase).isNull()
                assertThat(import(text, UNICODE_PASSPHRASE).passphrase).isNull()
            }
    }
}
