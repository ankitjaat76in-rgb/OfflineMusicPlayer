package com.sonora.offlineplayer.core.model

data class FolderGroup(
    val path: String,
    val name: String,
    val songCount: Int,
    val totalDurationMs: Long,
    val previewArtUri: String?,
    val songs: List<Song>
)

data class AlbumGroup(
    val albumId: Long,
    val title: String,
    val artist: String,
    val year: Int,
    val artUri: String?,
    val songCount: Int,
    val songs: List<Song>
)

data class ArtistGroup(
    val name: String,
    val albumCount: Int,
    val songCount: Int,
    val previewArtUri: String?,
    val songs: List<Song>
)
