package io.github.yuioto.anictl

import io.github.yuioto.anictl.data.AniflowRepository
import io.github.yuioto.anictl.data.AniflowState
import io.github.yuioto.anictl.data.config.ConnectionConfig
import io.github.yuioto.anictl.data.config.ConnectionMode
import io.github.yuioto.anictl.data.config.ConnectionStore
import io.github.yuioto.anictl.data.model.HistoryItem
import io.github.yuioto.anictl.data.model.TorrentView
import io.github.yuioto.anictl.data.remote.AniflowApiClient
import io.github.yuioto.anictl.data.remote.AniflowTransport
import io.github.yuioto.anictl.data.remote.HttpResult
import io.github.yuioto.anictl.ui.screens.historyOutsideSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

internal val httpConfig = ConnectionConfig(mode = ConnectionMode.DIRECT_HTTP, baseUrl = "https://first.invalid")

internal class MemoryStore : ConnectionStore {
    override val configFlow = MutableStateFlow(httpConfig)
    override suspend fun save(config: ConnectionConfig) { configFlow.value = config }
    override suspend fun saveAutoRefreshSeconds(seconds: Int) {
        configFlow.value = configFlow.value.copy(autoRefreshSeconds = seconds)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.repository(
    store: MemoryStore,
    handler: suspend (ConnectionConfig, String, String?) -> HttpResult,
) = AniflowRepository(store, File("unused"), StandardTestDispatcher(testScheduler)) { cfg, _ ->
    AniflowApiClient(object : AniflowTransport {
        override suspend fun execute(method: String, pathAndQuery: String, jsonBody: String?) =
            handler(cfg, pathAndQuery, jsonBody)
    })
}

internal fun status(name: String = "one") = HttpResult(
    200,
    """{"system":{},"torrents":[{"info_hash":"aa","name":"$name","tags":null,"files":null}]}""",
)

@OptIn(ExperimentalCoroutinesApi::class)
class RepositoryTest {
    @Test
    fun publishesStatusAndPeersBeforeSlowHistoryCompletes() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repo = repository(MemoryStore()) { _, path, _ ->
            when (path) {
                "/api/status" -> status()
                "/api/peers" -> HttpResult(200, """[{"ip":"127.0.0.1"}]""")
                "/api/history" -> { gate.await(); HttpResult(200, "[]") }
                else -> error(path)
            }
        }
        backgroundScope.launch { repo.configFlow.collect() }
        runCurrent()
        val refresh = launch { repo.refresh(httpConfig) }
        runCurrent()
        assertTrue(repo.state.value.isRefreshing)
        assertFalse(repo.state.value.historyLoaded)
        assertEquals("one", repo.state.value.status?.torrents?.single()?.name)
        assertEquals("127.0.0.1", repo.state.value.peers.single().ip)
        gate.complete(Unit)
        refresh.join()
        assertTrue(repo.state.value.historyLoaded)
        assertFalse(repo.state.value.isRefreshing)
    }

    @Test
    fun changingServersDiscardsQueuedOperationsBeforeSending() = runTest {
        val gate = CompletableDeferred<Unit>()
        val calls = mutableListOf<String>()
        val repo = repository(MemoryStore()) { _, path, _ ->
            calls += path
            gate.await()
            status()
        }
        backgroundScope.launch { repo.configFlow.collect() }
        runCurrent()
        val refresh = launch { repo.refresh(httpConfig) }
        runCurrent()
        val guard = launch { repo.refreshGuard(httpConfig) }
        runCurrent()
        assertTrue(repo.state.value.isRefreshingGuard)
        repo.saveConfig(httpConfig.copy(baseUrl = "https://second.invalid"))
        runCurrent()
        gate.complete(Unit)
        refresh.join()
        guard.join()
        assertTrue(guard.isCancelled)
        assertEquals(listOf("/api/status"), calls)
        assertEquals(AniflowState(), repo.state.value)
    }

    @Test
    fun partialFailureKeepsWorkingEndpointsAndRecovers() = runTest {
        var failing = false
        val repo = repository(MemoryStore()) { _, path, _ ->
            when (path) {
                "/api/status" -> status(if (failing) "updated" else "first")
                "/api/peers" -> if (failing) HttpResult(500, "backend busy") else HttpResult(200, """[{"ip":"127.0.0.1"}]""")
                "/api/history" -> if (failing) HttpResult(404, "not supported") else HttpResult(200, """[{"info_hash":"bb"}]""")
                else -> error(path)
            }
        }
        backgroundScope.launch { repo.configFlow.collect() }
        runCurrent()
        repo.refresh(httpConfig)
        failing = true
        repo.refresh(httpConfig)
        val state = repo.state.value
        assertEquals("updated", state.status?.torrents?.single()?.name)
        assertNull(state.error)
        assertTrue(state.peersError.orEmpty().contains("500"))
        assertTrue(state.historyError.orEmpty().contains("404"))
        assertEquals("127.0.0.1", state.peers.single().ip)
        assertEquals("bb", state.history.single().infoHash)
        failing = false
        repo.refresh(httpConfig)
        assertNull(repo.state.value.peersError)
        assertNull(repo.state.value.historyError)
    }

    @Test
    fun switchingConnectionsDiscardsLateResultsEvenIfFirstServerIsSlow() = runTest {
        val gate = CompletableDeferred<Unit>()
        val store = MemoryStore()
        val repo = repository(store) { cfg, path, _ ->
            if (path == "/api/status") {
                if (cfg == httpConfig) gate.await()
                status(cfg.baseUrl)
            } else HttpResult(200, "[]")
        }
        backgroundScope.launch { repo.configFlow.collect() }
        runCurrent()
        val late = launch { repo.refresh(httpConfig) }
        runCurrent()
        assertTrue(repo.state.value.isRefreshing)
        val next = httpConfig.copy(baseUrl = "https://second.invalid")
        repo.saveConfig(next)
        runCurrent()
        assertEquals(AniflowState(), repo.state.value)
        repo.refresh(next)
        gate.complete(Unit)
        late.join()
        assertEquals(next.baseUrl, repo.state.value.status?.torrents?.single()?.name)
        repo.updateAutoRefreshSeconds(42)
        runCurrent()
        assertEquals(next.baseUrl, repo.state.value.status?.torrents?.single()?.name)
        repo.saveConfig(ConnectionConfig())
        runCurrent()
        assertEquals(AniflowState(), repo.state.value)
    }

    @Test
    fun cancelledRefreshDoesNotShowAnErrorOrKeepSpinnerRunning() = runTest {
        val repo = repository(MemoryStore()) { _, _, _ -> kotlinx.coroutines.awaitCancellation() }
        backgroundScope.launch { repo.configFlow.collect() }
        runCurrent()
        val refresh = launch { repo.refresh(httpConfig) }
        runCurrent()
        assertTrue(repo.state.value.isRefreshing)
        refresh.cancel()
        refresh.join()
        assertFalse(repo.state.value.isRefreshing)
        assertNull(repo.state.value.error)
    }

    @Test
    fun rejectsUnrelatedJsonAndKeepsPerFeedResults() = runTest {
        val repo = repository(MemoryStore()) { _, path, _ ->
            if (path == "/api/feeds/refresh") {
                HttpResult(200, """{"feeds":[{"feed":"A","error":"temporary failure","fetched":5}]}""")
            } else HttpResult(200, """{"ok":true}""")
        }
        backgroundScope.launch { repo.configFlow.collect() }
        runCurrent()
        assertTrue(repo.testConnection(httpConfig).isFailure)
        assertTrue(repo.refreshFeeds(httpConfig).isSuccess)
        assertEquals("temporary failure", repo.state.value.feedResult?.feeds?.single()?.error)
        assertFalse(repo.state.value.isRefreshingFeeds)
        assertTrue(repo.state.value.error != null)
    }

    @Test
    fun savedButUnloadedTorrentsAreNotLostOrDuplicated() {
        val active = listOf(TorrentView(infoHash = "ABC"))
        val stored = listOf(
            HistoryItem(infoHash = "abc", state = "seeding"),
            HistoryItem(infoHash = "def", state = "paused"),
            HistoryItem(infoHash = "ghi", state = "deleted"),
            HistoryItem(infoHash = "DEF", state = "paused"),
        )
        assertEquals(listOf("def", "ghi"), historyOutsideSnapshot(active, stored).map { it.infoHash })
    }
}
