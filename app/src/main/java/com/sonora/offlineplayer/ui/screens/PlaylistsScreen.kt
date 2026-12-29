package com.sonora.offlineplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sonora.offlineplayer.core.artwork.AlbumArtLoader
import com.sonora.offlineplayer.core.model.PlaylistDetail
import com.sonora.offlineplayer.core.model.PlaylistSummary
import com.sonora.offlineplayer.core.model.Song
import com.sonora.offlineplayer.ui.components.CreateOrRenamePlaylistDialog
import com.sonora.offlineplayer.ui.components.DeletePlaylistConfirmDialog
import com.sonora.offlineplayer.ui.components.SongRowItem
import com.sonora.offlineplayer.ui.components.formatDuration
import com.sonora.offlineplayer.ui.theme.LocalSonoraColors
import kotlinx.coroutines.flow.Flow

private sealed interface PlaylistSelection {
    data object Favorites : PlaylistSelection
    data class Custom(val id: Long) : PlaylistSelection
}

@Composable
fun PlaylistsScreen(
    allSongs: List<Song>,
    favoriteSongs: List<Song>,
    playlists: List<PlaylistSummary>,
    currentSongId: Long?,
    isPlaying: Boolean,
    albumArtLoader: AlbumArtLoader,
    observePlaylistDetail: (Long) -> Flow<PlaylistDetail?>,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onAddSongsToPlaylist: (Long, List<Long>) -> Unit,
    onRemoveSongFromPlaylist: (Long, Long) -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: (List<Song>, String) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onEditTags: (Song) -> Unit,
    onShowDetails: (Song) -> Unit,
    onEditOrderNumber: ((Song) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalSonoraColors.current
    var selected by remember { mutableStateOf<PlaylistSelection?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<PlaylistSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<PlaylistSummary?>(null) }
    var showAddSongsPickerForId by remember { mutableStateOf<Long?>(null) }

    BackHandler(enabled = selected != null) {
        selected = null
    }

    val currentSelection = selected
    if (currentSelection != null) {
        when (currentSelection) {
            PlaylistSelection.Favorites -> {
                Column(modifier = modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { selected = null }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Favorites", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "${favoriteSongs.size} liked tracks",
                                style = MaterialTheme.typography.bodyMedium,
                                color = extraColors.textSecondary
                            )
                        }
                    }

                    PlayAndShuffleBar(
                        enabled = favoriteSongs.isNotEmpty(),
                        onPlayAll = { onPlaySongs(favoriteSongs, 0, "Favorites") },
                        onShuffleAll = { onShuffleSongs(favoriteSongs, "Favorites") }
                    )

                    if (favoriteSongs.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Tap the heart icon on any song to save it here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = extraColors.textSecondary
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 140.dp)
                        ) {
                            itemsIndexed(favoriteSongs, key = { _, s -> s.id }) { index, song ->
                                SongRowItem(
                                    song = song,
                                    isCurrentSong = song.id == currentSongId,
                                    isPlaying = isPlaying,
                                    albumArtLoader = albumArtLoader,
                                    onClick = { onPlaySongs(favoriteSongs, index, "Favorites") },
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
            }

            is PlaylistSelection.Custom -> {
                val detail by observePlaylistDetail(currentSelection.id).collectAsState(initial = null)
                val playlistSongs = detail?.songs.orEmpty()
                val title = detail?.name ?: "Playlist"

                Column(modifier = modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { selected = null }) {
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
                                text = "${playlistSongs.size} tracks",
                                style = MaterialTheme.typography.bodyMedium,
                                color = extraColors.textSecondary
                            )
                        }
                        TextButton(onClick = { showAddSongsPickerForId = currentSelection.id }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = extraColors.accent)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Tracks", color = extraColors.accent)
                        }
                    }

                    PlayAndShuffleBar(
                        enabled = playlistSongs.isNotEmpty(),
                        onPlayAll = { onPlaySongs(playlistSongs, 0, "Playlist: $title") },
                        onShuffleAll = { onShuffleSongs(playlistSongs, "Playlist: $title") }
                    )

                    if (playlistSongs.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            TextButton(onClick = { showAddSongsPickerForId = currentSelection.id }) {
                                Text("Add local songs to this playlist", color = extraColors.accent)
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 140.dp)
                        ) {
                            itemsIndexed(playlistSongs, key = { _, s -> s.id }) { index, song ->
                                SongRowItem(
                                    song = song,
                                    isCurrentSong = song.id == currentSongId,
                                    isPlaying = isPlaying,
                                    albumArtLoader = albumArtLoader,
                                    onClick = { onPlaySongs(playlistSongs, index, "Playlist: $title") },
                                    onToggleFavorite = { onToggleFavorite(song.id) },
                                    onPlayNext = { onPlayNext(song) },
                                    onAddToQueue = { onAddToQueue(song) },
                                    onAddToPlaylist = { onAddToPlaylist(song) },
                                    onEditTags = { onEditTags(song) },
                                    onShowDetails = { onShowDetails(song) },
                                    onRemoveFromPlaylist = {
                                        onRemoveSongFromPlaylist(currentSelection.id, song.id)
                                    },
                                    onEditOrderNumber = onEditOrderNumber
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Playlists", style = MaterialTheme.typography.headlineMedium)
                Button(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extraColors.accent,
                        contentColor = extraColors.onAccent
                    )
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New", fontWeight = FontWeight.Bold)
                }
            }

            // Favorites Hero Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                extraColors.accent.copy(alpha = 0.25f),
                                extraColors.cardBackground
                            )
                        )
                    )
                    .clickable { selected = PlaylistSelection.Favorites }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(extraColors.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = extraColors.onAccent,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Favorites",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${favoriteSongs.size} liked tracks",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extraColors.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "Your Playlists",
                style = MaterialTheme.typography.titleMedium,
                color = extraColors.textSecondary
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (playlists.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Create local playlists for workouts, chill vibes, or drives.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extraColors.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(playlists, key = { it.id }) { playlist ->
                        var menuOpen by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(extraColors.cardBackground)
                                .clickable { selected = PlaylistSelection.Custom(playlist.id) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(extraColors.elevatedBackground),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = extraColors.accent
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${playlist.songCount} tracks • ${formatDuration(playlist.totalDurationMs)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = extraColors.textSecondary
                                )
                            }
                            Box {
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "Playlist Options",
                                        tint = extraColors.textSecondary
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuOpen,
                                    onDismissRequest = { menuOpen = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Rename") },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                        onClick = {
                                            menuOpen = false
                                            renameTarget = playlist
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete") },
                                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                                        onClick = {
                                            menuOpen = false
                                            deleteTarget = playlist
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateOrRenamePlaylistDialog(
            title = "Create Playlist",
            confirmLabel = "Create",
            onConfirm = onCreatePlaylist,
            onDismiss = { showCreateDialog = false }
        )
    }

    renameTarget?.let { target ->
        CreateOrRenamePlaylistDialog(
            title = "Rename Playlist",
            initialName = target.name,
            confirmLabel = "Save",
            onConfirm = { newName -> onRenamePlaylist(target.id, newName) },
            onDismiss = { renameTarget = null }
        )
    }

    deleteTarget?.let { target ->
        DeletePlaylistConfirmDialog(
            playlistName = target.name,
            onConfirmDelete = {
                onDeletePlaylist(target.id)
                if ((selected as? PlaylistSelection.Custom)?.id == target.id) {
                    selected = null
                }
            },
            onDismiss = { deleteTarget = null }
        )
    }

    showAddSongsPickerForId?.let { targetId ->
        MultiSongPickerSheet(
            songs = allSongs,
            onConfirmAdd = { ids -> onAddSongsToPlaylist(targetId, ids) },
            onDismiss = { showAddSongsPickerForId = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MultiSongPickerSheet(
    songs: List<Song>,
    onConfirmAdd: (List<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    val extraColors = LocalSonoraColors.current
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = extraColors.cardBackground,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Select Tracks", style = MaterialTheme.typography.titleLarge)
                Button(
                    enabled = selectedIds.isNotEmpty(),
                    onClick = {
                        onConfirmAdd(selectedIds.toList())
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extraColors.accent,
                        contentColor = extraColors.onAccent
                    )
                ) {
                    Text("Add (${selectedIds.size})")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn {
                items(songs, key = { it.id }) { song ->
                    val checked = song.id in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedIds = if (checked) selectedIds - song.id else selectedIds + song.id
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                selectedIds = if (checked) selectedIds - song.id else selectedIds + song.id
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = song.displayArtist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = extraColors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
