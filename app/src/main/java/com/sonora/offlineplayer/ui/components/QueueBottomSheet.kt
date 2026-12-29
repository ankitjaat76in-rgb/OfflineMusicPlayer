package com.sonora.offlineplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.sonora.offlineplayer.core.artwork.AlbumArtLoader
import com.sonora.offlineplayer.core.model.Song
import com.sonora.offlineplayer.ui.theme.LocalSonoraColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    queue: List<Song>,
    currentIndex: Int,
    isPlaying: Boolean,
    albumArtLoader: AlbumArtLoader,
    onDismiss: () -> Unit,
    onJumpToIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onClearUpcoming: () -> Unit,
    onApplyCustomOrder: (() -> Unit)? = null
) {
    val extraColors = LocalSonoraColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hasCustomOrderedTracks = remember(queue) { queue.any { (it.customOrderNumber ?: 0) > 0 } }

    var draggedIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var itemHeightPx by remember { mutableFloatStateOf(160f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = extraColors.cardBackground,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Up Next Queue",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${queue.size} tracks • Drag handle to reorder",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extraColors.textSecondary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onApplyCustomOrder != null && hasCustomOrderedTracks) {
                        TextButton(onClick = onApplyCustomOrder) {
                            Text("Apply Order", color = extraColors.accent)
                        }
                    }
                    if (queue.size > currentIndex + 1 && currentIndex >= 0) {
                        TextButton(onClick = onClearUpcoming) {
                            Text("Clear", color = extraColors.accent)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (queue.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Your queue is empty",
                        style = MaterialTheme.typography.bodyLarge,
                        color = extraColors.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(
                        items = queue,
                        key = { idx, song -> "${song.id}_$idx" }
                    ) { index, song ->
                        val isCurrent = index == currentIndex
                        val isBeingDragged = index == draggedIndex

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { size ->
                                    if (size.height > 0) itemHeightPx = size.height.toFloat()
                                }
                                .zIndex(if (isBeingDragged) 2f else 0f)
                                .graphicsLayer {
                                    translationY = if (isBeingDragged) dragOffsetY else 0f
                                    scaleX = if (isBeingDragged) 1.02f else 1f
                                    scaleY = if (isBeingDragged) 1.02f else 1f
                                }
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        isBeingDragged -> extraColors.elevatedBackground
                                        isCurrent -> extraColors.accent.copy(alpha = 0.14f)
                                        else -> Color.Transparent
                                    }
                                )
                                .clickable { onJumpToIndex(index) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DragHandle,
                                contentDescription = "Drag to reorder",
                                tint = if (isBeingDragged) extraColors.accent else extraColors.textSecondary,
                                modifier = Modifier
                                    .size(32.dp)
                                    .padding(4.dp)
                                    .pointerInput(index, queue.size) {
                                        detectVerticalDragGestures(
                                            onDragStart = {
                                                draggedIndex = index
                                                dragOffsetY = 0f
                                            },
                                            onDragEnd = {
                                                draggedIndex = -1
                                                dragOffsetY = 0f
                                            },
                                            onDragCancel = {
                                                draggedIndex = -1
                                                dragOffsetY = 0f
                                            },
                                            onVerticalDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetY += dragAmount
                                                val step = (itemHeightPx * 0.72f).coerceAtLeast(48f)
                                                val currentDragIdx = draggedIndex
                                                if (currentDragIdx >= 0) {
                                                    if (dragOffsetY > step && currentDragIdx < queue.lastIndex) {
                                                        onMoveItem(currentDragIdx, currentDragIdx + 1)
                                                        draggedIndex = currentDragIdx + 1
                                                        dragOffsetY -= step
                                                    } else if (dragOffsetY < -step && currentDragIdx > 0) {
                                                        onMoveItem(currentDragIdx, currentDragIdx - 1)
                                                        draggedIndex = currentDragIdx - 1
                                                        dragOffsetY += step
                                                    }
                                                }
                                            }
                                        )
                                    }
                            )

                            Spacer(modifier = Modifier.width(6.dp))

                            AlbumArtwork(
                                contentUri = song.contentUri,
                                albumArtUri = song.albumArtUri,
                                title = song.title,
                                albumArtLoader = albumArtLoader,
                                shape = RoundedCornerShape(8.dp),
                                targetSizePx = 144,
                                modifier = Modifier.size(42.dp)
                            )

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isCurrent) extraColors.accent else MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        val num = song.customOrderNumber?.takeIf { it > 0 }
                                        if (num != null) append("#$num • ")
                                        append(song.displayArtist)
                                        append(" • ")
                                        append(formatDuration(song.durationMs))
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = extraColors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (isCurrent) {
                                AnimatedPlayingBars(
                                    isPlaying = isPlaying,
                                    barColor = extraColors.accent,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            } else {
                                IconButton(
                                    onClick = { onRemoveItem(index) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove from queue",
                                        tint = extraColors.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
