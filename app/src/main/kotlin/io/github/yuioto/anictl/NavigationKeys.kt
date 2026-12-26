package io.github.yuioto.anictl

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object Home : NavKey

@Serializable
data class TorrentDetail(val hash: String) : NavKey
