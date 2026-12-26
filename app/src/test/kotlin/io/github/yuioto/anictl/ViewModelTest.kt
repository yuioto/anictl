package io.github.yuioto.anictl

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import io.github.yuioto.anictl.data.remote.HttpResult
import io.github.yuioto.anictl.ui.AnictlViewModel
import io.github.yuioto.anictl.ui.TestConnectionResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelTest {
    private fun scenario(
        handler: suspend (String, String?) -> HttpResult,
        test: suspend TestScope.(AnictlViewModel, MemoryStore) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val models = ViewModelStore()
        try {
            val settings = MemoryStore()
            val repo = repository(settings) { _, path, body -> handler(path, body) }
            val vm = ViewModelProvider.create(models, AnictlViewModel.factory(repo))[AnictlViewModel::class]
            runCurrent()
            test(vm, settings)
        } finally {
            models.clear()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun pollingStopsOnBackgroundAndUpdatesDetailAndInterval() {
        var count = 0
        scenario({ path, _ ->
            when (path) {
                "/api/status" -> status("snapshot-${++count}")
                "/api/inspect?hash=aa" -> HttpResult(200, """{"info_hash":"aa","name":"detail"}""")
                else -> HttpResult(200, "[]")
            }
        }) { vm, store ->
            val visible = backgroundScope.launch { vm.refreshWhileVisible() }
            runCurrent()
            assertEquals(1, count)
            vm.loadTorrentDetail("aa")
            runCurrent()
            assertEquals("detail", vm.detail.value.torrent?.name)
            vm.updateAutoRefreshSeconds(1)
            vm.updateAutoRefreshSeconds(2)
            advanceTimeBy(401)
            runCurrent()
            assertEquals(2, store.configFlow.value.autoRefreshSeconds)
            assertEquals("snapshot-2", vm.detail.value.torrent?.name)
            advanceTimeBy(2000)
            runCurrent()
            assertEquals(3, count)
            visible.cancel()
            advanceTimeBy(20_000)
            runCurrent()
            assertEquals(3, count)
        }
    }

    @Test
    fun lateInspectAndPeerResponsesDoNotRollBackANewerRefresh() {
        val gate = CompletableDeferred<Unit>()
        scenario({ path, _ ->
            when (path) {
                "/api/status" -> status("new")
                "/api/peers" -> HttpResult(200, """[{"info_hash":"aa","ip":"127.0.0.2"}]""")
                "/api/inspect?hash=aa" -> {
                    gate.await()
                    HttpResult(200, """{"info_hash":"aa","name":"old"}""")
                }
                "/api/peers?hash=aa" -> {
                    gate.await()
                    HttpResult(200, """[{"info_hash":"aa","ip":"127.0.0.1"}]""")
                }
                else -> HttpResult(200, "[]")
            }
        }) { vm, _ ->
            vm.loadTorrentDetail("aa")
            runCurrent()
            vm.refreshNow()
            runCurrent()
            gate.complete(Unit)
            runCurrent()
            assertFalse(vm.detail.value.loading)
            assertEquals("new", vm.detail.value.torrent?.name)
            assertEquals("127.0.0.2", vm.detail.value.peers.single().ip)
        }
    }

    @Test
    fun oldTestAndDetailsCannotOverwriteNewSelection() {
        val gate = CompletableDeferred<Unit>()
        scenario({ path, _ ->
            when (path) {
                "/api/status" -> { gate.await(); status() }
                "/api/inspect?hash=aa" -> { gate.await(); HttpResult(200, """{"info_hash":"aa"}""") }
                "/api/inspect?hash=bb" -> HttpResult(200, """{"info_hash":"bb"}""")
                else -> HttpResult(200, "[]")
            }
        }) { vm, _ ->
            vm.testConnection(httpConfig)
            vm.loadTorrentDetail("aa")
            runCurrent()
            vm.resetTestResult()
            vm.loadTorrentDetail("bb")
            gate.complete(Unit)
            runCurrent()
            assertEquals(TestConnectionResult.Idle, vm.testResult.value)
            assertEquals("bb", vm.detail.value.torrent?.infoHash)
            assertFalse(vm.detail.value.loading)
            vm.closeTorrentDetail("aa")
            assertEquals("bb", vm.detail.value.hash)
        }
    }

    @Test
    fun previewNeverFallsBackToRefreshAndBlocksDoubleClicks() {
        val gate = CompletableDeferred<Unit>()
        val requests = mutableListOf<String>()
        var supported = false
        scenario({ path, _ ->
            requests += path
            when (path) {
                "/api/status" -> if (supported) HttpResult(200, """{"system":{},"can_plan_feed":true}""") else status()
                "/api/plan/feed" -> {
                    gate.await()
                    HttpResult(503, "temporary error")
                }
                else -> HttpResult(200, "[]")
            }
        }) { vm, _ ->
            vm.refreshNow()
            runCurrent()
            vm.refreshFeeds(preview = true)
            runCurrent()
            assertFalse(requests.contains("/api/plan/feed"))
            supported = true
            vm.refreshNow()
            runCurrent()
            requests.clear()
            vm.refreshFeeds(preview = true)
            runCurrent()
            assertTrue(vm.aniflowState.value.isPreviewingFeeds)
            vm.refreshFeeds(preview = true)
            vm.refreshFeeds()
            gate.complete(Unit)
            runCurrent()
            assertEquals(listOf("/api/plan/feed"), requests)
            assertTrue(vm.aniflowState.value.feedError.orEmpty().contains("503"))
            assertFalse(vm.aniflowState.value.isPreviewingFeeds)
        }
    }

    @Test
    fun factsValidationAndDoubleClickDoNotSendExtraWrites() {
        var writes = 0
        scenario({ path, body ->
            when (path) {
                "/api/inspect?hash=aa" -> HttpResult(200, """{"info_hash":"aa"}""")
                "/api/torrents/aa/facts" -> {
                    assertEquals("""{"watched":true}""", body)
                    writes++
                    HttpResult(200, "{}")
                }
                "/api/status" -> status()
                else -> HttpResult(200, "[]")
            }
        }) { vm, _ ->
            vm.loadTorrentDetail("aa")
            runCurrent()
            vm.patchFacts("aa", "[]")
            assertTrue(vm.detail.value.editError != null)
            assertEquals(0, writes)
            repeat(2) { vm.patchFacts("aa", """{"watched":true}""") }
            runCurrent()
            assertEquals(1, writes)
            assertNull(vm.detail.value.editError)
            assertFalse(vm.detail.value.saving)
            assertEquals("true", vm.detail.value.torrent?.facts?.get("watched").toString())
        }
    }
}
