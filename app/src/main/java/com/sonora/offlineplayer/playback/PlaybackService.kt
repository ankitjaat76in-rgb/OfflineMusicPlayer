package com.sonora.offlineplayer.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.sonora.offlineplayer.MainActivity
import com.sonora.offlineplayer.R
import com.sonora.offlineplayer.SonoraApp
import com.sonora.offlineplayer.core.model.EqualizerPreset
import com.sonora.offlineplayer.core.model.RepeatMode
import com.sonora.offlineplayer.core.model.Song
import com.sonora.offlineplayer.playback.PlaybackCommands.toMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground MediaSessionService delivering:
 * - Gapless offline playback via ExoPlayer
 * - Persistent Media Notification & Lock Screen controls (Prev, Play/Pause, Next, Seek Bar, Close)
 * - Automatic Audio Focus handling (incoming calls / transient focus loss + ducking)
 * - Automatic pause on Bluetooth/wired headphone disconnect (AUDIO_BECOMING_NOISY)
 * - Bluetooth headset single/double/triple tap detection
 * - Background A-B Repeat loop & Sleep Timer (countdown + End of current track)
 * - Built-in 5-band Equalizer bound to ExoPlayer's audioSessionId
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    companion object {
        const val NOTIFICATION_CHANNEL_ID = "sonora_playback_channel"
        const val NOTIFICATION_ID = 4102
        const val EXTRA_OPEN_NOW_PLAYING = "extra_open_now_playing"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var player: ExoPlayer
    private var mediaSession: MediaSession? = null

    private val appContainer by lazy { (application as SonoraApp).container }
    private val abLoopController = AbLoopController()
    private lateinit var headsetTapHandler: HeadsetTapHandler

    private var positionMonitorJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var sleepEndOfTrackArmed = false

    private var currentSongsById: Map<Long, Song> = emptyMap()
    private var trackedPlayCountSongId: Long? = null
    private var playCountRecordedForCurrent = false
    private var lastSnapshotSaveMs = 0L

    private val closeSessionCommand = SessionCommand(PlaybackCommands.ACTION_CLOSE_PLAYER, Bundle.EMPTY)

    override fun onCreate() {
        super.onCreate()
        createPlaybackNotificationChannel()

        headsetTapHandler = HeadsetTapHandler(serviceScope) { action ->
            when (action) {
                HeadsetTapAction.SINGLE_PLAY_PAUSE -> {
                    if (player.isPlaying) player.pause() else player.play()
                }
                HeadsetTapAction.DOUBLE_NEXT -> {
                    if (player.hasNextMediaItem()) {
                        player.seekToNextMediaItem()
                    }
                }
                HeadsetTapAction.TRIPLE_PREVIOUS -> {
                    if (player.currentPosition > 3_500L) {
                        player.seekTo(0L)
                    } else if (player.hasPreviousMediaItem()) {
                        player.seekToPreviousMediaItem()
                    } else {
                        player.seekTo(0L)
                    }
                }
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build().apply {
                pauseAtEndOfMediaItems = false
                addListener(playerListener)
            }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NOW_PLAYING, true)
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            100,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val closeButton = CommandButton.Builder(CommandButton.ICON_STOP)
            .setDisplayName(getString(R.string.action_close_player))
            .setCustomIconResId(R.drawable.ic_close)
            .setSessionCommand(closeSessionCommand)
            .setEnabled(true)
            .build()

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(sessionCallback)
            .setCustomLayout(ImmutableList.of(closeButton))
            .build()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(NOTIFICATION_CHANNEL_ID)
            .setChannelName(R.string.playback_channel_name)
            .setNotificationId(NOTIFICATION_ID)
            .build().apply {
                setSmallIcon(R.drawable.ic_music_note)
            }
        setMediaNotificationProvider(notificationProvider)

        observeSongsAndRestoreInitialState()
        startPositionAndLoopMonitor()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep playing if active; stop service cleanly if paused/stopped when user swipes away app
        if (!player.playWhenReady || player.mediaItemCount == 0) {
            saveQueueSnapshotAsync()
            stopSelf()
        }
    }

    override fun onDestroy() {
        saveQueueSnapshotNow()
        positionMonitorJob?.cancel()
        sleepTimerJob?.cancel()
        headsetTapHandler.cancel()
        appContainer.equalizerManager.release()
        mediaSession?.run {
            player.removeListener(playerListener)
            player.release()
            release()
            mediaSession = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun observeSongsAndRestoreInitialState() {
        serviceScope.launch {
            appContainer.musicRepository.songsFlow.collect { songs ->
                currentSongsById = songs.associateBy { it.id }
                syncTransportStateToHolder()
            }
        }

        serviceScope.launch {
            val prefs = appContainer.preferencesRepository.getPreferencesOnce()
            player.shuffleModeEnabled = prefs.shuffleEnabled
            player.repeatMode = prefs.repeatMode.toMedia3RepeatMode()
            player.setPlaybackParameters(PlaybackParameters(prefs.playbackSpeed))

            if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET && player.audioSessionId > 0) {
                appContainer.equalizerManager.attachToSession(
                    audioSessionId = player.audioSessionId,
                    enabled = prefs.equalizerEnabled,
                    preset = prefs.equalizerPreset,
                    customBandLevelsMb = prefs.equalizerCustomBandsMb
                )
                appContainer.playbackEngineHolder.updateEqualizer(appContainer.equalizerManager.state.value)
            }

            // Restore last local queue if player is currently empty
            if (player.mediaItemCount == 0) {
                val snapshot = appContainer.preferencesRepository.getSavedQueueSnapshot()
                if (snapshot.songIds.isNotEmpty()) {
                    val availableSongs = appContainer.musicRepository.songsFlow.first()
                    val byId = availableSongs.associateBy { it.id }
                    val restoredQueue = snapshot.songIds.mapNotNull { byId[it] }
                    if (restoredQueue.isNotEmpty()) {
                        val safeIdx = snapshot.currentIndex.coerceIn(0, restoredQueue.lastIndex)
                        player.setMediaItems(
                            restoredQueue.map { it.toMediaItem() },
                            safeIdx,
                            snapshot.positionMs.coerceAtLeast(0L)
                        )
                        player.prepare()
                        syncTransportStateToHolder()
                    }
                }
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                serviceScope.launch {
                    val prefs = appContainer.preferencesRepository.getPreferencesOnce()
                    appContainer.equalizerManager.attachToSession(
                        audioSessionId = audioSessionId,
                        enabled = prefs.equalizerEnabled,
                        preset = prefs.equalizerPreset,
                        customBandLevelsMb = prefs.equalizerCustomBandsMb
                    )
                    appContainer.playbackEngineHolder.updateEqualizer(appContainer.equalizerManager.state.value)
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // If End-of-Current-Track Sleep Timer was armed and track finished naturally, pause immediately
            if (sleepEndOfTrackArmed &&
                (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
            ) {
                sleepEndOfTrackArmed = false
                player.pause()
                player.seekTo(0L)
                appContainer.playbackEngineHolder.updateSleepTimer(SleepTimerState())
            }

            // Reset A-B loop & play-count tracker when switching tracks
            if (abLoopController.state.pointAMs != null || abLoopController.state.pointBMs != null) {
                appContainer.playbackEngineHolder.updateAbLoop(abLoopController.clear())
            }
            trackedPlayCountSongId = mediaItem?.mediaId?.toLongOrNull()
            playCountRecordedForCurrent = false
            syncTransportStateToHolder()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && sleepEndOfTrackArmed) {
                sleepEndOfTrackArmed = false
                player.pause()
                appContainer.playbackEngineHolder.updateSleepTimer(SleepTimerState())
            }
            syncTransportStateToHolder()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) {
                saveQueueSnapshotAsync()
            }
            syncTransportStateToHolder()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            serviceScope.launch {
                appContainer.preferencesRepository.setShuffleEnabled(shuffleModeEnabled)
            }
            syncTransportStateToHolder()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            serviceScope.launch {
                appContainer.preferencesRepository.setRepeatMode(repeatMode.toDomainRepeatMode())
            }
            syncTransportStateToHolder()
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            serviceScope.launch {
                appContainer.preferencesRepository.setPlaybackSpeed(playbackParameters.speed)
            }
            syncTransportStateToHolder()
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            syncTransportStateToHolder()
        }

        override fun onPlayerError(error: PlaybackException) {
            // Skip broken/unreadable local file smoothly if next track exists
            if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
                player.play()
            }
        }
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(closeSessionCommand)
                .add(SessionCommand(PlaybackCommands.ACTION_TOGGLE_AB_LOOP, Bundle.EMPTY))
                .add(SessionCommand(PlaybackCommands.ACTION_CLEAR_AB_LOOP, Bundle.EMPTY))
                .add(SessionCommand(PlaybackCommands.ACTION_SET_AB_POINTS, Bundle.EMPTY))
                .add(SessionCommand(PlaybackCommands.ACTION_START_SLEEP_TIMER, Bundle.EMPTY))
                .add(SessionCommand(PlaybackCommands.ACTION_START_SLEEP_END_OF_TRACK, Bundle.EMPTY))
                .add(SessionCommand(PlaybackCommands.ACTION_CANCEL_SLEEP_TIMER, Bundle.EMPTY))
                .add(SessionCommand(PlaybackCommands.ACTION_SET_EQ_ENABLED, Bundle.EMPTY))
                .add(SessionCommand(PlaybackCommands.ACTION_SET_EQ_PRESET, Bundle.EMPTY))
                .add(SessionCommand(PlaybackCommands.ACTION_SET_EQ_BAND, Bundle.EMPTY))
                .build()

            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent
        ): Boolean {
            val keyEvent: KeyEvent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
            }

            if (keyEvent != null &&
                keyEvent.action == KeyEvent.ACTION_DOWN &&
                keyEvent.repeatCount == 0 &&
                (keyEvent.keyCode == KeyEvent.KEYCODE_HEADSETHOOK ||
                    keyEvent.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            ) {
                headsetTapHandler.registerTap()
                return true
            }

            return super.onMediaButtonEvent(session, controllerInfo, intent)
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                PlaybackCommands.ACTION_CLOSE_PLAYER -> {
                    closePlaybackAndService()
                }
                PlaybackCommands.ACTION_TOGGLE_AB_LOOP -> {
                    val newState = abLoopController.toggleNextStep(
                        currentPositionMs = player.currentPosition,
                        trackDurationMs = player.duration.coerceAtLeast(0L)
                    )
                    appContainer.playbackEngineHolder.updateAbLoop(newState)
                }
                PlaybackCommands.ACTION_CLEAR_AB_LOOP -> {
                    appContainer.playbackEngineHolder.updateAbLoop(abLoopController.clear())
                }
                PlaybackCommands.ACTION_SET_AB_POINTS -> {
                    val a = if (args.containsKey(PlaybackCommands.EXTRA_POINT_A)) {
                        args.getLong(PlaybackCommands.EXTRA_POINT_A)
                    } else null
                    val b = if (args.containsKey(PlaybackCommands.EXTRA_POINT_B)) {
                        args.getLong(PlaybackCommands.EXTRA_POINT_B)
                    } else null
                    appContainer.playbackEngineHolder.updateAbLoop(abLoopController.setPoints(a, b))
                }
                PlaybackCommands.ACTION_START_SLEEP_TIMER -> {
                    val mins = args.getInt(PlaybackCommands.EXTRA_MINUTES, 15).coerceAtLeast(1)
                    startCountdownSleepTimer(mins)
                }
                PlaybackCommands.ACTION_START_SLEEP_END_OF_TRACK -> {
                    armEndOfTrackSleepTimer()
                }
                PlaybackCommands.ACTION_CANCEL_SLEEP_TIMER -> {
                    cancelSleepTimer()
                }
                PlaybackCommands.ACTION_SET_EQ_ENABLED -> {
                    val enabled = args.getBoolean(PlaybackCommands.EXTRA_EQ_ENABLED, false)
                    updateEqualizerEnabled(enabled)
                }
                PlaybackCommands.ACTION_SET_EQ_PRESET -> {
                    val presetName = args.getString(PlaybackCommands.EXTRA_EQ_PRESET)
                    val preset = EqualizerPreset.fromName(presetName)
                    updateEqualizerPreset(preset)
                }
                PlaybackCommands.ACTION_SET_EQ_BAND -> {
                    val index = args.getInt(PlaybackCommands.EXTRA_EQ_BAND_INDEX, 0)
                    val level = args.getInt(PlaybackCommands.EXTRA_EQ_BAND_LEVEL, 0)
                    updateEqualizerBand(index, level)
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    private fun startPositionAndLoopMonitor() {
        positionMonitorJob?.cancel()
        positionMonitorJob = serviceScope.launch {
            while (isActive) {
                val isPlaying = player.isPlaying
                val pos = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }

                if (isPlaying) {
                    val loopTarget = abLoopController.checkLoopSeekTarget(pos)
                    if (loopTarget != null) {
                        player.seekTo(loopTarget)
                    }

                    // Increment Most Played counter once per played song after 8s (or 40% for short tracks)
                    val currentId = player.currentMediaItem?.mediaId?.toLongOrNull()
                    if (currentId != null && !playCountRecordedForCurrent) {
                        val threshold = minOf(8_000L, ((dur ?: 30_000L) * 0.4f).toLong().coerceAtLeast(2_000L))
                        if (pos >= threshold) {
                            playCountRecordedForCurrent = true
                            trackedPlayCountSongId = currentId
                            serviceScope.launch(Dispatchers.IO) {
                                appContainer.musicRepository.incrementPlayCount(currentId)
                            }
                        }
                    }

                    val now = System.currentTimeMillis()
                    if (now - lastSnapshotSaveMs > 10_000L) {
                        lastSnapshotSaveMs = now
                        saveQueueSnapshotAsync()
                    }
                }

                appContainer.playbackEngineHolder.updatePosition(pos, dur)
                delay(if (isPlaying) 120L else 500L)
            }
        }
    }

    private fun startCountdownSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        sleepEndOfTrackArmed = false
        val totalMs = minutes * 60_000L
        var remaining = totalMs
        appContainer.playbackEngineHolder.updateSleepTimer(
            SleepTimerState(mode = SleepTimerMode.COUNTDOWN, remainingMs = remaining, totalMinutes = minutes)
        )

        sleepTimerJob = serviceScope.launch {
            while (remaining > 0L && isActive) {
                delay(1_000L)
                remaining = (remaining - 1_000L).coerceAtLeast(0L)
                appContainer.playbackEngineHolder.updateSleepTimer(
                    SleepTimerState(
                        mode = SleepTimerMode.COUNTDOWN,
                        remainingMs = remaining,
                        totalMinutes = minutes
                    )
                )
            }

            if (isActive && remaining <= 0L) {
                // Smooth 1.5s fade-out before pausing
                val steps = 15
                val initialVolume = player.volume
                for (i in steps downTo 1) {
                    if (!isActive) break
                    player.volume = initialVolume * (i.toFloat() / steps)
                    delay(100L)
                }
                player.pause()
                player.volume = initialVolume
                appContainer.playbackEngineHolder.updateSleepTimer(SleepTimerState())
            }
        }
    }

    private fun armEndOfTrackSleepTimer() {
        sleepTimerJob?.cancel()
        sleepEndOfTrackArmed = true
        appContainer.playbackEngineHolder.updateSleepTimer(
            SleepTimerState(mode = SleepTimerMode.END_OF_TRACK, remainingMs = 0L, totalMinutes = 0)
        )
    }

    private fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepEndOfTrackArmed = false
        player.volume = 1f
        appContainer.playbackEngineHolder.updateSleepTimer(SleepTimerState())
    }

    private fun updateEqualizerEnabled(enabled: Boolean) {
        serviceScope.launch {
            val eqState = appContainer.equalizerManager.state.value
            appContainer.equalizerManager.setEnabled(enabled)
            val bands = appContainer.equalizerManager.state.value.bands.map { it.levelMb }
            appContainer.preferencesRepository.setEqualizerConfig(enabled, eqState.preset, bands)
            appContainer.playbackEngineHolder.updateEqualizer(appContainer.equalizerManager.state.value)
        }
    }

    private fun updateEqualizerPreset(preset: EqualizerPreset) {
        serviceScope.launch {
            val current = appContainer.equalizerManager.state.value
            val customBands = current.bands.map { it.levelMb }
            appContainer.equalizerManager.applyConfig(
                enabled = true,
                preset = preset,
                customBandLevelsMb = customBands
            )
            val newState = appContainer.equalizerManager.state.value
            appContainer.preferencesRepository.setEqualizerConfig(
                enabled = newState.isEnabled,
                preset = newState.preset,
                customBandsMb = newState.bands.map { it.levelMb }
            )
            appContainer.playbackEngineHolder.updateEqualizer(newState)
        }
    }

    private fun updateEqualizerBand(bandIndex: Int, levelMb: Int) {
        serviceScope.launch {
            val updatedLevels = appContainer.equalizerManager.updateSingleBand(bandIndex, levelMb)
            if (!appContainer.equalizerManager.state.value.isEnabled) {
                appContainer.equalizerManager.setEnabled(true)
            }
            val newState = appContainer.equalizerManager.state.value
            appContainer.preferencesRepository.setEqualizerConfig(
                enabled = newState.isEnabled,
                preset = EqualizerPreset.CUSTOM,
                customBandsMb = updatedLevels
            )
            appContainer.playbackEngineHolder.updateEqualizer(newState)
        }
    }

    private fun closePlaybackAndService() {
        saveQueueSnapshotNow()
        cancelSleepTimer()
        player.pause()
        player.stop()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun syncTransportStateToHolder() {
        val queue = buildList {
            for (i in 0 until player.mediaItemCount) {
                val id = player.getMediaItemAt(i).mediaId.toLongOrNull()
                if (id != null) {
                    val song = currentSongsById[id]
                    if (song != null) add(song)
                }
            }
        }
        val currentIdx = player.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
        val currentSong = if (currentIdx >= 0) queue[currentIdx] else null
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
            ?: currentSong?.durationMs
            ?: 0L

        appContainer.playbackEngineHolder.updateTransport(
            currentSong = currentSong,
            queue = queue,
            currentIndex = currentIdx,
            isPlaying = player.isPlaying,
            durationMs = duration,
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode.toDomainRepeatMode(),
            playbackSpeed = player.playbackParameters.speed
        )
    }

    private fun saveQueueSnapshotAsync() {
        val ids = (0 until player.mediaItemCount).mapNotNull {
            player.getMediaItemAt(it).mediaId.toLongOrNull()
        }
        val idx = player.currentMediaItemIndex.coerceAtLeast(0)
        val pos = player.currentPosition.coerceAtLeast(0L)
        serviceScope.launch(Dispatchers.IO) {
            appContainer.preferencesRepository.saveQueueSnapshot(ids, idx, pos)
        }
    }

    private fun saveQueueSnapshotNow() {
        saveQueueSnapshotAsync()
    }

    private fun createPlaybackNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = manager.getNotificationChannel(NOTIFICATION_CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    getString(R.string.playback_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.playback_channel_description)
                    setShowBadge(false)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun RepeatMode.toMedia3RepeatMode(): Int = when (this) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
    }

    private fun Int.toDomainRepeatMode(): RepeatMode = when (this) {
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        else -> RepeatMode.OFF
    }
}
