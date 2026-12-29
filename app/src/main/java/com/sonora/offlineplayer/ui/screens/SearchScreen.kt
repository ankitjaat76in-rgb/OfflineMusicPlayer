package com.sonora.offlineplayer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sonora.offlineplayer.core.artwork.AlbumArtLoader
import com.sonora.offlineplayer.core.model.Song
import com.sonora.offlineplayer.ui.components.SongRowItem
import com.sonora.offlineplayer.ui.theme.LocalSonoraColors

@Composable
fun SearchScreen(
    query: String,
    results: List<Song>,
    totalSongCount: Int,
    currentSongId: Long?,
    isPlaying: Boolean,
    albumArtLoader: AlbumArtLoader,
    onQueryChange: (String) -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 10.dp)
    ) {
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search song titles, artists, or folders...") },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = extraColors.accent)
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = extraColors.cardBackground,
                unfocusedContainerColor = extraColors.cardBackground,
                focusedBorderColor = extraColors.accent,
                unfocusedBorderColor = extraColors.subtleBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        when {
            query.isBlank() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = extraColors.textSecondary.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Instant offline search across $totalSongCount tracks",
                            style = MaterialTheme.typography.bodyLarge,
                            color = extraColors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Matches song titles, artist names, and local folder paths",
                            style = MaterialTheme.typography.bodyMedium,
                            color = extraColors.textSecondary.copy(alpha = 0.75f)
                        )
                    }
                }
            }

            results.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No offline tracks matching \"$query\"",
                        style = MaterialTheme.typography.bodyLarge,
                        color = extraColors.textSecondary
                    )
                }
            }

            else -> {
                Text(
                    text = "${results.size} matching tracks",
                    style = MaterialTheme.typography.labelMedium,
                    color = extraColors.textSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(results, key = { _, song -> song.id }) { index, song ->
                        SongRowItem(
                            song = song,
                            isCurrentSong = song.id == currentSongId,
                            isPlaying = isPlaying,
                            albumArtLoader = albumArtLoader,
                            onClick = { onPlaySongs(results, index, "Search: $query") },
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
}
