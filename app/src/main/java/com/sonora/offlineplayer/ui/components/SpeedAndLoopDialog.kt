package com.sonora.offlineplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sonora.offlineplayer.playback.AbLoopState
import com.sonora.offlineplayer.ui.theme.LocalSonoraColors
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeedAndLoopDialog(
    playbackSpeed: Float,
    abLoopState: AbLoopState,
    onSpeedChange: (Float) -> Unit,
    onToggleAbStep: () -> Unit,
    onClearAbLoop: () -> Unit,
    onDismiss: () -> Unit
) {
    val extraColors = LocalSonoraColors.current
    val presets = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = extraColors.cardBackground,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Playback Speed",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = String.format(Locale.US, "%.2fx", playbackSpeed),
                    style = MaterialTheme.typography.titleMedium,
                    color = extraColors.accent
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Slider(
                value = playbackSpeed,
                onValueChange = { raw ->
                    val stepped = (raw * 20f).roundToInt() / 20f
                    onSpeedChange(stepped.coerceIn(0.5f, 2.0f))
                },
                valueRange = 0.5f..2.0f,
                colors = SliderDefaults.colors(
                    thumbColor = extraColors.accent,
                    activeTrackColor = extraColors.accent
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { preset ->
                    val isSelected = kotlin.math.abs(playbackSpeed - preset) < 0.02f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) extraColors.accent.copy(alpha = 0.22f)
                                else extraColors.elevatedBackground
                            )
                            .clickable { onSpeedChange(preset) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${preset}x",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) extraColors.accent else MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "A-B Repeat Loop",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = when {
                            abLoopState.isActive ->
                                "Looping ${formatDuration(abLoopState.pointAMs!!)} → ${formatDuration(abLoopState.pointBMs!!)}"
                            abLoopState.isWaitingForB ->
                                "Point A set at ${formatDuration(abLoopState.pointAMs!!)} • Tap to set B"
                            else -> "Loop any section of the current track"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = extraColors.textSecondary
                    )
                }

                if (abLoopState.pointAMs != null) {
                    TextButton(onClick = onClearAbLoop) {
                        Text("Clear", color = extraColors.accent)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(extraColors.accent.copy(alpha = 0.16f))
                    .clickable(onClick = onToggleAbStep)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when {
                        abLoopState.isActive -> "Clear Active A-B Loop"
                        abLoopState.isWaitingForB -> "Set Point B at Current Position"
                        else -> "Set Point A at Current Position"
                    },
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = extraColors.accent
                )
            }
        }
    }
}
