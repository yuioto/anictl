package io.github.yuioto.anictl

import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import com.sun.net.httpserver.HttpServer
import io.github.yuioto.anictl.data.config.ConnectionConfig
import io.github.yuioto.anictl.data.config.ConnectionMode
import io.github.yuioto.anictl.data.model.PeerInfo
import io.github.yuioto.anictl.data.remote.HttpAniflowTransport
import io.github.yuioto.anictl.data.remote.TrustedHostKeys
import io.github.yuioto.anictl.ui.screens.peerRowKeys
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class ConnectionTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun persistsFirstHostKeyAndRejectsChangesAcrossConnections() {
        val file = folder.newFile()
        val first = TrustedHostKeys(file)
        val parallel = TrustedHostKeys(file)
        fun key() = KeyPair.genKeyPair(JSch(), KeyPair.ECDSA, 256).publicKeyBlob
        val original = key()
        val replacement = key()
        assertEquals(HostKeyRepository.OK, first.check("host", original))
        assertEquals(HostKeyRepository.CHANGED, parallel.check("host", replacement))
        assertEquals(HostKeyRepository.OK, TrustedHostKeys(file).check("host", original))
        assertEquals(HostKeyRepository.OK, parallel.check("[host]:2222", replacement))
        assertEquals(2, file.readLines().size)
        assertTrue(TrustedHostKeys.clear(file))
        assertEquals(HostKeyRepository.OK, TrustedHostKeys(file).check("host", replacement))
    }

    @Test
    fun rejectsMalformedEndpointsAndFormatsIpv6() {
        val ssh = ConnectionConfig(sshHost = "server", sshUser = "guest", sshPrivateKey = "test")
        assertTrue(ssh.isConfigured)
        assertFalse(ssh.copy(sshPort = 0).isConfigured)
        assertFalse(ssh.copy(sshPort = 65536).isConfigured)
        assertFalse(ssh.copy(remoteSocketPath = "relative.sock").isConfigured)
        assertFalse(ssh.copy(sshHost = "other@host").isConfigured)
        val http = ConnectionConfig(mode = ConnectionMode.DIRECT_HTTP)
        for (url in listOf("not a URL", "ftp://server", "https://user:pass@server", "https://host?q=x",
            "http://host/#x", "https:host", "https:///host", "https://host\\path")) {
            assertFalse(url, http.copy(baseUrl = url).isConfigured)
        }
        assertTrue(http.copy(baseUrl = "https://[::1]:8443/reverse-proxy/").isConfigured)
        assertEquals("[2001:db8::7]:8080", PeerInfo(ip = "2001:db8::7", port = 8080).endpoint)
        assertEquals("ssh://guest@[2001:db8::7]:22", ssh.copy(sshHost = "2001:db8::7").endpointSummary)
    }

    @Test
    fun concurrentConnectionsToOneAddressHaveDistinctStableKeys() {
        val peer = PeerInfo(infoHash = "abc", ip = "::1", port = 8080, peerId = "same")
        val peers = listOf(peer, peer, peer.copy(connectedAt = "2026-01-02T12:00:00Z"))
        assertEquals(3, peerRowKeys(peers).toSet().size)
        assertEquals(peerRowKeys(peers), peerRowKeys(peers.map { it.copy(uploaded = 1234) }))
    }

    @Test
    fun proxyRetryAfterZeroDoesNotRepeatPostOrPatch() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val writes = AtomicInteger()
        server.createContext("/api/") { exchange ->
            writes.incrementAndGet()
            exchange.requestBody.readBytes()
            exchange.responseHeaders.add("Retry-After", "0")
            exchange.sendResponseHeaders(503, -1)
            exchange.close()
        }
        server.start()
        try {
            HttpAniflowTransport("http://127.0.0.1:${server.address.port}", "").use {
                withTimeout(5_000) {
                    assertEquals(503, it.execute("POST", "/api/feeds/refresh").code)
                    assertEquals(503, it.execute("PATCH", "/api/torrents/aa/facts", "{}").code)
                }
                assertEquals(2, writes.get())
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun httpPreservesPrefixAndAuthAndDoesNotReplayTimedOutWrites() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val writes = AtomicInteger()
        server.createContext("/prefix/api/feeds/refresh") { exchange ->
            writes.incrementAndGet()
            val ok = exchange.requestMethod == "POST" && exchange.requestHeaders.getFirst("Authorization") == "Bearer example"
            exchange.sendResponseHeaders(if (ok) 408 else 403, -1)
            exchange.close()
        }
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}/prefix/"
            HttpAniflowTransport(base, " example ").use {
                val result = withTimeout(5_000) { it.execute("POST", "/api/feeds/refresh") }
                assertEquals(408, result.code)
                assertEquals(1, writes.get())
            }
        } finally {
            server.stop(0)
        }
    }
}
