package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.data.local.LauncherThemePreset

private fun buildDarkScheme(
    primary: Color,
    primaryContainer: Color,
    secondary: Color,
    secondaryContainer: Color,
    background: Color,
    surface: Color,
    surfaceCard: Color,
    surfaceElevated: Color,
    surfaceHighest: Color,
    outline: Color,
    consoleBg: Color,
): ColorScheme = darkColorScheme(
    primary = primary,
    onPrimary = background,
    primaryContainer = primaryContainer,
    onPrimaryContainer = TextPrimary,
    secondary = secondary,
    onSecondary = background,
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = secondary,
    tertiary = StatusEmerald,
    onTertiary = background,
    tertiaryContainer = StatusEmeraldContainer,
    onTertiaryContainer = StatusEmerald,
    background = background,
    onBackground = TextPrimary,
    surface = surface,
    onSurface = TextPrimary,
    surfaceVariant = surfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = consoleBg,
    surfaceContainerLow = surface,
    surfaceContainer = surfaceCard,
    surfaceContainerHigh = surfaceElevated,
    surfaceContainerHighest = surfaceHighest,
    outline = outline,
    outlineVariant = surfaceHighest,
    error = StatusRose,
    onError = background,
    errorContainer = StatusRoseContainer,
    onErrorContainer = StatusRose,
)

private val RoyalDarkColorScheme = buildDarkScheme(
    primary = RoyalViolet,
    primaryContainer = AmethystContainer,
    secondary = CrystalLavender,
    secondaryContainer = DeepAmethyst,
    background = VoidObsidian,
    surface = DeepObsidian,
    surfaceCard = SurfaceCard,
    surfaceElevated = SurfaceElevated,
    surfaceHighest = SurfaceHighest,
    outline = BorderHairline,
    consoleBg = ConsoleBackground,
)

private val EmeraldForestScheme = buildDarkScheme(
    primary = Color(0xFF34D399),
    primaryContainer = Color(0xFF144232),
    secondary = Color(0xFFA7F3D0),
    secondaryContainer = Color(0xFF102E24),
    background = Color(0xFF0C1411),
    surface = Color(0xFF111C18),
    surfaceCard = Color(0xFF16251F),
    surfaceElevated = Color(0xFF1D3028),
    surfaceHighest = Color(0xFF263E34),
    outline = Color(0xFF315244),
    consoleBg = Color(0xFF080D0B),
)

private val ShaderSunsetScheme = buildDarkScheme(
    primary = Color(0xFFF59E0B),
    primaryContainer = Color(0xFF47300E),
    secondary = Color(0xFFFDE68A),
    secondaryContainer = Color(0xFF33220B),
    background = Color(0xFF17110D),
    surface = Color(0xFF1E1712),
    surfaceCard = Color(0xFF261D17),
    surfaceElevated = Color(0xFF30241C),
    surfaceHighest = Color(0xFF3D2E24),
    outline = Color(0xFF523E30),
    consoleBg = Color(0xFF0F0B08),
)

private val ArcticFrostScheme = buildDarkScheme(
    primary = Color(0xFF38BDF8),
    primaryContainer = Color(0xFF11384D),
    secondary = Color(0xFFBAE6FD),
    secondaryContainer = Color(0xFF0E2938),
    background = Color(0xFF0B121B),
    surface = Color(0xFF101A26),
    surfaceCard = Color(0xFF162333),
    surfaceElevated = Color(0xFF1C2D42),
    surfaceHighest = Color(0xFF253B54),
    outline = Color(0xFF314D6D),
    consoleBg = Color(0xFF070C12),
)

private val CrimsonNetherScheme = buildDarkScheme(
    primary = Color(0xFFFB7185),
    primaryContainer = Color(0xFF4A1B27),
    secondary = Color(0xFFFECDD3),
    secondaryContainer = Color(0xFF34141D),
    background = Color(0xFF160C11),
    surface = Color(0xFF1E1118),
    surfaceCard = Color(0xFF27161F),
    surfaceElevated = Color(0xFF321C27),
    surfaceHighest = Color(0xFF402432),
    outline = Color(0xFF543042),
    consoleBg = Color(0xFF0E070B),
)

private val OledPureScheme = buildDarkScheme(
    primary = Color(0xFF9F85FF),
    primaryContainer = Color(0xFF2A2152),
    secondary = Color(0xFFD8CEFF),
    secondaryContainer = Color(0xFF1D173A),
    background = Color(0xFF000000),
    surface = Color(0xFF0A0A0F),
    surfaceCard = Color(0xFF12121A),
    surfaceElevated = Color(0xFF1A1A26),
    surfaceHighest = Color(0xFF242433),
    outline = Color(0xFF33304A),
    consoleBg = Color(0xFF000000),
)

@Composable
fun RoyalLauncherTheme(
    themePreset: LauncherThemePreset = LauncherThemePreset.ROYAL_OBSIDIAN,
    content: @Composable () -> Unit,
) {
    val scheme = when (themePreset) {
        LauncherThemePreset.ROYAL_OBSIDIAN -> RoyalDarkColorScheme
        LauncherThemePreset.EMERALD_FOREST -> EmeraldForestScheme
        LauncherThemePreset.SHADER_SUNSET -> ShaderSunsetScheme
        LauncherThemePreset.ARCTIC_FROST -> ArcticFrostScheme
        LauncherThemePreset.CRIMSON_NETHER -> CrimsonNetherScheme
        LauncherThemePreset.OLED_PURE -> OledPureScheme
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = RoyalTypography,
        shapes = RoyalShapes,
        content = content,
    )
}
