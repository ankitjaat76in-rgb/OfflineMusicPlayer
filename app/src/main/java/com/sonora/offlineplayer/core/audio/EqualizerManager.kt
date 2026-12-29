package com.sonora.offlineplayer.core.audio

import android.media.audiofx.Equalizer
import com.sonora.offlineplayer.core.model.EqualizerBand
import com.sonora.offlineplayer.core.model.EqualizerPreset
import com.sonora.offlineplayer.core.model.EqualizerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/**
 * Manages Android's hardware/DSP 5-band Equalizer attached to ExoPlayer's audioSessionId.
 * Falls back gracefully on devices/emulators that do not support AudioEffect.
 */
class EqualizerManager {

    private var equalizer: Equalizer? = null
    private var attachedSessionId: Int = 0

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    fun attachToSession(
        audioSessionId: Int,
        enabled: Boolean,
        preset: EqualizerPreset,
        customBandLevelsMb: List<Int>
    ) {
        if (audioSessionId <= 0) return
        if (attachedSessionId == audioSessionId && equalizer != null) {
            applyConfig(enabled, preset, customBandLevelsMb)
            return
        }

        release()
        attachedSessionId = audioSessionId

        val created = runCatching {
            Equalizer(0, audioSessionId)
        }.getOrNull()

        if (created == null) {
            _state.value = EqualizerState(
                isAvailable = false,
                isEnabled = enabled,
                preset = preset,
                bands = buildFallbackBands(preset, customBandLevelsMb)
            )
            return
        }

        equalizer = created
        applyConfig(enabled, preset, customBandLevelsMb)
    }

    fun applyConfig(
        enabled: Boolean,
        preset: EqualizerPreset,
        customBandLevelsMb: List<Int>
    ) {
        val eq = equalizer
        if (eq == null) {
            _state.value = EqualizerState(
                isAvailable = false,
                isEnabled = enabled,
                preset = preset,
                bands = buildFallbackBands(preset, customBandLevelsMb)
            )
            return
        }

        runCatching {
            eq.enabled = enabled
            val bandCount = minOf(5, eq.numberOfBands.toInt())
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()

            val normalized = EqualizerState.presetNormalizedLevels(preset)
            val bands = (0 until bandCount).map { idx ->
                val targetMb = if (preset == EqualizerPreset.CUSTOM) {
                    customBandLevelsMb.getOrElse(idx) { 0 }.coerceIn(minMb, maxMb)
                } else {
                    val norm = normalized.getOrElse(idx) { 0f }
                    (norm * maxMb).roundToInt().coerceIn(minMb, maxMb)
                }
                eq.setBandLevel(idx.toShort(), targetMb.toShort())
                val freqHz = (eq.getCenterFreq(idx.toShort()) / 1000).coerceAtLeast(20)
                EqualizerBand(
                    index = idx,
                    centerFreqHz = freqHz,
                    levelMb = targetMb,
                    minLevelMb = minMb,
                    maxLevelMb = maxMb
                )
            }

            _state.value = EqualizerState(
                isAvailable = true,
                isEnabled = enabled,
                preset = preset,
                bands = bands
            )
        }.onFailure {
            _state.value = _state.value.copy(
                isAvailable = false,
                isEnabled = enabled,
                preset = preset
            )
        }
    }

    fun updateSingleBand(bandIndex: Int, levelMb: Int): List<Int> {
        val current = _state.value
        val updatedBands = current.bands.map { band ->
            if (band.index == bandIndex) {
                val clamped = levelMb.coerceIn(band.minLevelMb, band.maxLevelMb)
                runCatching {
                    equalizer?.setBandLevel(bandIndex.toShort(), clamped.toShort())
                }
                band.copy(levelMb = clamped)
            } else {
                band
            }
        }
        val levels = updatedBands.map { it.levelMb }
        _state.value = current.copy(
            preset = EqualizerPreset.CUSTOM,
            bands = updatedBands
        )
        return levels
    }

    fun setEnabled(enabled: Boolean) {
        runCatching { equalizer?.enabled = enabled }
        _state.value = _state.value.copy(isEnabled = enabled)
    }

    fun release() {
        runCatching { equalizer?.release() }
        equalizer = null
        attachedSessionId = 0
    }

    private fun buildFallbackBands(
        preset: EqualizerPreset,
        customLevels: List<Int>
    ): List<EqualizerBand> {
        val normalized = EqualizerState.presetNormalizedLevels(preset)
        val levels = (0 until 5).map { idx ->
            if (preset == EqualizerPreset.CUSTOM) {
                customLevels.getOrElse(idx) { 0 }.coerceIn(-1500, 1500)
            } else {
                (normalized[idx] * 1500).roundToInt()
            }
        }
        return EqualizerState.defaultFiveBands(levels)
    }
}
