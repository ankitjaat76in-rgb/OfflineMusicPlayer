package com.sonora.offlineplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.sonora.offlineplayer.core.model.Song
import com.sonora.offlineplayer.ui.components.AddToPlaylistSheet
import com.sonora.offlineplayer.ui.components.EditTagsDialog
import com.sonora.offlineplayer.ui.components.EqualizerDialog
import com.sonora.offlineplayer.ui.components.MiniPlayer
import com.sonora.offlineplayer.ui.components.NowPlayingSheet
import com.sonora.offlineplayer.ui.components.QueueBottomSheet
import com.sonora.offlineplayer.ui.components.SleepTimerDialog
import com.sonora.offlineplayer.ui.components.SongDetailsDialog
import com.sonora.offlineplayer.ui.components.SpeedAndLoopDialog
import com.sonora.offlineplayer.ui.components.TrackOrderDialog
import com.sonora.offlineplayer.ui.screens.LibraryScreen
import com.sonora.offlineplayer.ui.screens.PlaylistsScreen
import com.sonora.offlineplayer.ui.screens.SearchScreen
import com.sonora.offlineplayer.ui.screens.SettingsScreen
import com.sonora.offlineplayer.ui.theme.LocalSonoraColors

enum class MainNavTab(val label: String, val icon: ImageVector) {
    LIBRARY("Library", Icons.Rounded.LibraryMusic),
    PLAYLISTS("Playlists", Icons.AutoMirrored.Rounded.QueueMusic),
    SEARCH("Search", Icons.Rounded.Search),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

@Composable
fun SonoraMainScreen(
    viewModel: SonoraViewModel,
    openNowPlayingTrigger: Boolean,
    onConsumedOpenNowPlaying: () -> Unit
) {
    val extraColors = LocalSonoraColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    val preferences by viewModel.userPreferences.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val allSongs by viewModel.allSongs.collectAsState()
    val sortedSongs by viewModel.sortedSongs.collectAsState()
    val recentlyAdded by viewModel.recentlyAddedSongs.collectAsState()
    val folders by viewModel.folderGroups.collectAsState()
    val albums by viewModel.albumGroups.collectAsState()
    val artists by viewModel.artistGroups.collectAsState()
    val favorites by viewModel.favoriteSongs.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val currentLyrics by viewModel.currentLyrics.collectAsState()
    val isLyricsLoading by viewModel.isLyricsLoading.collectAsState()

    var currentTab by rememberSaveable { mutableStateOf(MainNavTab.LIBRARY) }
    var isNowPlayingExpanded by rememberSaveable { mutableStateOf(false) }

    var showQueueSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showSpeedAndLoopSheet by remember { mutableStateOf(false) }

    var addToPlaylistSong by remember { mutableStateOf<Song?>(null) }
    var editTagsSong by remember { mutableStateOf<Song?>(null) }
    var detailsSong by remember { mutableStateOf<Song?>(null) }
    var orderEditSong by remember { mutableStateOf<Song?>(null) }

    LaunchedEffect(openNowPlayingTrigger, playbackState.currentSong) {
        if (openNowPlayingTrigger && playbackState.currentSong != null) {
            isNowPlayingExpanded = true
            onConsumedOpenNowPlaying()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    BackHandler(enabled = isNowPlayingExpanded) {
        isNowPlayingExpanded = false
    }

    val controller = viewModel.playbackController
    val currentSong = playbackState.currentSong

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    if (currentSong != null) {
                        MiniPlayer(
                            song = currentSong,
                            isPlaying = playbackState.isPlaying,
                            positionMs = playbackState.positionMs,
                            durationMs = playbackState.durationMs,
                            albumArtLoader = viewModel.albumArtLoader,
                            onExpand = { isNowPlayingExpanded = true },
                            onTogglePlayPause = controller::togglePlayPause,
                            onNext = controller::skipToNext,
                            onToggleFavorite = { viewModel.toggleFavorite(currentSong.id) }
                        )
                    }

                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        MainNavTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = extraColors.accent,
                                    selectedTextColor = extraColors.accent,
                                    indicatorColor = extraColors.accent.copy(alpha = 0.16f),
                                    unselectedIconColor = extraColors.textSecondary,
                                    unselectedTextColor = extraColors.textSecondary
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(bottom = innerPadding.calculateBottomPadding())
            ) {
                when (currentTab) {
                    MainNavTab.LIBRARY -> {
                        LibraryScreen(
                            sortedSongs = sortedSongs,
                            recentlyAddedSongs = recentlyAdded,
                            folders = folders,
                            albums = albums,
                            artists = artists,
                            currentSortOption = preferences.sortOption,
                            currentSongId = currentSong?.id,
                            isPlaying = playbackState.isPlaying,
                            isScanning = isScanning,
                            albumArtLoader = viewModel.albumArtLoader,
                            onSelectSortOption = viewModel::setSortOption,
                            onRescan = viewModel::rescanLibrary,
                            onPlaySongs = viewModel::playSongs,
                            onShuffleSongs = viewModel::shuffleAndPlay,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onPlayNext = viewModel::playNext,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = { addToPlaylistSong = it },
                            onEditTags = { editTagsSong = it },
                            onShowDetails = { detailsSong = it },
                            onToggleCustomOrder = viewModel::toggleCustomOrderSort,
                            onEditOrderNumber = { orderEditSong = it }
                        )
                    }

                    MainNavTab.PLAYLISTS -> {
                        PlaylistsScreen(
                            allSongs = sortedSongs,
                            favoriteSongs = favorites,
                            playlists = playlists,
                            currentSongId = currentSong?.id,
                            isPlaying = playbackState.isPlaying,
                            albumArtLoader = viewModel.albumArtLoader,
                            observePlaylistDetail = viewModel::observePlaylistDetail,
                            onCreatePlaylist = { viewModel.createPlaylist(it) },
                            onRenamePlaylist = viewModel::renamePlaylist,
                            onDeletePlaylist = viewModel::deletePlaylist,
                            onAddSongsToPlaylist = viewModel::addSongsToPlaylist,
                            onRemoveSongFromPlaylist = viewModel::removeSongFromPlaylist,
                            onPlaySongs = viewModel::playSongs,
                            onShuffleSongs = viewModel::shuffleAndPlay,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onPlayNext = viewModel::playNext,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = { addToPlaylistSong = it },
                            onEditTags = { editTagsSong = it },
                            onShowDetails = { detailsSong = it },
                            onEditOrderNumber = { orderEditSong = it }
                        )
                    }

                    MainNavTab.SEARCH -> {
                        SearchScreen(
                            query = searchQuery,
                            results = searchResults,
                            totalSongCount = allSongs.size,
                            currentSongId = currentSong?.id,
                            isPlaying = playbackState.isPlaying,
                            albumArtLoader = viewModel.albumArtLoader,
                            onQueryChange = viewModel::updateSearchQuery,
                            onPlaySongs = viewModel::playSongs,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onPlayNext = viewModel::playNext,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = { addToPlaylistSong = it },
                            onEditTags = { editTagsSong = it },
                            onShowDetails = { detailsSong = it },
                            onEditOrderNumber = { orderEditSong = it }
                        )
                    }

                    MainNavTab.SETTINGS -> {
                        SettingsScreen(
                            preferences = preferences,
                            equalizerState = playbackState.equalizerState,
                            songCount = allSongs.size,
                            folderCount = folders.size,
                            isScanning = isScanning,
                            onToggleOledBlack = viewModel::setOledBlackEnabled,
                            onToggleDynamicColors = viewModel::setDynamicAlbumColorsEnabled,
                            onToggleFilterUnder30s = viewModel::setFilterShortAudioUnder30s,
                            onRescanLibrary = viewModel::rescanLibrary,
                            onOpenEqualizer = { showEqualizerSheet = true }
                        )
                    }
                }
            }
        }

        // Full-Screen Now Playing Expansion
        AnimatedVisibility(
            visible = isNowPlayingExpanded && currentSong != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            NowPlayingSheet(
                playbackState = playbackState,
                lyricsResult = currentLyrics,
                isLyricsLoading = isLyricsLoading,
                albumArtLoader = viewModel.albumArtLoader,
                onCollapse = { isNowPlayingExpanded = false },
                onTogglePlayPause = controller::togglePlayPause,
                onNext = controller::skipToNext,
                onPrevious = controller::skipToPrevious,
                onSeekTo = controller::seekTo,
                onToggleShuffle = controller::toggleShuffle,
                onCycleRepeat = controller::cycleRepeatMode,
                onToggleFavorite = viewModel::toggleFavorite,
                onToggleAbLoopStep = controller::toggleAbLoopStep,
                onOpenQueue = { showQueueSheet = true },
                onOpenEqualizer = { showEqualizerSheet = true },
                onOpenSleepTimer = { showSleepTimerSheet = true },
                onOpenSpeedAndLoop = { showSpeedAndLoopSheet = true },
                onEditTags = { editTagsSong = it },
                onAddToPlaylist = { addToPlaylistSong = it },
                onShowDetails = { detailsSong = it }
            )
        }
    }

