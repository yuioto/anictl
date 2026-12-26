package io.github.yuioto.anictl.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.yuioto.anictl.R
import io.github.yuioto.anictl.data.AniflowState
import io.github.yuioto.anictl.data.config.ConnectionConfig
import io.github.yuioto.anictl.data.config.ConnectionMode
import io.github.yuioto.anictl.data.model.Action
import io.github.yuioto.anictl.data.model.formatBytes
import io.github.yuioto.anictl.data.model.formatSpeed
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OverviewScreen(
    config: ConnectionConfig,
    state: AniflowState,
    onRefresh: () -> Unit,
    onRefreshFeeds: () -> Unit,
    onPreviewFeeds: () -> Unit,
    onPlanManage: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTorrents: (TorrentFilter) -> Unit,
    onOpenGuard: () -> Unit,
) {
    val status = state.status
    val listState = rememberLazyListState()
    var revealFeedResult by remember { mutableStateOf(false) }
    LaunchedEffect(state.feedResult, state.feedError) {
        if (revealFeedResult && (state.feedResult != null || state.feedError != null)) {
            revealFeedResult = false
            // Bring results into view on a small screen, unless the user has
            // already scrolled away while waiting for the server.
            val controls = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "feed_actions" }
            if (controls != null && controls.offset > 0 && !listState.isScrollInProgress) {
                listState.animateScrollToItem(controls.index)
            }
        }
    }
    val totalDl10s = status?.torrents?.sumOf { it.speed.download10s } ?: 0L
    val totalUl10s = status?.torrents?.sumOf { it.speed.upload10s } ?: 0L
    val endpointText = when (config.mode) {
        ConnectionMode.SSH_UNIX_SOCKET ->
            if (config.sshHost.isBlank()) stringResource(R.string.unconfigured_ssh) else config.endpointSummary
        ConnectionMode.DIRECT_HTTP ->
            if (config.validUrl) config.endpointSummary else stringResource(R.string.unconfigured_http)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = endpointText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RefreshIconButton(
                        isRefreshing = state.isRefreshing,
                        enabled = config.isConfigured,
                        onClick = onRefresh,
                    )
                    FilledTonalIconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.action_settings))
                    }
                }
            }
        }

        if (!config.isConfigured) {
            item {
                Card(
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            Icons.Rounded.CloudOff,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = stringResource(R.string.connect_card_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = stringResource(R.string.connect_card_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Button(onClick = onOpenSettings) {
                            Text(stringResource(R.string.action_open_settings))
                        }
                    }
                }
            }
            return@LazyColumn
        }

        state.error?.let { message ->
            item(key = "error_banner") { ErrorNotice(message) }
        }

        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AssistChip(
                    onClick = onOpenSettings,
                    label = {
                        Text(
                            when (config.mode) {
                                ConnectionMode.SSH_UNIX_SOCKET -> stringResource(R.string.mode_ssh_unix_socket)
                                ConnectionMode.DIRECT_HTTP -> stringResource(R.string.mode_direct_http)
                            }
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                )
                state.lastUpdatedEpochMs?.let { ts ->
                    val timeText = DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(ts))
                    Text(
                        text = stringResource(R.string.updated_at, timeText),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (status == null) return@LazyColumn

        // Disk hero card with wavy progress indicator
        item {
            val sys = status.system
            val rawUsedFraction = (sys.diskUsedPercent / 100.0).toFloat().coerceIn(0f, 1f)
            val usedFraction by animateFloatAsState(
                targetValue = rawUsedFraction,
                animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
                label = "disk_used_progress",
            )
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Storage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = stringResource(R.string.storage_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Text(
                            text = stringResource(R.string.storage_used_pct, sys.diskUsedPercent),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }

                    LinearWavyProgressIndicator(
                        progress = { usedFraction },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        MetricCaption(
                            label = stringResource(R.string.metric_effective_free),
                            value = formatBytes(sys.effectiveDiskFree),
                        )
                        MetricCaption(
                            label = stringResource(R.string.metric_managed),
                            value = formatBytes(sys.totalManagedBytes),
                        )
                        MetricCaption(
                            label = stringResource(R.string.metric_committed),
                            value = formatBytes(sys.committedBytes),
                        )
                    }
                }
            }
        }

        // Throughput card
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SpeedCard(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.speed_download_10s),
                    value = formatSpeed(totalDl10s),
                    icon = Icons.Rounded.ArrowDownward,
                )
                SpeedCard(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.speed_upload_10s),
                    value = formatSpeed(totalUl10s),
                    icon = Icons.Rounded.ArrowUpward,
                )
            }
        }

        // KPI grid
        item {
            val sys = status.system
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                KpiCard(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.kpi_downloading),
                    value = sys.activeDownloads.toString(),
                    onClick = { onOpenTorrents(TorrentFilter.DOWNLOADING) },
                )
                KpiCard(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.kpi_seeding),
                    value = sys.activeSeeding.toString(),
                    onClick = { onOpenTorrents(TorrentFilter.SEEDING) },
                )
                KpiCard(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.kpi_active_bans),
                    value = status.bans.size.toString(),
                    onClick = onOpenGuard,
                )
            }
        }

        // Immediate RSS subscription refresh card
        item(key = "feed_actions") {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val enabled = !state.isRefreshingFeeds && !state.isPreviewingFeeds
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.feeds_refresh_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(if (status.canPlanFeed) R.string.feed_preview_hint else R.string.feeds_refresh_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (status.canPlanFeed) {
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                enabled = enabled,
                                onClick = { revealFeedResult = true; onPreviewFeeds() },
                            ) {
                                if (state.isPreviewingFeeds) {
                                    LoadingIndicator(modifier = Modifier.size(18.dp))
                                } else {
                                    Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_preview_feeds))
                            }
                        }
                        FilledTonalButton(
                            modifier = Modifier.weight(1f),
                            enabled = enabled,
                            onClick = { revealFeedResult = true; onRefreshFeeds() },
                        ) {
                            if (state.isRefreshingFeeds) {
                                LoadingIndicator(modifier = Modifier.size(18.dp))
                            } else {
                                Icon(Icons.Rounded.RssFeed, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_refresh_feeds))
                        }
                    }
                }
            }
        }

        state.feedError?.let { message -> item { ErrorNotice(message) } }
        state.feedResult?.let { result ->
            if (result.feeds.isEmpty()) {
                item { Text(stringResource(R.string.feeds_empty), style = MaterialTheme.typography.bodyMedium) }
            }
            result.feeds.forEach { feed ->
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(feed.feed, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (result.preview) {
                                    stringResource(R.string.feed_plan_counts, feed.fetched, feed.unseen, feed.planned.size)
                                } else {
                                    stringResource(R.string.feed_counts, feed.fetched, feed.unseen, feed.downloaded)
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (feed.deferred > 0) {
                                Text(
                                    stringResource(R.string.feed_deferred, feed.deferred),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
                            }
                            if (feed.error.isNotBlank()) ErrorNotice(feed.error.take(320))
                        }
                    }
                }
                if (result.preview) {
                    items(feed.planned) { plan ->
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(plan.title, style = MaterialTheme.typography.bodyMedium)
                            if (plan.dir.isNotBlank()) {
                                Text(
                                    text = plan.dir,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Dry-run manage.expr planner
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.policy_dry_run_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.policy_dry_run_hint),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilledTonalButton(
                            onClick = onPlanManage,
                            enabled = !state.isPlanning,
                        ) {
                            AnimatedContent(
                                targetState = state.isPlanning,
                                transitionSpec = {
                                    (scaleIn(initialScale = 0.7f) + fadeIn()) togetherWith
                                        (scaleOut(targetScale = 0.7f) + fadeOut())
                                },
                                label = "plan_manage_icon",
                            ) { planning ->
                                if (planning) {
                                    LoadingIndicator(modifier = Modifier.size(18.dp))
                                } else {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_evaluate))
                        }
                    }

                    state.planError?.let { ErrorNotice(it) }
                    val planned = state.plannedActions
                    if (planned != null && planned.isEmpty()) {
                        Text(
                            text = stringResource(R.string.policy_dry_run_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        val planned = state.plannedActions.orEmpty()
        if (planned.isNotEmpty()) {
            items(planned) { action ->
                PlannedActionRow(
                    action = action,
                    name = status.torrents.firstOrNull { it.infoHash == action.infoHash }?.name,
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun MetricCaption(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun SpeedCard(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    icon: ImageVector,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Keep the feed buttons in place as live rates change on narrow screens.
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 22.sp, stepSize = 1.sp),
            )
        }
    }
}

@Composable
private fun KpiCard(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PlannedActionRow(
    action: Action,
    name: String?,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Rounded.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = action.kind.uppercase() + if (action.infoHash.isNotBlank()) " · ${action.infoHash.take(8)}" else "",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
                if (!name.isNullOrBlank()) {
                    Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (action.kind == "limit") {
                    val unlimited = stringResource(R.string.rate_unlimited)
                    val unchanged = stringResource(R.string.rate_unchanged)
                    fun limit(rate: Long) = when {
                        rate < 0 -> unchanged
                        rate == 0L -> unlimited
                        else -> formatSpeed(rate)
                    }
                    Text(
                        "↓ ${limit(action.maxDown)}   ↑ ${limit(action.maxUp)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (action.tags.isNotEmpty()) {
                    Text(action.tags.joinToString(", "), style = MaterialTheme.typography.bodySmall)
                }
                val desc = action.reason.ifBlank { action.message }.ifBlank { action.dir }.ifBlank { action.hookName }
                if (desc.isNotBlank()) {
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
