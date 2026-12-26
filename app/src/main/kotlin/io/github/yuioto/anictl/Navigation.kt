package io.github.yuioto.anictl

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import io.github.yuioto.anictl.ui.AnictlViewModel
import io.github.yuioto.anictl.ui.UiText
import io.github.yuioto.anictl.ui.screens.GuardScreen
import io.github.yuioto.anictl.ui.screens.GuardTab
import io.github.yuioto.anictl.ui.screens.OverviewScreen
import io.github.yuioto.anictl.ui.screens.SettingsScreen
import io.github.yuioto.anictl.ui.screens.TorrentDetailScreen
import io.github.yuioto.anictl.ui.screens.TorrentsScreen
import io.github.yuioto.anictl.ui.screens.TorrentFilter

private enum class HomeTab(@param:StringRes val labelRes: Int, val icon: ImageVector) {
    OVERVIEW(R.string.tab_overview, Icons.Rounded.Dashboard),
    TORRENTS(R.string.tab_torrents, Icons.Rounded.Download),
    GUARD(R.string.tab_guard, Icons.Rounded.Shield),
    SETTINGS(R.string.tab_settings, Icons.Rounded.Settings),
}

fun UiText.resolve(context: Context): String = when (this) {
    is UiText.Dynamic -> value
    is UiText.Resource -> if (args.isEmpty()) {
        context.getString(resId)
    } else {
        context.getString(resId, *args.toTypedArray())
    }
}

