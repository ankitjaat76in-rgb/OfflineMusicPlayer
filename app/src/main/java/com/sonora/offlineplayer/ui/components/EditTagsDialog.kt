package com.sonora.offlineplayer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sonora.offlineplayer.core.model.Song
import com.sonora.offlineplayer.ui.theme.LocalSonoraColors

@Composable
fun EditTagsDialog(
    song: Song,
    onSave: (newTitle: String, newArtist: String) -> Unit,
    onDismiss: () -> Unit
) {
    val extraColors = LocalSonoraColors.current
    var title by remember(song.id) { mutableStateOf(song.title) }
    var artist by remember(song.id) { mutableStateOf(song.displayArtist) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = extraColors.cardBackground,
        title = { Text("Edit Local Tags") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Song Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("Artist") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Updates local library metadata and writes embedded MP3/MediaStore tags when permitted.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = extraColors.textSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onSave(title.trim(), artist.trim().ifBlank { "Unknown Artist" })
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = extraColors.accent,
                    contentColor = extraColors.onAccent
                )
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = extraColors.textSecondary)
            }
        }
    )
}

@Composable
fun SongDetailsDialog(
    song: Song,
    onDismiss: () -> Unit
) {
    val extraColors = LocalSonoraColors.current
    val sizeMb = String.format(java.util.Locale.US, "%.2f MB", song.sizeBytes / (1024.0 * 1024.0))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = extraColors.cardBackground,
        title = { Text("Track Information") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailRow("Title", song.title)
                DetailRow("Artist", song.displayArtist)
                DetailRow("Album", song.displayAlbum)
                DetailRow("Format", song.formatLabel)
                DetailRow("Duration", formatDuration(song.durationMs))
                DetailRow("Size", sizeMb)
                DetailRow("Play Count", song.playCount.toString())
                DetailRow("Folder", song.folderPath)
                song.filePath?.let { DetailRow("File Path", it) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = extraColors.accent)
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    val extraColors = LocalSonoraColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = extraColors.textSecondary
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
