package com.sonora.offlineplayer

import android.app.Application
import android.content.Context
import com.sonora.offlineplayer.core.artwork.AlbumArtLoader
import com.sonora.offlineplayer.core.audio.EqualizerManager
import com.sonora.offlineplayer.core.preferences.UserPreferencesRepository
import com.sonora.offlineplayer.data.local.db.SonoraDatabase
import com.sonora.offlineplayer.data.local.scanner.MediaStoreAudioScanner
import com.sonora.offlineplayer.data.repository.MusicRepository
import com.sonora.offlineplayer.playback.PlaybackController
import com.sonora.offlineplayer.playback.PlaybackEngineHolder

/**
 * Lightweight manual dependency container avoiding heavy DI reflection/startup overhead.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database by lazy { SonoraDatabase.getInstance(appContext) }
    val preferencesRepository by lazy { UserPreferencesRepository(appContext) }
    val scanner by lazy { MediaStoreAudioScanner(appContext) }
    val musicRepository by lazy {
        MusicRepository(
            context = appContext,
            scanner = scanner,
            dao = database.sonoraDao(),
            prefsRepo = preferencesRepository
        )
    }
    val albumArtLoader by lazy { AlbumArtLoader(appContext) }
    val equalizerManager by lazy { EqualizerManager() }
    val playbackEngineHolder by lazy { PlaybackEngineHolder() }
    val playbackController by lazy { PlaybackController(appContext, playbackEngineHolder) }
}

class SonoraApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
