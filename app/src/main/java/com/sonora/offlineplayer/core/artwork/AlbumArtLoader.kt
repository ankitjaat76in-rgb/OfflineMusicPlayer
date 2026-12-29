package com.sonora.offlineplayer.core.artwork

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class AlbumColorTheme(
    val accent: Color,
    val onAccent: Color,
    val ambientTop: Color,
    val ambientBottom: Color
) {
    companion object {
        val Default = AlbumColorTheme(
            accent = Color(0xFF34D399),
            onAccent = Color(0xFF041C12),
            ambientTop = Color(0xFF132620),
            ambientBottom = Color(0xFF0B0D12)
        )
    }
}

/**
 * Lightweight, memory-bounded album art loader & Palette extractor.
 * Avoids heavy network image-loading libraries so startup stays fast and RAM minimal.
 */
class AlbumArtLoader(context: Context) {

    private val contentResolver: ContentResolver = context.contentResolver

    // Bounded to 1/12th of available app memory (typically ~16-24 MB)
    private val bitmapCache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(
        ((Runtime.getRuntime().maxMemory() / 1024L) / 12L).toInt().coerceAtLeast(4 * 1024)
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    private val paletteCache = LruCache<String, AlbumColorTheme>(128)
    private val decodeMutex = Mutex()

    suspend fun loadBitmap(
        contentUri: String,
        albumArtUri: String?,
        targetSizePx: Int = 512
    ): Bitmap? {
        val cacheKey = "$contentUri#$targetSizePx"
        bitmapCache.get(cacheKey)?.let { return it }

        return withContext(Dispatchers.IO) {
            decodeMutex.withLock {
                bitmapCache.get(cacheKey)?.let { return@withLock it }

                val decoded = loadFromSystemOrEmbedded(
                    contentUri = contentUri,
                    albumArtUri = albumArtUri,
                    targetSizePx = targetSizePx
                )
                if (decoded != null) {
                    bitmapCache.put(cacheKey, decoded)
                }
                decoded
            }
        }
    }

    suspend fun extractColorTheme(
        contentUri: String,
        albumArtUri: String?
    ): AlbumColorTheme {
        paletteCache.get(contentUri)?.let { return it }
        val bitmap = loadBitmap(contentUri, albumArtUri, targetSizePx = 256) ?: return AlbumColorTheme.Default

        return withContext(Dispatchers.Default) {
            val palette = Palette.from(bitmap).maximumColorCount(16).generate()
            val candidateRgb = palette.vibrantSwatch?.rgb
                ?: palette.lightVibrantSwatch?.rgb
                ?: palette.mutedSwatch?.rgb
                ?: palette.dominantSwatch?.rgb

            val bgRgb = palette.darkMutedSwatch?.rgb
                ?: palette.darkVibrantSwatch?.rgb
                ?: candidateRgb

            val theme = if (candidateRgb != null) {
                val accentColor = normalizeAccentForDarkUi(candidateRgb)
                val ambientTopColor = normalizeAmbientTop(bgRgb ?: candidateRgb)
                val onAccent = if (accentColor.luminance() > 0.42f) Color(0xFF0A0D10) else Color.White
                AlbumColorTheme(
                    accent = accentColor,
                    onAccent = onAccent,
                    ambientTop = ambientTopColor,
                    ambientBottom = Color(0xFF090B0E)
                )
            } else {
                AlbumColorTheme.Default
            }

            paletteCache.put(contentUri, theme)
            theme
        }
    }

    /**
     * Produces compressed JPEG bytes suitable for Media3 notification / lock screen artwork.
     */
    suspend fun loadArtworkBytesForNotification(
        contentUri: String,
        albumArtUri: String?
    ): ByteArray? {
        val bitmap = loadBitmap(contentUri, albumArtUri, targetSizePx = 384) ?: return null
        return withContext(Dispatchers.Default) {
            runCatching {
                ByteArrayOutputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                    out.toByteArray()
                }
            }.getOrNull()
        }
    }

    fun clearCache() {
        bitmapCache.evictAll()
        paletteCache.evictAll()
    }

    private fun loadFromSystemOrEmbedded(
        contentUri: String,
        albumArtUri: String?,
        targetSizePx: Int
    ): Bitmap? {
        val songUri = runCatching { Uri.parse(contentUri) }.getOrNull() ?: return null

        // 1. Android 10+ ContentResolver.loadThumbnail (fast, respects scoped storage)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                return contentResolver.loadThumbnail(songUri, Size(targetSizePx, targetSizePx), null)
            }
        }

        // 2. Embedded artwork via MediaMetadataRetriever (accurate per-track cover art)
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(contentResolver.openFileDescriptor(songUri, "r")?.fileDescriptor)
                val embedded = retriever.embeddedPicture
                if (embedded != null && embedded.isNotEmpty()) {
                    return decodeSampledBytes(embedded, targetSizePx)
                }
            } finally {
                retriever.release()
            }
        }

        // 3. AlbumArt ContentUri fallback
        if (!albumArtUri.isNullOrBlank()) {
            runCatching {
                val artUri = Uri.parse(albumArtUri)
                contentResolver.openInputStream(artUri)?.use { stream ->
                    val bytes = stream.readBytes()
                    if (bytes.isNotEmpty()) {
                        return decodeSampledBytes(bytes, targetSizePx)
                    }
                }
            }
        }
        return null
    }

    private fun decodeSampledBytes(bytes: ByteArray, targetSizePx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > targetSizePx * 2 ||
            bounds.outHeight / sampleSize > targetSizePx * 2
        ) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun normalizeAccentForDarkUi(rgb: Int): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(rgb, hsl)
        // Ensure vibrant readability against dark/OLED backgrounds
        hsl[1] = hsl[1].coerceIn(0.40f, 0.85f)
        hsl[2] = hsl[2].coerceIn(0.55f, 0.72f)
        return Color(ColorUtils.HSLToColor(hsl))
    }

    private fun normalizeAmbientTop(rgb: Int): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(rgb, hsl)
        hsl[1] = hsl[1].coerceAtMost(0.55f)
        hsl[2] = hsl[2].coerceIn(0.14f, 0.24f)
        return Color(ColorUtils.HSLToColor(hsl))
    }
}
