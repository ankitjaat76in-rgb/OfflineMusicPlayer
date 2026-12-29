package com.sonora.offlineplayer.core.audio

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentValues
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

sealed interface TagEditResult {
    data class Success(val updatedFileTags: Boolean, val updatedMediaStore: Boolean) : TagEditResult
    data class RequiresWritePermission(val intentSender: IntentSender) : TagEditResult
    data class SavedLocallyOnly(val reason: String) : TagEditResult
}

/**
 * Edits song Title & Artist locally:
 * 1. Attempts embedded ID3v2 update for writable MP3 files (preserving APIC album art, USLT lyrics, etc.).
 * 2. Updates MediaStore metadata (requesting user consent via MediaStore.createWriteRequest on Android 11+ if needed).
 * 3. Always lets the repository persist local overrides in Room so edits work seamlessly on all Android versions.
 */
object LocalTagEditor {

    fun updateMediaStoreAndFileTags(
        contentResolver: ContentResolver,
        contentUri: Uri,
        filePath: String?,
        newTitle: String,
        newArtist: String
    ): TagEditResult {
        val cleanTitle = newTitle.trim()
        val cleanArtist = newArtist.trim()
        if (cleanTitle.isBlank()) {
            return TagEditResult.SavedLocallyOnly("Title cannot be blank")
        }

        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.TITLE, cleanTitle)
            put(MediaStore.Audio.Media.ARTIST, cleanArtist)
        }

        var mediaStoreUpdated = false
        try {
            val rows = contentResolver.update(contentUri, values, null, null)
            mediaStoreUpdated = rows > 0
        } catch (sec: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pendingIntent = MediaStore.createWriteRequest(contentResolver, listOf(contentUri))
                return TagEditResult.RequiresWritePermission(pendingIntent.intentSender)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                return TagEditResult.RequiresWritePermission(sec.userAction.actionIntent.intentSender)
            }
            return TagEditResult.SavedLocallyOnly(sec.message ?: "Scoped storage denied file modification")
        } catch (e: Exception) {
            return TagEditResult.SavedLocallyOnly(e.message ?: "MediaStore update unavailable")
        }

        val fileUpdated = tryUpdateMp3Id3Tags(contentResolver, contentUri, filePath, cleanTitle, cleanArtist)
        return TagEditResult.Success(
            updatedFileTags = fileUpdated,
            updatedMediaStore = mediaStoreUpdated
        )
    }

    private fun tryUpdateMp3Id3Tags(
        contentResolver: ContentResolver,
        contentUri: Uri,
        filePath: String?,
        title: String,
        artist: String
    ): Boolean {
        val file = filePath?.let(::File)
        if (file != null && file.exists() && file.canRead() && file.canWrite() &&
            file.extension.equals("mp3", ignoreCase = true)
        ) {
            return runCatching { updateId3v2OnFile(file, title, artist) }.getOrDefault(false)
        }

        // On Android 11+, after user grants createWriteRequest, contentResolver.openFileDescriptor(..., "rw") can write!
        if (filePath?.endsWith(".mp3", ignoreCase = true) == true) {
            return runCatching {
                contentResolver.openFileDescriptor(contentUri, "rw")?.use { pfd ->
                    val tempFile = File.createTempFile("sonora_tag_", ".mp3")
                    try {
                        contentResolver.openInputStream(contentUri)?.use { input ->
                            tempFile.outputStream().use { output -> input.copyTo(output) }
                        } ?: return false

                        if (!updateId3v2OnFile(tempFile, title, artist)) return false

                        java.io.FileOutputStream(pfd.fileDescriptor).use { out ->
                            out.channel.truncate(0)
                            tempFile.inputStream().use { it.copyTo(out) }
                            out.flush()
                        }
                        true
                    } finally {
                        tempFile.delete()
                    }
                } ?: false
            }.getOrDefault(false)
        }
        return false
    }

    /**
     * Pure-Kotlin ID3v2.3/v2.4 updater for TIT2 (Title) and TPE1 (Artist).
     * Preserves all existing frames (APIC, USLT, TALB, etc.). If the new tag fits inside existing
     * header/padding space, writes strictly in-place; otherwise performs a safe atomic temp-file rewrite.
     */
    internal fun updateId3v2OnFile(file: File, title: String, artist: String): Boolean {
        if (!file.exists() || file.length() < 10) return false

        val header = ByteArray(10)
        RandomAccessFile(file, "r").use { raf ->
            raf.readFully(header)
        }

        val hasId3 = header[0] == 'I'.code.toByte() &&
            header[1] == 'D'.code.toByte() &&
            header[2] == '3'.code.toByte()

        val existingTagTotalSize: Int
        val majorVersion: Int
        val preservedFramesBytes = ByteArrayOutputStream()

        if (hasId3) {
            majorVersion = header[3].toInt() and 0xFF
            if (majorVersion !in 3..4) return false
            val payloadSize = decodeSynchsafe(header, 6)
            existingTagTotalSize = 10 + payloadSize
            val existingPayload = ByteArray(payloadSize)
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(10)
                raf.readFully(existingPayload)
            }

            var offset = 0
            while (offset + 10 <= existingPayload.size) {
                val frameId = String(existingPayload, offset, 4, StandardCharsets.ISO_8859_1)
                if (frameId.all { it == '\u0000' }) break
                val frameSize = if (majorVersion == 4) {
                    decodeSynchsafe(existingPayload, offset + 4)
                } else {
                    decodeBigEndian(existingPayload, offset + 4)
                }
                if (frameSize <= 0 || offset + 10 + frameSize > existingPayload.size) break
                if (frameId != "TIT2" && frameId != "TPE1") {
                    preservedFramesBytes.write(existingPayload, offset, 10 + frameSize)
                }
                offset += 10 + frameSize
            }
        } else {
            majorVersion = 3
            existingTagTotalSize = 0
        }

        val newFramesOut = ByteArrayOutputStream()
        newFramesOut.write(buildTextFrame("TIT2", title, majorVersion))
        newFramesOut.write(buildTextFrame("TPE1", artist, majorVersion))
        newFramesOut.write(preservedFramesBytes.toByteArray())
        val rawFrames = newFramesOut.toByteArray()

        if (hasId3 && rawFrames.size <= existingTagTotalSize - 10) {
            // Fits in existing tag + padding: overwrite in-place with zero audio rewrite
            val paddedPayloadSize = existingTagTotalSize - 10
            val newHeader = buildId3Header(majorVersion, paddedPayloadSize)
            val zeroPadding = ByteArray(paddedPayloadSize - rawFrames.size)
            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(0)
                raf.write(newHeader)
                raf.write(rawFrames)
                raf.write(zeroPadding)
            }
            return true
        }

        // Otherwise rewrite safely via temp file in same directory
        val paddingSize = 512
        val newPayloadSize = rawFrames.size + paddingSize
        val newHeader = buildId3Header(majorVersion, newPayloadSize)
        val parent = file.parentFile ?: return false
        val temp = File.createTempFile("tag_rewrite_", ".tmp", parent)
        return try {
            temp.outputStream().buffered().use { out ->
                out.write(newHeader)
                out.write(rawFrames)
                out.write(ByteArray(paddingSize))
                file.inputStream().buffered().use { input ->
                    var skipped = 0L
                    while (skipped < existingTagTotalSize) {
                        val s = input.skip(existingTagTotalSize - skipped)
                        if (s <= 0) break
                        skipped += s
                    }
                    input.copyTo(out)
                }
            }
            if (!temp.renameTo(file)) {
                temp.inputStream().use { src ->
                    file.outputStream().use { dst -> src.copyTo(dst) }
                }
            }
            true
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    private fun buildTextFrame(frameId: String, text: String, majorVersion: Int): ByteArray {
        val textBytes = text.toByteArray(StandardCharsets.UTF_8)
        // Encoding byte 0x03 = UTF-8 (valid in ID3v2.4; for v2.3 use UTF-16 with BOM for max player compatibility)
        val framePayload = if (majorVersion == 4) {
            ByteArray(1 + textBytes.size).apply {
                this[0] = 0x03
                System.arraycopy(textBytes, 0, this, 1, textBytes.size)
            }
        } else {
            val utf16 = text.toByteArray(Charsets.UTF_16LE)
            ByteArray(3 + utf16.size).apply {
                this[0] = 0x01 // UTF-16 with BOM
                this[1] = 0xFF.toByte()
                this[2] = 0xFE.toByte()
                System.arraycopy(utf16, 0, this, 3, utf16.size)
            }
        }

        val header = ByteArray(10)
        val idBytes = frameId.toByteArray(StandardCharsets.ISO_8859_1)
        System.arraycopy(idBytes, 0, header, 0, 4)
        val sizeBytes = if (majorVersion == 4) encodeSynchsafe(framePayload.size) else encodeBigEndian(framePayload.size)
        System.arraycopy(sizeBytes, 0, header, 4, 4)
        return header + framePayload
    }

    private fun buildId3Header(majorVersion: Int, payloadSize: Int): ByteArray {
        val header = ByteArray(10)
        header[0] = 'I'.code.toByte()
        header[1] = 'D'.code.toByte()
        header[2] = '3'.code.toByte()
        header[3] = majorVersion.toByte()
        header[4] = 0
        header[5] = 0
        val sizeBytes = encodeSynchsafe(payloadSize)
        System.arraycopy(sizeBytes, 0, header, 6, 4)
        return header
    }

    private fun decodeSynchsafe(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0x7F) shl 21) or
            ((data[offset + 1].toInt() and 0x7F) shl 14) or
            ((data[offset + 2].toInt() and 0x7F) shl 7) or
            (data[offset + 3].toInt() and 0x7F)
    }

    private fun encodeSynchsafe(value: Int): ByteArray = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(),
        ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte()
    )

    private fun decodeBigEndian(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)
    }

    private fun encodeBigEndian(value: Int): ByteArray = byteArrayOf(
        ((value shr 24) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        (value and 0xFF).toByte()
    )
}
