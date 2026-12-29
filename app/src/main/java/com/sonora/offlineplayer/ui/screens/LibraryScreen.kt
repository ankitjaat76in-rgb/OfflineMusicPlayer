package com.sonora.offlineplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sonora.offlineplayer.core.artwork.AlbumArtLoader
import com.sonora.offlineplayer.core.model.AlbumGroup
import com.sonora.offlineplayer.core.model.ArtistGroup
import com.sonora.offlineplayer.core.model.FolderGroup
import com.sonora.offlineplayer.core.model.LibraryCategory
import com.sonora.offlineplayer.core.model.Song
import com.sonora.offlineplayer.core.model.SortOption
import com.sonora.offlineplayer.ui.components.AlbumArtwork
import com.sonora.offlineplayer.ui.components.SongRowItem
import com.sonora.offlineplayer.ui.components.formatDuration
import com.sonora.offlineplayer.ui.theme.LocalSonoraColors

private sealed interface LibraryDrillDown {
    data class Folder(val path: String) : LibraryDrillDown
    data class Album(val albumId: Long, val title: String) : LibraryDrillDown
    data class Artist(val name: String) : LibraryDrillDown
}

@Composable
fun LibraryScreen(
    sortedSongs: List<Song>,
    recentlyAddedSongs: List<Song>,
    folders: List<FolderGroup>,
    albums: List<AlbumGroup>,
    artists: List<ArtistGroup>,
    currentSortOption: SortOption,
    currentSongId: Long?,
    isPlaying: Boolean,
    isScanning: Boolean,
    albumArtLoader: AlbumArtLoader,
    onSelectSortOption: (SortOption) -> Unit,
    onRescan: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: (List<Song>, String) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onEditTags: (Song) -> Unit,
    onShowDetails: (Song) -> Unit,
    onToggleCustomOrder: (() -> Unit)? = null,
    onEditOrderNumber: ((Song) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalSonoraColors.current
    var selectedCategory by remember { mutableStateOf(LibraryCategory.ALL_SONGS) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var drillDown by remember { mutableStateOf<LibraryDrillDown?>(null) }

    BackHandler(enabled = drillDown != null) {
        drillDown = null
    }

    val activeDrillDown = drillDown
    if (activeDrillDown != null) {
        val (title, subtitle, songs, sourceLabel) = when (activeDrillDown) {
            is LibraryDrillDown.Folder -> {
                val group = folders.firstOrNull { it.path == activeDrillDown.path }
                Quad(
                    group?.name ?: "Folder",
                    "${group?.songCount ?: 0} tracks • ${activeDrillDown.path}",
                    group?.songs.orEmpty(),
                    "Folder: ${group?.name ?: "Music"}"
                )
            }
            is LibraryDrillDown.Album -> {
                val group = albums.firstOrNull {
                    if (activeDrillDown.albumId > 0L) it.albumId == activeDrillDown.albumId
                    else it.title == activeDrillDown.title
                }
                Quad(
                    group?.title ?: activeDrillDown.title,
                    "${group?.artist ?: ""} • ${group?.songCount ?: 0} tracks",
                    group?.songs.orEmpty(),
                    "Album: ${group?.title ?: activeDrillDown.title}"
                )
            }
            is LibraryDrillDown.Artist -> {
                val group = artists.firstOrNull { it.name == activeDrillDown.name }
                Quad(
                    group?.name ?: activeDrillDown.name,
                    "${group?.albumCount ?: 0} albums • ${group?.songCount ?: 0} tracks",
                    group?.songs.orEmpty(),
                    "Artist: ${group?.name ?: activeDrillDown.name}"
                )
            }
        }

        Column(modifier = modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { drillDown = null }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = extraColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            PlayAndShuffleBar(
                enabled = songs.isNotEmpty(),
                onPlayAll = { onPlaySongs(songs, 0, sourceLabel) },
                onShuffleAll = { onShuffleSongs(songs, sourceLabel) }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 140.dp, top = 4.dp)
            ) {
                itemsIndexed(songs, key = { _, s -> s.id }) { index, song ->
                    SongRowItem(
                        song = song,
                        isCurrentSong = song.id == currentSongId,
                        isPlaying = isPlaying,
                        albumArtLoader = albumArtLoader,
                        onClick = { onPlaySongs(songs, index, sourceLabel) },
                        onToggleFavorite = { onToggleFavorite(song.id) },
                        onPlayNext = { onPlayNext(song) },
                        onAddToQueue = { onAddToQueue(song) },
                        onAddToPlaylist = { onAddToPlaylist(song) },
                        onEditTags = { onEditTags(song) },
                        onShowDetails = { onShowDetails(song) }
                    )
                }
            }
        }
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Sonora",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${sortedSongs.size} offline tracks",
                    style = MaterialTheme.typography.bodyMedium,
                    color = extraColors.textSecondary
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isScanning) {
                    CircularProgressIndicator(
                        color = extraColors.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(20.dp)
                    )
                } else {
                    IconButton(onClick = onRescan) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Rescan Local Storage",
                            tint = extraColors.textSecondary
                        )
                    }
                }

                if (onToggleCustomOrder != null) {
                    val isCustomActive = currentSortOption == SortOption.CUSTOM_ORDER
                    IconButton(onClick = onToggleCustomOrder) {
                        Icon(
                            imageVector = Icons.Rounded.FormatListNumbered,
                            contentDescription = "Custom Order",
                            tint = if (isCustomActive) extraColors.accent else extraColors.textSecondary
                        )
                    }
                }

                Box {
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sort Songs",
                            tint = extraColors.accent
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        SortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        fontWeight = if (option == currentSortOption) FontWeight.Bold else FontWeight.Normal,
                                        color = if (option == currentSortOption) extraColors.accent else MaterialTheme.colorScheme.onBackground
                                    )
                                },
                                onClick = {
                                    sortMenuExpanded = false
                                    onSelectSortOption(option)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Category Chips: All Songs, Folders, Albums, Artists, Recently Added
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LibraryCategory.entries.forEach { category ->
                val selected = selectedCategory == category
                FilterChip(
                    selected = selected,
                    onClick = { selectedCategory = category },
                    label = { Text(category.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = extraColors.accent.copy(alpha = 0.20f),
                        selectedLabelColor = extraColors.accent
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        when (selectedCategory) {
            LibraryCategory.ALL_SONGS -> {
                if (sortedSongs.isEmpty()) {
                    EmptyLibraryPlaceholder(isScanning = isScanning, onRescan = onRescan)
                } else {
                    PlayAndShuffleBar(
                        enabled = true,
                        onPlayAll = { onPlaySongs(sortedSongs, 0, "All Songs") },
                        onShuffleAll = { onShuffleSongs(sortedSongs, "All Songs") }
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 140.dp)
                    ) {
                        itemsIndexed(sortedSongs, key = { _, song -> song.id }) { index, song ->
                            SongRowItem(
                                song = song,
                                isCurrentSong = song.id == currentSongId,
                                isPlaying = isPlaying,
                                albumArtLoader = albumArtLoader,
                                onClick = { onPlaySongs(sortedSongs, index, "All Songs") },
                                onToggleFavorite = { onToggleFavorite(song.id) },
                                onPlayNext = { onPlayNext(song) },
                                onAddToQueue = { onAddToQueue(song) },
                                onAddToPlaylist = { onAddToPlaylist(song) },
                                onEditTags = { onEditTags(song) },
                                onShowDetails = { onShowDetails(song) },
                                onEditOrderNumber = onEditOrderNumber
                            )
                        }
                    }
                }
            }

            LibraryCategory.RECENTLY_ADDED -> {
                if (recentlyAddedSongs.isEmpty()) {
                    EmptyLibraryPlaceholder(isScanning = isScanning, onRescan = onRescan)
                } else {
                    PlayAndShuffleBar(
                        enabled = true,
                        onPlayAll = { onPlaySongs(recentlyAddedSongs, 0, "Recently Added") },
                        onShuffleAll = { onShuffleSongs(recentlyAddedSongs, "Recently Added") }
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 140.dp)
                    ) {
                        itemsIndexed(recentlyAddedSongs, key = { _, song -> song.id }) { index, song ->
                            SongRowItem(
                                song = song,
                                isCurrentSong = song.id == currentSongId,
                                isPlaying = isPlaying,
                                albumArtLoader = albumArtLoader,
                                onClick = { onPlaySongs(recentlyAddedSongs, index, "Recently Added") },
                                onToggleFavorite = { onToggleFavorite(song.id) },
                                onPlayNext = { onPlayNext(song) },
                                onAddToQueue = { onAddToQueue(song) },
                                onAddToPlaylist = { onAddToPlaylist(song) },
                                onEditTags = { onEditTags(song) },
                                onShowDetails = { onShowDetails(song) },
                                onEditOrderNumber = onEditOrderNumber
                            )
                        }
                    }
                }
            }

            LibraryCategory.FOLDERS -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp).let {
                        PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 140.dp)
                    },
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(folders, key = { it.path }) { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(extraColors.cardBackground)
                                .clickable { drillDown = LibraryDrillDown.Folder(folder.path) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(extraColors.accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = extraColors.accent
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${folder.songCount} tracks • ${formatDuration(folder.totalDurationMs)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = extraColors.textSecondary
                                )
                                Text(
                                    text = folder.path,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extraColors.textSecondary.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            LibraryCategory.ALBUMS -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 140.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(albums, key = { "${it.albumId}_${it.title}" }) { album ->
                        val previewSong = album.songs.firstOrNull()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(extraColors.cardBackground)
                                .clickable { drillDown = LibraryDrillDown.Album(album.albumId, album.title) }
                                .padding(10.dp)
                        ) {
                            AlbumArtwork(
                                contentUri = previewSong?.contentUri,
                                albumArtUri = album.artUri,
                                title = album.title,
                                albumArtLoader = albumArtLoader,
                                shape = RoundedCornerShape(12.dp),
                                targetSizePx = 320,
                                iconSize = 42.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = album.title,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${album.artist} • ${album.songCount}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = extraColors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            LibraryCategory.ARTISTS -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(artists, key = { it.name }) { artist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(extraColors.cardBackground)
                                .clickable { drillDown = LibraryDrillDown.Artist(artist.name) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(extraColors.elevatedBackground),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = extraColors.accent
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${artist.albumCount} albums • ${artist.songCount} tracks",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = extraColors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlayAndShuffleBar(
    enabled: Boolean,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalSonoraColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onPlayAll,
            enabled = enabled,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = extraColors.accent,
                contentColor = extraColors.onAccent
            ),
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Play All", fontWeight = FontWeight.Bold)
        }

        OutlinedButton(
            onClick = onShuffleAll,
            enabled = enabled,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = extraColors.accent, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Shuffle", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun EmptyLibraryPlaceholder(
    isScanning: Boolean,
    onRescan: () -> Unit
) {
    val extraColors = LocalSonoraColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Album,
            contentDescription = null,
            tint = extraColors.textSecondary.copy(alpha = 0.6f),
            modifier = Modifier.size(56.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (isScanning) "Scanning local storage..." else "No audio tracks found",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Supported formats: MP3, WAV, FLAC, M4A, AAC. Short clips under 30s are hidden when filter is enabled.",
            style = MaterialTheme.typography.bodyMedium,
            color = extraColors.textSecondary
        )
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedButton(onClick = onRescan) {
            Text("Scan Again", color = extraColors.accent)
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
