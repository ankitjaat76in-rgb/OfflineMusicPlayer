package com.sonora.offlineplayer.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.sonora.offlineplayer.core.artwork.AlbumColorTheme

@Immutable
data class SonoraExtraColors(
    val isOled: Boolean,
    val cardBackground: Color,
    val elevatedBackground: Color,
    val subtleBorder: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val ambientTop: Color,
    val ambientBottom: Color
)

val LocalSonoraColors = staticCompositionLocalOf {
    SonoraExtraColors(
        isOled = false,
        cardBackground = Color(0xFF171A23),
        elevatedBackground = Color(0xFF1E2330),
        subtleBorder = Color(0xFF282E3D),
        textSecondary = Color(0xFF9AA3B5),
        accent = Color(0xFF34D399),
        onAccent = Color(0xFF041C12),
        ambientTop = Color(0xFF132620),
        ambientBottom = Color(0xFF0B0D12)
    )
}

@Composable
fun SonoraTheme(
    oledBlack: Boolean,
    albumColorTheme: AlbumColorTheme,
    dynamicColorsEnabled: Boolean,
    content: @Composable () -> Unit
) {
    val targetTheme = if (dynamicColorsEnabled) albumColorTheme else AlbumColorTheme.Default

    val animatedAccent by animateColorAsState(
        targetValue = targetTheme.accent,
        animationSpec = tween(durationMillis = 450),
        label = "accentColor"
    )
    val animatedOnAccent by animateColorAsState(
        targetValue = targetTheme.onAccent,
        animationSpec = tween(durationMillis = 450),
        label = "onAccentColor"
    )
    val animatedAmbientTop by animateColorAsState(
        targetValue = targetTheme.ambientTop,
        animationSpec = tween(durationMillis = 550),
        label = "ambientTop"
    )

    val bg = if (oledBlack) Color(0xFF000000) else Color(0xFF0B0D12)
    val surface = if (oledBlack) Color(0xFF050608) else Color(0xFF11141C)
    val card = if (oledBlack) Color(0xFF0C0E13) else Color(0xFF171B24)
    val elevated = if (oledBlack) Color(0xFF141720) else Color(0xFF1F2430)
    val border = if (oledBlack) Color(0xFF1D202A) else Color(0xFF272D3C)
    val ambientBottom = if (oledBlack) Color(0xFF000000) else Color(0xFF0B0D12)

    val colorScheme: ColorScheme = darkColorScheme(
        primary = animatedAccent,
        onPrimary = animatedOnAccent,
        primaryContainer = animatedAccent.copy(alpha = 0.20f),
        onPrimaryContainer = animatedAccent,
        secondary = animatedAccent.copy(alpha = 0.85f),
        onSecondary = animatedOnAccent,
        background = bg,
        onBackground = Color(0xFFF3F5F9),
        surface = surface,
        onSurface = Color(0xFFF3F5F9),
        surfaceVariant = card,
        onSurfaceVariant = Color(0xFF9BA4B5),
        outline = border,
        error = Color(0xFFFF6B6B),
        onError = Color(0xFF230000)
    )

    val extraColors = SonoraExtraColors(
        isOled = oledBlack,
        cardBackground = card,
        elevatedBackground = elevated,
        subtleBorder = border,
        textSecondary = Color(0xFF9BA4B5),
        accent = animatedAccent,
        onAccent = animatedOnAccent,
        ambientTop = if (oledBlack) Color(0xFF000000).lerpWith(animatedAmbientTop, 0.55f) else animatedAmbientTop,
        ambientBottom = ambientBottom
    )

    CompositionLocalProvider(LocalSonoraColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SonoraTypography,
            content = content
        )
    }
}

private fun Color.lerpWith(other: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = red + (other.red - red) * t,
        green = green + (other.green - green) * t,
        blue = blue + (other.blue - blue) * t,
        alpha = alpha + (other.alpha - alpha) * t
    )
}
