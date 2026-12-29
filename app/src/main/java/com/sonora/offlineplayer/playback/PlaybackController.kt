package com.sonora.offlineplayer.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.sonora.offlineplayer.core.model.EqualizerPreset
import com.sonora.offlineplayer.core.model.RepeatMode
import com.sonora.offlineplayer.core.model.Song
import com.sonora.offlineplayer.playback.PlaybackCommands.toMediaItem
import kotlinx.coroutines.flow.StateFlow

/**
 * UI-facing playback facade communicating with PlaybackService via Media3 MediaController
 * and reading live service state from PlaybackEngineHolder.
 */
class PlaybackController(
    private val context: Context,
    private val engineHolder: PlaybackEngineHolder
) {
    val state: StateFlow<PlaybackState> = engineHolder.state

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    fun connect() {
        if (mediaController != null || controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    mediaController = future.get()
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    fun release() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    fun playQueue(
        songs: List<Song>,
        startIndex: Int = 0,
        sourceLabel: String = "Library"
    ) {
        if (songs.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, songs.lastIndex)
        engineHolder.updateSourceLabel(sourceLabel)

        withController { controller ->
            val mediaItems = songs.map { it.toMediaItem() }
            controller.setMediaItems(mediaItems, safeIdx, 0L)
            controller.prepare()
            controller.play()
        }
    }

    fun playNext(song: Song) {
        withController { controller ->
            if (controller.mediaItemCount == 0) {
                playQueue(listOf(song), 0, "Up Next")
            } else {
                val insertIdx = (controller.currentMediaItemIndex + 1)
                    .coerceIn(0, controller.mediaItemCount)
                controller.addMediaItem(insertIdx, song.toMediaItem())
            }
        }
    }

    fun addToQueue(song: Song) {
        withController { controller ->
            if (controller.mediaItemCount == 0) {
                playQueue(listOf(song), 0, "Queue")
            } else {
                controller.addMediaItem(song.toMediaItem())
            }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        withController { controller ->
            val count = controller.mediaItemCount
            if (fromIndex in 0 until count && toIndex in 0 until count && fromIndex != toIndex) {
                controller.moveMediaItem(fromIndex, toIndex)
            }
        }
    }

    fun removeQueueItem(index: Int) {
        withController { controller ->
            if (index in 0 until controller.mediaItemCount) {
                controller.removeMediaItem(index)
            }
        }
    }

    fun jumpToQueueIndex(index: Int) {
        withController { controller ->
            if (index in 0 until controller.mediaItemCount) {
                controller.seekToDefaultPosition(index)
                controller.play()
            }
        }
    }

    fun clearUpcomingQueue() {
        withController { controller ->
            val currentIdx = controller.currentMediaItemIndex
            if (currentIdx >= 0 && controller.mediaItemCount > currentIdx + 1) {
                controller.removeMediaItems(currentIdx + 1, controller.mediaItemCount)
            }
        }
    }

    /**
     * Reorders the active playback queue strictly by manual customOrderNumber
     * (unnumbered songs stay at the end in their original relative order).
     * Uses moveMediaItem in-place so active playback continues seamlessly.
     */
    fun applyCustomOrderToQueue(
        customOrderNumbers: Map<Long, Int>,
        fallbackSongs: List<Song> = emptyList(),
        onApplied: (reorderedCount: Int, isShuffleOn: Boolean) -> Unit = { _, _ -> }
    ) {
        withController { controller ->
            val count = controller.mediaItemCount
            if (count == 0) {
                if (fallbackSongs.isNotEmpty()) {
                    val ordered = fallbackSongs
                        .filter { (customOrderNumbers[it.id] ?: 0) > 0 }
                        .sortedBy { customOrderNumbers[it.id] } +
                        fallbackSongs.filter { (customOrderNumbers[it.id] ?: 0) <= 0 }
                    controller.setMediaItems(ordered.map { it.toMediaItem() }, 0, 0L)
                    controller.prepare()
                    engineHolder.updateSourceLabel("Custom Order")
                    onApplied(ordered.size, controller.shuffleModeEnabled)
                } else {
                    onApplied(0, controller.shuffleModeEnabled)
                }
                return@withController
            }

            // Build target sequence preserving original relative order for unnumbered tracks
            val indexedItems = (0 until count).map { idx ->
                val mediaId = controller.getMediaItemAt(idx).mediaId.toLongOrNull()
                idx to mediaId
            }
            val desiredIds = (
                indexedItems
                    .filter { (_, id) -> id != null && (customOrderNumbers[id] ?: 0) > 0 }
                    .sortedBy { (_, id) -> customOrderNumbers[id] ?: Int.MAX_VALUE } +
                    indexedItems.filter { (_, id) -> id == null || (customOrderNumbers[id] ?: 0) <= 0 }
                ).map { it.second }

            val workingIds = indexedItems.map { it.second }.toMutableList()
            for (targetIdx in desiredIds.indices) {
                val targetId = desiredIds[targetIdx]
                var currentIdx = -1
                for (searchIdx in targetIdx until workingIds.size) {
                    if (workingIds[searchIdx] == targetId) {
                        currentIdx = searchIdx
                        break
                    }
                }
                if (currentIdx > targetIdx) {
                    controller.moveMediaItem(currentIdx, targetIdx)
                    val moved = workingIds.removeAt(currentIdx)
                    workingIds.add(targetIdx, moved)
                }
            }
            onApplied(count, controller.shuffleModeEnabled)
        }
    }

    fun togglePlayPause() {
        withController { controller ->
            if (controller.isPlaying) {
                controller.pause()
            } else {
                if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
                    controller.prepare()
                }
                controller.play()
            }
        }
    }

    fun skipToNext() {
        withController { controller ->
            if (controller.hasNextMediaItem()) {
                controller.seekToNextMediaItem()
                controller.play()
            }
        }
    }

    fun skipToPrevious() {
        withController { controller ->
            if (controller.currentPosition > 3_500L) {
                controller.seekTo(0L)
            } else if (controller.hasPreviousMediaItem()) {
                controller.seekToPreviousMediaItem()
                controller.play()
            } else {
                controller.seekTo(0L)
            }
        }
    }

    fun seekTo(positionMs: Long) {
        withController { controller ->
            val clamped = positionMs.coerceAtLeast(0L)
            controller.seekTo(clamped)
            engineHolder.updatePosition(clamped)
        }
    }

    fun toggleShuffle() {
        withController { controller ->
            controller.shuffleModeEnabled = !controller.shuffleModeEnabled
        }
    }

    fun cycleRepeatMode() {
        withController { controller ->
            controller.repeatMode = when (controller.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    fun setRepeatMode(mode: RepeatMode) {
        withController { controller ->
            controller.repeatMode = when (mode) {
                RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                RepeatMode.ONE -> Player.REPEAT_MODE_ONE
                RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        withController { controller ->
            controller.setPlaybackParameters(PlaybackParameters(clamped))
        }
    }

    fun toggleAbLoopStep() {
        sendCustomCommand(PlaybackCommands.ACTION_TOGGLE_AB_LOOP)
    }

    fun clearAbLoop() {
        sendCustomCommand(PlaybackCommands.ACTION_CLEAR_AB_LOOP)
    }

    fun startSleepTimer(minutes: Int) {
        sendCustomCommand(
            PlaybackCommands.ACTION_START_SLEEP_TIMER,
            Bundle().apply { putInt(PlaybackCommands.EXTRA_MINUTES, minutes) }
        )
    }

    fun startSleepTimerEndOfTrack() {
        sendCustomCommand(PlaybackCommands.ACTION_START_SLEEP_END_OF_TRACK)
    }

    fun cancelSleepTimer() {
        sendCustomCommand(PlaybackCommands.ACTION_CANCEL_SLEEP_TIMER)
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        sendCustomCommand(
            PlaybackCommands.ACTION_SET_EQ_ENABLED,
            Bundle().apply { putBoolean(PlaybackCommands.EXTRA_EQ_ENABLED, enabled) }
        )
    }

    fun setEqualizerPreset(preset: EqualizerPreset) {
        sendCustomCommand(
            PlaybackCommands.ACTION_SET_EQ_PRESET,
            Bundle().apply { putString(PlaybackCommands.EXTRA_EQ_PRESET, preset.name) }
        )
    }

    fun setEqualizerBand(bandIndex: Int, levelMb: Int) {
        sendCustomCommand(
            PlaybackCommands.ACTION_SET_EQ_BAND,
            Bundle().apply {
                putInt(PlaybackCommands.EXTRA_EQ_BAND_INDEX, bandIndex)
                putInt(PlaybackCommands.EXTRA_EQ_BAND_LEVEL, levelMb)
            }
        )
    }

    fun closePlayer() {
        sendCustomCommand(PlaybackCommands.ACTION_CLOSE_PLAYER)
    }

    private fun sendCustomCommand(action: String, args: Bundle = Bundle.EMPTY) {
        withController { controller ->
            controller.sendCustomCommand(SessionCommand(action, Bundle.EMPTY), args)
        }
    }

    private inline fun withController(crossinline block: (MediaController) -> Unit) {
        val existing = mediaController
        if (existing != null) {
            block(existing)
            return
        }
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val ready = future.get()
                    mediaController = ready
                    block(ready)
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }
}
