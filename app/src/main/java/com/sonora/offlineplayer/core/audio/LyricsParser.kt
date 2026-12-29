package com.sonora.offlineplayer.core.audio

import com.sonora.offlineplayer.core.model.LyricLine
import com.sonora.offlineplayer.core.model.LyricsResult
import com.sonora.offlineplayer.core.model.LyricsSource
import kotlin.math.max

/**
 * Parses both synchronized LRC files and plain unsynchronized lyrics text.
 * Supports multi-timestamp lines (e.g. [00:15.00][01:12.50]Chorus) and [offset:+/-ms].
 */
object LyricsParser {

    private val timestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val offsetRegex = Regex("""\[offset:([+-]?\d+)]""", RegexOption.IGNORE_CASE)
    private val metaTagRegex = Regex("""^\[[a-zA-Z]+:.*]$""")

    fun parse(rawText: String, source: LyricsSource, sourceLabel: String? = null): LyricsResult {
        if (rawText.isBlank()) return LyricsResult.EMPTY

        val normalizedLines = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lines()

        var offsetMs = 0L
        for (line in normalizedLines) {
            val offsetMatch = offsetRegex.find(line.trim())
            if (offsetMatch != null) {
                offsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                break
            }
        }

        val syncedLines = mutableListOf<LyricLine>()
        val plainLines = mutableListOf<LyricLine>()

        for (rawLine in normalizedLines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue

            val matches = timestampRegex.findAll(trimmed).toList()
            if (matches.isNotEmpty()) {
                val lyricText = timestampRegex.replace(trimmed, "").trim()
                for (match in matches) {
                    val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                    val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                    val fractionRaw = match.groupValues[3]
                    val millis = when (fractionRaw.length) {
                        0 -> 0L
                        1 -> (fractionRaw.toLongOrNull() ?: 0L) * 100L
                        2 -> (fractionRaw.toLongOrNull() ?: 0L) * 10L
                        else -> fractionRaw.take(3).toLongOrNull() ?: 0L
                    }
                    val totalMs = max(0L, minutes * 60_000L + seconds * 1_000L + millis - offsetMs)
                    if (lyricText.isNotEmpty()) {
                        syncedLines.add(LyricLine(timestampMs = totalMs, text = lyricText))
                    } else if (syncedLines.lastOrNull()?.text?.isNotEmpty() == true) {
                        // Keep instrumental / breathing pause markers as empty synced breaks
                        syncedLines.add(LyricLine(timestampMs = totalMs, text = "♪"))
                    }
                }
            } else if (!metaTagRegex.matches(trimmed)) {
                plainLines.add(LyricLine(timestampMs = null, text = trimmed))
            }
        }

        return if (syncedLines.isNotEmpty()) {
            val sorted = syncedLines.sortedBy { it.timestampMs ?: 0L }
            LyricsResult(
                lines = sorted,
                isSynced = true,
                source = source,
                sourceLabel = sourceLabel
            )
        } else if (plainLines.isNotEmpty()) {
            LyricsResult(
                lines = plainLines,
                isSynced = false,
                source = source,
                sourceLabel = sourceLabel
            )
        } else {
            LyricsResult.EMPTY
        }
    }

    /**
     * Binary search returning the index of the currently active lyric line for [positionMs],
     * or -1 if playback has not reached the first timestamp yet.
     */
    fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val ts = lines[mid].timestampMs ?: return -1
            if (ts <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }
}
