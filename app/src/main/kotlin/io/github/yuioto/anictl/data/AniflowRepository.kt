package io.github.yuioto.anictl.data

import io.github.yuioto.anictl.data.config.ConnectionConfig
import io.github.yuioto.anictl.data.config.ConnectionMode
import io.github.yuioto.anictl.data.config.ConnectionStore
import io.github.yuioto.anictl.data.model.Action
import io.github.yuioto.anictl.data.model.GuardStats
import io.github.yuioto.anictl.data.model.HistoryItem
import io.github.yuioto.anictl.data.model.PeerInfo
import io.github.yuioto.anictl.data.model.RefreshFeedsResponse
import io.github.yuioto.anictl.data.model.StatusResponse
import io.github.yuioto.anictl.data.model.TorrentView
import io.github.yuioto.anictl.data.remote.AniflowApiClient
import io.github.yuioto.anictl.data.remote.HttpAniflowTransport
import io.github.yuioto.anictl.data.remote.SshUnixSocketTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.io.File

data class AniflowState(
    val status: StatusResponse? = null,
    val peers: List<PeerInfo> = emptyList(),
    val history: List<HistoryItem> = emptyList(),
    val peersError: String? = null,
    val historyError: String? = null,
    val plannedActions: List<Action>? = null,
    val feedResult: RefreshFeedsResponse? = null,
    val feedError: String? = null,
    val planError: String? = null,
    val isRefreshing: Boolean = false,
    val isRefreshingFeeds: Boolean = false,
    val isPreviewingFeeds: Boolean = false,
    val isRefreshingGuard: Boolean = false,
    val isPlanning: Boolean = false,
    val error: String? = null,
    val lastUpdatedEpochMs: Long? = null,
    // Separate revisions keep a late detail response from replacing a newer
    // snapshot, even for successive updates in the same millisecond.
    val statusRevision: Long = 0,
    val peersRevision: Long = 0,
    val historyLoaded: Boolean = false,
)

private fun newClient(config: ConnectionConfig, knownHosts: File) = AniflowApiClient(
    when (config.mode) {
        ConnectionMode.SSH_UNIX_SOCKET -> SshUnixSocketTransport(config, knownHosts)
        ConnectionMode.DIRECT_HTTP -> HttpAniflowTransport(config.baseUrl, config.bearerToken)
    }
)

internal suspend inline fun <T> requestResult(block: () -> T): Result<T> = try {
    val result = block()
    currentCoroutineContext().ensureActive()
    Result.success(result)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    currentCoroutineContext().ensureActive()
    Result.failure(e)
}

private fun Throwable.description() = message?.take(320)?.takeIf { it.isNotBlank() } ?: javaClass.simpleName

