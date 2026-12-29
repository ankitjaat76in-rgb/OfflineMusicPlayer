package com.sonora.offlineplayer.data.local.scanner

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.sonora.offlineplayer.core.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Scans device local storage via MediaStore for offline audio files:
 * MP3, WAV, FLAC, M4A, AAC.
 */
class MediaStoreAudioScanner(private val context: Context) {

    private val contentResolver: ContentResolver = context.contentResolver

    companion object {
        const val MIN_DURATION_FILTER_MS = 30_000L

        val SUPPORTED_EXTENSIONS = setOf("mp3", "wav", "flac", "m4a", "aac")
        val SUPPORTED_MIME_TYPES = setOf(
            "audio/mpeg",
            "audio/mp3",
            "audio/wav",
            "audio/x-wav",
            "audio/wave",
            "audio/vnd.wave",
            "audio/flac",
            "audio/x-flac",
            "audio/mp4",
            "audio/mp4a-latm",
            "audio/m4a",
            "audio/x-m4a",
            "audio/aac",
            "audio/aac-adts"
        )
    }

    suspend fun scanAudioFiles(filterShortUnder30s: Boolean): List<Song> = withContext(Dispatchers.IO) {
        val songs = mutableListOf<Song>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ARTIST_ID)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.YEAR)
            add(MediaStore.Audio.Media.IS_MUSIC)
            add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val minDuration = if (filterShortUnder30s) MIN_DURATION_FILTER_MS else 0L
        val selection = "${MediaStore.Audio.Media.DURATION} >= ? AND ${MediaStore.Audio.Media.SIZE} > 0"
        val selectionArgs = arrayOf(minDuration.toString())
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val albumArtBaseUri = Uri.parse("content://media/external/audio/albumart")

        runCatching {
            contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val displayNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val artistIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST_ID)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val trackCol = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
                val yearCol = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val displayName = if (displayNameCol >= 0) cursor.getString(displayNameCol) else null
                    val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""

                    if (!isSupportedAudio(displayName, filePath, mimeType)) {
                        continue
                    }

                    val durationMs = cursor.getLong(durationCol)
                    if (filterShortUnder30s && durationMs < MIN_DURATION_FILTER_MS) {
                        continue
                    }

                    val id = cursor.getLong(idCol)
                    val albumId = cursor.getLong(albumIdCol)
                    val artistId = if (artistIdCol >= 0) cursor.getLong(artistIdCol) else 0L
                    val rawTitle = cursor.getString(titleCol).orEmpty().trim()
                    val fallbackTitle = displayName?.substringBeforeLast('.')?.trim().orEmpty()
                    val title = rawTitle.ifBlank { fallbackTitle.ifBlank { "Unknown Track" } }

                    val rawArtist = cursor.getString(artistCol).orEmpty().trim()
                    val artist = if (rawArtist.equals("<unknown>", ignoreCase = true) || rawArtist.isBlank()) {
                        "Unknown Artist"
                    } else {
                        rawArtist
                    }

                    val rawAlbum = cursor.getString(albumCol).orEmpty().trim()
                    val album = if (rawAlbum.equals("<unknown>", ignoreCase = true) || rawAlbum.isBlank()) {
                        "Unknown Album"
                    } else {
                        rawAlbum
                    }

                    val relativePath = if (relPathCol >= 0) cursor.getString(relPathCol) else null
                    val (folderPath, folderName) = resolveFolder(relativePath, filePath)

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                    val albumArtUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(albumArtBaseUri, albumId).toString()
                    } else {
                        null
                    }

                    songs.add(
                        Song(
                            id = id,
                            contentUri = contentUri,
                            albumArtUri = albumArtUri,
                            title = title,
                            artist = artist,
                            album = album,
                            albumId = albumId,
                            artistId = artistId,
                            durationMs = durationMs,
                            dateAddedSec = cursor.getLong(dateAddedCol),
                            sizeBytes = cursor.getLong(sizeCol),
                            mimeType = mimeType,
                            trackNumber = if (trackCol >= 0) cursor.getInt(trackCol) else 0,
                            year = if (yearCol >= 0) cursor.getInt(yearCol) else 0,
                            folderName = folderName,
                            folderPath = folderPath,
                            filePath = filePath
                        )
                    )
                }
            }
        }

        songs
    }

    fun observeMediaStoreChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )
        awaitClose {
            contentResolver.unregisterContentObserver(observer)
        }
    }

    private fun isSupportedAudio(
        displayName: String?,
        filePath: String?,
        mimeType: String
    ): Boolean {
        val ext = (filePath ?: displayName)
            ?.substringAfterLast('.', "")
            ?.lowercase()
            .orEmpty()
        if (ext in SUPPORTED_EXTENSIONS) return true
        return mimeType.lowercase() in SUPPORTED_MIME_TYPES
    }

    private fun resolveFolder(relativePath: String?, filePath: String?): Pair<String, String> {
        val rawFolder = when {
            !filePath.isNullOrBlank() -> File(filePath).parent ?: "/"
            !relativePath.isNullOrBlank() -> relativePath.trimEnd('/')
            else -> "Internal Storage"
        }
        val cleanName = rawFolder.trimEnd('/').substringAfterLast('/').ifBlank { "Root" }
        return rawFolder to cleanName
    }
}
