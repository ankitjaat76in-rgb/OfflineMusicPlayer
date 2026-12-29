package com.sonora.offlineplayer.core.model

data class LyricLine(
    val timestampMs: Long?,
    val text: String
)

enum class LyricsSource {
    LRC_FILE,
    EMBEDDED,
    NONE
}

data class LyricsResult(
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val source: LyricsSource,
    val sourceLabel: String? = null
) {
    val isEmpty: Boolean get() = lines.isEmpty()

    companion object {
        val EMPTY = LyricsResult(
            lines = emptyList(),
            isSynced = false,
            source = LyricsSource.NONE
        )
    }
}