@Composable
fun UiText.asString(): String = resolve(LocalContext.current)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MainNavigation(viewModel: AnictlViewModel) {
    val backStack = rememberNavBackStack(Home)
    val loadedConfig by viewModel.loadedConfig.collectAsStateWithLifecycle()
    val state by viewModel.aniflowState.collectAsStateWithLifecycle()
    val testResult by viewModel.testResult.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val motionScheme = MaterialTheme.motionScheme

    LaunchedEffect(message) {
        val msg = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg.resolve(context))
        viewModel.consumeMessage()
    }

    val config = loadedConfig
    if (config == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            LoadingIndicator()
        }
        return
    }

    val defaultSpatialIntOffset = motionScheme.defaultSpatialSpec<IntOffset>()
    val defaultSpatialFloat = motionScheme.defaultSpatialSpec<Float>()
    val defaultEffectsFloat = motionScheme.defaultEffectsSpec<Float>()
    val fastEffectsFloat = motionScheme.fastEffectsSpec<Float>()

    NavDisplay(
        backStack = backStack,
        modifier = Modifier.fillMaxSize(),
        onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
        transitionSpec = {
            ContentTransform(
                targetContentEnter = slideInHorizontally(
                    animationSpec = defaultSpatialIntOffset,
                    initialOffsetX = { (it * 0.25f).toInt() },
                ) + fadeIn(animationSpec = fastEffectsFloat),
                initialContentExit = slideOutHorizontally(
                    animationSpec = defaultSpatialIntOffset,
                    targetOffsetX = { -(it * 0.08f).toInt() },
                ) + scaleOut(
                    animationSpec = defaultSpatialFloat,
                    targetScale = 0.96f,
                ) + fadeOut(animationSpec = defaultEffectsFloat),
                targetContentZIndex = 1f,
            )
        },
        popTransitionSpec = {
            ContentTransform(
                targetContentEnter = slideInHorizontally(
                    animationSpec = defaultSpatialIntOffset,
                    initialOffsetX = { -(it * 0.08f).toInt() },
                ) + scaleIn(
                    animationSpec = defaultSpatialFloat,
                    initialScale = 0.96f,
                ) + fadeIn(animationSpec = fastEffectsFloat),
                initialContentExit = slideOutHorizontally(
                    animationSpec = defaultSpatialIntOffset,
                    targetOffsetX = { (it * 0.3f).toInt() },
                ) + fadeOut(animationSpec = fastEffectsFloat),
                targetContentZIndex = -1f,
            )
        },
        predictivePopTransitionSpec = { swipeEdge ->
            // swipeEdge: 0 = EDGE_LEFT, 1 = EDGE_RIGHT
            val fromLeft = swipeEdge == 0
            val dir = if (fromLeft) 1 else -1
            val exitPivot = TransformOrigin(
                pivotFractionX = if (fromLeft) 0.92f else 0.08f,
                pivotFractionY = 0.5f,
            )
            val linearFloat = tween<Float>(durationMillis = 300, easing = LinearEasing)
            val linearIntOffset = tween<IntOffset>(durationMillis = 300, easing = LinearEasing)
            ContentTransform(
                targetContentEnter = scaleIn(
                    animationSpec = linearFloat,
                    initialScale = 0.94f,
                ) + slideInHorizontally(
                    animationSpec = linearIntOffset,
                    initialOffsetX = { -dir * (it * 0.06f).toInt() },
                ) + fadeIn(animationSpec = linearFloat),
                initialContentExit = scaleOut(
                    animationSpec = linearFloat,
                    targetScale = 0.86f,
                    transformOrigin = exitPivot,
                ) + slideOutHorizontally(
                    animationSpec = linearIntOffset,
                    targetOffsetX = { dir * (it * 0.14f).toInt() },
                ) + fadeOut(animationSpec = tween(durationMillis = 260, easing = LinearEasing)),
                targetContentZIndex = -1f,
            )
        },
        entryProvider = entryProvider {
            entry<Home> {
                var currentTab by rememberSaveable {
                    mutableStateOf(if (config.isConfigured) HomeTab.OVERVIEW else HomeTab.SETTINGS)
                }
                val tabState = rememberSaveableStateHolder()
                var torrentFilter by rememberSaveable { mutableStateOf(TorrentFilter.ALL) }
                var guardTab by rememberSaveable { mutableStateOf(GuardTab.PEERS) }
                val openDetail: (String) -> Unit = { hash ->
                    if (backStack.lastOrNull() == Home) backStack.add(TorrentDetail(hash))
                }

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            HomeTab.entries.forEach { tab ->
                                val label = stringResource(tab.labelRes)
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = label) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        AnimatedContent(
                            targetState = currentTab,
                            transitionSpec = {
                                val movingForward = targetState.ordinal >= initialState.ordinal
                                val dir = if (movingForward) 1 else -1
                                (slideInHorizontally(
                                    animationSpec = defaultSpatialIntOffset,
                                    initialOffsetX = { dir * (it * 0.08f).toInt() },
                                ) + fadeIn(animationSpec = fastEffectsFloat))
                                    .togetherWith(
                                        slideOutHorizontally(
                                            animationSpec = defaultSpatialIntOffset,
                                            targetOffsetX = { -dir * (it * 0.08f).toInt() },
                                        ) + fadeOut(animationSpec = fastEffectsFloat),
                                    )
                                    .using(SizeTransform(clip = false))
                            },
                            label = "home_tab",
                        ) { tab ->
                            tabState.SaveableStateProvider(tab.name) {
                                when (tab) {
                                    HomeTab.OVERVIEW -> OverviewScreen(
                                        config = config,
                                        state = state,
                                        onRefresh = viewModel::refreshNow,
                                        onRefreshFeeds = { viewModel.refreshFeeds() },
                                        onPreviewFeeds = { viewModel.refreshFeeds(preview = true) },
                                        onPlanManage = viewModel::runPlanManage,
                                        onOpenSettings = { currentTab = HomeTab.SETTINGS },
                                        onOpenTorrents = {
                                            // A dashboard count refers to the complete selection.
                                            tabState.removeState(HomeTab.TORRENTS.name)
                                            torrentFilter = it
                                            currentTab = HomeTab.TORRENTS
                                        },
                                        onOpenGuard = {
                                            tabState.removeState(HomeTab.GUARD.name)
                                            guardTab = GuardTab.BANS
                                            currentTab = HomeTab.GUARD
                                        },
                                    )
                                    HomeTab.TORRENTS -> TorrentsScreen(
                                        state = state,
                                        isConfigured = config.isConfigured,
                                        onRefresh = viewModel::refreshNow,
                                        filter = torrentFilter,
                                        onFilter = { torrentFilter = it },
                                        onTorrentClick = openDetail,
                                        onOpenSettings = { currentTab = HomeTab.SETTINGS },
                                    )
                                    HomeTab.GUARD -> GuardScreen(
                                        state = state,
                                        activeTab = guardTab,
                                        onTab = { guardTab = it },
                                        onRefreshGuard = viewModel::refreshGuard,
                                        onTorrentClick = openDetail,
                                        isConfigured = config.isConfigured,
                                        onRefresh = viewModel::refreshNow,
                                        onOpenSettings = { currentTab = HomeTab.SETTINGS },
                                    )
                                    HomeTab.SETTINGS -> SettingsScreen(
                                        savedConfig = config,
                                        testResult = testResult,
                                        onTest = viewModel::testConnection,
                                        onSave = viewModel::saveConfig,
                                        onUpdateAutoRefresh = viewModel::updateAutoRefreshSeconds,
                                        onClearKnownHosts = viewModel::clearKnownHosts,
                                        onResetTest = viewModel::resetTestResult,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            entry<TorrentDetail> { key ->
                TorrentDetailScreen(
                    hash = key.hash,
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState,
                    onBack = { if (backStack.lastOrNull() == key) backStack.removeLastOrNull() },
                )
            }
        },
    )
}
