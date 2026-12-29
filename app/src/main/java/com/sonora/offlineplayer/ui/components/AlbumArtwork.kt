package com.sonora.offlineplayer.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sonora.offlineplayer.core.artwork.AlbumArtLoader
import kotlin.math.abs

@Composable
fun AlbumArtwork(
    contentUri: String?,
    albumArtUri: String?,
    title: String,
    albumArtLoader: AlbumArtLoader,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
    targetSizePx: Int = 256,
    iconSize: Dp = 24.dp
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = contentUri, key2 = albumArtUri) {
        value = if (!contentUri.isNullOrBlank()) {
            albumArtLoader.loadBitmap(contentUri, albumArtUri, targetSizePx)
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(fallbackGradient(title)),
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

private fun fallbackGradient(seed: String): Brush {
    val palettes = listOf(
        Color(0xFF1F2A44) to Color(0xFF121826),
        Color(0xFF28203E) to Color(0xFF151221),
        Color(0xFF1B332C) to Color(0xFF0F1B18),
        Color(0xFF38242B) to Color(0xFF191115),
        Color(0xFF1E3240) to Color(0xFF0E171E)
    )
    val idx = abs(seed.hashCode()) % palettes.size
    val (c1, c2) = palettes[idx]
    return Brush.linearGradient(listOf(c1, c2))
}
