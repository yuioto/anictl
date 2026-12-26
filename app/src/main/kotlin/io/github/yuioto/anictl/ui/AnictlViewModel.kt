package io.github.yuioto.anictl.ui

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.yuioto.anictl.R
import io.github.yuioto.anictl.data.AniflowRepository
import io.github.yuioto.anictl.data.AniflowState
import io.github.yuioto.anictl.data.requestResult
import io.github.yuioto.anictl.data.config.ConnectionConfig
import io.github.yuioto.anictl.data.model.PeerInfo
import io.github.yuioto.anictl.data.model.TorrentView
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

sealed interface UiText {
    data class Dynamic(val value: String) : UiText
    data class Resource(@param:StringRes val resId: Int, val args: List<Any> = emptyList()) : UiText {
        constructor(@StringRes resId: Int, vararg formatArgs: Any) : this(resId, formatArgs.toList())
    }
}

sealed interface TestConnectionResult {
    data object Idle : TestConnectionResult
    data object Testing : TestConnectionResult
    data class Success(val message: UiText) : TestConnectionResult
    data class Failure(val message: UiText) : TestConnectionResult
}

data class TorrentDetailState(
    val hash: String = "",
    val torrent: TorrentView? = null,
    val peers: List<PeerInfo> = emptyList(),
    val error: UiText? = null,
    val peersError: String? = null,
    val loading: Boolean = false,
    val saving: Boolean = false,
    val editError: UiText? = null,
)

