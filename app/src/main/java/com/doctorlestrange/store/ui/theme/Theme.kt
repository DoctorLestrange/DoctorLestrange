package com.doctorlestrange.store.ui.theme

import android.app.Activity
import android.os.Build
import androidx.core.graphics.drawable.toDrawable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class AppThemeMode(val id: String, val label: String, val subtitle: String, val isDark: Boolean) {
    MATERIAL_YOU("material_you", "Material You", "Follows device wallpaper colors", true),
    DARK_GRAPHITE("dark_graphite", "Dark Graphite", "Matte charcoal studio", true),
    AMOLED_OBSIDIAN("amoled_obsidian", "AMOLED Obsidian", "True black high-contrast OLED", true),
    EDITORIAL_DAYLIGHT("editorial_daylight", "Editorial Daylight", "Crisp light surface & slate ink", false),
    TERMINAL_PHOSPHOR("terminal_phosphor", "Terminal Phosphor", "Deep pine slate studio", true);

    companion object {
        fun fromId(id: String?): AppThemeMode = entries.firstOrNull { it.id == id } ?: MATERIAL_YOU
    }
}

enum class AppAccentPreset(
    val id: String,
    val label: String,
    val darkColor: Color,
    val lightColor: Color
) {
    COBALT("cobalt", "Cobalt", AccentCobalt, AccentCobaltLight),
    EMERALD("emerald", "Emerald", AccentEmerald, AccentEmeraldLight),
    AMBER("amber", "Amber", AccentAmber, AccentAmberLight),
    VIOLET("violet", "Violet", AccentViolet, AccentVioletLight),
    CORAL("coral", "Coral", AccentCoral, AccentCoralLight),
    NEUTRAL("neutral", "Neutral", AccentNeutral, AccentNeutralLight);

    fun colorFor(isDark: Boolean): Color = if (isDark) darkColor else lightColor

    companion object {
        fun fromId(id: String?): AppAccentPreset = entries.firstOrNull { it.id == id } ?: COBALT
    }
}

enum class CardDensity(val id: String, val label: String) {
    COMFORTABLE("comfortable", "Comfortable"),
    COMPACT("compact", "Compact");

    companion object {
        fun fromId(id: String?): CardDensity = entries.firstOrNull { it.id == id } ?: COMFORTABLE
    }
}

/**
 * Returns whichever foreground ink (dark obsidian vs pure white) achieves the strictly
 * higher WCAG 2.1 contrast ratio against [background].
 */
fun contrastingOnColor(background: Color): Color {
    val bgLum = background.luminance()
    val darkInk = Color(0xFF0A0E17)
    val darkLum = darkInk.luminance()
    val contrastWithWhite = (1.0f + 0.05f) / (bgLum + 0.05f)
    val contrastWithDark = (maxOf(bgLum, darkLum) + 0.05f) / (minOf(bgLum, darkLum) + 0.05f)
    return if (contrastWithDark >= contrastWithWhite) darkInk else Color.White
}

@Immutable
data class ExtendedStudioColors(
    val statusLive: Color,
    val onStatusLive: Color,
    val statusUpdate: Color,
    val onStatusUpdate: Color,
    val statusError: Color,
    val onStatusError: Color,
    val statusArchived: Color,
    val hairline: Color,
    val cardSurface: Color,
    val isDark: Boolean
)

val LocalStudioColors = staticCompositionLocalOf {
    ExtendedStudioColors(
        statusLive = StatusLiveDark,
        onStatusLive = contrastingOnColor(StatusLiveDark),
        statusUpdate = StatusUpdateDark,
        onStatusUpdate = contrastingOnColor(StatusUpdateDark),
        statusError = StatusErrorDark,
        onStatusError = contrastingOnColor(StatusErrorDark),
        statusArchived = StatusArchivedDark,
        hairline = GraphiteOutlineVariant,
        cardSurface = GraphiteSurfaceContainer,
        isDark = true
    )
}

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

/**
 * Builds an opaque tonal container color and a high-contrast foreground color for Material 3
 * roles (`primaryContainer`, `secondaryContainer`, `tertiaryContainer`, `errorContainer`).
 */
