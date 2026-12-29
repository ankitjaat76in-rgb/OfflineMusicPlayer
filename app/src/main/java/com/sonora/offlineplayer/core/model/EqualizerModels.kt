package com.sonora.offlineplayer.core.model

enum class EqualizerPreset(val label: String) {
    NORMAL("Normal"),
    BASS_BOOST("Bass Boost"),
    ROCK("Rock"),
    POP("Pop"),
    CLASSICAL("Classical"),
    CUSTOM("Custom");

    companion object {
        fun fromName(name: String?): EqualizerPreset =
            entries.firstOrNull { it.name == name } ?: NORMAL
    }
}

data class EqualizerBand(
    val index: Int,
    val centerFreqHz: Int,
    val levelMb: Int,
    val minLevelMb: Int,
    val maxLevelMb: Int
) {
    val frequencyLabel: String
        get() = if (centerFreqHz >= 1000) {
            val khz = centerFreqHz / 1000f
            if (khz % 1f == 0f) "${khz.toInt()}kHz" else String.format("%.1fkHz", khz)
        } else {
            "${centerFreqHz}Hz"
        }
}

data class EqualizerState(
    val isAvailable: Boolean = true,
    val isEnabled: Boolean = false,
    val preset: EqualizerPreset = EqualizerPreset.NORMAL,
    val bands: List<EqualizerBand> = defaultFiveBands()
) {
    companion object {
        fun defaultFiveBands(levelsMb: List<Int> = listOf(0, 0, 0, 0, 0)): List<EqualizerBand> {
            val freqs = listOf(60, 230, 910, 3600, 14000)
            return freqs.mapIndexed { idx, freq ->
                EqualizerBand(
                    index = idx,
                    centerFreqHz = freq,
                    levelMb = levelsMb.getOrElse(idx) { 0 }.coerceIn(-1500, 1500),
                    minLevelMb = -1500,
                    maxLevelMb = 1500
                )
            }
        }

        /**
         * Returns standard 5-band millibel offsets (-1500mB .. +1500mB, i.e., -15dB .. +15dB)
         * scaled smoothly to whatever min/max range the hardware equalizer exposes.
         */
        fun presetNormalizedLevels(preset: EqualizerPreset): List<Float> = when (preset) {
            EqualizerPreset.NORMAL -> listOf(0f, 0f, 0f, 0f, 0f)
            EqualizerPreset.BASS_BOOST -> listOf(0.48f, 0.32f, 0.0f, 0.0f, 0.08f)
            EqualizerPreset.ROCK -> listOf(0.32f, 0.16f, -0.08f, 0.22f, 0.38f)
            EqualizerPreset.POP -> listOf(-0.08f, 0.24f, 0.34f, 0.16f, -0.08f)
            EqualizerPreset.CLASSICAL -> listOf(0.30f, 0.18f, -0.06f, 0.18f, 0.30f)
            EqualizerPreset.CUSTOM -> listOf(0f, 0f, 0f, 0f, 0f)
        }
    }
}
