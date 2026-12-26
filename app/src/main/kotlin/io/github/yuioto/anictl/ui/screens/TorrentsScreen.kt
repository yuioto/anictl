package io.github.yuioto.anictl.ui.screens

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.yuioto.anictl.R
import io.github.yuioto.anictl.data.AniflowState
import io.github.yuioto.anictl.data.model.HistoryItem
import io.github.yuioto.anictl.data.model.TorrentView
import io.github.yuioto.anictl.data.model.formatBytes
import io.github.yuioto.anictl.data.model.formatSpeed
import java.util.Locale

enum class TorrentFilter(@param:StringRes val labelRes: Int) {
    ALL(R.string.filter_all),
    DOWNLOADING(R.string.filter_downloading),
    SEEDING(R.string.filter_seeding),
    PAUSED(R.string.filter_paused),
    WAITING(R.string.state_waiting),
    HISTORY(R.string.filter_history),
}

internal fun historyOutsideSnapshot(active: List<TorrentView>, history: List<HistoryItem>): List<HistoryItem> {
    val hashes = active.mapTo(mutableSetOf()) { it.infoHash.lowercase() }
    return history.filter { hashes.add(it.infoHash.lowercase()) }
}

@Composable
fun torrentStateLabel(state: String): String = when (state.lowercase(Locale.ROOT)) {
    "meta" -> stringResource(R.string.state_meta)
    "downloading" -> stringResource(R.string.state_downloading)
    "seeding" -> stringResource(R.string.state_seeding)
    "paused" -> stringResource(R.string.state_paused)
    "waiting_for_space" -> stringResource(R.string.state_waiting)
    "deleting" -> stringResource(R.string.state_deleting)
    "dropped" -> stringResource(R.string.state_dropped)
    "deleted" -> stringResource(R.string.state_deleted)
    else -> state.uppercase(Locale.ROOT)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TorrentsScreen(
    state: AniflowState,
    isConfigured: Boolean,
    filter: TorrentFilter,
    onFilter: (TorrentFilter) -> Unit,
    onRefresh: () -> Unit,
    onTorrentClick: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }

    val allTorrents = state.status?.torrents.orEmpty()
    val allHistory = remember(state.history, allTorrents) {
        historyOutsideSnapshot(allTorrents, state.history)
    }

    val q = remember(query) { query.trim().lowercase() }

    val filteredActive = remember(allTorrents, filter, q) {
        if (filter == TorrentFilter.HISTORY) {
            emptyList()
        } else {
            allTorrents.filter { tv ->
                val matchesFilter = when (filter) {
                    TorrentFilter.ALL -> true
                    TorrentFilter.DOWNLOADING -> tv.downloading || tv.state == "meta" || tv.state == "downloading"
                    TorrentFilter.SEEDING -> tv.seeding || tv.state == "seeding"
                    TorrentFilter.PAUSED -> tv.paused || tv.state == "paused"
                    TorrentFilter.WAITING -> tv.state == "waiting_for_space"
                    TorrentFilter.HISTORY -> false
                }
                val matchesQuery = q.isEmpty() ||
                    tv.name.lowercase().contains(q) ||
                    tv.feedName.lowercase().contains(q) ||
                    tv.tags.any { it.contains(q, ignoreCase = true) } ||
                    tv.parsed.anime.lowercase().contains(q) ||
                    tv.parsed.fansub.lowercase().contains(q) ||
                    tv.infoHash.lowercase().contains(q)
                matchesFilter && matchesQuery
            }.sortedWith(compareByDescending<TorrentView> { it.speed.download10s + it.speed.upload10s }
                .thenBy { it.name }.thenBy { it.infoHash })
        }
    }

    val filteredHistory = remember(allHistory, filter, q) {
        if (filter != TorrentFilter.ALL && filter != TorrentFilter.HISTORY) {
            emptyList()
        } else {
            allHistory.filter { h ->
                q.isEmpty() ||
                    h.title.lowercase().contains(q) ||
                    h.feedName.lowercase().contains(q) ||
                    h.parsed.anime.lowercase().contains(q) ||
                    h.parsed.fansub.lowercase().contains(q) ||
                    h.infoHash.lowercase().contains(q) ||
                    h.deleteReason.lowercase().contains(q)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.torrents_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            RefreshIconButton(
                isRefreshing = state.isRefreshing,
                enabled = isConfigured,
                onClick = onRefresh,
            )
        }

        if (!isConfigured) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.prompt_configure_first))
                Button(onClick = onOpenSettings) { Text(stringResource(R.string.action_open_settings)) }
            }
            return@Column
        }

        state.error?.let { ErrorNotice(it) }
        if (state.status == null) return@Column
        if (filter == TorrentFilter.ALL || filter == TorrentFilter.HISTORY) {
            state.historyError?.let { ErrorNotice(stringResource(R.string.history_load_failed, it)) }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.search_torrents_placeholder)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TorrentFilter.entries.forEach { f ->
                if (f == TorrentFilter.WAITING && filter != f && allTorrents.none { it.state == "waiting_for_space" }) {
                    return@forEach
                }
                FilterChip(
                    selected = filter == f,
                    onClick = { onFilter(f) },
                    label = { Text(stringResource(f.labelRes)) },
                )
            }
        }

        if (filteredActive.isEmpty() && filteredHistory.isEmpty()) {
            if (state.isRefreshing && !state.historyLoaded &&
                (filter == TorrentFilter.HISTORY || filter == TorrentFilter.ALL)) return@Column
            if (state.error != null || (state.historyError != null &&
                    (filter == TorrentFilter.HISTORY || filter == TorrentFilter.ALL))) return@Column
            val hasAny = allTorrents.isNotEmpty() || allHistory.isNotEmpty()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(if (!hasAny) R.string.torrents_empty else R.string.torrents_no_match),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (filteredActive.isNotEmpty()) {
                    if (filter == TorrentFilter.ALL && filteredHistory.isNotEmpty()) {
                        item(key = "header_active") {
                            Text(
                                text = stringResource(R.string.torrents_section_active, filteredActive.size),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(filteredActive, key = { "active_${it.infoHash}" }) { tv ->
                        TorrentCard(
                            tv = tv,
                            onClick = { onTorrentClick(tv.infoHash) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }

                if (filteredHistory.isNotEmpty()) {
                    if (filter == TorrentFilter.ALL) {
                        item(key = "header_history") {
                            Text(
                                text = stringResource(R.string.torrents_section_history, filteredHistory.size),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .animateItem()
                                    .padding(top = if (filteredActive.isNotEmpty()) 8.dp else 0.dp),
                            )
                        }
                    }
                    items(filteredHistory, key = { "history_${it.infoHash}" }) { item ->
                        HistoryTorrentCard(
                            item = item,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TorrentCard(
    tv: TorrentView,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val badgeColor = when (tv.state) {
        "downloading", "meta" -> MaterialTheme.colorScheme.primaryContainer
        "seeding" -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val badgeTextColor = when (tv.state) {
        "downloading", "meta" -> MaterialTheme.colorScheme.onPrimaryContainer
        "seeding" -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val animatedProgress by animateFloatAsState(
        targetValue = tv.progress.toFloat().coerceIn(0f, 1f),
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "torrent_progress",
    )

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = tv.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (tv.parsed.fansub.isNotBlank() || tv.parsed.resolution.isNotBlank()) {
                        Text(
                            text = listOfNotNull(
                                tv.parsed.fansub.takeIf { it.isNotBlank() },
                                tv.parsed.episodeRaw.takeIf { it.isNotBlank() }?.let { "EP $it" },
                                tv.parsed.resolution.takeIf { it.isNotBlank() },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = badgeColor,
                ) {
                    Text(
                        text = torrentStateLabel(tv.state),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeTextColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            LinearWavyProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = String.format(Locale.US, "%.1f%% · %s", tv.progress * 100.0, formatBytes(tv.totalBytes)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = String.format(Locale.US, "R %.2f · %dP", tv.ratio, tv.peers.active),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "↓ ${formatSpeed(tv.speed.download10s)}   ↑ ${formatSpeed(tv.speed.upload10s)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = tv.infoHash.take(8),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HistoryTorrentCard(
    item: HistoryItem,
    modifier: Modifier = Modifier,
) {
    val epText = item.parsed.episodeRaw.ifBlank {
        if (item.parsed.episode > 0) item.parsed.episode.toString() else ""
    }
    val metaLine = listOfNotNull(
        item.parsed.fansub.takeIf { it.isNotBlank() },
        epText.takeIf { it.isNotBlank() }?.let { "EP $it" },
        item.parsed.resolution.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (metaLine.isNotBlank()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Text(
                        text = torrentStateLabel(item.state),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            if (!item.isRetired) {
                Text(
                    text = stringResource(R.string.history_not_live),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            if (item.deleteReason.isNotBlank()) {
                Text(
                    text = stringResource(R.string.history_reason, item.deleteReason),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Text(
                text = stringResource(
                    R.string.history_transfer,
                    formatBytes(item.uploaded),
                    formatBytes(item.downloaded),
                    item.ratio,
                ),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val timeText = when {
                    !item.deletedAt.isNullOrBlank() ->
                        stringResource(R.string.history_deleted_at, shortTimestamp(item.deletedAt))
                    !item.addedAt.isNullOrBlank() ->
                        stringResource(R.string.history_added_at, shortTimestamp(item.addedAt))
                    else -> ""
                }
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = item.infoHash.take(8),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun shortTimestamp(iso: String): String =
    localTimestamp(iso).take(16)
