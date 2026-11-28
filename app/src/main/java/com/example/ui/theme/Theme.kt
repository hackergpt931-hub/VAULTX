package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val VaultXDarkColorScheme = darkColorScheme(
    primary = EmeraldPulse,
    onPrimary = Color(0xFF00382B),
    primaryContainer = EmeraldMuted,
    onPrimaryContainer = EmeraldTint,
    secondary = SteelAccent,
    onSecondary = Color(0xFF002F5C),
    secondaryContainer = Color(0xFF17314D),
    onSecondaryContainer = SteelTint,
    tertiary = AmberAlert,
    onTertiary = Color(0xFF3E2200),
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = Color(0xFFFFDDB3),
    error = CrimsonDanger,
    onError = Color(0xFF470005),
    errorContainer = CrimsonContainerDark,
    onErrorContainer = Color(0xFFFFDAD6),
    background = ObsidianVoid,
    onBackground = PlatinumText,
    surface = ObsidianSurface,
    onSurface = PlatinumText,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = SlateTextSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianElevated,
    surfaceContainerHigh = ObsidianHighest,
    surfaceContainerHighest = Color(0xFF22364F),
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF1B2B3F),
)

private val VaultXLightColorScheme = lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = EmeraldTint,
    onPrimaryContainer = Color(0xFF00211A),
    secondary = SteelDeep,
    onSecondary = Color.White,
    secondaryContainer = SteelTint,
    onSecondaryContainer = Color(0xFF001C3B),
    tertiary = AmberDeep,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE0B2),
    onTertiaryContainer = Color(0xFF2D1600),
    error = CrimsonDeep,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = AlabasterBg,
    onBackground = InkPrimary,
    surface = AlabasterSurface,
    onSurface = InkPrimary,
    surfaceVariant = AlabasterVariant,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9FBFD),
    surfaceContainer = AlabasterVariant,
    surfaceContainerHigh = Color(0xFFE2E8F0),
    surfaceContainerHighest = Color(0xFFD6DFEA),
    outline = AlabasterBorder,
    outlineVariant = Color(0xFFE2E8F0),
)

val VaultXShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

enum class AppThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}

@Composable
fun VaultXTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> VaultXDarkColorScheme
        else -> VaultXLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = VaultXShapes,
        content = content,
    )
}
