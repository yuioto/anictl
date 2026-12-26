package io.github.yuioto.anictl.ui.screens

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeviceHub
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.yuioto.anictl.R
import io.github.yuioto.anictl.data.AniflowState
import io.github.yuioto.anictl.data.model.BanRecord

enum class GuardTab {
    PEERS,
    BANS,
}

private enum class BanRuleFilter(@param:StringRes val labelRes: Int) {
    ALL(R.string.guard_rule_all),
    BLACKLIST(R.string.guard_rule_blacklist),
    PROGRESS(R.string.guard_rule_progress),
    MULTIDIAL(R.string.guard_rule_multidial),
    OTHER(R.string.guard_rule_other),
}

private fun BanRecord.matches(filter: BanRuleFilter): Boolean = when (filter) {
    BanRuleFilter.ALL -> true
    BanRuleFilter.BLACKLIST -> rule == "builtin.client_blacklist"
    BanRuleFilter.PROGRESS -> rule == "builtin.progress_cheat"
    BanRuleFilter.MULTIDIAL -> rule == "builtin.multi_dial"
    BanRuleFilter.OTHER -> rule !in setOf("builtin.client_blacklist", "builtin.progress_cheat", "builtin.multi_dial")
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GuardScreen(
    state: AniflowState,
    activeTab: GuardTab,
    onTab: (GuardTab) -> Unit,
    onRefreshGuard: () -> Unit,
    onTorrentClick: (String) -> Unit,
    isConfigured: Boolean,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var ruleFilter by rememberSaveable { mutableStateOf(BanRuleFilter.ALL) }
    var peerQuery by rememberSaveable { mutableStateOf("") }
    var banQuery by rememberSaveable { mutableStateOf("") }
    val names = remember(state.status?.torrents) {
        state.status?.torrents.orEmpty().associate { it.infoHash to it.name }
    }
    val peers = remember(state.peers, peerQuery, names) {
        val q = peerQuery.trim()
        state.peers.filter { peer ->
            q.isEmpty() || peer.endpoint.contains(q, true) || peer.clientName.contains(q, true) ||
                peer.peerId.contains(q, true) || peer.infoHash.contains(q, true) ||
                names[peer.infoHash]?.contains(q, true) == true
        }
    }
    val peerKeys = remember(peers) { peerRowKeys(peers) }
    val allBans = state.status?.bans.orEmpty()
    val loadingPeers = state.isRefreshing && state.peersRevision == 0L
    val filteredBans = remember(allBans, ruleFilter, banQuery) {
        val q = banQuery.trim()
        allBans.filter { ban ->
            ban.matches(ruleFilter) && (q.isEmpty() || ban.prefix.contains(q, true) ||
                ban.rule.contains(q, true) || ban.reason.contains(q, true))
        }
    }
    val ruleCounts = remember(allBans) {
        BanRuleFilter.entries.associateWith { filter -> allBans.count { it.matches(filter) } }
    }

    val spatialOffset = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fastEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.guard_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (state.status != null && !loadingPeers && state.peersError == null) {
                    Text(
                        text = stringResource(R.string.guard_subtitle, state.peers.size, allBans.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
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

        val status = state.status
        if (status == null) {
            state.error?.let { ErrorNotice(it) }
            return@Column
        }
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            SegmentedButton(
                selected = activeTab == GuardTab.PEERS,
                onClick = { onTab(GuardTab.PEERS) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            ) {
                if (loadingPeers || state.peersError != null) {
                    Text(stringResource(R.string.guard_tab_peers_pending))
                } else {
                    Text(stringResource(R.string.guard_tab_peers, state.peers.size))
                }
            }
            SegmentedButton(
                selected = activeTab == GuardTab.BANS,
                onClick = { onTab(GuardTab.BANS) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            ) {
                Text(stringResource(R.string.guard_tab_bans, allBans.size))
            }
        }

        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                (slideInHorizontally(spatialOffset) { dir * (it * 0.08f).toInt() } + fadeIn(fastEffects))
                    .togetherWith(
                        slideOutHorizontally(spatialOffset) { -dir * (it * 0.08f).toInt() } + fadeOut(fastEffects),
                    )
                    .using(SizeTransform(clip = false))
            },
            label = "guard_tab",
        ) { tab ->
            val showPeers = tab == GuardTab.PEERS
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.error?.let { message -> item { ErrorNotice(message) } }
                item(key = "guard_summary") {
                    val stats = status.guard
                    val label = when {
                        stats == null -> R.string.guard_unknown
                        !stats.enabled -> R.string.guard_disabled
                        stats.dryRun -> R.string.guard_dry_run
                        else -> R.string.guard_enabled
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
                            if (stats?.enabled == true) {
                                Text(
                                    stringResource(if (stats.builtinRules) R.string.guard_builtin_on else R.string.guard_builtin_off),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    stringResource(R.string.guard_static_rules, stats.staticRanges, stats.subscriptions),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                stats.lastUpdatedAt?.let {
                                    Text(
                                        stringResource(R.string.guard_updated, localTimestamp(it)),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                if (stats.failedSubscriptions > 0) {
                                    ErrorNotice(stringResource(R.string.guard_update_partial, stats.failedSubscriptions))
                                }
                                if (stats.canRefresh) {
                                    FilledTonalButton(
                                        onClick = onRefreshGuard,
                                        enabled = !state.isRefreshingGuard,
                                    ) {
                                        if (state.isRefreshingGuard) LoadingIndicator(modifier = Modifier.size(22.dp))
                                        Text(stringResource(R.string.guard_update_action))
                                    }
                                }
                            }
                        }
                    }
                }
                if (showPeers) {
                    state.peersError?.let { message ->
                        item { ErrorNotice(stringResource(R.string.peers_load_failed, message)) }
                    }
                }
                item(key = "guard_query") {
                    OutlinedTextField(
                        value = if (showPeers) peerQuery else banQuery,
                        onValueChange = { if (showPeers) peerQuery = it else banQuery = it },
                        placeholder = {
                            Text(stringResource(if (showPeers) R.string.guard_search_peers else R.string.guard_search_bans))
                        },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (!showPeers) {
                    item(key = "guard_filters") {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BanRuleFilter.entries.forEach { filter ->
                                val count = ruleCounts[filter] ?: 0
                                if (filter == BanRuleFilter.ALL || count > 0 || ruleFilter == filter) {
                                    FilterChip(
                                        selected = ruleFilter == filter,
                                        onClick = { ruleFilter = filter },
                                        label = { Text("${stringResource(filter.labelRes)} ($count)") },
                                    )
                                }
                            }
                        }
                    }
                }
                if (showPeers && peers.isNotEmpty()) {
                    itemsIndexed(peers, key = { index, _ -> peerKeys[index] }) { _, peer ->
                        PeerCard(
                            peer = peer,
                            torrentName = names[peer.infoHash],
                            onTorrentClick = onTorrentClick,
                            modifier = Modifier.animateItem(),
                        )
                    }
                } else if (!showPeers && filteredBans.isNotEmpty()) {
                    items(filteredBans, key = { it.prefix }) { ban ->
                        BanCard(ban = ban, modifier = Modifier.animateItem())
                    }
                } else if (state.error == null && (!showPeers || (!loadingPeers && state.peersError == null))) {
                    item {
                        val filtered = if (showPeers) peerQuery.isNotBlank()
                            else banQuery.isNotBlank() || ruleFilter != BanRuleFilter.ALL
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                if (showPeers) Icons.Rounded.DeviceHub else Icons.Rounded.Shield,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                stringResource(when {
                                    filtered -> R.string.guard_no_match
                                    showPeers -> R.string.guard_peers_empty_title
                                    else -> R.string.guard_empty_title
                                }),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (!filtered && showPeers) {
                                Text(
                                    stringResource(R.string.guard_peers_empty_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BanCard(
    ban: BanRecord,
    modifier: Modifier = Modifier,
) {
    val bannedText = ban.bannedAt?.let { stringResource(R.string.guard_banned_at, localTimestamp(it)) }
    val expiresText = if (!ban.expiresAt.isNullOrBlank()) {
        stringResource(R.string.guard_expires_at, localTimestamp(ban.expiresAt))
    } else {
        stringResource(R.string.guard_expires_permanent)
    }

    val isProgressCheat = ban.rule == "builtin.progress_cheat"
    val badgeBg = if (isProgressCheat) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val badgeFg = if (isProgressCheat) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                Icons.Rounded.Shield,
                contentDescription = null,
                tint = if (isProgressCheat) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = ban.prefix,
                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = badgeBg,
                    ) {
                        Text(
                            text = ban.rule,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                if (ban.reason.isNotBlank()) {
                    Text(
                        text = ban.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = listOfNotNull(bannedText, expiresText).joinToString("\n"),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