private fun tonalContainerPair(
    surfaceBase: Color,
    accent: Color,
    isDark: Boolean
): Pair<Color, Color> {
    val container = if (isDark) {
        lerp(surfaceBase, accent, 0.20f)
    } else {
        lerp(surfaceBase, accent, 0.13f)
    }
    val onContainer = if (isDark) {
        lerp(accent, Color.White, 0.30f)
    } else {
        lerp(accent, Color.Black, 0.28f)
    }
    return container to onContainer
}

private fun buildDaylightScheme(accent: AppAccentPreset): Pair<ColorScheme, ExtendedStudioColors> {
    val primary = accent.lightColor
    val onPrimary = contrastingOnColor(primary)
    val (accentContainer, onAccentContainer) = tonalContainerPair(DaylightSurfaceLowest, primary, isDark = false)
    val (tertiaryContainer, onTertiaryContainer) = tonalContainerPair(DaylightSurfaceLowest, StatusUpdateLight, isDark = false)
    val (errorContainer, onErrorContainer) = tonalContainerPair(DaylightSurfaceLowest, StatusErrorLight, isDark = false)
    val scheme = lightColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = accentContainer,
        onPrimaryContainer = onAccentContainer,
        secondary = primary,
        onSecondary = onPrimary,
        secondaryContainer = accentContainer,
        onSecondaryContainer = onAccentContainer,
        tertiary = StatusUpdateLight,
        onTertiary = contrastingOnColor(StatusUpdateLight),
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        error = StatusErrorLight,
        onError = contrastingOnColor(StatusErrorLight),
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
        background = DaylightBackground,
        onBackground = DaylightOnSurface,
        surface = DaylightSurfaceLow,
        onSurface = DaylightOnSurface,
        surfaceVariant = DaylightSurface,
        onSurfaceVariant = DaylightOnSurfaceVariant,
        surfaceContainerLowest = DaylightSurfaceLowest,
        surfaceContainerLow = DaylightSurfaceLow,
        surfaceContainer = DaylightSurfaceContainer,
        surfaceContainerHigh = DaylightSurfaceHigh,
        surfaceContainerHighest = DaylightSurfaceHighest,
        outline = DaylightOutline,
        outlineVariant = DaylightOutlineVariant
    )
    return scheme to ExtendedStudioColors(
        statusLive = StatusLiveLight,
        onStatusLive = contrastingOnColor(StatusLiveLight),
        statusUpdate = StatusUpdateLight,
        onStatusUpdate = contrastingOnColor(StatusUpdateLight),
        statusError = StatusErrorLight,
        onStatusError = contrastingOnColor(StatusErrorLight),
        statusArchived = StatusArchivedLight,
        hairline = DaylightOutlineVariant,
        cardSurface = DaylightSurfaceLowest,
        isDark = false
    )
}

private fun buildGraphiteScheme(accent: AppAccentPreset): Pair<ColorScheme, ExtendedStudioColors> {
    val primary = accent.darkColor
    val onPrimary = contrastingOnColor(primary)
    val (accentContainer, onAccentContainer) = tonalContainerPair(GraphiteSurfaceContainer, primary, isDark = true)
    val (tertiaryContainer, onTertiaryContainer) = tonalContainerPair(GraphiteSurfaceContainer, StatusUpdateDark, isDark = true)
    val (errorContainer, onErrorContainer) = tonalContainerPair(GraphiteSurfaceContainer, StatusErrorDark, isDark = true)
    val scheme = darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = accentContainer,
        onPrimaryContainer = onAccentContainer,
        secondary = primary,
        onSecondary = onPrimary,
        secondaryContainer = accentContainer,
        onSecondaryContainer = onAccentContainer,
        tertiary = StatusUpdateDark,
        onTertiary = contrastingOnColor(StatusUpdateDark),
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        error = StatusErrorDark,
        onError = contrastingOnColor(StatusErrorDark),
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
        background = GraphiteBackground,
        onBackground = GraphiteOnSurface,
        surface = GraphiteSurfaceLow,
        onSurface = GraphiteOnSurface,
        surfaceVariant = GraphiteSurface,
        onSurfaceVariant = GraphiteOnSurfaceVariant,
        surfaceContainerLowest = GraphiteSurfaceLowest,
        surfaceContainerLow = GraphiteSurfaceLow,
        surfaceContainer = GraphiteSurfaceContainer,
        surfaceContainerHigh = GraphiteSurfaceHigh,
        surfaceContainerHighest = GraphiteSurfaceHighest,
        outline = GraphiteOutline,
        outlineVariant = GraphiteOutlineVariant
    )
    return scheme to ExtendedStudioColors(
        statusLive = StatusLiveDark,
        onStatusLive = contrastingOnColor(StatusLiveDark),
        statusUpdate = StatusUpdateDark,
        onStatusUpdate = contrastingOnColor(StatusUpdateDark),
        statusError = StatusErrorDark,
        onStatusError = contrastingOnColor(StatusErrorDark),
        statusArchived = StatusArchivedDark,
        hairline = GraphiteOutlineVariant,
        cardSurface = GraphiteSurfaceContainer,
        isDark = true
    )
}

