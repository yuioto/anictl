package io.github.yuioto.anictl.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.yuioto.anictl.R
import io.github.yuioto.anictl.asString
import io.github.yuioto.anictl.data.model.formatBytes
import io.github.yuioto.anictl.data.model.formatDurationNanos
import io.github.yuioto.anictl.data.model.formatSpeed
import io.github.yuioto.anictl.ui.AnictlViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TorrentDetailScreen(
    hash: String,
    viewModel: AnictlViewModel,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
) {
    val current by viewModel.detail.collectAsStateWithLifecycle()
    val detail = current.takeIf { it.hash == hash }
    val tv = detail?.torrent
    val detailPeers = detail?.peers.orEmpty()
    val peerKeys = remember(detailPeers) { peerRowKeys(detailPeers) }
    val error = detail?.error
    val loading = detail == null || detail.loading || detail.saving
    var showFactsDialog by remember(hash) { mutableStateOf(false) }

    DisposableEffect(hash) {
        viewModel.loadTorrentDetail(hash)
        onDispose { viewModel.closeTorrentDetail(hash) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = tv?.name ?: hash.take(12),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    Box(
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = loading,
                            transitionSpec = {
                                (scaleIn(initialScale = 0.6f) + fadeIn()) togetherWith
                                    (scaleOut(targetScale = 0.6f) + fadeOut())
                            },
                            label = "detail_refresh",
                        ) { isLoading ->
                            if (isLoading) {
                                LoadingIndicator(modifier = Modifier.size(32.dp))
                            } else {
                                IconButton(onClick = { viewModel.loadTorrentDetail(hash) }) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = stringResource(R.string.action_refresh),
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        val torrent = tv
        if (torrent == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (loading) {
                    LoadingIndicator()
                } else {
                    Text(error?.asString() ?: stringResource(R.string.detail_not_found))
                }
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            error?.let { message ->
                item(key = "detail_error") { ErrorNotice(message.asString()) }
            }

            item {
                val animatedProgress by animateFloatAsState(
                    targetValue = torrent.progress.toFloat().coerceIn(0f, 1f),
                    animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
                    label = "detail_progress",
                )
                Card(
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth().animateContentSize(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = torrentStateLabel(torrent.state),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        LinearWavyProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "%.2f%% · %s / %s · R %.2f",
                                torrent.progress * 100.0,
                                formatBytes(torrent.completedBytes),
                                formatBytes(torrent.totalBytes),
                                torrent.ratio,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = torrent.infoHash,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        )
                    }
                }
            }

            item {
                SectionCard(title = stringResource(R.string.detail_section_transfer)) {
                    DetailRow(
                        label = stringResource(R.string.detail_dl_windows),
                        value = "${formatSpeed(torrent.speed.download10s)} / ${formatSpeed(torrent.speed.download1m)}",
                    )
                    DetailRow(
                        label = stringResource(R.string.detail_ul_windows),
                        value = "${formatSpeed(torrent.speed.upload10s)} / ${formatSpeed(torrent.speed.upload1m)} / ${formatSpeed(torrent.speed.upload5m)}",
                    )
                    DetailRow(
                        label = stringResource(R.string.detail_uploaded_downloaded),
                        value = "${formatBytes(torrent.uploaded)} / ${formatBytes(torrent.downloaded)}",
                    )
                    if (torrent.maxDown > 0 || torrent.maxUp > 0) {
                        val unlimited = stringResource(R.string.rate_unlimited)
                        DetailRow(
                            stringResource(R.string.detail_limits),
                            listOf(torrent.maxDown, torrent.maxUp).joinToString(" / ") {
                                if (it > 0) formatSpeed(it) else unlimited
                            },
                        )
                    }
                    DetailRow(
                        label = stringResource(R.string.detail_age_seed_idle),
                        value = "${formatDurationNanos(torrent.age)} / ${formatDurationNanos(torrent.seedAge)} / ${formatDurationNanos(torrent.idleAge)}",
                    )
                    DetailRow(
                        label = stringResource(R.string.detail_pieces),
                        value = stringResource(
                            R.string.detail_pieces_value,
                            torrent.piecesComplete,
                            torrent.piecesTotal,
                            torrent.piecesPending,
                        ),
                    )
                    DetailRow(
                        label = stringResource(R.string.detail_peers),
                        value = stringResource(
                            R.string.detail_peers_value,
                            torrent.peers.active,
                            torrent.peers.total,
                            torrent.peers.halfOpen,
                            torrent.peers.swarmSeeders,
                        ),
                    )
                }
            }

            item {
                SectionCard(title = stringResource(R.string.detail_section_metadata)) {
                    DetailRow(stringResource(R.string.detail_feed), torrent.feedName.ifBlank { "—" })
                    DetailRow(stringResource(R.string.detail_directory), torrent.dir.ifBlank { "—" })
                    if (torrent.parsed.valid) {
                        DetailRow(stringResource(R.string.detail_anime), torrent.parsed.anime)
                        DetailRow(
                            stringResource(R.string.detail_fansub_episode),
                            "${torrent.parsed.fansub} · EP ${torrent.parsed.episodeRaw} (v${torrent.parsed.version})",
                        )
                        DetailRow(
                            stringResource(R.string.detail_format),
                            listOf(torrent.parsed.resolution, torrent.parsed.codec)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                                .ifBlank { "—" },
                        )
                    }
                    if (torrent.tags.isNotEmpty()) {
                        DetailRow(stringResource(R.string.detail_tags), torrent.tags.joinToString(", "))
                    }
                }
            }

            item {
                SectionCard(
                    title = stringResource(R.string.detail_section_facts),
                    action = {
                        FilledTonalButton(
                            enabled = !loading,
                            onClick = { viewModel.clearEditError(); showFactsDialog = true },
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_edit), style = MaterialTheme.typography.labelLarge)
                        }
                    },
                ) {
                    Text(
                        text = torrent.facts.toString(),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }

            detail.peersError?.let { message ->
                item { ErrorNotice(stringResource(R.string.peers_load_failed, message)) }
            }
            if (detailPeers.isNotEmpty()) {
                item(key = "detail_peers_header") {
                    Text(
                        text = stringResource(R.string.detail_peers_section, detailPeers.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                itemsIndexed(detailPeers, key = { index, _ -> peerKeys[index] }) { _, peer ->
                    PeerCard(
                        peer = peer,
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            if (torrent.files.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.detail_files_count, torrent.files.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                items(torrent.files) { file ->
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = file.path,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                text = "${formatBytes(file.completedBytes)} / ${formatBytes(file.length)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFactsDialog && tv != null) {
        var jsonInput by remember(hash) { mutableStateOf(tv.facts.toString()) }
        AlertDialog(
            onDismissRequest = { if (!detail.saving) showFactsDialog = false },
            title = { Text(stringResource(R.string.detail_patch_facts_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.detail_patch_facts_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = jsonInput,
                        onValueChange = { jsonInput = it; viewModel.clearEditError() },
                        enabled = !detail.saving,
                        isError = detail.editError != null,
                        minLines = 4,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )
                    detail.editError?.let { ErrorNotice(it.asString()) }
                    if (detail.saving) LoadingIndicator(modifier = Modifier.size(24.dp))
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !detail.saving,
                    onClick = {
                        viewModel.patchFacts(hash, jsonInput) {
                            showFactsDialog = false
                        }
                    },
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(enabled = !detail.saving, onClick = { showFactsDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    action: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                action?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
        )
    }
}
