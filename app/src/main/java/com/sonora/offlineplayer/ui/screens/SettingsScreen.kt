package com.sonora.offlineplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sonora.offlineplayer.core.model.EqualizerState
import com.sonora.offlineplayer.core.preferences.UserPreferences
import com.sonora.offlineplayer.ui.theme.LocalSonoraColors

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    equalizerState: EqualizerState,
    songCount: Int,
    folderCount: Int,
    isScanning: Boolean,
    onToggleOledBlack: (Boolean) -> Unit,
    onToggleDynamicColors: (Boolean) -> Unit,
    onToggleFilterUnder30s: (Boolean) -> Unit,
    onRescanLibrary: () -> Unit,
    onOpenEqualizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalSonoraColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium
            )
        }

        item {
            SectionLabel("Appearance & Theme")
        }

        item {
            SettingsToggleCard(
                icon = Icons.Rounded.Contrast,
                title = "OLED Pure Black Mode",
                subtitle = "True #000000 black surfaces for AMOLED screens and extra battery savings",
                checked = preferences.oledBlackEnabled,
                onCheckedChange = onToggleOledBlack
            )
        }

        item {
            SettingsToggleCard(
                icon = Icons.Rounded.Palette,
                title = "Dynamic Album Art Colors",
                subtitle = "Extract accent and atmospheric glow colors from the active song's cover art",
                checked = preferences.dynamicAlbumColorsEnabled,
                onCheckedChange = onToggleDynamicColors
            )
        }

        item {
            SectionLabel("Local Storage Scanner")
        }

        item {
            SettingsToggleCard(
                icon = Icons.Rounded.FilterList,
                title = "Ignore Audio Under 30 Seconds",
                subtitle = "Skip short WhatsApp voice notes, notifications, and ringtones automatically",
                checked = preferences.filterShortAudioUnder30s,
                onCheckedChange = onToggleFilterUnder30s
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(extraColors.cardBackground)
                    .clickable(enabled = !isScanning, onClick = onRescanLibrary)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = extraColors.accent
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Rescan Local Storage",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = "$songCount tracks indexed across $folderCount folders",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extraColors.textSecondary
                    )
                }
                if (isScanning) {
                    CircularProgressIndicator(
                        color = extraColors.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        item {
            SectionLabel("Audio Engine")
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(extraColors.cardBackground)
                    .clickable(onClick = onOpenEqualizer)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = extraColors.accent
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "5-Band Equalizer",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = if (equalizerState.isEnabled) {
                            "Enabled • ${equalizerState.preset.label}"
                        } else {
                            "Disabled • Tap to configure presets & custom bands"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = extraColors.textSecondary
                    )
                }
            }
        }

        item {
            SectionLabel("Privacy & Architecture")
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(extraColors.cardBackground)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = extraColors.accent
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = "100% Offline • Zero Internet Permission",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "No servers, no telemetry, no background network traffic. All playback, tags, playlists, and lyrics stay on your device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extraColors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val extraColors = LocalSonoraColors.current
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = extraColors.accent,
        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
    )
}

@Composable
private fun SettingsToggleCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val extraColors = LocalSonoraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(extraColors.cardBackground)
            .clickable { onCheckedChange(!checked) }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = extraColors.accent
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = extraColors.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = extraColors.onAccent,
                checkedTrackColor = extraColors.accent
            )
        )
    }
}
