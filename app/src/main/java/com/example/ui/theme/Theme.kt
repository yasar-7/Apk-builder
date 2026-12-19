package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val SonicShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class WorkspaceThemePreset(
    val displayName: String,
    val primary: Color,
    val secondary: Color,
    val background: Color,
    val surface: Color
) {
    SONIC_CYAN(
        displayName = "Sonic Cyan",
        primary = SonicCyan,
        secondary = SonicBlue,
        background = ObsidianBg,
        surface = DeepSlateSurface
    ),
    SAPPHIRE_PRO(
        displayName = "Sapphire Pro",
        primary = Color(0xFF60A5FA),
        secondary = Color(0xFF818CF8),
        background = Color(0xFF0A0E17),
        surface = Color(0xFF121A29)
    ),
    EMERALD_MATRIX(
        displayName = "Emerald Build",
        primary = Color(0xFF34D399),
        secondary = Color(0xFF22D3EE),
        background = Color(0xFF071110),
        surface = Color(0xFF0F1D1B)
    ),
    AMBER_CARBON(
        displayName = "Amber Carbon",
        primary = Color(0xFFFBBF24),
        secondary = Color(0xFFF97316),
        background = Color(0xFF100E0A),
        surface = Color(0xFF1B1711)
    ),
    VIOLET_GLASS(
        displayName = "Violet Glass",
        primary = Color(0xFFA78BFA),
        secondary = Color(0xFF38BDF8),
        background = Color(0xFF0C0A18),
        surface = Color(0xFF151228)
    )
}

@Composable
fun SonicBuilderTheme(
    preset: WorkspaceThemePreset = WorkspaceThemePreset.SONIC_CYAN,
    content: @Composable () -> Unit
) {
    val colorScheme = darkColorScheme(
        primary = preset.primary,
        onPrimary = OnCyan,
        primaryContainer = preset.primary.copy(alpha = 0.16f),
        onPrimaryContainer = preset.primary,
        secondary = preset.secondary,
        onSecondary = OnBlue,
        secondaryContainer = preset.secondary.copy(alpha = 0.16f),
        onSecondaryContainer = preset.secondary,
        tertiary = SonicViolet,
        onTertiary = OnBlue,
        tertiaryContainer = SonicVioletContainer,
        onTertiaryContainer = SonicViolet,
        background = preset.background,
        onBackground = TextPrimary,
        surface = preset.surface,
        onSurface = TextPrimary,
        surfaceVariant = ElevatedCard,
        onSurfaceVariant = TextSecondary,
        surfaceContainerLowest = preset.background,
        surfaceContainerLow = preset.surface,
        surfaceContainer = ElevatedCard,
        surfaceContainerHigh = HighCard,
        surfaceContainerHighest = Color(0xFF22314F),
        outline = GlassBorder,
        outlineVariant = SubtleDivider,
        error = ErrorCoral,
        onError = Color.White,
        errorContainer = ErrorCoralContainer,
        onErrorContainer = Color(0xFFFCA5A5)
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SonicTypography,
        shapes = SonicShapes,
        content = content
    )
}
