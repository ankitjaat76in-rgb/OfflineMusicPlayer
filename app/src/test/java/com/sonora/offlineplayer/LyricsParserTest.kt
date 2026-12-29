package com.sonora.offlineplayer

import com.sonora.offlineplayer.core.audio.LyricsParser
import com.sonora.offlineplayer.core.model.LyricsSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsParserTest {

    @Test
    fun parsesSyncedLrcWithMultipleTimestampsAndOffset() {
        val raw = """
            [ar:Test Artist]
            [ti:Midnight Echo]
            [offset:500]
            [00:05.50]First line
            [00:10.00][00:25.00]Chorus line
            [00:15.250]Verse two
        """.trimIndent()

        val result = LyricsParser.parse(raw, LyricsSource.LRC_FILE, "test.lrc")

        assertTrue(result.isSynced)
        assertEquals(4, result.lines.size)
        // Offset 500ms shifts timestamps earlier by 500ms
        assertEquals(5_000L, result.lines[0].timestampMs)
        assertEquals("First line", result.lines[0].text)

        assertEquals(9_500L, result.lines[1].timestampMs)
        assertEquals("Chorus line", result.lines[1].text)

        assertEquals(14_750L, result.lines[2].timestampMs)
        assertEquals("Verse two", result.lines[2].text)

        assertEquals(24_500L, result.lines[3].timestampMs)
        assertEquals("Chorus line", result.lines[3].text)

        // Binary search active line checks
        assertEquals(-1, LyricsParser.findActiveLineIndex(result.lines, 4_000L))
        assertEquals(0, LyricsParser.findActiveLineIndex(result.lines, 5_000L))
        assertEquals(1, LyricsParser.findActiveLineIndex(result.lines, 12_000L))
        assertEquals(3, LyricsParser.findActiveLineIndex(result.lines, 30_000L))
    }

    @Test
    fun parsesUnsyncedPlainLyricsFallback() {
        val raw = """
            Line one of the song
            Line two of the song
        """.trimIndent()

        val result = LyricsParser.parse(raw, LyricsSource.EMBEDDED, "Embedded")
        assertFalse(result.isSynced)
        assertEquals(2, result.lines.size)
        assertEquals("Line one of the song", result.lines[0].text)
    }
}
