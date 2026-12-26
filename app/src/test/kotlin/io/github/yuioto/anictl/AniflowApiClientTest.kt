package io.github.yuioto.anictl

import io.github.yuioto.anictl.data.remote.AniflowApiClient
import io.github.yuioto.anictl.data.remote.AniflowTransport
import io.github.yuioto.anictl.data.remote.HttpResult
import io.github.yuioto.anictl.data.remote.SshUnixSocketTransport
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AniflowApiClientTest {
    private class FakeTransport(
        private val handler: (String, String, String?) -> HttpResult,
    ) : AniflowTransport {
        override suspend fun execute(method: String, pathAndQuery: String, jsonBody: String?): HttpResult =
            handler(method, pathAndQuery, jsonBody)
    }

    @Test
    fun parsesSnakeCaseStatusAndPatchesFacts() = runTest {
        val statusJson = """
            {
              "system": {
                "now": "2026-12-20T01:30:00Z",
                "disk_total": 1000,
                "disk_free": 400,
                "committed_bytes": 50,
                "effective_disk_free": 350,
                "disk_used_percent": 60.0,
                "total_managed_bytes": 500,
                "active_downloads": 1,
                "active_seeding": 2
              },
              "torrents": [
                {
                  "info_hash": "abcdef123456",
                  "name": "[LoliHouse] Frieren - 01",
                  "state": "seeding",
                  "progress": 1.0,
                  "ratio": 2.5,
                  "speed": { "download_10s": 0, "upload_10s": 1024 },
                  "peers": { "total": 5, "active": 2 }
                }
              ],
              "bans": [
                {
                  "prefix": "198.51.100.7/32",
                  "rule": "builtin.client_blacklist",
                  "reason": "xunlei"
                }
              ]
            }
        """.trimIndent()

        var patchedPath = ""
        var patchedBody = ""
        val historyJson = """
            [
              {
                "info_hash": "deadbeef1234",
                "title": "[LoliHouse] Test - 02",
                "feed_name": "mikan",
                "state": "deleted",
                "uploaded": 2048,
                "downloaded": 1024,
                "added_at": "2026-12-12T13:38:09+08:00",
                "deleted_at": "2026-12-15T13:39:39+08:00",
                "delete_reason": "seed target reached"
              }
            ]
        """.trimIndent()
        val client = AniflowApiClient(
            FakeTransport { method, path, body ->
                when {
                    method == "GET" && path == "/api/status" -> HttpResult(200, statusJson)
                    method == "GET" && path == "/api/peers" -> HttpResult(
                        200,
                        """[{"info_hash":"abcdef123456","ip":"203.0.113.10","port":51413,"peer_id":"-qB4650-","client_name":"qBittorrent/4.6.5","progress":0.75,"is_seed":false,"uploaded":4096,"downloaded":2048,"upload_speed":512,"download_speed":256}]""",
                    )
                    method == "GET" && path == "/api/history" -> HttpResult(200, historyJson)
                    method == "POST" && path == "/api/feeds/refresh" -> HttpResult(
                        200,
                        """{"feeds":[{"feed":"mikan","fetched":10,"unseen":2,"downloaded":1}],"downloaded":1}""",
                    )
                    method == "PATCH" -> {
                        patchedPath = path
                        patchedBody = body.orEmpty()
                        HttpResult(200, """{"status":"ok"}""")
                    }
                    else -> HttpResult(404, "not found")
                }
            }
        )

        val status = client.getStatus()
        assertEquals(350L, status.system.effectiveDiskFree)
        assertEquals(1, status.torrents.size)
        assertEquals(1024L, status.torrents[0].speed.upload10s)
        assertEquals("198.51.100.7/32", status.bans[0].prefix)

        val peers = client.getPeers()
        assertEquals(1, peers.size)
        assertEquals("203.0.113.10:51413", peers[0].endpoint)
        assertEquals("qBittorrent/4.6.5", peers[0].clientName)
        assertEquals(512L, peers[0].uploadSpeed)

        val history = client.getHistory()
        assertEquals(1, history.size)
        assertTrue(history[0].isRetired)
        assertEquals("seed target reached", history[0].deleteReason)
        assertEquals(2.0, history[0].ratio, 0.001)

        val refreshRes = client.refreshFeeds()
        assertEquals(1, refreshRes.downloaded)
        assertEquals("mikan", refreshRes.feeds[0].feed)
        assertEquals(10, refreshRes.feeds[0].fetched)

        client.patchFacts("ABCDEF", buildJsonObject { put("watched", true) })
        assertEquals("/api/torrents/abcdef/facts", patchedPath)
        assertTrue(patchedBody.contains("\"watched\":true"))
    }

    @Test
    fun shellQuoteEscapesSingleQuotes() {
        assertEquals("'/var/lib/aniflow/aniflow.sock'", SshUnixSocketTransport.shellQuote("/var/lib/aniflow/aniflow.sock"))
        assertEquals("'/tmp/a'\"'\"'b.sock'", SshUnixSocketTransport.shellQuote("/tmp/a'b.sock"))
    }
}