    // Modal Bottom Sheets & Dialogs
    if (showQueueSheet) {
        QueueBottomSheet(
            queue = playbackState.queue,
            currentIndex = playbackState.currentIndex,
            isPlaying = playbackState.isPlaying,
            albumArtLoader = viewModel.albumArtLoader,
            onDismiss = { showQueueSheet = false },
            onJumpToIndex = controller::jumpToQueueIndex,
            onMoveItem = controller::moveQueueItem,
            onRemoveItem = controller::removeQueueItem,
            onClearUpcoming = controller::clearUpcomingQueue,
            onApplyCustomOrder = viewModel::applyCustomOrderToQueue
        )
    }

    if (showEqualizerSheet) {
        EqualizerDialog(
            equalizerState = playbackState.equalizerState,
            onToggleEnabled = viewModel::setEqualizerEnabled,
            onSelectPreset = viewModel::setEqualizerPreset,
            onBandLevelChange = viewModel::setEqualizerBand,
            onDismiss = { showEqualizerSheet = false }
        )
    }

    if (showSleepTimerSheet) {
        SleepTimerDialog(
            sleepTimerState = playbackState.sleepTimerState,
            onSelectMinutes = controller::startSleepTimer,
            onSelectEndOfTrack = controller::startSleepTimerEndOfTrack,
            onCancelTimer = controller::cancelSleepTimer,
            onDismiss = { showSleepTimerSheet = false }
        )
    }

