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
        SortOption.CUSTOM_ORDER -> sortByCustomOrder(songs)
        SortOption.DATE_ADDED_DESC -> songs.sortedByDescending { it.dateAddedSec }
        SortOption.DURATION_DESC -> songs.sortedByDescending { it.durationMs }
        SortOption.MOST_PLAYED -> songs.sortedWith(
            compareByDescending<Song> { it.playCount }
                .thenBy { it.title.lowercase() }
        )
    }

    /**
     * Sorts songs by manual customOrderNumber ascending (1, 2, 3...).
     * Unnumbered songs remain at the end in their exact original relative order.
     */
    fun sortByCustomOrder(songs: List<Song>): List<Song> {
        val numbered = songs
            .filter { (it.customOrderNumber ?: 0) > 0 }
            .sortedBy { it.customOrderNumber }
        val unnumbered = songs.filter { (it.customOrderNumber ?: 0) <= 0 }
        return numbered + unnumbered
    }

    /**
     * Updates a song's manual track number cleanly with zero duplicates and zero gaps:
     * - If [newNumber] is null or <= 0: clears the song's number and rebalances remaining 1..N.
     * - If both [songId] and the current holder of [newNumber] are numbered: swaps their numbers,
     *   then rebalances 1..N.
     * - Otherwise inserts [songId] at the clamped target position and rebalances 1..N.
     */
    fun computeUpdatedOrderMap(
        currentOrders: Map<Long, Int>,
        songId: Long,
        newNumber: Int?
    ): Map<Long, Int> {
        val orderedIds = currentOrders.entries
            .filter { it.value > 0 }
            .sortedWith(compareBy<Map.Entry<Long, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
            .toMutableList()

        if (newNumber == null || newNumber <= 0) {
            orderedIds.remove(songId)
            return orderedIds.mapIndexed { idx, id -> id to (idx + 1) }.toMap()
        }

        val currentIdx = orderedIds.indexOf(songId)
        val targetIdx = (newNumber - 1).coerceIn(0, if (currentIdx >= 0) orderedIds.lastIndex else orderedIds.size)

        if (currentIdx >= 0) {
            // If exact requested position maps to an existing numbered track, swap them cleanly
            if (newNumber in 1..orderedIds.size && targetIdx != currentIdx) {
                val otherId = orderedIds[targetIdx]
                orderedIds[targetIdx] = songId
                orderedIds[currentIdx] = otherId
            } else if (targetIdx != currentIdx) {
                orderedIds.removeAt(currentIdx)
                orderedIds.add(targetIdx.coerceIn(0, orderedIds.size), songId)
            }
        } else {
            orderedIds.add(targetIdx, songId)
        }

        return orderedIds.mapIndexed { idx, id -> id to (idx + 1) }.toMap()
    }

    /**
     * Moves a track up (delta < 0) or down (delta > 0) in the manual numbered sequence.
     * If an unnumbered track is moved, it is appended at the end (max + 1).
     */
    fun computeMoveOrderMap(
        currentOrders: Map<Long, Int>,
        songId: Long,
        delta: Int
    ): Map<Long, Int> {
        if (delta == 0) return currentOrders
        val orderedIds = currentOrders.entries
            .filter { it.value > 0 }
            .sortedWith(compareBy<Map.Entry<Long, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
            .toMutableList()

        val currentIdx = orderedIds.indexOf(songId)
        if (currentIdx < 0) {
            // Unnumbered song joins the end of the custom sequence
            orderedIds.add(songId)
            return orderedIds.mapIndexed { idx, id -> id to (idx + 1) }.toMap()
        }

        val targetIdx = (currentIdx + delta).coerceIn(0, orderedIds.lastIndex)
        if (targetIdx != currentIdx) {
            val otherId = orderedIds[targetIdx]
            orderedIds[targetIdx] = songId
            orderedIds[currentIdx] = otherId
        }
        return orderedIds.mapIndexed { idx, id -> id to (idx + 1) }.toMap()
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
