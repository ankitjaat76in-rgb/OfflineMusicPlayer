package com.sonora.offlineplayer

import com.sonora.offlineplayer.core.audio.EmbeddedLyricsReader
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

class EmbeddedLyricsReaderTest {

    @Test
    fun parsesId3v2UsltUtf8Lyrics() {
        val lyricsText = "[00:01.00]Hello Offline World"
        val usltPayload = byteArrayOf(0x03) + // UTF-8
            "eng".toByteArray(StandardCharsets.ISO_8859_1) +
            byteArrayOf(0x00) + // Empty descriptor + null terminator
            lyricsText.toByteArray(StandardCharsets.UTF_8)

        val frameHeader = "USLT".toByteArray(StandardCharsets.ISO_8859_1) +
            synchsafe(usltPayload.size) +
            byteArrayOf(0, 0)

        val frameBytes = frameHeader + usltPayload
        val tagHeader = "ID3".toByteArray(StandardCharsets.ISO_8859_1) +
            byteArrayOf(4, 0, 0) +
            synchsafe(frameBytes.size)

        val parsed = EmbeddedLyricsReader.parseId3v2Lyrics(ByteArrayInputStream(tagHeader + frameBytes))
        assertEquals(lyricsText, parsed)
    }

    @Test
    fun parsesFlacVorbisCommentLyrics() {
        val vendor = "SonoraTest".toByteArray(StandardCharsets.UTF_8)
        val comment1 = "ARTIST=Test".toByteArray(StandardCharsets.UTF_8)
        val comment2 = "LYRICS=Flac Embedded Verse".toByteArray(StandardCharsets.UTF_8)

        val vorbisPayload = ByteArrayOutputStream().apply {
            write(intLe(vendor.size))
            write(vendor)
            write(intLe(2))
            write(intLe(comment1.size))
            write(comment1)
            write(intLe(comment2.size))
            write(comment2)
        }.toByteArray()

        // FLAC stream: "fLaC" + block header (last=true, type=4 VORBIS_COMMENT, 24-bit length)
        val blockHeader = byteArrayOf(
            (0x80 or 4).toByte(),
            ((vorbisPayload.size shr 16) and 0xFF).toByte(),
            ((vorbisPayload.size shr 8) and 0xFF).toByte(),
            (vorbisPayload.size and 0xFF).toByte()
        )
        val streamBytes = "fLaC".toByteArray(StandardCharsets.ISO_8859_1) + blockHeader + vorbisPayload

        val parsed = EmbeddedLyricsReader.parseFlacLyrics(ByteArrayInputStream(streamBytes))
        assertEquals("Flac Embedded Verse", parsed)
    }

    @Test
    fun parsesMp4CopyrightLyrAtom() {
        val lyricBytes = "M4A Synced Lyric".toByteArray(StandardCharsets.UTF_8)
        val dataBox = box("data", ByteArray(8) + lyricBytes)
        val lyrBox = box("\u00A9lyr", dataBox)
        val ilstBox = box("ilst", lyrBox)
        val metaBox = box("meta", ByteArray(4) + ilstBox)
        val udtaBox = box("udta", metaBox)
        val moovBox = box("moov", udtaBox)

        val parsed = EmbeddedLyricsReader.parseMp4Lyrics(ByteArrayInputStream(moovBox))
        assertEquals("M4A Synced Lyric", parsed)
    }

    private fun box(type: String, payload: ByteArray): ByteArray {
        val size = 8 + payload.size
        return intBe(size) + type.toByteArray(StandardCharsets.ISO_8859_1) + payload
    }

    private fun synchsafe(value: Int): ByteArray = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(),
        ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte()
    )

    private fun intLe(v: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

    private fun intBe(v: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(v).array()
}
