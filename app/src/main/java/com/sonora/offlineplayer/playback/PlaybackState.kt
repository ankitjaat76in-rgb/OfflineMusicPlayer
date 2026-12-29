package com.sonora.offlineplayer.playback

import com.sonora.offlineplayer.core.model.EqualizerState
import com.sonora.offlineplayer.core.model.RepeatMode
import com.sonora.offlineplayer.core.model.Song

data class AbLoopState(
    val pointAMs: Long? = null,
    val pointBMs: Long? = null
) {
    val isActive: Boolean
        get() = pointAMs != null && pointBMs != null && pointBMs > pointAMs

    val isWaitingForB: Boolean
        get() = pointAMs != null && pointBMs == null
}

enum class SleepTimerMode {
    OFF,
    COUNTDOWN,
    END_OF_TRACK
}

data class SleepTimerState(
    val mode: SleepTimerMode = SleepTimerMode.OFF,
    val remainingMs: Long = 0L,
    val totalMinutes: Int = 0
) {
    val isActive: Boolean
        get() = mode != SleepTimerMode.OFF
}

data class PlaybackState(
    val currentSong: Song? = null,
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val abLoopState: AbLoopState = AbLoopState(),
    val sleepTimerState: SleepTimerState = SleepTimerState(),
    val equalizerState: EqualizerState = EqualizerState(),
    val playingSourceLabel: String = "Library"
)
