package com.sonora.offlineplayer.data.repository

import com.sonora.offlineplayer.core.model.AlbumGroup
import com.sonora.offlineplayer.core.model.ArtistGroup
import com.sonora.offlineplayer.core.model.FolderGroup
import com.sonora.offlineplayer.core.model.Song
import com.sonora.offlineplayer.core.model.SortOption

/**
 * Pure, deterministic library sorting, grouping, and real-time search utilities.
 */
object LibraryOrganizer {

    fun sortSongs(songs: List<Song>, option: SortOption): List<Song> = when (option) {
        SortOption.TITLE_ASC -> songs.sortedBy { it.title.lowercase() }
        SortOption.DATE_ADDED_DESC -> songs.sortedByDescending { it.dateAddedSec }
        SortOption.DURATION_DESC -> songs.sortedByDescending { it.durationMs }
        SortOption.MOST_PLAYED -> songs.sortedWith(
            compareByDescending<Song> { it.playCount }
                .thenBy { it.title.lowercase() }
        )
    }

    fun recentlyAdded(songs: List<Song>, limit: Int = 50): List<Song> =
        songs.sortedByDescending { it.dateAddedSec }.take(limit)

    fun groupByFolder(songs: List<Song>): List<FolderGroup> {
        return songs
            .groupBy { it.folderPath }
            .map { (path, folderSongs) ->
                val sorted = folderSongs.sortedBy { it.title.lowercase() }
                FolderGroup(
                    path = path,
                    name = sorted.first().folderName,
                    songCount = sorted.size,
                    totalDurationMs = sorted.sumOf { it.durationMs },
                    previewArtUri = sorted.firstOrNull { !it.albumArtUri.isNullOrBlank() }?.albumArtUri,
                    songs = sorted
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    fun groupByAlbum(songs: List<Song>): List<AlbumGroup> {
        return songs
            .groupBy { if (it.albumId > 0L) it.albumId.toString() else it.displayAlbum.lowercase() }
            .map { (_, albumSongs) ->
                val sorted = albumSongs.sortedWith(
                    compareBy<Song> { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
                        .thenBy { it.title.lowercase() }
                )
                val first = sorted.first()
                AlbumGroup(
                    albumId = first.albumId,
                    title = first.displayAlbum,
                    artist = first.displayArtist,
                    year = sorted.maxOfOrNull { it.year } ?: 0,
                    artUri = sorted.firstOrNull { !it.albumArtUri.isNullOrBlank() }?.albumArtUri,
                    songCount = sorted.size,
                    songs = sorted
                )
            }
            .sortedBy { it.title.lowercase() }
    }

    fun groupByArtist(songs: List<Song>): List<ArtistGroup> {
        return songs
            .groupBy { it.displayArtist.lowercase() }
            .map { (_, artistSongs) ->
                val sorted = artistSongs.sortedBy { it.title.lowercase() }
                ArtistGroup(
                    name = sorted.first().displayArtist,
                    albumCount = sorted.map { it.displayAlbum.lowercase() }.distinct().size,
                    songCount = sorted.size,
                    previewArtUri = sorted.firstOrNull { !it.albumArtUri.isNullOrBlank() }?.albumArtUri,
                    songs = sorted
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    /**
     * Real-time search across song titles, artists, and folders (plus album fallback).
     */
    fun searchSongs(songs: List<Song>, query: String): List<Song> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val tokens = trimmed.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        return songs.filter { song ->
            tokens.all { token ->
                song.title.contains(token, ignoreCase = true) ||
                    song.displayArtist.contains(token, ignoreCase = true) ||
                    song.folderName.contains(token, ignoreCase = true) ||
                    song.folderPath.contains(token, ignoreCase = true)
            }
        }
    }
}
