package com.sonora.offlineplayer.playback

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.sonora.offlineplayer.BuildConfig
import com.sonora.offlineplayer.core.model.Song

object PlaybackCommands {
    const val ACTION_CLOSE_PLAYER = "com.sonora.offlineplayer.ACTION_CLOSE_PLAYER"
    const val ACTION_TOGGLE_AB_LOOP = "com.sonora.offlineplayer.ACTION_TOGGLE_AB_LOOP"
    const val ACTION_CLEAR_AB_LOOP = "com.sonora.offlineplayer.ACTION_CLEAR_AB_LOOP"
    const val ACTION_SET_AB_POINTS = "com.sonora.offlineplayer.ACTION_SET_AB_POINTS"
    const val ACTION_START_SLEEP_TIMER = "com.sonora.offlineplayer.ACTION_START_SLEEP_TIMER"
    const val ACTION_START_SLEEP_END_OF_TRACK = "com.sonora.offlineplayer.ACTION_START_SLEEP_END_OF_TRACK"
    const val ACTION_CANCEL_SLEEP_TIMER = "com.sonora.offlineplayer.ACTION_CANCEL_SLEEP_TIMER"
    const val ACTION_SET_EQ_ENABLED = "com.sonora.offlineplayer.ACTION_SET_EQ_ENABLED"
    const val ACTION_SET_EQ_PRESET = "com.sonora.offlineplayer.ACTION_SET_EQ_PRESET"
    const val ACTION_SET_EQ_BAND = "com.sonora.offlineplayer.ACTION_SET_EQ_BAND"

    const val EXTRA_MINUTES = "extra_minutes"
    const val EXTRA_EQ_ENABLED = "extra_eq_enabled"
    const val EXTRA_EQ_PRESET = "extra_eq_preset"
    const val EXTRA_EQ_BAND_INDEX = "extra_eq_band_index"
    const val EXTRA_EQ_BAND_LEVEL = "extra_eq_band_level"
    const val EXTRA_POINT_A = "extra_point_a"
    const val EXTRA_POINT_B = "extra_point_b"

    fun Song.toMediaItem(): MediaItem {
        val extras = Bundle().apply {
            putLong("song_id", id)
            putLong("duration_ms", durationMs)
            putString("folder_name", folderName)
        }
        val providerArtUri = Uri.Builder()
            .scheme("content")
            .authority("${BuildConfig.APPLICATION_ID}.art")
            .appendPath(id.toString())
            .appendQueryParameter("songUri", contentUri)
            .appendQueryParameter("albumArt", albumArtUri.orEmpty())
            .build()

        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(displayArtist)
            .setAlbumTitle(displayAlbum)
            .setTrackNumber(if (trackNumber > 0) trackNumber else null)
            .setArtworkUri(providerArtUri)
            .setExtras(extras)
            .build()

        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(Uri.parse(contentUri))
            .setMediaMetadata(metadata)
            .build()
    }
}
