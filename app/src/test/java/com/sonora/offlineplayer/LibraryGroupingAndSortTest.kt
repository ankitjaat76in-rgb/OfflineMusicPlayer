package com.sonora.offlineplayer

import com.sonora.offlineplayer.core.model.Song
import com.sonora.offlineplayer.core.model.SortOption
import com.sonora.offlineplayer.data.repository.LibraryOrganizer
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryGroupingAndSortTest {

    private val sampleSongs = listOf(
        Song(
            id = 1L,
            contentUri = "content://media/external/audio/media/1",
            albumArtUri = null,
            title = "Zebra Horizon",
            artist = "Nova",
            album = "Skyline",
            albumId = 10L,
            artistId = 100L,
            durationMs = 210_000L,
            dateAddedSec = 1_700_000_000L,
            sizeBytes = 5_000_000L,
            mimeType = "audio/mpeg",
            folderName = "Synthwave",
            folderPath = "/storage/emulated/0/Music/Synthwave",
            playCount = 3
        ),
        Song(
            id = 2L,
            contentUri = "content://media/external/audio/media/2",
            albumArtUri = null,
            title = "Alpha Drift",
            artist = "Aria",
            album = "Skyline",
            albumId = 10L,
            artistId = 101L,
            durationMs = 310_000L,
            dateAddedSec = 1_700_000_500L,
            sizeBytes = 18_000_000L,
            mimeType = "audio/flac",
            folderName = "Lossless",
            folderPath = "/storage/emulated/0/Music/Lossless",
            playCount = 12
        ),
        Song(
            id = 3L,
            contentUri = "content://media/external/audio/media/3",
            albumArtUri = null,
            title = "Midnight Rain",
            artist = "Aria",
            album = "Nocturne",
            albumId = 11L,
            artistId = 101L,
            durationMs = 185_000L,
            dateAddedSec = 1_700_000_200L,
            sizeBytes = 4_000_000L,
            mimeType = "audio/mp4",
            folderName = "Lossless",
            folderPath = "/storage/emulated/0/Music/Lossless",
            playCount = 7
        )
    )

    @Test
    fun sortOptionsProduceExpectedOrder() {
        assertEquals(listOf(2L, 3L, 1L), LibraryOrganizer.sortSongs(sampleSongs, SortOption.TITLE_ASC).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), LibraryOrganizer.sortSongs(sampleSongs, SortOption.DATE_ADDED_DESC).map { it.id })
        assertEquals(listOf(2L, 1L, 3L), LibraryOrganizer.sortSongs(sampleSongs, SortOption.DURATION_DESC).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), LibraryOrganizer.sortSongs(sampleSongs, SortOption.MOST_PLAYED).map { it.id })
    }

    @Test
    fun groupsFoldersAlbumsAndArtistsAccurately() {
        val folders = LibraryOrganizer.groupByFolder(sampleSongs)
        assertEquals(2, folders.size)
        assertEquals("Lossless", folders[0].name)
        assertEquals(2, folders[0].songCount)

        val albums = LibraryOrganizer.groupByAlbum(sampleSongs)
        assertEquals(2, albums.size)
        assertEquals("Nocturne", albums[0].title)
        assertEquals("Skyline", albums[1].title)
        assertEquals(2, albums[1].songCount)

        val artists = LibraryOrganizer.groupByArtist(sampleSongs)
        assertEquals(2, artists.size)
        assertEquals("Aria", artists[0].name)
        assertEquals(2, artists[0].albumCount)
        assertEquals(2, artists[0].songCount)
    }

    @Test
    fun searchMatchesTitleArtistAndFolderInRealTime() {
        assertEquals(listOf(1L), LibraryOrganizer.searchSongs(sampleSongs, "synthwave").map { it.id })
        assertEquals(listOf(2L, 3L), LibraryOrganizer.searchSongs(sampleSongs, "aria").map { it.id })
        assertEquals(listOf(3L), LibraryOrganizer.searchSongs(sampleSongs, "aria midnight").map { it.id })
        assertEquals(emptyList<Long>(), LibraryOrganizer.searchSongs(sampleSongs, "   ").map { it.id })
    }

    @Test
    fun customOrderPlacesNumberedTracksFirstAndKeepsUnnumberedOrder() {
        val numbered = listOf(
            sampleSongs[0].copy(customOrderNumber = null),
            sampleSongs[1].copy(customOrderNumber = 2),
            sampleSongs[2].copy(customOrderNumber = 1)
        )
        val extraUnnumbered = sampleSongs[0].copy(id = 4L, title = "Breeze", customOrderNumber = null)
        val combined = numbered + extraUnnumbered

        val sorted = LibraryOrganizer.sortSongs(combined, SortOption.CUSTOM_ORDER)
        assertEquals(listOf(3L, 2L, 1L, 4L), sorted.map { it.id })
    }

    @Test
    fun updateOrderHandlesInsertSwapClampAndClearWithoutGaps() {
        // Insert into empty
        var map = LibraryOrganizer.computeUpdatedOrderMap(emptyMap(), songId = 10L, newNumber = 1)
        assertEquals(mapOf(10L to 1), map)

        // Append second & third
        map = LibraryOrganizer.computeUpdatedOrderMap(map, songId = 20L, newNumber = 2)
        map = LibraryOrganizer.computeUpdatedOrderMap(map, songId = 30L, newNumber = 3)
        assertEquals(mapOf(10L to 1, 20L to 2, 30L to 3), map)

        // Duplicate number between two numbered tracks swaps cleanly
        map = LibraryOrganizer.computeUpdatedOrderMap(map, songId = 10L, newNumber = 3)
        assertEquals(mapOf(30L to 1, 20L to 2, 10L to 3), map)

        // Unnumbered track taking position 1 shifts others cleanly with no gaps
        map = LibraryOrganizer.computeUpdatedOrderMap(map, songId = 40L, newNumber = 1)
        assertEquals(mapOf(40L to 1, 30L to 2, 20L to 3, 10L to 4), map)

        // Out-of-range high number clamps cleanly with no broken gaps
        map = LibraryOrganizer.computeUpdatedOrderMap(map, songId = 40L, newNumber = 99)
        assertEquals(mapOf(30L to 1, 20L to 2, 10L to 3, 40L to 4), map)

        // Clearing removes song and rebalances 1..N
        map = LibraryOrganizer.computeUpdatedOrderMap(map, songId = 20L, newNumber = null)
        assertEquals(mapOf(30L to 1, 10L to 2, 40L to 3), map)
    }

    @Test
    fun moveOrderSwapsAdjacentAndAppendsUnnumbered() {
        val initial = mapOf(1L to 1, 2L to 2, 3L to 3)
        val movedUp = LibraryOrganizer.computeMoveOrderMap(initial, songId = 2L, delta = -1)
        assertEquals(mapOf(2L to 1, 1L to 2, 3L to 3), movedUp)

        val movedDown = LibraryOrganizer.computeMoveOrderMap(movedUp, songId = 1L, delta = 1)
        assertEquals(mapOf(2L to 1, 3L to 2, 1L to 3), movedDown)

        // Unnumbered joins at the end
        val appended = LibraryOrganizer.computeMoveOrderMap(movedDown, songId = 99L, delta = -1)
        assertEquals(mapOf(2L to 1, 3L to 2, 1L to 3, 99L to 4), appended)

        // Out of bounds stays clamped
        val topClamped = LibraryOrganizer.computeMoveOrderMap(appended, songId = 2L, delta = -1)
        assertEquals(appended, topClamped)
    }
}
