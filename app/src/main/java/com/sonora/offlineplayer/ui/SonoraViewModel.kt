package com.sonora.offlineplayer.ui

import android.app.Application
import android.content.IntentSender
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sonora.offlineplayer.SonoraApp
import com.sonora.offlineplayer.core.artwork.AlbumColorTheme
import com.sonora.offlineplayer.core.audio.TagEditResult
import com.sonora.offlineplayer.core.model.AlbumGroup
import com.sonora.offlineplayer.core.model.ArtistGroup
import com.sonora.offlineplayer.core.model.EqualizerPreset
import com.sonora.offlineplayer.core.model.FolderGroup
import com.sonora.offlineplayer.core.model.LyricsResult
import com.sonora.offlineplayer.core.model.PlaylistDetail
import com.sonora.offlineplayer.core.model.PlaylistSummary
import com.sonora.offlineplayer.core.model.Song
import com.sonora.offlineplayer.core.model.SortOption
import com.sonora.offlineplayer.core.preferences.UserPreferences
import com.sonora.offlineplayer.data.repository.LibraryOrganizer
import com.sonora.offlineplayer.playback.PlaybackState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PendingTagWrite(
    val intentSender: IntentSender,
    val song: Song,
    val newTitle: String,
    val newArtist: String
)

class SonoraViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as SonoraApp).container
    private val repository = container.musicRepository
    private val prefsRepo = container.preferencesRepository
    val playbackController = container.playbackController
    val albumArtLoader = container.albumArtLoader

    val userPreferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    val playbackState: StateFlow<PlaybackState> = playbackController.state

    val isScanning: StateFlow<Boolean> = repository.isScanning

    val allSongs: StateFlow<List<Song>> = repository.songsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sortedSongs: StateFlow<List<Song>> = combine(allSongs, userPreferences) { songs, prefs ->
        LibraryOrganizer.sortSongs(songs, prefs.sortOption)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentlyAddedSongs: StateFlow<List<Song>> = allSongs
        .map { LibraryOrganizer.recentlyAdded(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val folderGroups: StateFlow<List<FolderGroup>> = allSongs
        .map { LibraryOrganizer.groupByFolder(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val albumGroups: StateFlow<List<AlbumGroup>> = allSongs
        .map { LibraryOrganizer.groupByAlbum(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artistGroups: StateFlow<List<ArtistGroup>> = allSongs
        .map { LibraryOrganizer.groupByArtist(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteSongs: StateFlow<List<Song>> = repository.favoriteSongsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<PlaylistSummary>> = repository.playlistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val searchResults: StateFlow<List<Song>> = combine(allSongs, _searchQuery) { songs, query ->
        LibraryOrganizer.searchSongs(songs, query)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _albumColorTheme = MutableStateFlow(AlbumColorTheme.Default)
    val albumColorTheme: StateFlow<AlbumColorTheme> = _albumColorTheme.asStateFlow()

    private val _currentLyrics = MutableStateFlow(LyricsResult.EMPTY)
    val currentLyrics: StateFlow<LyricsResult> = _currentLyrics.asStateFlow()

    private val _isLyricsLoading = MutableStateFlow(false)
    val isLyricsLoading: StateFlow<Boolean> = _isLyricsLoading.asStateFlow()

    private val _pendingTagWrite = MutableSharedFlow<PendingTagWrite>(extraBufferCapacity = 1)
    val pendingTagWrite = _pendingTagWrite.asSharedFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages = _snackbarMessages.asSharedFlow()

    private var hasMediaPermission = false

    init {
        playbackController.connect()

        // Rescan automatically when <30s filter preference changes
        viewModelScope.launch {
            repository.observeFilterShortAudio().collect { filterUnder30s ->
                if (hasMediaPermission) {
                    repository.refreshLibrary(filterShortUnder30s = filterUnder30s)
                }
            }
        }

        // Observe MediaStore storage updates while app is active
        viewModelScope.launch {
            repository.observeMediaChanges().collect {
                if (hasMediaPermission) {
                    repository.refreshLibrary()
                }
            }
        }

        // Dynamically extract album colors & load local/embedded lyrics whenever current song changes
        viewModelScope.launch {
            playbackState
                .map { it.currentSong }
                .distinctUntilChanged { old, new -> old?.id == new?.id && old?.contentUri == new?.contentUri }
                .collect { song ->
                    if (song == null) {
                        _albumColorTheme.value = AlbumColorTheme.Default
                        _currentLyrics.value = LyricsResult.EMPTY
                        _isLyricsLoading.value = false
                    } else {
                        launch {
                            _albumColorTheme.value = albumArtLoader.extractColorTheme(
                                contentUri = song.contentUri,
                                albumArtUri = song.albumArtUri
                            )
                        }
                        launch {
                            _isLyricsLoading.value = true
                            _currentLyrics.value = repository.loadLyricsForSong(song)
                            _isLyricsLoading.value = false
                        }
                    }
                }
        }
    }

    fun onStoragePermissionGranted() {
        val wasGranted = hasMediaPermission
        hasMediaPermission = true
        if (!wasGranted || allSongs.value.isEmpty()) {
            rescanLibrary()
        }
    }

    fun rescanLibrary() {
        viewModelScope.launch {
            repository.refreshLibrary()
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortOption(option: SortOption) {
        viewModelScope.launch {
            prefsRepo.setSortOption(option)
            if (option == SortOption.CUSTOM_ORDER) {
                applyCustomOrderToQueueInternal()
            }
        }
    }

    fun toggleCustomOrderSort() {
        val current = userPreferences.value.sortOption
        if (current == SortOption.CUSTOM_ORDER) {
            setSortOption(SortOption.TITLE_ASC)
        } else {
            setSortOption(SortOption.CUSTOM_ORDER)
        }
    }

    fun setSongCustomOrder(songId: Long, newNumber: Int?) {
        viewModelScope.launch {
            val updatedMap = repository.setSongCustomOrder(songId, newNumber)
            val assigned = updatedMap[songId]
            if (userPreferences.value.sortOption == SortOption.CUSTOM_ORDER) {
                playbackController.applyCustomOrderToQueue(
                    customOrderNumbers = updatedMap,
                    fallbackSongs = allSongs.value
                )
            }
            if (assigned != null) {
                _snackbarMessages.tryEmit("Track order set to #$assigned")
            } else {
                _snackbarMessages.tryEmit("Removed track number")
            }
        }
    }

    fun moveSongCustomOrder(songId: Long, delta: Int) {
        viewModelScope.launch {
            val updatedMap = repository.moveSongCustomOrder(songId, delta)
            if (userPreferences.value.sortOption == SortOption.CUSTOM_ORDER) {
                playbackController.applyCustomOrderToQueue(
                    customOrderNumbers = updatedMap,
                    fallbackSongs = allSongs.value
                )
            }
        }
    }

    fun applyCustomOrderToQueue() {
        applyCustomOrderToQueueInternal()
    }

    fun clearAllCustomOrders() {
        viewModelScope.launch {
            repository.clearAllCustomOrders()
            _snackbarMessages.tryEmit("Cleared all manual track numbers")
        }
    }

    private fun applyCustomOrderToQueueInternal() {
        val orderMap = allSongs.value
            .mapNotNull { song -> song.customOrderNumber?.takeIf { it > 0 }?.let { song.id to it } }
            .toMap()
        if (orderMap.isEmpty()) {
            _snackbarMessages.tryEmit("No track numbers assigned yet — tap # on a song")
            return
        }
        playbackController.applyCustomOrderToQueue(
            customOrderNumbers = orderMap,
            fallbackSongs = allSongs.value
        ) { _, isShuffleOn ->
            val msg = if (isShuffleOn) {
                "Custom order applied (turn off Shuffle to play in sequence)"
            } else {
                "Active queue sorted by custom order"
            }
            _snackbarMessages.tryEmit(msg)
        }
    }

    fun setOledBlackEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setOledBlackEnabled(enabled) }
    }

    fun setDynamicAlbumColorsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDynamicAlbumColorsEnabled(enabled) }
    }

    fun setFilterShortAudioUnder30s(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setFilterShortAudioUnder30s(enabled) }
    }

    fun toggleFavorite(songId: Long) {
        viewModelScope.launch { repository.toggleFavorite(songId) }
    }

    fun playSongs(songs: List<Song>, startIndex: Int, sourceLabel: String) {
        playbackController.playQueue(songs, startIndex, sourceLabel)
    }

    fun shuffleAndPlay(songs: List<Song>, sourceLabel: String) {
        if (songs.isEmpty()) return
        val shuffled = songs.shuffled()
        playbackController.playQueue(shuffled, 0, sourceLabel)
    }

    fun playNext(song: Song) {
        playbackController.playNext(song)
        _snackbarMessages.tryEmit("Playing \"${song.title}\" next")
    }

    fun addToQueue(song: Song) {
        playbackController.addToQueue(song)
        _snackbarMessages.tryEmit("Added \"${song.title}\" to queue")
    }

    fun observePlaylistDetail(playlistId: Long): Flow<PlaylistDetail?> =
        repository.observePlaylistDetail(playlistId)

    fun createPlaylist(name: String, initialSongId: Long? = null) {
        viewModelScope.launch {
            val id = repository.createPlaylist(name)
            if (initialSongId != null) {
                repository.addSongToPlaylist(id, initialSongId)
                _snackbarMessages.tryEmit("Added to \"$name\"")
            } else {
                _snackbarMessages.tryEmit("Created playlist \"$name\"")
            }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        viewModelScope.launch { repository.renamePlaylist(playlistId, newName) }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch { repository.deletePlaylist(playlistId) }
    }

    fun addSongToPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            repository.addSongToPlaylist(playlistId, songId)
            _snackbarMessages.tryEmit("Added to playlist")
        }
    }

    fun addSongsToPlaylist(playlistId: Long, songIds: List<Long>) {
        viewModelScope.launch {
            repository.addSongsToPlaylist(playlistId, songIds)
            _snackbarMessages.tryEmit("Added ${songIds.size} tracks to playlist")
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch { repository.removeSongFromPlaylist(playlistId, songId) }
    }

    fun editSongTags(song: Song, newTitle: String, newArtist: String) {
        viewModelScope.launch {
            when (val result = repository.updateSongTags(song, newTitle, newArtist)) {
                is TagEditResult.Success -> {
                    val msg = if (result.updatedFileTags) {
                        "Updated local audio tags"
                    } else {
                        "Updated song metadata locally"
                    }
                    _snackbarMessages.tryEmit(msg)
                }
                is TagEditResult.RequiresWritePermission -> {
                    _pendingTagWrite.tryEmit(
                        PendingTagWrite(
                            intentSender = result.intentSender,
                            song = song,
                            newTitle = newTitle,
                            newArtist = newArtist
                        )
                    )
                }
                is TagEditResult.SavedLocallyOnly -> {
                    _snackbarMessages.tryEmit("Saved locally in Sonora library")
                }
            }
        }
    }

    fun onWritePermissionGranted(pending: PendingTagWrite) {
        viewModelScope.launch {
            repository.completeTagWriteAfterPermission(
                pending.song,
                pending.newTitle,
                pending.newArtist
            )
            _snackbarMessages.tryEmit("Saved audio tags to device storage")
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) = playbackController.setEqualizerEnabled(enabled)
    fun setEqualizerPreset(preset: EqualizerPreset) = playbackController.setEqualizerPreset(preset)
    fun setEqualizerBand(index: Int, levelMb: Int) = playbackController.setEqualizerBand(index, levelMb)

    override fun onCleared() {
        playbackController.release()
        super.onCleared()
    }
}
