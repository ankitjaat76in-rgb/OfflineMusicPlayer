package com.sonora.offlineplayer.data.repository

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import com.sonora.offlineplayer.core.audio.EmbeddedLyricsReader
import com.sonora.offlineplayer.core.audio.LocalTagEditor
import com.sonora.offlineplayer.core.audio.LyricsParser
import com.sonora.offlineplayer.core.audio.TagEditResult
import com.sonora.offlineplayer.core.model.LyricsResult
import com.sonora.offlineplayer.core.model.LyricsSource
import com.sonora.offlineplayer.core.model.PlaylistDetail
import com.sonora.offlineplayer.core.model.PlaylistSummary
import com.sonora.offlineplayer.core.model.Song
import com.sonora.offlineplayer.core.preferences.UserPreferencesRepository
import com.sonora.offlineplayer.data.local.db.FavoriteEntity
import com.sonora.offlineplayer.data.local.db.PlaylistEntity
import com.sonora.offlineplayer.data.local.db.SongCustomOrderEntity
import com.sonora.offlineplayer.data.local.db.SongMetadataOverrideEntity
import com.sonora.offlineplayer.data.local.db.SonoraDao
import com.sonora.offlineplayer.data.local.scanner.MediaStoreAudioScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(FlowPreview::class)
class MusicRepository(
    private val context: Context,
    private val scanner: MediaStoreAudioScanner,
    private val dao: SonoraDao,
    private val prefsRepo: UserPreferencesRepository
) {
    private val _rawSongs = MutableStateFlow<List<Song>>(emptyList())
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    /**
     * Reactive list of all scanned songs enriched with local favorites, play counts,
     * edited Title/Artist tag overrides, and manual track order numbers.
     */
    val songsFlow: Flow<List<Song>> = combine(
        _rawSongs,
        dao.observeFavoriteSongIds(),
        dao.observeAllStats(),
        dao.observeAllMetadataOverrides(),
        dao.observeAllCustomOrders()
    ) { rawSongs, favoriteIds, stats, overrides, customOrders ->
        val favSet = favoriteIds.toHashSet()
        val statsMap = stats.associateBy { it.songId }
        val overrideMap = overrides.associateBy { it.songId }
        val orderMap = customOrders.associate { it.songId to it.orderNumber }

        rawSongs.map { song ->
            val stat = statsMap[song.id]
            val override = overrideMap[song.id]
            song.copy(
                title = override?.customTitle?.ifBlank { song.title } ?: song.title,
                artist = override?.customArtist?.ifBlank { song.artist } ?: song.artist,
                isFavorite = song.id in favSet,
                playCount = stat?.playCount ?: 0,
                hasMetadataOverride = override != null,
                customOrderNumber = orderMap[song.id]?.takeIf { it > 0 }
            )
        }
    }

    val favoriteSongsFlow: Flow<List<Song>> = combine(
        songsFlow,
        dao.observeFavoriteSongIds()
    ) { songs, favIds ->
        val byId = songs.associateBy { it.id }
        favIds.mapNotNull { byId[it] }
    }

    val playlistsFlow: Flow<List<PlaylistSummary>> = combine(
        dao.observePlaylists(),
        dao.observeAllPlaylistSongs(),
        songsFlow
    ) { playlists, crossRefs, songs ->
        val songsById = songs.associateBy { it.id }
        val refsByPlaylist = crossRefs.groupBy { it.playlistId }
        playlists.map { pl ->
            val plSongs = refsByPlaylist[pl.id].orEmpty().mapNotNull { songsById[it.songId] }
            PlaylistSummary(
                id = pl.id,
                name = pl.name,
                songCount = plSongs.size,
                coverArtUri = plSongs.firstOrNull { !it.albumArtUri.isNullOrBlank() }?.albumArtUri,
                totalDurationMs = plSongs.sumOf { it.durationMs },
                createdAt = pl.createdAt
            )
        }
    }

    fun observePlaylistDetail(playlistId: Long): Flow<PlaylistDetail?> = combine(
        dao.observePlaylists(),
        dao.observePlaylistSongs(playlistId),
        songsFlow
    ) { playlists, crossRefs, songs ->
        val playlist = playlists.firstOrNull { it.id == playlistId } ?: return@combine null
        val songsById = songs.associateBy { it.id }
        val orderedSongs = crossRefs.mapNotNull { songsById[it.songId] }
        PlaylistDetail(
            id = playlist.id,
            name = playlist.name,
            songs = orderedSongs
        )
    }

    fun observeMediaChanges(): Flow<Unit> =
        scanner.observeMediaStoreChanges().debounce(750)

    fun observeFilterShortAudio(): Flow<Boolean> =
        prefsRepo.preferencesFlow.map { it.filterShortAudioUnder30s }.distinctUntilChanged()

    suspend fun refreshLibrary(filterShortUnder30s: Boolean? = null) {
        _isScanning.value = true
        try {
            val useFilter = filterShortUnder30s ?: prefsRepo.getPreferencesOnce().filterShortAudioUnder30s
            val scanned = scanner.scanAudioFiles(filterShortUnder30s = useFilter)
            _rawSongs.value = scanned
        } finally {
            _isScanning.value = false
        }
    }

    suspend fun toggleFavorite(songId: Long) {
        if (dao.isFavorite(songId)) {
            dao.removeFavorite(songId)
        } else {
            dao.addFavorite(FavoriteEntity(songId = songId))
        }
    }

    suspend fun incrementPlayCount(songId: Long) {
        dao.incrementPlayCount(songId)
    }

    /**
     * Persists a song's manual track number (swap/rebalance handled atomically via Room transaction).
     */
    suspend fun setSongCustomOrder(songId: Long, orderNumber: Int?): Map<Long, Int> = withContext(Dispatchers.IO) {
        val currentMap = dao.getAllCustomOrders().associate { it.songId to it.orderNumber }
        val updatedMap = LibraryOrganizer.computeUpdatedOrderMap(currentMap, songId, orderNumber)
        val entities = updatedMap.entries.map { (id, num) ->
            SongCustomOrderEntity(songId = id, orderNumber = num)
        }
        dao.replaceAllCustomOrders(entities)
        updatedMap
    }

    /**
     * Moves a song up (delta = -1) or down (delta = +1) in the manual numbered sequence.
     */
    suspend fun moveSongCustomOrder(songId: Long, delta: Int): Map<Long, Int> = withContext(Dispatchers.IO) {
        val currentMap = dao.getAllCustomOrders().associate { it.songId to it.orderNumber }
        val updatedMap = LibraryOrganizer.computeMoveOrderMap(currentMap, songId, delta)
        val entities = updatedMap.entries.map { (id, num) ->
            SongCustomOrderEntity(songId = id, orderNumber = num)
        }
        dao.replaceAllCustomOrders(entities)
        updatedMap
    }

    suspend fun clearAllCustomOrders() = withContext(Dispatchers.IO) {
        dao.clearAllCustomOrders()
    }

    suspend fun createPlaylist(name: String): Long {
        val clean = name.trim().ifBlank { "Untitled Playlist" }
        return dao.insertPlaylist(PlaylistEntity(name = clean))
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        val clean = newName.trim()
        if (clean.isNotBlank()) {
            dao.renamePlaylist(playlistId, clean)
        }
    }

    suspend fun deletePlaylist(playlistId: Long) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun addSongToPlaylist(playlistId: Long, songId: Long) {
        dao.addSongsToPlaylist(playlistId, listOf(songId))
    }

    suspend fun addSongsToPlaylist(playlistId: Long, songIds: List<Long>) {
        if (songIds.isNotEmpty()) {
            dao.addSongsToPlaylist(playlistId, songIds)
        }
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        dao.removeSongFromPlaylist(playlistId, songId)
    }

    /**
     * Edits song Title & Artist locally: updates Room override immediately and attempts
     * MediaStore + embedded MP3 ID3 tag mutation.
     */
    suspend fun updateSongTags(
        song: Song,
        newTitle: String,
        newArtist: String
    ): TagEditResult = withContext(Dispatchers.IO) {
        val cleanTitle = newTitle.trim().ifBlank { song.title }
        val cleanArtist = newArtist.trim().ifBlank { "Unknown Artist" }

        // Always persist locally in Room first so UI, search, queue, and notifications reflect immediately
        dao.upsertMetadataOverride(
            SongMetadataOverrideEntity(
                songId = song.id,
                customTitle = cleanTitle,
                customArtist = cleanArtist
            )
        )

        val uri = runCatching { Uri.parse(song.contentUri) }.getOrNull()
            ?: return@withContext TagEditResult.SavedLocallyOnly("Invalid media URI")

        val result = LocalTagEditor.updateMediaStoreAndFileTags(
            contentResolver = context.contentResolver,
            contentUri = uri,
            filePath = song.filePath,
            newTitle = cleanTitle,
            newArtist = cleanArtist
        )

        if (result is TagEditResult.Success && !song.filePath.isNullOrBlank()) {
            MediaScannerConnection.scanFile(context, arrayOf(song.filePath), null, null)
            refreshLibrary()
        }
        result
    }

    suspend fun completeTagWriteAfterPermission(song: Song, newTitle: String, newArtist: String): TagEditResult {
        return updateSongTags(song, newTitle, newArtist)
    }

    /**
     * Resolves local lyrics with priority:
     * 1. Matching .lrc sidecar file in the same folder (exact base name or case-insensitive match)
     * 2. Embedded lyrics inside MP3 (USLT/SYLT), FLAC (VORBIS_COMMENT), or M4A (©lyr)
     */
    suspend fun loadLyricsForSong(song: Song): LyricsResult = withContext(Dispatchers.IO) {
        // 1. Check matching .lrc sidecar file on local storage
        val lrcFile = findMatchingLrcFile(song.filePath)
        if (lrcFile != null) {
            val text = runCatching { lrcFile.readText(Charsets.UTF_8) }.getOrNull()
            if (!text.isNullOrBlank()) {
                val parsed = LyricsParser.parse(
                    rawText = text,
                    source = LyricsSource.LRC_FILE,
                    sourceLabel = lrcFile.name
                )
                if (!parsed.isEmpty) return@withContext parsed
            }
        }

        // 2. Fall back to embedded audio lyrics
        val uri = runCatching { Uri.parse(song.contentUri) }.getOrNull() ?: return@withContext LyricsResult.EMPTY
        val embeddedText = EmbeddedLyricsReader.readEmbeddedLyrics(
            contentResolver = context.contentResolver,
            contentUri = uri,
            filePath = song.filePath,
            mimeType = song.mimeType
        )
        if (!embeddedText.isNullOrBlank()) {
            val parsed = LyricsParser.parse(
                rawText = embeddedText,
                source = LyricsSource.EMBEDDED,
                sourceLabel = "Embedded (${song.formatLabel})"
            )
            if (!parsed.isEmpty) return@withContext parsed
        }

        LyricsResult.EMPTY
    }

    private fun findMatchingLrcFile(audioFilePath: String?): File? {
        if (audioFilePath.isNullOrBlank()) return null
        val audioFile = File(audioFilePath)
        val parentDir = audioFile.parentFile ?: return null
        if (!parentDir.exists() || !parentDir.canRead()) return null

        val baseName = audioFile.nameWithoutExtension
        val directCandidate = File(parentDir, "$baseName.lrc")
        if (directCandidate.exists() && directCandidate.isFile && directCandidate.canRead()) {
            return directCandidate
        }

        // Case-insensitive match (e.g. .LRC or slightly different casing on FAT32/exFAT)
        return parentDir.listFiles()?.firstOrNull { candidate ->
            candidate.isFile &&
                candidate.canRead() &&
                candidate.extension.equals("lrc", ignoreCase = true) &&
                candidate.nameWithoutExtension.equals(baseName, ignoreCase = true)
        }
    }
}
