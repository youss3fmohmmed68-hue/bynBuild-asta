package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val AstaDarkColorScheme = darkColorScheme(
    primary = CyanPrimary,
    onPrimary = ObsidianBg,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanBright,
    secondary = TealSecondary,
    onSecondary = ObsidianBg,
    tertiary = AmberTertiary,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfaceElevated,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceChip,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
)

@Composable
fun AstaEngineTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = AstaDarkColorScheme,
        typography = AstaTypography,
        content = content,
    )
}
