package com.sonora.offlineplayer.core.artwork

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import com.sonora.offlineplayer.SonoraApp
import kotlinx.coroutines.runBlocking
import java.io.FileOutputStream

/**
 * Local-only read-only ContentProvider serving album art bitmaps (via AlbumArtLoader)
 * to Media3's MediaNotificationProvider for Notification & Lock Screen artwork.
 */
class AlbumArtContentProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val app = context?.applicationContext as? SonoraApp ?: return null
        val songUri = uri.getQueryParameter("songUri") ?: return null
        val albumArt = uri.getQueryParameter("albumArt")?.takeIf { it.isNotBlank() }

        val jpegBytes = runBlocking {
            app.container.albumArtLoader.loadArtworkBytesForNotification(songUri, albumArt)
        } ?: return null

        return openPipeHelper(
            uri,
            "image/jpeg",
            null,
            jpegBytes
        ) { output, _, _, _, bytes ->
            runCatching {
                FileOutputStream(output.fileDescriptor).use { stream ->
                    stream.write(bytes)
                    stream.flush()
                }
            }
        }
    }

    override fun getType(uri: Uri): String = "image/jpeg"

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0
}
