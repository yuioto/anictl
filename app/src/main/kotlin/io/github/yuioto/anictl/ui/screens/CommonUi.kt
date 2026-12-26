package io.github.yuioto.anictl.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeviceHub
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.yuioto.anictl.R
import io.github.yuioto.anictl.data.model.PeerInfo
import io.github.yuioto.anictl.data.model.formatBytes
import io.github.yuioto.anictl.data.model.formatSpeed
import java.util.Locale
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun localTimestamp(iso: String): String = runCatching {
    OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
}.getOrElse { iso }

// A single endpoint can have multiple connections. Older servers may omit
// connected_at, so disambiguate even otherwise identical rows for LazyColumn.
internal fun peerRowKeys(peers: List<PeerInfo>): List<String> {
    val counts = mutableMapOf<String, Int>()
    return peers.map { peer ->
        val id = "peer_${peer.infoHash}_${peer.endpoint}_${peer.connectedAt}_${peer.peerId}"
        val ordinal = counts.getOrDefault(id, 0)
        counts[id] = ordinal + 1
        "${id}_$ordinal"
    }
}

@Composable
internal fun ErrorNotice(message: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RefreshIconButton(
    isRefreshing: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val fastSpatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val fastEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    Box(
        modifier = Modifier.size(40.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = isRefreshing,
            transitionSpec = {
                (scaleIn(animationSpec = fastSpatial, initialScale = 0.6f) +
                    fadeIn(animationSpec = fastEffects))
                    .togetherWith(
                        scaleOut(animationSpec = fastSpatial, targetScale = 0.6f) +
                            fadeOut(animationSpec = fastEffects),
                    )
            },
            label = "refresh_indicator",
        ) { refreshing ->
            if (refreshing) {
                LoadingIndicator(modifier = Modifier.size(36.dp))
            } else {
                FilledTonalIconButton(
                    onClick = onClick,
                    enabled = enabled,
                ) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.action_refresh),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PeerCard(
    peer: PeerInfo,
    modifier: Modifier = Modifier,
    torrentName: String? = null,
    onTorrentClick: ((String) -> Unit)? = null,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = peer.progress.toFloat().coerceIn(0f, 1f),
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "peer_progress",
    )
    val clientLabel = peer.clientName.ifBlank {
        peer.peerId.ifBlank { stringResource(R.string.peer_unknown_client) }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = modifier.fillMaxWidth().then(
            if (onTorrentClick != null && peer.infoHash.isNotBlank()) {
                Modifier.clickable { onTorrentClick(peer.infoHash) }
            } else Modifier
        ),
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
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.DeviceHub,
                        contentDescription = null,
                        tint = if (peer.progressRegressed) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = peer.endpoint,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = clientLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (peer.progressRegressed) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                        ) {
                            Text(
                                text = stringResource(R.string.peer_regressed_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                    if (peer.isSeed) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                        ) {
                            Text(
                                text = stringResource(R.string.peer_seed_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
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
                    text = String.format(
                        Locale.US,
                        "%.1f%% · ↓ %s · ↑ %s",
                        peer.progress * 100.0,
                        formatBytes(peer.downloaded),
                        formatBytes(peer.uploaded),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (onTorrentClick != null && peer.infoHash.isNotBlank()) {
                    Text(
                        text = peer.infoHash.take(8),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "↓ ${formatSpeed(peer.downloadSpeed)}   ↑ ${formatSpeed(peer.uploadSpeed)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (peer.peerId.isNotBlank() && peer.clientName.isNotBlank()) {
                    Text(
                        text = peer.peerId.take(8),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (peer.uploadedTotalIp > peer.uploaded || peer.reconnectCount > 0) {
                Text(
                    text = stringResource(
                        R.string.peer_total_ip_meta,
                        formatBytes(maxOf(peer.uploadedTotalIp, peer.uploaded)),
                        peer.reconnectCount,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            peer.connectedAt?.let {
                Text(
                    text = stringResource(R.string.peer_connected_at, localTimestamp(it)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!torrentName.isNullOrBlank()) {
                Text(
                    text = torrentName,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
