package com.sonora.offlineplayer.core.audio

import android.content.ContentResolver
import android.net.Uri
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * Lightweight pure-Kotlin reader for embedded audio lyrics without loading full audio payloads into RAM.
 * Supports:
 * - MP3 ID3v2.3 / ID3v2.4 USLT (unsynchronized/LRC-formatted) and SYLT (synchronized) frames
 * - FLAC VORBIS_COMMENT LYRICS / UNSYNCEDLYRICS tags
 * - MP4 / M4A ©lyr atom inside moov -> udta -> meta -> ilst
 */
object EmbeddedLyricsReader {

    private const val MAX_METADATA_READ_BYTES = 8 * 1024 * 1024 // 8 MB cap to protect RAM

    fun readEmbeddedLyrics(
        contentResolver: ContentResolver,
        contentUri: Uri,
        filePath: String?,
        mimeType: String
    ): String? {
        // Prefer direct buffered file read when accessible; fall back to ContentResolver stream.
        val opener: () -> InputStream? = {
            val file = filePath?.let { File(it) }
            if (file != null && file.exists() && file.canRead()) {
                file.inputStream()
            } else {
                runCatching { contentResolver.openInputStream(contentUri) }.getOrNull()
            }
        }

        return opener()?.use { raw ->
            BufferedInputStream(raw, 16 * 1024).let { stream ->
                stream.mark(16)
                val header = ByteArray(12)
                val read = readFullyAtMost(stream, header)
                stream.reset()
                if (read < 4) return null

                when {
                    header[0] == 'I'.code.toByte() &&
                        header[1] == 'D'.code.toByte() &&
                        header[2] == '3'.code.toByte() -> parseId3v2Lyrics(stream)

                    header[0] == 'f'.code.toByte() &&
                        header[1] == 'L'.code.toByte() &&
                        header[2] == 'a'.code.toByte() &&
                        header[3] == 'C'.code.toByte() -> parseFlacLyrics(stream)

                    read >= 8 &&
                        header[4] == 'f'.code.toByte() &&
                        header[5] == 't'.code.toByte() &&
                        header[6] == 'y'.code.toByte() &&
                        header[7] == 'p'.code.toByte() -> parseMp4Lyrics(stream)

                    mimeType.contains("mpeg", ignoreCase = true) ||
                        mimeType.contains("mp3", ignoreCase = true) -> parseId3v2Lyrics(stream)

                    else -> null
                }
            }
        }
    }

    // ==================== MP3 ID3v2 (USLT / SYLT) ====================

