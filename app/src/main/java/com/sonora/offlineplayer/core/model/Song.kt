package com.sonora.offlineplayer.core.model

/**
 * Immutable domain representation of a local audio track scanned from MediaStore
 * and enriched with local Room metadata (favorites, play counts, custom tag edits).
 */
data class Song(
    val id: Long,
    val contentUri: String,
    val albumArtUri: String?,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val artistId: Long,
    val durationMs: Long,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val mimeType: String,
    val trackNumber: Int = 0,
    val year: Int = 0,
    val folderName: String,
    val folderPath: String,
    val filePath: String? = null,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val hasMetadataOverride: Boolean = false,
    val customOrderNumber: Int? = null
) {
    val displayArtist: String
        get() = artist.ifBlank { "Unknown Artist" }

    val displayAlbum: String
        get() = album.ifBlank { "Unknown Album" }

    val formatLabel: String
        get() {
            val ext = filePath?.substringAfterLast('.', "")?.uppercase().orEmpty()
            if (ext.isNotBlank()) return ext
            return when {
                mimeType.contains("flac", ignoreCase = true) -> "FLAC"
                mimeType.contains("wav", ignoreCase = true) -> "WAV"
                mimeType.contains("mp4", ignoreCase = true) || mimeType.contains("m4a", ignoreCase = true) -> "M4A"
                mimeType.contains("aac", ignoreCase = true) -> "AAC"
                mimeType.contains("mpeg", ignoreCase = true) || mimeType.contains("mp3", ignoreCase = true) -> "MP3"
                else -> "AUDIO"
            }
        }
}

enum class SortOption(val label: String) {
    TITLE_ASC("A-Z"),
    CUSTOM_ORDER("Custom Order"),
    DATE_ADDED_DESC("Date Added"),
    DURATION_DESC("Duration"),
    MOST_PLAYED("Most Played")
}

enum class LibraryCategory(val label: String) {
    ALL_SONGS("All Songs"),
    FOLDERS("Folders"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    RECENTLY_ADDED("Recently Added")
}

enum class RepeatMode {
    OFF,
    ONE,
    ALL
}
