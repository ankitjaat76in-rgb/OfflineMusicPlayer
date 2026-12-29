package com.sonora.offlineplayer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sonora.offlineplayer.core.model.EqualizerBand
import com.sonora.offlineplayer.core.model.EqualizerPreset
import com.sonora.offlineplayer.core.model.EqualizerState
import com.sonora.offlineplayer.ui.theme.LocalSonoraColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerDialog(
    equalizerState: EqualizerState,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqualizerPreset) -> Unit,
    onBandLevelChange: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val extraColors = LocalSonoraColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "5-Band Equalizer",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = if (equalizerState.isAvailable) {
                            "Hardware DSP • ${equalizerState.preset.label}"
                        } else {
                            "DSP preview (${equalizerState.preset.label})"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = extraColors.textSecondary
                    )
                }

                Switch(
                    checked = equalizerState.isEnabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = extraColors.onAccent,
                        checkedTrackColor = extraColors.accent
                    )
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EqualizerPreset.entries.forEach { preset ->
                    val selected = equalizerState.preset == preset
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPreset(preset) },
                        label = { Text(preset.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = extraColors.accent.copy(alpha = 0.22f),
                            selectedLabelColor = extraColors.accent
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(extraColors.elevatedBackground.copy(alpha = 0.7f))
                    .padding(horizontal = 12.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    equalizerState.bands.forEach { band ->
                        EqualizerBandFader(
                            band = band,
                            enabled = equalizerState.isEnabled,
                            accentColor = extraColors.accent,
                            mutedColor = extraColors.textSecondary,
                            onLevelChanged = { level -> onBandLevelChange(band.index, level) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EqualizerBandFader(
    band: EqualizerBand,
    enabled: Boolean,
    accentColor: Color,
    mutedColor: Color,
    onLevelChanged: (Int) -> Unit
) {
    val dbValue = band.levelMb / 100f
    val dbLabel = if (dbValue >= 0f) "+${dbValue.roundToInt()}dB" else "${dbValue.roundToInt()}dB"
    val span = (band.maxLevelMb - band.minLevelMb).coerceAtLeast(1)
    val fraction = ((band.levelMb - band.minLevelMb).toFloat() / span.toFloat()).coerceIn(0f, 1f)

    fun updateFromY(y: Float, height: Float) {
        if (height <= 0f) return
        val newFrac = (1f - (y / height)).coerceIn(0f, 1f)
        val level = (band.minLevelMb + newFrac * span).roundToInt()
        onLevelChanged(level)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(54.dp)
    ) {
        Text(
            text = dbLabel,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) accentColor else mutedColor,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .width(40.dp)
                .height(172.dp)
                .pointerInput(band.index, band.minLevelMb, band.maxLevelMb) {
                    detectTapGestures { offset ->
                        updateFromY(offset.y, size.height.toFloat())
                    }
                }
                .pointerInput(band.index, band.minLevelMb, band.maxLevelMb) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        updateFromY(change.position.y, size.height.toFloat())
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackWidth = 6.dp.toPx()
                val centerX = size.width / 2f
                val padY = 12.dp.toPx()
                val usableHeight = (size.height - padY * 2f).coerceAtLeast(1f)
                val activeColor = if (enabled) accentColor else mutedColor.copy(alpha = 0.5f)
                val trackBg = mutedColor.copy(alpha = 0.22f)

                // Background track
                drawRoundRect(
                    color = trackBg,
                    topLeft = Offset(centerX - trackWidth / 2f, padY),
                    size = Size(trackWidth, usableHeight),
                    cornerRadius = CornerRadius(trackWidth / 2f)
                )

                // Center 0 dB tick
                val midY = padY + usableHeight / 2f
                drawLine(
                    color = mutedColor.copy(alpha = 0.45f),
                    start = Offset(centerX - 10.dp.toPx(), midY),
                    end = Offset(centerX + 10.dp.toPx(), midY),
                    strokeWidth = 1.5.dp.toPx()
                )

                // Active fill from center 0dB toward thumb
                val thumbY = padY + usableHeight * (1f - fraction)
                val fillTop = minOf(midY, thumbY)
                val fillHeight = kotlin.math.abs(thumbY - midY)
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(centerX - trackWidth / 2f, fillTop),
                    size = Size(trackWidth, fillHeight),
                    cornerRadius = CornerRadius(trackWidth / 2f)
                )

                // Thumb knob
                drawCircle(
                    color = activeColor,
                    radius = 9.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = band.frequencyLabel,
            style = MaterialTheme.typography.labelSmall,
            color = mutedColor
        )
    }
}
