package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val BotControlDarkColorScheme = darkColorScheme(
    primary = SovereignGold,
    onPrimary = ObsidianBlack,
    primaryContainer = GoldContainer,
    onPrimaryContainer = LuminousGold,
    secondary = ChampagneGold,
    onSecondary = ObsidianBlack,
    secondaryContainer = CharcoalSurfaceHigh,
    onSecondaryContainer = PlatinumText,
    tertiary = CyanBridge,
    onTertiary = ObsidianBlack,
    tertiaryContainer = CyanBridgeBg,
    onTertiaryContainer = CyanBridge,
    background = ObsidianBlack,
    onBackground = PlatinumText,
    surface = ObsidianElevated,
    onSurface = PlatinumText,
    surfaceVariant = CharcoalSurface,
    onSurfaceVariant = SilverText,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = ObsidianElevated,
    surfaceContainer = CharcoalSurface,
    surfaceContainerHigh = CharcoalSurfaceHigh,
    surfaceContainerHighest = GraphiteBorder,
    outline = GraphiteBorder,
    outlineVariant = GraphiteSubtle,
    error = LossCrimson,
    onError = PlatinumText,
    errorContainer = LossCrimsonBg,
    onErrorContainer = LossCrimson
)

@Composable
fun BotControlTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = BotControlDarkColorScheme,
        typography = BotTypography,
        shapes = BotShapes,
        content = content
    )
}