    internal fun parseId3v2Lyrics(stream: InputStream): String? {
        val header = ByteArray(10)
        if (!readExact(stream, header)) return null
        if (header[0] != 'I'.code.toByte() ||
            header[1] != 'D'.code.toByte() ||
            header[2] != '3'.code.toByte()
        ) {
            return null
        }

        val majorVersion = header[3].toInt() and 0xFF
        val flags = header[5].toInt() and 0xFF
        val tagSize = decodeSynchsafeInt(header, 6)
        if (tagSize <= 0 || tagSize > MAX_METADATA_READ_BYTES) return null

        val tagBytes = ByteArray(tagSize)
        if (!readExact(stream, tagBytes)) return null

        var offset = 0
        // Extended header in ID3v2.3 / v2.4
        if ((flags and 0x40) != 0 && offset + 4 <= tagBytes.size) {
            val extSize = if (majorVersion == 4) {
                decodeSynchsafeInt(tagBytes, offset)
            } else {
                decodeBigEndianInt(tagBytes, offset) + 4
            }
            if (extSize > 0) offset += extSize
        }

        var usltLyrics: String? = null
        var syltLyrics: String? = null

        if (majorVersion == 2) {
            while (offset + 6 <= tagBytes.size) {
                val frameId = String(tagBytes, offset, 3, StandardCharsets.ISO_8859_1)
                if (frameId.all { it == '\u0000' }) break
                val frameSize = ((tagBytes[offset + 3].toInt() and 0xFF) shl 16) or
                    ((tagBytes[offset + 4].toInt() and 0xFF) shl 8) or
                    (tagBytes[offset + 5].toInt() and 0xFF)
                offset += 6
                if (frameSize <= 0 || offset + frameSize > tagBytes.size) break
                if (frameId == "ULT") {
                    usltLyrics = decodeUsltFrame(tagBytes, offset, frameSize)
                    if (!usltLyrics.isNullOrBlank()) return usltLyrics
                }
                offset += frameSize
            }
            return usltLyrics
        }

        while (offset + 10 <= tagBytes.size) {
            val frameId = String(tagBytes, offset, 4, StandardCharsets.ISO_8859_1)
            if (frameId.all { it == '\u0000' }) break
            val frameSize = if (majorVersion == 4) {
                decodeSynchsafeInt(tagBytes, offset + 4)
            } else {
                decodeBigEndianInt(tagBytes, offset + 4)
            }
            val frameFlags = ((tagBytes[offset + 8].toInt() and 0xFF) shl 8) or
                (tagBytes[offset + 9].toInt() and 0xFF)
            offset += 10
            if (frameSize <= 0 || offset + frameSize > tagBytes.size) break

            val isCompressedOrEncrypted = (frameFlags and 0x0080) != 0 || (frameFlags and 0x0040) != 0
            if (!isCompressedOrEncrypted) {
                when (frameId) {
                    "SYLT" -> {
                        val decoded = decodeSyltFrame(tagBytes, offset, frameSize)
                        if (!decoded.isNullOrBlank()) syltLyrics = decoded
                    }
                    "USLT" -> {
                        val decoded = decodeUsltFrame(tagBytes, offset, frameSize)
                        if (!decoded.isNullOrBlank() && usltLyrics == null) usltLyrics = decoded
                    }
                }
            }
            offset += frameSize
        }

        return syltLyrics ?: usltLyrics
    }

    private fun decodeUsltFrame(data: ByteArray, start: Int, length: Int): String? {
        if (length < 5) return null
        val encoding = data[start].toInt() and 0xFF
        // Bytes start+1..start+3 are ISO-639-2 language code; followed by content descriptor + null terminator + lyrics
        val descriptorStart = start + 4
        val textStart = findAfterStringTerminator(data, descriptorStart, start + length, encoding)
        if (textStart >= start + length) return null
        return decodeId3Text(data, textStart, (start + length) - textStart, encoding)
            .trim('\u0000', ' ', '\n', '\r')
            .takeIf { it.isNotBlank() }
    }

    private fun decodeSyltFrame(data: ByteArray, start: Int, length: Int): String? {
        if (length < 7) return null
        val encoding = data[start].toInt() and 0xFF
        val timestampFormat = data[start + 4].toInt() and 0xFF
        if (timestampFormat != 2) return null // 2 = milliseconds
        val end = start + length
        var pos = findAfterStringTerminator(data, start + 6, end, encoding)
        val sb = StringBuilder()
        while (pos < end) {
            val lineEnd = findNullTerminatorIndex(data, pos, end, encoding)
            val lineText = decodeId3Text(data, pos, lineEnd - pos, encoding)
                .replace("\r", "")
                .replace("\n", " ")
                .trim()
            val afterNull = lineEnd + if (encoding == 1 || encoding == 2) 2 else 1
            if (afterNull + 4 > end) break
            val tsMs = decodeBigEndianInt(data, afterNull).toLong() and 0xFFFFFFFFL
            if (lineText.isNotBlank()) {
                val mins = tsMs / 60_000L
                val secs = (tsMs % 60_000L) / 1000L
                val hundredths = (tsMs % 1000L) / 10L
                sb.append("[%02d:%02d.%02d]%s\n".format(mins, secs, hundredths, lineText))
            }
            pos = afterNull + 4
        }
        return sb.toString().takeIf { it.isNotBlank() }
    }

    private fun findAfterStringTerminator(data: ByteArray, from: Int, limit: Int, encoding: Int): Int {
        val termIdx = findNullTerminatorIndex(data, from, limit, encoding)
        val termWidth = if (encoding == 1 || encoding == 2) 2 else 1
        return minOf(limit, termIdx + termWidth)
    }

