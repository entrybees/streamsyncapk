package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.example.data.settings.KaiAccentPreset
import com.example.data.settings.KaiSettings
import com.example.data.settings.KaiThemeMode

private fun buildKaiColorScheme(
    themeMode: KaiThemeMode,
    accentPreset: KaiAccentPreset
): ColorScheme {
    val bg = when (themeMode) {
        KaiThemeMode.OLED_BLACK -> OledPureBlack
        KaiThemeMode.GLASS_MIDNIGHT -> MidnightGlassBg
        KaiThemeMode.CINEMA_DARK -> ObsidianBackground
    }
    val surface = when (themeMode) {
        KaiThemeMode.OLED_BLACK -> OledGlassSurface
        KaiThemeMode.GLASS_MIDNIGHT -> MidnightGlassSurface
        KaiThemeMode.CINEMA_DARK -> SlateSurface
    }
    val surfaceVariant = when (themeMode) {
        KaiThemeMode.OLED_BLACK -> OledGlassVariant
        KaiThemeMode.GLASS_MIDNIGHT -> MidnightGlassVariant
        KaiThemeMode.CINEMA_DARK -> SlateSurfaceVariant
    }
    val surfaceBright = when (themeMode) {
        KaiThemeMode.OLED_BLACK -> OledGlassBright
        KaiThemeMode.GLASS_MIDNIGHT -> MidnightGlassBright
        KaiThemeMode.CINEMA_DARK -> SlateSurfaceBright
    }
    val outline = when (themeMode) {
        KaiThemeMode.OLED_BLACK -> OledBorder
        KaiThemeMode.GLASS_MIDNIGHT -> MidnightBorder
        KaiThemeMode.CINEMA_DARK -> SubtleBorder
    }

    return darkColorScheme(
        primary = accentPreset.color,
        onPrimary = bg,
        primaryContainer = accentPreset.containerColor,
        onPrimaryContainer = CloudWhite,
        secondary = BroadcastAmber,
        onSecondary = bg,
        secondaryContainer = BroadcastAmberContainer,
        onSecondaryContainer = CloudWhite,
        tertiary = EmeraldSuccess,
        onTertiary = bg,
        background = bg,
        onBackground = CloudWhite,
        surface = surface,
        onSurface = CloudWhite,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = MutedSlate,
        surfaceContainerLowest = bg,
        surfaceContainerLow = surface,
        surfaceContainer = surfaceVariant,
        surfaceContainerHigh = surfaceBright,
        outline = outline,
        outlineVariant = surfaceBright,
        error = CrimsonError,
        onError = CloudWhite,
        errorContainer = CrimsonContainer,
        onErrorContainer = CloudWhite
    )
}

private val StreamSyncShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StreamSyncTheme(
    kaiSettings: KaiSettings = KaiSettings(),
    content: @Composable () -> Unit
) {
    val colorScheme = remember(kaiSettings.themeMode, kaiSettings.accentPreset) {
        buildKaiColorScheme(kaiSettings.themeMode, kaiSettings.accentPreset)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = StreamSyncShapes,
        content = content
    )
}