class AnictlViewModel(
    private val repository: AniflowRepository,
) : ViewModel() {
    val loadedConfig: StateFlow<ConnectionConfig?> = repository.configFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = null,
    )

    val aniflowState: StateFlow<AniflowState> = repository.state

    private val _testResult = MutableStateFlow<TestConnectionResult>(TestConnectionResult.Idle)
    val testResult: StateFlow<TestConnectionResult> = _testResult.asStateFlow()

    private val _detail = MutableStateFlow(TorrentDetailState())
    val detail = _detail.asStateFlow()
    private var detailJob: Job? = null
    private var testJob: Job? = null
    private var feedJob: Job? = null
    private var guardJob: Job? = null
    private var planJob: Job? = null
    private var intervalJob: Job? = null

    private val _message = MutableStateFlow<UiText?>(null)
    val message: StateFlow<UiText?> = _message.asStateFlow()

    private val jsonParser = Json { ignoreUnknownKeys = true }

    init {
        viewModelScope.launch {
            var previous = aniflowState.value
            aniflowState.collect { state ->
                val statusChanged = previous.statusRevision != state.statusRevision
                val peersChanged = previous.peersRevision != state.peersRevision
                val refreshFailed = previous.error != state.error && state.error != null
                previous = state
                val hash = detail.value.hash
                if (hash.isEmpty() || !(statusChanged || peersChanged || refreshFailed)) return@collect
                val status = state.status
                if (status == null) {
                    if (statusChanged) closeTorrentDetail(hash)
                    return@collect
                }
                _detail.update { current ->
                    val updated = if (statusChanged) status.torrents.firstOrNull { it.infoHash == hash }
                        else current.torrent
                    current.copy(
                        torrent = updated,
                        error = when {
                            refreshFailed -> UiText.Dynamic(state.error)
                            !statusChanged -> current.error
                            updated == null -> UiText.Resource(R.string.detail_not_found)
                            else -> null
                        },
                        peers = if (peersChanged && state.peersError == null) {
                            state.peers.filter { it.infoHash == hash }
                        } else current.peers,
                        peersError = if (peersChanged) state.peersError else current.peersError,
                    )
                }
            }
        }
    }

    suspend fun refreshWhileVisible() {
        loadedConfig.filterNotNull().collectLatest { cfg ->
            if (!cfg.isConfigured) return@collectLatest
            while (true) {
                repository.refresh(cfg)
                if (cfg.autoRefreshSeconds <= 0) break
                delay(cfg.autoRefreshSeconds * 1_000L)
            }
        }
    }

    fun refreshNow() {
        val cfg = loadedConfig.value ?: return
        if (!cfg.isConfigured || aniflowState.value.isRefreshing) return
        viewModelScope.launch { repository.refresh(cfg) }
    }

    fun refreshFeeds(preview: Boolean = false) {
        val cfg = loadedConfig.value ?: return
        if (!cfg.isConfigured || feedJob?.isActive == true) return
        if (preview && aniflowState.value.status?.canPlanFeed != true) return
        feedJob = viewModelScope.launch {
            repository.refreshFeeds(cfg, preview)
                .onSuccess { res ->
                    val errCount = res.feeds.count { it.error.isNotBlank() }
                    _message.value = if (preview) {
                        UiText.Resource(R.string.feed_preview_result, res.feeds.sumOf { it.planned.size }, errCount)
                    } else if (errCount > 0) {
                        UiText.Resource(
                            R.string.feeds_refresh_result_with_errors,
                            res.feeds.size,
                            res.downloaded,
                            errCount,
                        )
                    } else {
                        UiText.Resource(
                            R.string.feeds_refresh_result,
                            res.feeds.size,
                            res.downloaded,
                        )
                    }
                }
                .onFailure { e ->
                    _message.value = e.message?.let { UiText.Dynamic(it) }
                        ?: UiText.Resource(R.string.feeds_refresh_failed)
                }
        }
    }

    fun refreshGuard() {
        val cfg = loadedConfig.value ?: return
        if (aniflowState.value.status?.guard?.canRefresh != true || guardJob?.isActive == true) return
        guardJob = viewModelScope.launch {
            repository.refreshGuard(cfg).onSuccess { stats ->
                _message.value = if (stats.failedSubscriptions > 0) {
                    UiText.Resource(R.string.guard_update_partial, stats.failedSubscriptions)
                } else {
                    UiText.Resource(R.string.guard_update_success, stats.staticRanges)
                }
            }.onFailure {
                _message.value = UiText.Resource(R.string.guard_update_failed, it.message.orEmpty())
            }
        }
    }

    fun runPlanManage() {
        val cfg = loadedConfig.value ?: return
        if (!cfg.isConfigured || planJob?.isActive == true) return
        planJob = viewModelScope.launch {
            repository.runPlanManage(cfg)
                .onSuccess { acts ->
                    _message.value = UiText.Resource(R.string.plan_result_count, acts.size)
                }
                .onFailure { e ->
                    _message.value = e.message?.let { UiText.Dynamic(it) }
                        ?: UiText.Resource(R.string.plan_failed)
                }
        }
    }

    fun saveConfig(cfg: ConnectionConfig) {
        if (!cfg.isConfigured) {
            _message.value = UiText.Resource(R.string.settings_fill_required)
            return
        }
        val previous = loadedConfig.value
        intervalJob?.cancel()
        resetTestResult()
        viewModelScope.launch {
            requestResult { repository.saveConfig(cfg) }.onFailure {
                _message.value = UiText.Resource(R.string.settings_save_failed, it.message.orEmpty())
                return@launch
            }
            _message.value = UiText.Resource(R.string.settings_saved)
            if (cfg.isConfigured && previous == cfg) {
                repository.refresh(cfg)
            }
        }
    }

    fun updateAutoRefreshSeconds(seconds: Int) {
        intervalJob?.cancel()
        val clamped = seconds.coerceIn(0, 300)
        if (loadedConfig.value?.autoRefreshSeconds == clamped) return
        intervalJob = viewModelScope.launch {
            delay(400)
            requestResult { repository.updateAutoRefreshSeconds(clamped) }.onFailure {
                _message.value = UiText.Resource(R.string.settings_save_failed, it.message.orEmpty())
            }
        }
    }

    fun testConnection(cfg: ConnectionConfig) {
        resetTestResult()
        if (!cfg.isConfigured) {
            _testResult.value = TestConnectionResult.Failure(
                UiText.Resource(R.string.settings_fill_required)
            )
            return
        }
        _testResult.value = TestConnectionResult.Testing
        testJob = viewModelScope.launch {
            repository.testConnection(cfg)
                .onSuccess { status ->
                    _testResult.value = TestConnectionResult.Success(
                        UiText.Resource(
                            R.string.settings_test_success,
                            status.torrents.size,
                            status.bans.size,
                        )
                    )
                }
                .onFailure { e ->
                    val text = e.message?.let { UiText.Dynamic(it) }
                        ?: e::class.simpleName?.let { UiText.Dynamic(it) }
                        ?: UiText.Resource(R.string.settings_test_failed)
                    _testResult.value = TestConnectionResult.Failure(text)
                }
        }
    }

    fun resetTestResult() {
        testJob?.cancel()
        _testResult.value = TestConnectionResult.Idle
    }

    fun clearKnownHosts() {
        resetTestResult()
        viewModelScope.launch {
            _message.value = if (requestResult { repository.clearKnownHosts() }.getOrDefault(false)) {
                UiText.Resource(R.string.settings_known_hosts_cleared)
            } else {
                UiText.Resource(R.string.settings_known_hosts_failed)
            }
        }
    }

    fun loadTorrentDetail(hash: String) {
        val cfg = loadedConfig.value ?: return
        if (!cfg.isConfigured || (detail.value.hash == hash && detail.value.saving)) return
        detailJob?.cancel()
        val snapshot = aniflowState.value
        _detail.value = TorrentDetailState(
            hash = hash,
            torrent = snapshot.status?.torrents?.firstOrNull { it.infoHash == hash },
            peers = snapshot.peers.filter { it.infoHash == hash },
            loading = true,
        )
        detailJob = viewModelScope.launch {
            launch {
                val peers = repository.getPeers(cfg, hash)
                if (aniflowState.value.peersRevision == snapshot.peersRevision) {
                    _detail.update {
                        it.copy(
                            peers = peers.getOrDefault(it.peers),
                            peersError = peers.exceptionOrNull()?.message,
                        )
                    }
                }
            }
            val inspected = repository.inspectTorrent(cfg, hash)
            _detail.update {
                if (aniflowState.value.statusRevision != snapshot.statusRevision) {
                    return@update it.copy(loading = false)
                }
                it.copy(
                    torrent = inspected.getOrNull() ?: it.torrent,
                    error = inspected.exceptionOrNull()?.let { e ->
                        e.message?.let { text -> UiText.Dynamic(text) }
                            ?: UiText.Resource(R.string.detail_inspect_failed)
                    },
                    loading = false,
                )
            }
        }
    }

    fun closeTorrentDetail(hash: String) {
        if (detail.value.hash != hash) return
        detailJob?.cancel()
        _detail.value = TorrentDetailState()
    }

    fun clearEditError() {
        _detail.update { it.copy(editError = null) }
    }

    fun patchFacts(hash: String, rawJsonObject: String, onSuccess: () -> Unit = {}) {
        val cfg = loadedConfig.value ?: return
        val current = detail.value
        if (current.hash != hash || current.saving || current.loading || current.torrent == null) return
        val patch = try {
            jsonParser.parseToJsonElement(rawJsonObject).jsonObject
        } catch (e: Exception) {
            _detail.update {
                it.copy(editError = UiText.Resource(R.string.detail_invalid_json, e.message.orEmpty().take(160)))
            }
            return
        }
        _detail.update { it.copy(saving = true, editError = null) }
        viewModelScope.launch {
            // Let a submitted write finish even if the user leaves this screen.
            val result = repository.patchFacts(cfg, hash, patch)
            if (detail.value.hash != hash || !detail.value.saving) return@launch
            result.onSuccess {
                _detail.update { old ->
                    val torrent = old.torrent
                    old.copy(
                        saving = false,
                        torrent = torrent?.copy(facts = JsonObject(torrent.facts + patch)),
                    )
                }
                _message.value = UiText.Resource(R.string.detail_facts_updated)
                onSuccess()
            }.onFailure { e ->
                _detail.update {
                    it.copy(
                        saving = false,
                        editError = e.message?.let { text -> UiText.Dynamic(text) }
                            ?: UiText.Resource(R.string.detail_patch_failed),
                    )
                }
            }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }

    companion object {
        fun factory(repository: AniflowRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AnictlViewModel(repository) as T
                }
            }
    }
}
