package io.github.yuioto.anictl.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Required
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.util.Locale

@Serializable
data class GuardStats(
    val enabled: Boolean = false,
    @SerialName("dry_run") val dryRun: Boolean = false,
    @SerialName("builtin_rules") val builtinRules: Boolean = false,
    @SerialName("static_ranges") val staticRanges: Int = 0,
    val subscriptions: Int = 0,
    @SerialName("failed_subscriptions") val failedSubscriptions: Int = 0,
    @SerialName("can_refresh") val canRefresh: Boolean = false,
    @SerialName("last_updated_at") val lastUpdatedAt: String? = null,
)

@Serializable
data class StatusResponse(
    @Required val system: SystemView = SystemView(),
    @SerialName("can_plan_feed") val canPlanFeed: Boolean = false,
    val torrents: List<TorrentView> = emptyList(),
    val bans: List<BanRecord> = emptyList(),
    val guard: GuardStats? = null,
)

@Serializable
data class SystemView(
    val now: String? = null,
    @SerialName("disk_total") val diskTotal: Long = 0,
    @SerialName("disk_free") val diskFree: Long = 0,
    @SerialName("committed_bytes") val committedBytes: Long = 0,
    @SerialName("effective_disk_free") val effectiveDiskFree: Long = 0,
    @SerialName("disk_used_percent") val diskUsedPercent: Double = 0.0,
    @SerialName("total_managed_bytes") val totalManagedBytes: Long = 0,
    @SerialName("active_downloads") val activeDownloads: Int = 0,
    @SerialName("active_seeding") val activeSeeding: Int = 0,
)

@Serializable
data class ParsedAnime(
    val fansub: String = "",
    val anime: String = "",
    val episode: Int = 0,
    @SerialName("episode_raw") val episodeRaw: String = "",
    val version: Int = 1,
    val resolution: String = "",
    val codec: String = "",
    @SerialName("is_batch") val isBatch: Boolean = false,
    val valid: Boolean = false,
)

@Serializable
data class BGMView(
    val matched: Boolean = false,
    val synced: Boolean = false,
    @SerialName("synced_at") val syncedAt: String? = null,
    @SerialName("subject_id") val subjectId: Int = 0,
    val status: String = "",
    @SerialName("episode_watched") val episodeWatched: Boolean = false,
)

@Serializable
data class SpeedStats(
    @SerialName("download_10s") val download10s: Long = 0,
    @SerialName("upload_10s") val upload10s: Long = 0,
    @SerialName("download_1m") val download1m: Long = 0,
    @SerialName("upload_1m") val upload1m: Long = 0,
    @SerialName("upload_5m") val upload5m: Long = 0,
)

@Serializable
data class PeerStats(
    val total: Int = 0,
    val active: Int = 0,
    @SerialName("half_open") val halfOpen: Int = 0,
    @SerialName("unchoking_me") val unchokingMe: Int = 0,
    @SerialName("interested_in") val interestedIn: Int = 0,
    @SerialName("swarm_seeders") val swarmSeeders: Int = 0,
    @SerialName("swarm_leechers") val swarmLeechers: Int = 0,
)

@Serializable
data class FileView(
    val path: String = "",
    val length: Long = 0,
    @SerialName("completed_bytes") val completedBytes: Long = 0,
)

@Serializable
data class TorrentView(
    @SerialName("info_hash") val infoHash: String = "",
    val name: String = "",
    @SerialName("feed_name") val feedName: String = "",
    val dir: String = "",
    val tags: List<String> = emptyList(),
    @SerialName("max_down") val maxDown: Long = 0,
    @SerialName("max_up") val maxUp: Long = 0,
    val parsed: ParsedAnime = ParsedAnime(),
    val bgm: BGMView = BGMView(),
    val facts: JsonObject = JsonObject(emptyMap()),
    val state: String = "",
    val downloading: Boolean = false,
    val seeding: Boolean = false,
    val paused: Boolean = false,
    @SerialName("added_at") val addedAt: String? = null,
    @SerialName("completed_at") val completedAt: String? = null,
    @SerialName("last_active_at") val lastActiveAt: String? = null,
    val age: Long = 0,
    @SerialName("seed_age") val seedAge: Long = 0,
    @SerialName("idle_age") val idleAge: Long = 0,
    @SerialName("total_bytes") val totalBytes: Long = 0,
    @SerialName("completed_bytes") val completedBytes: Long = 0,
    @SerialName("missing_bytes") val missingBytes: Long = 0,
    val progress: Double = 0.0,
    @SerialName("pieces_total") val piecesTotal: Int = 0,
    @SerialName("pieces_complete") val piecesComplete: Int = 0,
    @SerialName("pieces_pending") val piecesPending: Int = 0,
    val uploaded: Long = 0,
    val downloaded: Long = 0,
    val ratio: Double = 0.0,
    @SerialName("wasted_bytes") val wastedBytes: Long = 0,
    val speed: SpeedStats = SpeedStats(),
    val peers: PeerStats = PeerStats(),
    val files: List<FileView> = emptyList(),
)

