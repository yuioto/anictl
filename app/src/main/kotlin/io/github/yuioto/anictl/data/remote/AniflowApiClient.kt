package io.github.yuioto.anictl.data.remote

import io.github.yuioto.anictl.data.model.Action
import io.github.yuioto.anictl.data.model.GuardStats
import io.github.yuioto.anictl.data.model.HistoryItem
import io.github.yuioto.anictl.data.model.PeerInfo
import io.github.yuioto.anictl.data.model.RefreshFeedsResponse
import io.github.yuioto.anictl.data.model.StatusResponse
import io.github.yuioto.anictl.data.model.TorrentView
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.Closeable
import java.net.URLEncoder

class AniflowApiClient(
    private val transport: AniflowTransport,
) : Closeable {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        coerceInputValues = true
    }

    suspend fun getStatus(): StatusResponse {
        val res = transport.execute("GET", "/api/status")
        if (!res.isSuccessful) throw ApiHttpException(res.code, res.body)
        return json.decodeFromString<StatusResponse>(res.body)
    }

    suspend fun inspectAll(): List<TorrentView> {
        val res = transport.execute("GET", "/api/inspect")
        if (!res.isSuccessful) throw ApiHttpException(res.code, res.body)
        return json.decodeFromString<List<TorrentView>>(res.body)
    }

    suspend fun inspectOne(hashPrefix: String): TorrentView {
        val encoded = URLEncoder.encode(hashPrefix.trim(), Charsets.UTF_8.name())
        val res = transport.execute("GET", "/api/inspect?hash=$encoded")
        if (!res.isSuccessful) throw ApiHttpException(res.code, res.body)
        return json.decodeFromString<TorrentView>(res.body)
    }

    suspend fun getPeers(hashPrefix: String = ""): List<PeerInfo> {
        val trimmed = hashPrefix.trim()
        val path = if (trimmed.isEmpty()) {
            "/api/peers"
        } else {
            "/api/peers?hash=${URLEncoder.encode(trimmed, Charsets.UTF_8.name())}"
        }
        val res = transport.execute("GET", path)
        if (!res.isSuccessful) throw ApiHttpException(res.code, res.body)
        return json.decodeFromString<List<PeerInfo>>(res.body)
    }

    suspend fun getHistory(): List<HistoryItem> {
        val res = transport.execute("GET", "/api/history")
        if (!res.isSuccessful) throw ApiHttpException(res.code, res.body)
        return json.decodeFromString<List<HistoryItem>>(res.body)
    }

    suspend fun refreshFeeds(): RefreshFeedsResponse {
        val res = transport.execute("POST", "/api/feeds/refresh")
        if (!res.isSuccessful) throw ApiHttpException(res.code, res.body)
        return json.decodeFromString<RefreshFeedsResponse>(res.body)
    }

    suspend fun previewFeeds(): RefreshFeedsResponse {
        val res = transport.execute("POST", "/api/plan/feed")
        if (!res.isSuccessful) throw ApiHttpException(res.code, res.body)
        val result = json.decodeFromString<RefreshFeedsResponse>(res.body)
        check(result.preview) { "Expected a feed preview" }
        return result
    }

    suspend fun refreshGuard(): GuardStats {
        val res = transport.execute("POST", "/api/guard/refresh")
        if (!res.isSuccessful) throw ApiHttpException(res.code, res.body)
        return json.decodeFromString<GuardStats>(res.body)
    }

    suspend fun planManage(): List<Action> {
        val res = transport.execute("POST", "/api/plan/manage")
        if (!res.isSuccessful) throw ApiHttpException(res.code, res.body)
        return json.decodeFromString<List<Action>>(res.body)
    }

    suspend fun patchFacts(hash: String, patch: JsonObject) {
        val encodedHash = URLEncoder.encode(hash.trim().lowercase(), Charsets.UTF_8.name())
        val payload = json.encodeToString(JsonObject.serializer(), patch)
        val res = transport.execute("PATCH", "/api/torrents/$encodedHash/facts", payload)
        if (!res.isSuccessful) throw ApiHttpException(res.code, res.body)
    }

    override fun close() {
        transport.close()
    }
}