    if (showSpeedAndLoopSheet) {
        SpeedAndLoopDialog(
            playbackSpeed = playbackState.playbackSpeed,
            abLoopState = playbackState.abLoopState,
            onSpeedChange = controller::setPlaybackSpeed,
            onToggleAbStep = controller::toggleAbLoopStep,
            onClearAbLoop = controller::clearAbLoop,
            onDismiss = { showSpeedAndLoopSheet = false }
        )
    }

    addToPlaylistSong?.let { targetSong ->
        AddToPlaylistSheet(
            playlists = playlists,
            onSelectPlaylist = { playlistId -> viewModel.addSongToPlaylist(playlistId, targetSong.id) },
            onCreateNewPlaylist = { name -> viewModel.createPlaylist(name, targetSong.id) },
            onDismiss = { addToPlaylistSong = null }
        )
    }

    editTagsSong?.let { targetSong ->
        EditTagsDialog(
            song = targetSong,
            onSave = { newTitle, newArtist -> viewModel.editSongTags(targetSong, newTitle, newArtist) },
            onDismiss = { editTagsSong = null }
        )
    }

    detailsSong?.let { targetSong ->
        SongDetailsDialog(
            song = targetSong,
            onDismiss = { detailsSong = null }
        )
    }

    orderEditSong?.let { targetSong ->
        val nextSuggested = (allSongs.mapNotNull { it.customOrderNumber }.maxOrNull() ?: 0) + 1
        TrackOrderDialog(
            song = targetSong,
            nextSuggestedNumber = nextSuggested,
            onSaveOrder = { newNumber -> viewModel.setSongCustomOrder(targetSong.id, newNumber) },
            onMoveUp = { viewModel.moveSongCustomOrder(targetSong.id, -1) },
            onMoveDown = { viewModel.moveSongCustomOrder(targetSong.id, +1) },
            onDismiss = { orderEditSong = null }
        )
    }
}