internal fun buildColorScheme(
    mode: AppThemeMode,
    accent: AppAccentPreset,
    systemDark: Boolean
): Pair<ColorScheme, ExtendedStudioColors> {
    return when (mode) {
        AppThemeMode.EDITORIAL_DAYLIGHT -> buildDaylightScheme(accent)

        AppThemeMode.AMOLED_OBSIDIAN -> {
            val primary = accent.darkColor
            val onPrimary = contrastingOnColor(primary)
            val (accentContainer, onAccentContainer) = tonalContainerPair(AmoledSurfaceContainer, primary, isDark = true)
            val (tertiaryContainer, onTertiaryContainer) = tonalContainerPair(AmoledSurfaceContainer, StatusUpdateDark, isDark = true)
            val (errorContainer, onErrorContainer) = tonalContainerPair(AmoledSurfaceContainer, StatusErrorDark, isDark = true)
            val scheme = darkColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = accentContainer,
                onPrimaryContainer = onAccentContainer,
                secondary = primary,
                onSecondary = onPrimary,
                secondaryContainer = accentContainer,
                onSecondaryContainer = onAccentContainer,
                tertiary = StatusUpdateDark,
                onTertiary = contrastingOnColor(StatusUpdateDark),
                tertiaryContainer = tertiaryContainer,
                onTertiaryContainer = onTertiaryContainer,
                error = StatusErrorDark,
                onError = contrastingOnColor(StatusErrorDark),
                errorContainer = errorContainer,
                onErrorContainer = onErrorContainer,
                background = AmoledBackground,
                onBackground = GraphiteOnSurface,
                surface = AmoledSurfaceLow,
                onSurface = GraphiteOnSurface,
                surfaceVariant = AmoledSurface,
                onSurfaceVariant = GraphiteOnSurfaceVariant,
                surfaceContainerLowest = AmoledBackground,
                surfaceContainerLow = AmoledSurfaceLow,
                surfaceContainer = AmoledSurfaceContainer,
                surfaceContainerHigh = AmoledSurfaceHigh,
                surfaceContainerHighest = GraphiteSurfaceHigh,
                outline = GraphiteOutline,
                outlineVariant = AmoledOutlineVariant
            )
            scheme to ExtendedStudioColors(
                statusLive = StatusLiveDark,
                onStatusLive = contrastingOnColor(StatusLiveDark),
                statusUpdate = StatusUpdateDark,
                onStatusUpdate = contrastingOnColor(StatusUpdateDark),
                statusError = StatusErrorDark,
                onStatusError = contrastingOnColor(StatusErrorDark),
                statusArchived = StatusArchivedDark,
                hairline = AmoledOutlineVariant,
                cardSurface = AmoledSurfaceContainer,
                isDark = true
            )
        }

        AppThemeMode.TERMINAL_PHOSPHOR -> {
            val primary = accent.darkColor
            val onPrimary = contrastingOnColor(primary)
            val (accentContainer, onAccentContainer) = tonalContainerPair(TerminalSurfaceContainer, primary, isDark = true)
            val (tertiaryContainer, onTertiaryContainer) = tonalContainerPair(TerminalSurfaceContainer, AccentAmber, isDark = true)
            val (errorContainer, onErrorContainer) = tonalContainerPair(TerminalSurfaceContainer, StatusErrorDark, isDark = true)
            val scheme = darkColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = accentContainer,
                onPrimaryContainer = onAccentContainer,
                secondary = primary,
                onSecondary = onPrimary,
                secondaryContainer = accentContainer,
                onSecondaryContainer = onAccentContainer,
                tertiary = AccentAmber,
                onTertiary = contrastingOnColor(AccentAmber),
                tertiaryContainer = tertiaryContainer,
                onTertiaryContainer = onTertiaryContainer,
                error = StatusErrorDark,
                onError = contrastingOnColor(StatusErrorDark),
                errorContainer = errorContainer,
                onErrorContainer = onErrorContainer,
                background = TerminalBackground,
                onBackground = TerminalOnSurface,
                surface = TerminalSurfaceLow,
                onSurface = TerminalOnSurface,
                surfaceVariant = TerminalSurface,
                onSurfaceVariant = TerminalOnSurfaceVariant,
                surfaceContainerLowest = Color(0xFF060A08),
                surfaceContainerLow = TerminalSurfaceLow,
                surfaceContainer = TerminalSurfaceContainer,
                surfaceContainerHigh = TerminalSurfaceHigh,
                surfaceContainerHighest = Color(0xFF24352C),
                outline = Color(0xFF345042),
                outlineVariant = TerminalOutlineVariant
            )
            scheme to ExtendedStudioColors(
                statusLive = AccentPhosphor,
                onStatusLive = contrastingOnColor(AccentPhosphor),
                statusUpdate = AccentAmber,
                onStatusUpdate = contrastingOnColor(AccentAmber),
                statusError = StatusErrorDark,
                onStatusError = contrastingOnColor(StatusErrorDark),
                statusArchived = Color(0xFF6B8577),
                hairline = TerminalOutlineVariant,
                cardSurface = TerminalSurfaceContainer,
                isDark = true
            )
        }

        AppThemeMode.DARK_GRAPHITE -> buildGraphiteScheme(accent)

        // Fallback on Android 11 and below respects system light/dark mode instead of forcing dark.
        AppThemeMode.MATERIAL_YOU -> {
            if (systemDark) buildGraphiteScheme(accent) else buildDaylightScheme(accent)
        }
    }
}

