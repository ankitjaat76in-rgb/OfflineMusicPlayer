package com.sonora.offlineplayer

import com.sonora.offlineplayer.core.audio.EmbeddedLyricsReader
import com.sonora.offlineplayer.core.audio.LocalTagEditor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets

class LocalTagEditorTest {

    @Test
    fun writesId3v2TagsPreservingEmbeddedLyricsAndAudioPayload() {
        val tempMp3 = File.createTempFile("sonora_test_", ".mp3")
        try {
            // Create synthetic MP3 with USLT lyrics frame + dummy audio bytes
            val lyricsText = "Preserved Embedded Lyrics"
            val usltPayload = byteArrayOf(0x03) +
                "eng".toByteArray(StandardCharsets.ISO_8859_1) +
                byteArrayOf(0x00) +
                lyricsText.toByteArray(StandardCharsets.UTF_8)
            val usltFrame = "USLT".toByteArray(StandardCharsets.ISO_8859_1) +
                synchsafe(usltPayload.size) +
                byteArrayOf(0, 0) +
                usltPayload
            val id3Header = "ID3".toByteArray(StandardCharsets.ISO_8859_1) +
                byteArrayOf(4, 0, 0) +
                synchsafe(usltFrame.size)
            val dummyAudioFrames = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00, 0x11, 0x22)

            tempMp3.writeBytes(id3Header + usltFrame + dummyAudioFrames)

            val updated = LocalTagEditor.updateId3v2OnFile(
                file = tempMp3,
                title = "Updated Title",
                artist = "Updated Artist"
            )
            assertTrue(updated)

            // Verify USLT frame was preserved intact after TIT2/TPE1 tag update
            val readBackLyrics = tempMp3.inputStream().use { EmbeddedLyricsReader.parseId3v2Lyrics(it) }
            assertEquals(lyricsText, readBackLyrics)

            // Verify dummy audio frames remain intact at the end of the file
            val bytes = tempMp3.readBytes()
            val tail = bytes.copyOfRange(bytes.size - dummyAudioFrames.size, bytes.size)
            assertTrue(tail.contentEquals(dummyAudioFrames))
        } finally {
            tempMp3.delete()
        }
    }

    private fun synchsafe(value: Int): ByteArray = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(),
        ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte()
    )
}
