package com.sonora.offlineplayer.core.model

data class PlaylistSummary(
    val id: Long,
    val name: String,
    val songCount: Int,
    val coverArtUri: String?,
    val totalDurationMs: Long,
    val createdAt: Long
)

data class PlaylistDetail(
    val id: Long,
    val name: String,
    val songs: List<Song>
)
