package com.sonora.offlineplayer.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.offlineplayer.core.artwork.AlbumArtLoader
import com.sonora.offlineplayer.core.model.LyricsResult
import com.sonora.offlineplayer.core.model.RepeatMode
import com.sonora.offlineplayer.core.model.Song
import com.sonora.offlineplayer.playback.PlaybackState
import com.sonora.offlineplayer.playback.SleepTimerMode
import com.sonora.offlineplayer.ui.theme.LocalSonoraColors
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NowPlayingSheet(
    playbackState: PlaybackState,
    lyricsResult: LyricsResult,
    isLyricsLoading: Boolean,
    albumArtLoader: AlbumArtLoader,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onToggleAbLoopStep: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenSpeedAndLoop: () -> Unit,
    onEditTags: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onShowDetails: (Song) -> Unit
) {
    val song = playbackState.currentSong ?: return
    val extraColors = LocalSonoraColors.current
    val scope = rememberCoroutineScope()

    var showLyrics by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    val dragOffsetY = remember { Animatable(0f) }

    // Seek bar state guarded during user scrub
    var isDraggingSeek by remember { mutableStateOf(false) }
    var dragSeekMs by remember { mutableFloatStateOf(0f) }

    val durationMs = playbackState.durationMs.coerceAtLeast(1L)
    val effectivePositionMs = if (isDraggingSeek) dragSeekMs.toLong() else playbackState.positionMs

    LaunchedEffect(song.id) {
        isDraggingSeek = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        extraColors.ambientTop,
                        extraColors.ambientBottom,
                        extraColors.ambientBottom
                    )
                )
            )
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (dragOffsetY.value > 220f) {
                                onCollapse()
                            } else {
                                dragOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                        }
                    },
                    onVerticalDrag = { _, dragAmount ->
                        val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                        scope.launch { dragOffsetY.snapTo(next) }
                    }
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse player",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "NOW PLAYING",
                        style = MaterialTheme.typography.labelSmall,
                        color = extraColors.textSecondary,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        text = playbackState.playingSourceLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showLyrics = !showLyrics }) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = "Toggle Lyrics",
                            tint = if (showLyrics) extraColors.accent else Color.White.copy(alpha = 0.85f)
                        )
                    }
                    IconButton(onClick = onOpenQueue) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "Up Next Queue",
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Centerpiece: Artwork or Synced Lyrics
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Crossfade(targetState = showLyrics, label = "artOrLyrics") { lyricsVisible ->
                    if (lyricsVisible) {
                        LyricsView(
                            lyricsResult = lyricsResult,
                            isLoading = isLyricsLoading,
                            positionMs = effectivePositionMs,
                            onSeekTo = onSeekTo,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 330.dp)
                                    .fillMaxWidth(0.88f)
                                    .aspectRatio(1f)
                                    .shadow(
                                        elevation = 24.dp,
                                        shape = RoundedCornerShape(24.dp),
                                        ambientColor = extraColors.accent.copy(alpha = 0.4f),
                                        spotColor = extraColors.accent.copy(alpha = 0.35f)
                                    )
                                    .clickable { showLyrics = true }
                            ) {
                                AlbumArtwork(
                                    contentUri = song.contentUri,
                                    albumArtUri = song.albumArtUri,
                                    title = song.title,
                                    albumArtLoader = albumArtLoader,
                                    shape = RoundedCornerShape(24.dp),
                                    targetSizePx = 768,
                                    iconSize = 84.dp,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "${song.formatLabel} • ${song.displayAlbum}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extraColors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Track Info + Heart + Overflow
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = song.displayArtist,
                        style = MaterialTheme.typography.bodyLarge,
                        color = extraColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = { onToggleFavorite(song.id) }) {
                    Icon(
                        imageVector = if (song.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (song.isFavorite) extraColors.accent else Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(26.dp)
                    )
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Track Options",
                            tint = Color.White.copy(alpha = 0.8f)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Add to Playlist") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onAddToPlaylist(song)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Edit Tags") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEditTags(song)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Track Details") },
                            leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onShowDetails(song)
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Seek bar with A-B Loop indicator markers
            Box(modifier = Modifier.fillMaxWidth()) {
                Slider(
                    value = effectivePositionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                    onValueChange = {
                        isDraggingSeek = true
                        dragSeekMs = it
                    },
                    onValueChangeFinished = {
                        isDraggingSeek = false
                        onSeekTo(dragSeekMs.toLong())
                    },
                    valueRange = 0f..durationMs.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = extraColors.accent,
                        activeTrackColor = extraColors.accent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                val pointA = playbackState.abLoopState.pointAMs
                val pointB = playbackState.abLoopState.pointBMs
                if (pointA != null) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 10.dp)
                    ) {
                        val fracA = (pointA.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        val xA = size.width * fracA
                        drawCircle(color = Color(0xFFFBBF24), radius = 4.dp.toPx(), center = Offset(xA, size.height / 2f))
                        if (pointB != null) {
                            val fracB = (pointB.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                            val xB = size.width * fracB
                            drawLine(
                                color = Color(0xFFFBBF24),
                                start = Offset(xA, size.height / 2f),
                                end = Offset(xB, size.height / 2f),
                                strokeWidth = 2.5.dp.toPx()
                            )
                            drawCircle(color = Color(0xFFFBBF24), radius = 4.dp.toPx(), center = Offset(xB, size.height / 2f))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDuration(effectivePositionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = extraColors.textSecondary
                )
                if (playbackState.abLoopState.isActive) {
                    Text(
                        text = "Loop ${formatDuration(playbackState.abLoopState.pointAMs!!)}–${formatDuration(playbackState.abLoopState.pointBMs!!)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFBBF24)
                    )
                }
                Text(
                    text = formatDuration(durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = extraColors.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Primary Transport Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (playbackState.shuffleEnabled) extraColors.accent else extraColors.textSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier.size(54.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(70.dp)
                        .clip(CircleShape)
                        .background(extraColors.accent)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                        tint = extraColors.onAccent,
                        modifier = Modifier.size(38.dp)
                    )
                }

                IconButton(
                    onClick = onNext,
                    modifier = Modifier.size(54.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }

                IconButton(onClick = onCycleRepeat) {
                    val repeatIcon = when (playbackState.repeatMode) {
                        RepeatMode.ONE -> Icons.Rounded.RepeatOne
                        else -> Icons.Rounded.Repeat
                    }
                    val repeatActive = playbackState.repeatMode != RepeatMode.OFF
                    Icon(
                        imageVector = repeatIcon,
                        contentDescription = "Repeat",
                        tint = if (repeatActive) extraColors.accent else extraColors.textSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Secondary Controls Strip: Speed, A-B Repeat, Equalizer, Sleep Timer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ControlPill(
                    icon = Icons.Rounded.Speed,
                    label = String.format(Locale.US, "%.2gx", playbackState.playbackSpeed),
                    active = kotlin.math.abs(playbackState.playbackSpeed - 1.0f) > 0.01f,
                    onClick = onOpenSpeedAndLoop,
                    modifier = Modifier.weight(1f)
                )

                val abLabel = when {
                    playbackState.abLoopState.isActive -> "A↔B"
                    playbackState.abLoopState.isWaitingForB -> "Set B"
                    else -> "A-B"
                }
                ControlPill(
                    icon = Icons.Rounded.Repeat,
                    label = abLabel,
                    active = playbackState.abLoopState.pointAMs != null,
                    onClick = onToggleAbLoopStep,
                    modifier = Modifier.weight(1f)
                )

                ControlPill(
                    icon = Icons.Rounded.GraphicEq,
                    label = if (playbackState.equalizerState.isEnabled) {
                        playbackState.equalizerState.preset.label
                    } else "EQ",
                    active = playbackState.equalizerState.isEnabled,
                    onClick = onOpenEqualizer,
                    modifier = Modifier.weight(1f)
                )

                val timerLabel = when (playbackState.sleepTimerState.mode) {
                    SleepTimerMode.COUNTDOWN -> formatDuration(playbackState.sleepTimerState.remainingMs)
                    SleepTimerMode.END_OF_TRACK -> "End"
                    SleepTimerMode.OFF -> "Timer"
                }
                ControlPill(
                    icon = Icons.Rounded.Bedtime,
                    label = timerLabel,
                    active = playbackState.sleepTimerState.isActive,
                    onClick = onOpenSleepTimer,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ControlPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalSonoraColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (active) extraColors.accent.copy(alpha = 0.20f)
                else Color.White.copy(alpha = 0.08f)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) extraColors.accent else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (active) extraColors.accent else Color.White.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
