package com.sonora.offlineplayer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sonora.offlineplayer.core.model.Song
import com.sonora.offlineplayer.ui.theme.LocalSonoraColors

/**
 * Lightweight dialog matching EditTagsDialog styling to assign, swap, move up/down,
 * or clear a song's manual track order number.
 */
@Composable
fun TrackOrderDialog(
    song: Song,
    nextSuggestedNumber: Int,
    onSaveOrder: (Int?) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDismiss: () -> Unit
) {
    val extraColors = LocalSonoraColors.current
    var inputText by remember(song.id, song.customOrderNumber) {
        mutableStateOf(song.customOrderNumber?.toString() ?: "")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = extraColors.cardBackground,
        title = { Text("Track Order Number") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "${song.title} • ${song.displayArtist}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = extraColors.textSecondary,
                    maxLines = 2
                )

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { value ->
                        if (value.all { it.isDigit() } && value.length <= 5) {
                            inputText = value
                        }
                    },
                    label = { Text("Position (e.g. $nextSuggestedNumber)") },
                    placeholder = { Text("1, 2, 3...") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onMoveUp()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Move Up")
                    }
                    OutlinedButton(
                        onClick = {
                            onMoveDown()
                            onDismiss()
                        },
                        enabled = (song.customOrderNumber ?: 0) > 0,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Move Down")
                    }
                }

                Text(
                    text = "If a number is already used, tracks swap/rebalance cleanly with no duplicates or gaps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extraColors.textSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = inputText.trim().toIntOrNull()
                    if (parsed != null && parsed > 0) {
                        onSaveOrder(parsed)
                    } else if (inputText.isBlank()) {
                        onSaveOrder(null)
                    }
                    onDismiss()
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
            Row {
                if ((song.customOrderNumber ?: 0) > 0) {
                    TextButton(
                        onClick = {
                            onSaveOrder(null)
                            onDismiss()
                        }
                    ) {
                        Text("Clear", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = extraColors.textSecondary)
                }
            }
        }
    )
}