@Composable
fun DoctorLestrangeTheme(
    themeMode: AppThemeMode = AppThemeMode.MATERIAL_YOU,
    accentPreset: AppAccentPreset = AppAccentPreset.COBALT,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val (colorScheme, extended) = remember(themeMode, accentPreset, systemDark, context) {
        if (themeMode == AppThemeMode.MATERIAL_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (systemDark) {
                val dynScheme = dynamicDarkColorScheme(context)
                dynScheme to ExtendedStudioColors(
                    statusLive = StatusLiveDark,
                    onStatusLive = contrastingOnColor(StatusLiveDark),
                    statusUpdate = StatusUpdateDark,
                    onStatusUpdate = contrastingOnColor(StatusUpdateDark),
                    statusError = StatusErrorDark,
                    onStatusError = contrastingOnColor(StatusErrorDark),
                    statusArchived = StatusArchivedDark,
                    hairline = dynScheme.outlineVariant,
                    cardSurface = dynScheme.surfaceContainer,
                    isDark = true
                )
            } else {
                val dynScheme = dynamicLightColorScheme(context)
                dynScheme to ExtendedStudioColors(
                    statusLive = StatusLiveLight,
                    onStatusLive = contrastingOnColor(StatusLiveLight),
                    statusUpdate = StatusUpdateLight,
                    onStatusUpdate = contrastingOnColor(StatusUpdateLight),
                    statusError = StatusErrorLight,
                    onStatusError = contrastingOnColor(StatusErrorLight),
                    statusArchived = StatusArchivedLight,
                    hairline = dynScheme.outlineVariant,
                    cardSurface = dynScheme.surfaceContainerLowest,
                    isDark = false
                )
            }
        } else {
            buildColorScheme(themeMode, accentPreset, systemDark = systemDark)
        }
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        val bgArgb = colorScheme.background.toArgb()
        val isDark = extended.isDark
        LaunchedEffect(view, bgArgb, isDark) {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.setBackgroundDrawable(bgArgb.toDrawable())
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    @Suppress("DEPRECATION")
                    window.statusBarColor = Color.Transparent.toArgb()
                    @Suppress("DEPRECATION")
                    window.navigationBarColor = Color.Transparent.toArgb()
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    CompositionLocalProvider(LocalStudioColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StudioTypography,
            shapes = StudioShapes,
            content = content
        )
    }
}