class AniflowRepository(
    private val preferences: ConnectionStore,
    private val knownHostsFile: File,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clientFactory: (ConnectionConfig, File) -> AniflowApiClient = ::newClient,
) {
    private val _state = MutableStateFlow(AniflowState())
    val state: StateFlow<AniflowState> = _state.asStateFlow()

    private class Connection(val config: ConnectionConfig, val client: AniflowApiClient) {
        val refreshLock = Mutex()
    }

    private val lock = Any()
    private var active: Connection? = null

    // Only a persisted configuration can switch the active connection. A slow
    // request from a previous server may finish, but can never switch it back.
    val configFlow: Flow<ConnectionConfig> = preferences.configFlow.onEach { config ->
        synchronized(lock) {
            if (active?.config?.sameTransport(config) != true) {
                active?.client?.close()
                active = if (config.isConfigured) Connection(config, clientFactory(config, knownHostsFile)) else null
                _state.value = AniflowState()
            }
        }
    }.flowOn(dispatcher)

    private fun connection(config: ConnectionConfig) = synchronized(lock) {
        active?.takeIf { it.config.sameTransport(config) }
            ?: throw CancellationException("Connection changed")
    }

    private fun Connection.update(transform: (AniflowState) -> AniflowState) = synchronized(lock) {
        if (active === this) _state.value = transform(_state.value)
    }

    private fun Connection.isCurrent(): Boolean = synchronized(lock) { active === this }

    private suspend fun <T> execute(config: ConnectionConfig, block: suspend Connection.() -> T): Result<T> =
        withContext(dispatcher) {
            val session = connection(config)
            val result = requestResult { session.block() }
            if (connection(config) !== session) throw CancellationException("Connection changed")
            result
        }

    suspend fun saveConfig(config: ConnectionConfig) = preferences.save(config)

    suspend fun updateAutoRefreshSeconds(seconds: Int) = preferences.saveAutoRefreshSeconds(seconds)

    suspend fun clearKnownHosts(): Boolean = withContext(dispatcher) {
        synchronized(lock) {
            val session = active
            if (session?.config?.mode == ConnectionMode.SSH_UNIX_SOCKET) {
                session.client.close()
                active = Connection(session.config, clientFactory(session.config, knownHostsFile))
                _state.value = AniflowState()
            }
            SshUnixSocketTransport.clearKnownHosts(knownHostsFile)
        }
    }

    suspend fun testConnection(config: ConnectionConfig): Result<StatusResponse> = withContext(dispatcher) {
        requestResult { clientFactory(config, knownHostsFile).use { it.getStatus() } }
    }

    suspend fun refresh(config: ConnectionConfig) {
        if (!config.isConfigured) return
        withContext(dispatcher) { connection(config).refresh() }
    }

    private suspend fun Connection.refresh() = refreshLock.withLock {
        if (!isCurrent()) return@withLock
        update { it.copy(isRefreshing = true) }
        try {
            val status = requestResult { client.getStatus() }.getOrElse { error ->
                update { it.copy(error = error.description()) }
                return@withLock
            }
            if (!isCurrent()) return@withLock
            update {
                it.copy(
                    status = status,
                    error = null,
                    lastUpdatedEpochMs = System.currentTimeMillis(),
                    statusRevision = it.statusRevision + 1,
                )
            }
            // Publish each response as it arrives. History may be large and
            // older servers may lack one of these endpoints entirely.
            coroutineScope {
                launch {
                    val peers = requestResult { client.getPeers() }
                    update {
                        it.copy(
                            peers = peers.getOrDefault(it.peers),
                            peersError = peers.exceptionOrNull()?.description(),
                            peersRevision = it.peersRevision + 1,
                        )
                    }
                }
                launch {
                    val history = requestResult { client.getHistory() }
                    update {
                        it.copy(
                            history = history.getOrDefault(it.history),
                            historyError = history.exceptionOrNull()?.description(),
                            historyLoaded = true,
                        )
                    }
                }
            }
        } finally {
            update { it.copy(isRefreshing = false) }
        }
    }

    suspend fun refreshFeeds(config: ConnectionConfig, preview: Boolean = false): Result<RefreshFeedsResponse> = execute(config) {
        update { it.copy(isRefreshingFeeds = !preview, isPreviewingFeeds = preview, feedError = null, feedResult = null) }
        try {
            val result = requestResult { if (preview) client.previewFeeds() else client.refreshFeeds() }
            update { it.copy(feedResult = result.getOrNull(), feedError = result.exceptionOrNull()?.description()) }
            if (result.isSuccess && !preview) refresh()
            result.getOrThrow()
        } finally {
            update { it.copy(isRefreshingFeeds = false, isPreviewingFeeds = false) }
        }
    }

    suspend fun refreshGuard(config: ConnectionConfig): Result<GuardStats> = execute(config) {
        update { it.copy(isRefreshingGuard = true) }
        try {
            refreshLock.withLock {
                if (!isCurrent()) throw CancellationException("Connection changed")
                val stats = client.refreshGuard()
                update { it.copy(status = it.status?.copy(guard = stats)) }
                stats
            }
        } finally {
            update { it.copy(isRefreshingGuard = false) }
        }
    }

    suspend fun runPlanManage(config: ConnectionConfig): Result<List<Action>> = execute(config) {
        update { it.copy(isPlanning = true, planError = null, plannedActions = null) }
        try {
            val result = requestResult { client.planManage() }
            update { it.copy(plannedActions = result.getOrNull(), planError = result.exceptionOrNull()?.description()) }
            result.getOrThrow()
        } finally {
            update { it.copy(isPlanning = false) }
        }
    }

    suspend fun inspectTorrent(config: ConnectionConfig, hashPrefix: String): Result<TorrentView> =
        execute(config) { client.inspectOne(hashPrefix) }

    suspend fun getPeers(config: ConnectionConfig, hashPrefix: String): Result<List<PeerInfo>> =
        execute(config) { client.getPeers(hashPrefix) }

    suspend fun patchFacts(config: ConnectionConfig, hash: String, patch: JsonObject): Result<Unit> =
        execute(config) {
            client.patchFacts(hash, patch)
            refresh()
        }
}
