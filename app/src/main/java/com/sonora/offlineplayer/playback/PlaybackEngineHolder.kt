package com.sonora.offlineplayer.playback

import com.sonora.offlineplayer.core.model.EqualizerState
import com.sonora.offlineplayer.core.model.RepeatMode
import com.sonora.offlineplayer.core.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared in-process reactive playback state updated by PlaybackService and observed by UI.
 * Works alongside Media3 MediaController so service-managed features (A-B loop, Sleep Timer,
 * 5-band Equalizer, live position) survive Activity recreation while audio runs in background.
 */
class PlaybackEngineHolder {

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun updateState(transform: (PlaybackState) -> PlaybackState) {
        _state.update(transform)
    }

    fun updateTransport(
        currentSong: Song?,
        queue: List<Song>,
        currentIndex: Int,
        isPlaying: Boolean,
        durationMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode,
        playbackSpeed: Float
    ) {
        _state.update {
            it.copy(
                currentSong = currentSong,
                queue = queue,
                currentIndex = currentIndex,
                isPlaying = isPlaying,
                durationMs = durationMs.coerceAtLeast(currentSong?.durationMs ?: 0L),
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
                playbackSpeed = playbackSpeed
            )
        }
    }

    fun updatePosition(positionMs: Long, durationMs: Long? = null) {
        _state.update {
            it.copy(
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs?.coerceAtLeast(0L) ?: it.durationMs
            )
        }
    }

    fun updateAbLoop(abLoopState: AbLoopState) {
        _state.update { it.copy(abLoopState = abLoopState) }
    }

    fun updateSleepTimer(sleepTimerState: SleepTimerState) {
        _state.update { it.copy(sleepTimerState = sleepTimerState) }
    }

    fun updateEqualizer(equalizerState: EqualizerState) {
        _state.update { it.copy(equalizerState = equalizerState) }
    }

    fun updateSourceLabel(label: String) {
        _state.update { it.copy(playingSourceLabel = label) }
    }
}