    private fun findNullTerminatorIndex(data: ByteArray, from: Int, limit: Int, encoding: Int): Int {
        var i = from
        if (encoding == 1 || encoding == 2) {
            while (i + 1 < limit) {
                if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) return i
                i += 2
            }
        } else {
            while (i < limit) {
                if (data[i] == 0.toByte()) return i
                i++
            }
        }
        return limit
    }

    private fun decodeId3Text(data: ByteArray, offset: Int, length: Int, encoding: Int): String {
        if (length <= 0) return ""
        return when (encoding) {
            0 -> String(data, offset, length, StandardCharsets.ISO_8859_1)
            1 -> decodeUtf16WithBom(data, offset, length)
            2 -> String(data, offset, length, StandardCharsets.UTF_16BE)
            3 -> String(data, offset, length, StandardCharsets.UTF_8)
            else -> String(data, offset, length, StandardCharsets.UTF_8)
        }
    }

    private fun decodeUtf16WithBom(data: ByteArray, offset: Int, length: Int): String {
        if (length >= 2) {
            val b0 = data[offset].toInt() and 0xFF
            val b1 = data[offset + 1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) {
                return String(data, offset + 2, length - 2, Charset.forName("UTF-16LE"))
            }
            if (b0 == 0xFE && b1 == 0xFF) {
                return String(data, offset + 2, length - 2, StandardCharsets.UTF_16BE)
            }
        }
        return String(data, offset, length, StandardCharsets.UTF_16)
    }

    // ==================== FLAC VORBIS_COMMENT ====================

    internal fun parseFlacLyrics(stream: InputStream): String? {
        val marker = ByteArray(4)
        if (!readExact(stream, marker)) return null
        if (String(marker, StandardCharsets.ISO_8859_1) != "fLaC") return null

        val blockHeader = ByteArray(4)
        while (readExact(stream, blockHeader)) {
            val headerByte = blockHeader[0].toInt() and 0xFF
            val isLast = (headerByte and 0x80) != 0
            val blockType = headerByte and 0x7F
            val length = ((blockHeader[1].toInt() and 0xFF) shl 16) or
                ((blockHeader[2].toInt() and 0xFF) shl 8) or
                (blockHeader[3].toInt() and 0xFF)

            if (length < 0 || length > MAX_METADATA_READ_BYTES) return null

            if (blockType == 4) { // VORBIS_COMMENT
                val payload = ByteArray(length)
                if (!readExact(stream, payload)) return null
                return parseVorbisCommentForLyrics(payload)
            } else {
                skipExact(stream, length.toLong())
            }
            if (isLast) break
        }
        return null
    }

    private fun parseVorbisCommentForLyrics(payload: ByteArray): String? {
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.remaining() < 8) return null
        val vendorLen = buf.int
        if (vendorLen < 0 || vendorLen > buf.remaining()) return null
        buf.position(buf.position() + vendorLen)
        if (buf.remaining() < 4) return null
        val commentCount = buf.int
        if (commentCount < 0) return null

        var fallback: String? = null
        repeat(commentCount) {
            if (buf.remaining() < 4) return fallback
            val len = buf.int
            if (len < 0 || len > buf.remaining()) return fallback
            val bytes = ByteArray(len)
            buf.get(bytes)
            val entry = String(bytes, StandardCharsets.UTF_8)
            val eqIdx = entry.indexOf('=')
            if (eqIdx > 0) {
                val key = entry.substring(0, eqIdx).uppercase()
                val value = entry.substring(eqIdx + 1).trim()
                if (key == "LYRICS" && value.isNotBlank()) return value
                if ((key == "UNSYNCEDLYRICS" || key == "UNSYNCED LYRICS") && value.isNotBlank()) {
                    fallback = value
                }
            }
        }
        return fallback
    }

    // ==================== MP4 / M4A (©lyr atom) ====================

    internal fun parseMp4Lyrics(stream: InputStream): String? {
        return findMp4LyricsInContainer(stream, Long.MAX_VALUE, depth = 0)
    }

    private fun findMp4LyricsInContainer(
        stream: InputStream,
        remainingLimit: Long,
        depth: Int
    ): String? {
        if (depth > 8) return null
        var consumed = 0L
        val boxHeader = ByteArray(8)
        while (consumed + 8 <= remainingLimit) {
            if (!readExact(stream, boxHeader)) break
            consumed += 8
            var boxSize = (decodeBigEndianInt(boxHeader, 0).toLong() and 0xFFFFFFFFL)
            val boxType = String(boxHeader, 4, 4, StandardCharsets.ISO_8859_1)
            var headerSize = 8L

            if (boxSize == 1L) {
                val ext = ByteArray(8)
                if (!readExact(stream, ext)) break
                consumed += 8
                headerSize = 16L
                boxSize = ByteBuffer.wrap(ext).order(ByteOrder.BIG_ENDIAN).long
            } else if (boxSize == 0L) {
                boxSize = if (remainingLimit == Long.MAX_VALUE) MAX_METADATA_READ_BYTES.toLong() else remainingLimit - consumed + 8
            }

            val payloadSize = boxSize - headerSize
            if (payloadSize < 0) break

            when (boxType) {
                "moov", "udta", "ilst" -> {
                    val found = findMp4LyricsInContainer(stream, payloadSize, depth + 1)
                    if (found != null) return found
                }
                "meta" -> {
                    // MP4 'meta' box starts with 4-byte version/flags before child boxes
                    if (payloadSize > 4) {
                        skipExact(stream, 4)
                        val found = findMp4LyricsInContainer(stream, payloadSize - 4, depth + 1)
                        if (found != null) return found
                    } else {
                        skipExact(stream, payloadSize)
                    }
                }
                "\u00A9lyr" -> { // ©lyr
                    if (payloadSize <= MAX_METADATA_READ_BYTES) {
                        val bytes = ByteArray(payloadSize.toInt())
                        if (readExact(stream, bytes)) {
                            val decoded = parseIlstDataBox(bytes)
                            if (!decoded.isNullOrBlank()) return decoded
                        }
                    } else {
                        skipExact(stream, payloadSize)
                    }
                }
                else -> {
                    if (!skipExact(stream, payloadSize)) break
                }
            }
            consumed += payloadSize
        }
        return null
    }

    private fun parseIlstDataBox(bytes: ByteArray): String? {
        var pos = 0
        while (pos + 8 <= bytes.size) {
            val size = decodeBigEndianInt(bytes, pos)
            val type = String(bytes, pos + 4, 4, StandardCharsets.ISO_8859_1)
            if (size < 8 || pos + size > bytes.size) break
            if (type == "data" && size > 16) {
                // 8-byte box header + 8-byte version/flags/locale header
                return String(bytes, pos + 16, size - 16, StandardCharsets.UTF_8)
                    .trim('\u0000', ' ', '\n', '\r')
                    .takeIf { it.isNotBlank() }
            }
            pos += size
        }
        return null
    }

    // ==================== Binary helpers ====================

    private fun decodeSynchsafeInt(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0x7F) shl 21) or
            ((data[offset + 1].toInt() and 0x7F) shl 14) or
            ((data[offset + 2].toInt() and 0x7F) shl 7) or
            (data[offset + 3].toInt() and 0x7F)
    }

    private fun decodeBigEndianInt(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)
    }

    private fun readExact(stream: InputStream, target: ByteArray): Boolean {
        var offset = 0
        while (offset < target.size) {
            val read = stream.read(target, offset, target.size - offset)
            if (read <= 0) return false
            offset += read
        }
        return true
    }

    private fun readFullyAtMost(stream: InputStream, target: ByteArray): Int {
        var offset = 0
        while (offset < target.size) {
            val read = stream.read(target, offset, target.size - offset)
            if (read <= 0) break
            offset += read
        }
        return offset
    }

    private fun skipExact(stream: InputStream, count: Long): Boolean {
        var remaining = count
        while (remaining > 0) {
            val skipped = stream.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                val b = stream.read()
                if (b < 0) return false
                remaining--
            }
        }
        return true
    }
}
