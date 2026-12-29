package com.sonora.offlineplayer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.offlineplayer.core.audio.LyricsParser
import com.sonora.offlineplayer.core.model.LyricsResult
import com.sonora.offlineplayer.ui.theme.LocalSonoraColors

@Composable
fun LyricsView(
    lyricsResult: LyricsResult,
    isLoading: Boolean,
    positionMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalSonoraColors.current
    val listState = rememberLazyListState()

    val activeIndex = remember(lyricsResult, positionMs) {
        if (lyricsResult.isSynced) {
            LyricsParser.findActiveLineIndex(lyricsResult.lines, positionMs)
        } else {
            -1
        }
    }

    LaunchedEffect(activeIndex, lyricsResult.isSynced) {
        if (lyricsResult.isSynced && activeIndex >= 0) {
            val targetIdx = (activeIndex - 2).coerceAtLeast(0)
            listState.animateScrollToItem(targetIdx)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .background(Color.Black.copy(alpha = 0.28f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            isLoading -> {
                CircularProgressIndicator(color = extraColors.accent)
            }
            lyricsResult.isEmpty -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = extraColors.textSecondary.copy(alpha = 0.6f),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No Local Lyrics Found",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Place a matching .lrc file in the same folder or embed USLT / LYRICS tags in your audio file.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extraColors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
            else -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    lyricsResult.sourceLabel?.let { label ->
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .clip(RoundedCornerShape(20.dp))
                                .background(extraColors.elevatedBackground.copy(alpha = 0.8f))
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (lyricsResult.isSynced) "Synced • $label" else "Lyrics • $label",
                                style = MaterialTheme.typography.labelSmall,
                                color = extraColors.accent
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(lyricsResult.lines) { index, line ->
                            val isActive = lyricsResult.isSynced && index == activeIndex
                            val isPast = lyricsResult.isSynced && activeIndex >= 0 && index < activeIndex

                            val textColor by animateColorAsState(
                                targetValue = when {
                                    isActive -> Color.White
                                    !lyricsResult.isSynced -> Color.White.copy(alpha = 0.90f)
                                    isPast -> Color.White.copy(alpha = 0.42f)
                                    else -> Color.White.copy(alpha = 0.55f)
                                },
                                animationSpec = tween(250),
                                label = "lyricColor"
                            )
                            val fontSizeSp by animateFloatAsState(
                                targetValue = if (isActive) 21f else 17f,
                                animationSpec = tween(250),
                                label = "lyricSize"
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isActive) extraColors.accent.copy(alpha = 0.16f)
                                        else Color.Transparent
                                    )
                                    .then(
                                        if (line.timestampMs != null) {
                                            Modifier.clickable { onSeekTo(line.timestampMs) }
                                        } else Modifier
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = line.text,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp + 7f).sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    color = textColor,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
