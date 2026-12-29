package com.sonora.offlineplayer.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class HeadsetTapAction {
    SINGLE_PLAY_PAUSE,
    DOUBLE_NEXT,
    TRIPLE_PREVIOUS
}

/**
 * Multi-tap detector for Bluetooth/wired headset HOOK / PLAY_PAUSE buttons:
 * - 1 tap -> Toggle Play/Pause
 * - 2 taps -> Next Track
 * - 3 taps -> Previous Track
 */
class HeadsetTapHandler(
    private val scope: CoroutineScope,
    private val tapWindowMs: Long = 350L,
    private val onAction: (HeadsetTapAction) -> Unit
) {
    private var tapCount = 0
    private var pendingJob: Job? = null

    fun registerTap() {
        tapCount++
        pendingJob?.cancel()

        if (tapCount >= 3) {
            tapCount = 0
            onAction(HeadsetTapAction.TRIPLE_PREVIOUS)
            return
        }

        pendingJob = scope.launch {
            delay(tapWindowMs)
            val count = tapCount
            tapCount = 0
            when (count) {
                1 -> onAction(HeadsetTapAction.SINGLE_PLAY_PAUSE)
                2 -> onAction(HeadsetTapAction.DOUBLE_NEXT)
                else -> if (count >= 3) onAction(HeadsetTapAction.TRIPLE_PREVIOUS)
            }
        }
    }

    fun cancel() {
        pendingJob?.cancel()
        tapCount = 0
    }
}
