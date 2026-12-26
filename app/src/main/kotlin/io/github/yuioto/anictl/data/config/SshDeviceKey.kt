package io.github.yuioto.anictl.data.config

import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.util.OpenSSHPrivateKeyUtil
import org.bouncycastle.crypto.util.OpenSSHPublicKeyUtil
import java.security.SecureRandom
import java.util.Base64

/** Dedicated Ed25519 identities in the same OpenSSH format accepted by the SSH transport. */
internal object SshDeviceKey {
    private const val BEGIN = "-----BEGIN OPENSSH PRIVATE KEY-----"
    private const val END = "-----END OPENSSH PRIVATE KEY-----"

    fun generate(): String {
        val key = Ed25519PrivateKeyParameters(SecureRandom())
        val blob = OpenSSHPrivateKeyUtil.encodePrivateKey(key)
        return try {
            val lines = Base64.getEncoder().encodeToString(blob).chunked(70).joinToString("\n")
            "$BEGIN\n$lines\n$END\n"
        } finally {
            blob.fill(0)
        }
    }

    /** Leave encrypted, incomplete and other imported key types to JSch. */
    fun publicKey(privateKey: String): String? {
        if (privateKey.length !in 1..8192) return null
        val pem = privateKey.trim()
        if (!pem.startsWith(BEGIN) || !pem.endsWith(END)) return null
        return try {
            val payload = pem.removePrefix(BEGIN).removeSuffix(END).filterNot(Char::isWhitespace)
            val blob = Base64.getDecoder().decode(payload)
            val key = try {
                OpenSSHPrivateKeyUtil.parsePrivateKeyBlob(blob) as? Ed25519PrivateKeyParameters ?: return null
            } finally {
                blob.fill(0)
            }
            val encoded = OpenSSHPublicKeyUtil.encodePublicKey(key.generatePublicKey())
            "ssh-ed25519 ${Base64.getEncoder().encodeToString(encoded)} anictl"
        } catch (_: Exception) {
            null
        }
    }
}
