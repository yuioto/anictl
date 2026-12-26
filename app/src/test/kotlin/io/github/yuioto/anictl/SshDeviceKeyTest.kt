package io.github.yuioto.anictl

import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import io.github.yuioto.anictl.data.config.SshDeviceKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class SshDeviceKeyTest {
    @Test
    fun publicKeyMatchesTheIdentityUsedByJsch() {
        val pem = SshDeviceKey.generate()
        val publicKey = requireNotNull(SshDeviceKey.publicKey(pem))
        assertTrue(publicKey.startsWith("ssh-ed25519 "))
        assertFalse(publicKey.contains("PRIVATE"))
        assertEquals(publicKey, SshDeviceKey.publicKey(pem.replace("\n", "\r\n")))
        assertNotEquals(publicKey, SshDeviceKey.publicKey(SshDeviceKey.generate()))
        val pair = KeyPair.load(JSch(), pem.toByteArray(), null)
        try {
            assertFalse(pair.isEncrypted)
            assertEquals(Base64.getEncoder().encodeToString(pair.publicKeyBlob), publicKey.split(" ")[1])
        } finally {
            pair.dispose()
        }
    }

    @Test
    fun invalidOrIncompleteKeyHasNoCopyAction() {
        val pem = SshDeviceKey.generate()
        for (input in listOf("", "not a key", pem.take(90), pem + pem, pem.replaceAfter("\n", "!\n-----END OPENSSH PRIVATE KEY-----"), "x".repeat(8193))) {
            assertNull(SshDeviceKey.publicKey(input))
        }
    }
}