@Serializable
data class BanRecord(
    val prefix: String = "",
    val rule: String = "",
    val reason: String = "",
    @SerialName("banned_at") val bannedAt: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
)

@Serializable
data class PeerInfo(
    @SerialName("info_hash") val infoHash: String = "",
    val ip: String = "",
    val port: Int = 0,
    @SerialName("peer_id") val peerId: String = "",
    @SerialName("client_name") val clientName: String = "",
    val progress: Double = 0.0,
    @SerialName("is_seed") val isSeed: Boolean = false,
    val uploaded: Long = 0,
    val downloaded: Long = 0,
    @SerialName("upload_speed") val uploadSpeed: Long = 0,
    @SerialName("download_speed") val downloadSpeed: Long = 0,
    @SerialName("connected_at") val connectedAt: String? = null,
    @SerialName("uploaded_total_ip") val uploadedTotalIp: Long = 0,
    @SerialName("max_progress") val maxProgress: Double = 0.0,
    @SerialName("progress_regressed") val progressRegressed: Boolean = false,
    @SerialName("reconnect_count") val reconnectCount: Int = 0,
) {
    val endpoint: String get() = when {
        port <= 0 -> ip
        ':' in ip -> "[$ip]:$port"
        else -> "$ip:$port"
    }
}

@Serializable
data class HistoryItem(
    @SerialName("info_hash") val infoHash: String = "",
    val title: String = "",
    @SerialName("feed_name") val feedName: String = "",
    val state: String = "",
    val parsed: ParsedAnime = ParsedAnime(),
    val uploaded: Long = 0,
    val downloaded: Long = 0,
    @SerialName("added_at") val addedAt: String? = null,
    @SerialName("completed_at") val completedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("delete_reason") val deleteReason: String = "",
) {
    val isRetired: Boolean get() = state == "deleted" || state == "dropped"
    val ratio: Double get() = if (downloaded > 0L) uploaded.toDouble() / downloaded.toDouble() else 0.0
}

@Serializable
data class FeedItem(
    @SerialName("feed_name") val feedName: String = "",
    val guid: String = "",
    val title: String = "",
    val description: String = "",
    val link: String = "",
    @SerialName("torrent_url") val torrentUrl: String = "",
    val magnet: String = "",
    @SerialName("info_hash") val infoHash: String = "",
    val size: Long = 0,
    @SerialName("published_at") val publishedAt: String? = null,
    val parsed: ParsedAnime = ParsedAnime(),
    val bgm: BGMView = BGMView(),
    val facts: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class RefreshFeedsResponse(
    val preview: Boolean = false,
    val feeds: List<FeedRefreshResult> = emptyList(),
    val downloaded: Int = 0,
)

@Serializable
data class PlannedDownload(
    val title: String = "",
    val dir: String = "",
)

@Serializable
data class FeedRefreshResult(
    val feed: String = "",
    val fetched: Int = 0,
    val unseen: Int = 0,
    val deferred: Int = 0,
    val planned: List<PlannedDownload> = emptyList(),
    val downloaded: Int = 0,
    val error: String = "",
)

@Serializable
data class Action(
    val kind: String = "",
    val item: FeedItem? = null,
    @SerialName("info_hash") val infoHash: String = "",
    val dir: String = "",
    val tags: List<String> = emptyList(),
    @SerialName("max_down") val maxDown: Long = 0,
    @SerialName("max_up") val maxUp: Long = 0,
    val reason: String = "",
    @SerialName("dedup_key") val dedupKey: String = "",
    val message: String = "",
    val level: String = "",
    val cooldown: Long = 0,
    @SerialName("hook_name") val hookName: String = "",
    val data: Map<String, JsonElement> = emptyMap(),
)

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KiB", "MiB", "GiB", "TiB")
    var value = bytes.toDouble()
    var unitIdx = 0
    while (value >= 1024.0 && unitIdx < units.lastIndex) {
        value /= 1024.0
        unitIdx++
    }
    return if (unitIdx == 0) "$bytes B" else String.format(Locale.US, "%.2f %s", value, units[unitIdx])
}

fun formatSpeed(bytesPerSec: Long): String = "${formatBytes(bytesPerSec)}/s"

fun formatDurationNanos(nanos: Long): String {
    val totalSeconds = nanos / 1_000_000_000L
    if (totalSeconds <= 0L) return "0s"
    val days = totalSeconds / 86_400L
    val hours = (totalSeconds % 86_400L) / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        days > 0 -> "${days}d ${hours}h"
        hours > 0 -> "${hours}h ${minutes}m"
        minutes > 0 -> "${minutes}m ${seconds}s"
        else -> "${seconds}s"
    }
}
