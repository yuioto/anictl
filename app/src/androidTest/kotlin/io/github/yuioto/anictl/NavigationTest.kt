package io.github.yuioto.anictl

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import io.github.yuioto.anictl.data.AniflowRepository
import io.github.yuioto.anictl.data.config.ConnectionConfig
import io.github.yuioto.anictl.data.config.ConnectionMode
import io.github.yuioto.anictl.data.config.ConnectionStore
import io.github.yuioto.anictl.data.remote.AniflowApiClient
import io.github.yuioto.anictl.data.remote.AniflowTransport
import io.github.yuioto.anictl.data.remote.HttpResult
import io.github.yuioto.anictl.ui.AnictlViewModel
import io.github.yuioto.anictl.ui.theme.AnictlTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class NavigationTest {
    @get:Rule val compose = createComposeRule()
    private val models = ViewModelStore()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    // The chip and the torrent status have the same Chinese label.
    private fun seedingFilter() = compose.onNode(isSelectable() and hasText(text(R.string.filter_seeding)))

    private fun waitFor(label: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Before
    fun setup() {
        val store = object : ConnectionStore {
            override val configFlow = MutableStateFlow(
                ConnectionConfig(mode = ConnectionMode.DIRECT_HTTP, baseUrl = "https://example.invalid", autoRefreshSeconds = 0)
            )
            override suspend fun save(config: ConnectionConfig) { configFlow.value = config }
            override suspend fun saveAutoRefreshSeconds(seconds: Int) = Unit
        }
        val torrent = """{"info_hash":"abc","name":"Sample Episode","seeding":true,"state":"seeding","progress":1.0,"speed":{"upload_10s":1047552}}"""
        val transport = object : AniflowTransport {
            override suspend fun execute(method: String, pathAndQuery: String, jsonBody: String?) = HttpResult(
                200,
                when {
                    pathAndQuery == "/api/status" ->
                        """{"system":{"active_seeding":1},"can_plan_feed":true,"guard":{"enabled":true,"dry_run":true,"can_refresh":true,"subscriptions":1},"torrents":[$torrent],"bans":[{"prefix":"192.0.2.5/32","rule":"builtin.progress_cheat"}]}"""
                    pathAndQuery == "/api/plan/feed" && method == "POST" ->
                        """{"preview":true,"feeds":[{"feed":"Test RSS","fetched":3,"unseen":2,"deferred":1,"planned":[{"title":"Next episode","dir":"media/sample"}]}]}"""
                    pathAndQuery == "/api/feeds/refresh" && method == "POST" ->
                        """{"feeds":[{"feed":"Test RSS","fetched":3,"unseen":2,"downloaded":1}],"downloaded":1}"""
                    pathAndQuery == "/api/guard/refresh" && method == "POST" ->
                        """{"enabled":true,"dry_run":true,"static_ranges":37,"subscriptions":1,"can_refresh":true}"""
                    pathAndQuery.startsWith("/api/inspect") -> torrent
                    pathAndQuery == "/api/torrents/abc/facts" && method == "PATCH" &&
                        jsonBody == """{"watched":true}""" -> """{"status":"ok"}"""
                    pathAndQuery.startsWith("/api/peers") ->
                        """[{"info_hash":"abc","client_name":"Test Client","ip":"2001:db8::5","port":6881}]"""
                    pathAndQuery == "/api/history" ->
                        """[{"info_hash":"abc","title":"Duplicate"},{"info_hash":"bbb","title":"Offline Episode","state":"paused"}]"""
                    else -> error("Unexpected path $pathAndQuery")
                },
            )
        }
        val repo = AniflowRepository(store, context.cacheDir) { _, _ -> AniflowApiClient(transport) }
        compose.setContent {
            val vm = ViewModelProvider.create(models, AnictlViewModel.factory(repo))[AnictlViewModel::class]
            LaunchedEffect(vm) { vm.refreshWhileVisible() }
            AnictlTheme { MainNavigation(vm) }
        }
        waitFor(text(R.string.kpi_seeding))
    }

    @After
    fun tearDown() {
        compose.runOnUiThread { models.clear() }
    }

    @Test
    fun changingThroughputDoesNotWrapOrMoveTheControls() {
        val shortRate = compose.onNodeWithText("0 B/s").getUnclippedBoundsInRoot()
        val longRate = compose.onNodeWithText("1023.00 KiB/s").getUnclippedBoundsInRoot()
        assertEquals(shortRate.bottom, longRate.bottom)
        assertEquals(shortRate.top, longRate.top)
    }

    @Test
    fun previewShowsCandidatesThenRefreshReplacesTheProjection() {
        val preview = text(R.string.action_preview_feeds)
        val refresh = text(R.string.action_refresh_feeds)
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText(preview))
        compose.onNodeWithText(preview).performClick()
        waitFor("Test RSS")
        list.performScrollToNode(hasText("Next episode"))
        compose.onNodeWithText(context.getString(R.string.feed_plan_counts, 3, 2, 1)).assertExists()
        compose.onNodeWithText(context.getString(R.string.feed_deferred, 1)).assertExists()
        compose.onNodeWithText("media/sample").assertExists()
        list.performScrollToNode(hasText(refresh))
        compose.onNodeWithText(refresh).performClick()
        waitFor(context.getString(R.string.feed_counts, 3, 2, 1))
        compose.onNodeWithText("Next episode").assertDoesNotExist()
    }

    @Test
    fun invalidFactsStayEditableUntilAValidObjectIsSaved() {
        compose.onNodeWithText(text(R.string.kpi_seeding)).performClick()
        waitFor("Sample Episode")
        compose.onNodeWithText("Sample Episode").performClick()
        val edit = text(R.string.action_edit)
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(edit))
        compose.onNodeWithText(edit).performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("[]")
        compose.onNodeWithText(text(R.string.action_save)).performClick()
        val prefix = context.getString(R.string.detail_invalid_json, "").trim()
        compose.onNodeWithText(prefix, substring = true).assertExists()
        val patch = """{"watched":true}"""
        compose.onNode(hasSetTextAction()).performTextReplacement(patch)
        compose.onNodeWithText(text(R.string.action_save)).performClick()
        waitFor(text(R.string.detail_facts_updated))
        compose.onNodeWithText(text(R.string.detail_patch_facts_title)).assertDoesNotExist()
        compose.onNodeWithText(patch).assertExists()
    }

    @Test
    fun seedingShortcutAndBackPreserveFilterAndShowUnloadedHistory() {
        compose.onNodeWithText(text(R.string.kpi_seeding)).performClick()
        waitFor("Sample Episode")
        seedingFilter().assertIsSelected()
        compose.onNodeWithText("Sample Episode").performClick()
        compose.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        seedingFilter().assertIsSelected()
        compose.onNodeWithText(text(R.string.filter_history)).performScrollTo().performClick()
        compose.onNodeWithText("Offline Episode").assertIsDisplayed()
        compose.onNodeWithText("Duplicate").assertDoesNotExist()
    }

    @Test
    fun shortcutClearsPreviousSearchWhileNormalTabSwitchRetainsIt() {
        compose.onNodeWithText(text(R.string.tab_torrents)).performClick()
        waitFor("Sample Episode")
        compose.onNodeWithText(text(R.string.search_torrents_placeholder)).performTextInput("absent")
        compose.onNodeWithText(text(R.string.torrents_no_match)).assertExists()
        compose.onNodeWithText(text(R.string.tab_overview)).performClick()
        compose.onNodeWithText(text(R.string.tab_torrents)).performClick()
        compose.onNodeWithText(text(R.string.torrents_no_match)).assertExists()
        compose.onNodeWithText(text(R.string.tab_overview)).performClick()
        compose.onNodeWithText(text(R.string.kpi_seeding)).performClick()
        waitFor("Sample Episode")
        seedingFilter().assertIsSelected()
        compose.onNodeWithText("absent").assertDoesNotExist()
    }

    @Test
    fun guardShortcutSearchAndPeerNavigation() {
        compose.onNodeWithText(text(R.string.kpi_active_bans)).performClick()
        waitFor(text(R.string.guard_dry_run))
        compose.onNodeWithText(text(R.string.guard_update_action)).performClick()
        waitFor(context.getString(R.string.guard_static_rules, 37, 1))
        compose.onNodeWithText("192.0.2.5/32").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.guard_search_bans)).performTextInput("203.0.113.4")
        compose.onNodeWithText(text(R.string.guard_no_match)).assertExists()
        compose.onNodeWithText(text(R.string.tab_overview)).performClick()
        compose.onNodeWithText(text(R.string.kpi_active_bans)).performClick()
        compose.onNodeWithText("192.0.2.5/32").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.guard_tab_peers, 1)).performClick()
        compose.onNodeWithText("[2001:db8::5]:6881").performClick()
        compose.onNodeWithContentDescription(text(R.string.action_back)).assertIsDisplayed()
        compose.onNodeWithText("Sample Episode").assertIsDisplayed()
    }
}
