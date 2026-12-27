package com.doctorlestrange.store.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {

    private fun contrastRatio(a: Color, b: Color): Float {
        val lumA = a.luminance()
        val lumB = b.luminance()
        val lighter = maxOf(lumA, lumB)
        val darker = minOf(lumA, lumB)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    @Test
    fun defaultsAreMaterialYouAndCobalt() {
        assertEquals(AppThemeMode.MATERIAL_YOU, AppThemeMode.fromId(null))
        assertEquals(AppThemeMode.MATERIAL_YOU, AppThemeMode.fromId("unknown_theme"))
        assertEquals(AppAccentPreset.NEUTRAL, AppAccentPreset.fromId("neutral"))
        assertEquals(AppAccentPreset.COBALT, AppAccentPreset.fromId(null))
        assertEquals(AppAccentPreset.COBALT, AppAccentPreset.fromId("unknown_accent"))
        assertEquals(CardDensity.COMFORTABLE, CardDensity.fromId(null))
    }

    @Test
    fun allAccentPresetsMeetAaContrastWithContrastingOnColor() {
        AppAccentPreset.entries.forEach { preset ->
            listOf(preset.darkColor, preset.lightColor).forEach { bg ->
                val fg = contrastingOnColor(bg)
                val ratio = contrastRatio(bg, fg)
                assertTrue(
                    "Expected contrast >= 4.5 for ${preset.name} ($bg) vs $fg, got $ratio",
                    ratio >= 4.5f
                )
            }
        }
    }

    @Test
    fun allStatusColorsMeetAaContrastWithContrastingOnColor() {
        val statusColors = listOf(
            "StatusLiveDark" to StatusLiveDark,
            "StatusLiveLight" to StatusLiveLight,
            "StatusUpdateDark" to StatusUpdateDark,
            "StatusUpdateLight" to StatusUpdateLight,
            "StatusErrorDark" to StatusErrorDark,
            "StatusErrorLight" to StatusErrorLight,
            "AccentPhosphor" to AccentPhosphor
        )
        statusColors.forEach { (name, bg) ->
            val fg = contrastingOnColor(bg)
            val ratio = contrastRatio(bg, fg)
            assertTrue(
                "Expected contrast >= 4.5 for $name vs $fg, got $ratio",
                ratio >= 4.5f
            )
        }
    }

    @Test
    fun contrastingOnColorPicksStrictlyBetterOption() {
        val darkInk = Color(0xFF0A0E17)
        val samples = listOf(
            Color.Black,
            Color.White,
            Color(0xFF7AA2F7),
            Color(0xFF127A62),
            Color(0xFFB4690E),
            Color(0xFFBA2D3E),
            Color(0xFFD0D5DE),
            Color(0xFF3E4652)
        )
        samples.forEach { bg ->
            val chosen = contrastingOnColor(bg)
            val chosenRatio = contrastRatio(bg, chosen)
            val otherRatio = maxOf(contrastRatio(bg, darkInk), contrastRatio(bg, Color.White))
            assertEquals("Expected optimal ink for $bg", otherRatio, chosenRatio, 0.001f)
        }
    }

    @Test
    fun allCustomThemesRespectEveryAccentAndMaintainOpaqueAaContainers() {
        val cases = buildList {
            listOf(
                AppThemeMode.DARK_GRAPHITE,
                AppThemeMode.AMOLED_OBSIDIAN,
                AppThemeMode.EDITORIAL_DAYLIGHT,
                AppThemeMode.TERMINAL_PHOSPHOR
            ).forEach { mode ->
                add(mode to mode.isDark)
            }
            add(AppThemeMode.MATERIAL_YOU to true)
            add(AppThemeMode.MATERIAL_YOU to false)
        }

        for ((mode, systemDark) in cases) {
            for (accent in AppAccentPreset.entries) {
                val (scheme, extended) = buildColorScheme(mode, accent, systemDark)
                val expectedPrimary = accent.colorFor(extended.isDark)

                assertEquals("$mode/$accent primary", expectedPrimary, scheme.primary)
                assertEquals("$mode/$accent secondary tracks primary", expectedPrimary, scheme.secondary)
                assertEquals("$mode/$accent secondaryContainer tracks primaryContainer", scheme.primaryContainer, scheme.secondaryContainer)
                assertEquals("$mode/$accent onSecondaryContainer tracks onPrimaryContainer", scheme.onPrimaryContainer, scheme.onSecondaryContainer)

                assertEquals("$mode/$accent primaryContainer opaque", 1f, scheme.primaryContainer.alpha, 0.001f)
                assertEquals("$mode/$accent secondaryContainer opaque", 1f, scheme.secondaryContainer.alpha, 0.001f)
                assertEquals("$mode/$accent tertiaryContainer opaque", 1f, scheme.tertiaryContainer.alpha, 0.001f)
                assertEquals("$mode/$accent errorContainer opaque", 1f, scheme.errorContainer.alpha, 0.001f)

                val pairs = listOf(
                    "onPrimary/primary" to (scheme.onPrimary to scheme.primary),
                    "onPrimaryContainer/primaryContainer" to (scheme.onPrimaryContainer to scheme.primaryContainer),
                    "onSecondaryContainer/secondaryContainer" to (scheme.onSecondaryContainer to scheme.secondaryContainer),
                    "onTertiaryContainer/tertiaryContainer" to (scheme.onTertiaryContainer to scheme.tertiaryContainer),
                    "onErrorContainer/errorContainer" to (scheme.onErrorContainer to scheme.errorContainer),
                    "onSurface/background" to (scheme.onSurface to scheme.background)
                )
                for ((label, pair) in pairs) {
                    val ratio = contrastRatio(pair.first, pair.second)
                    assertTrue(
                        "Expected $mode/$accent $label contrast >= 4.5, got $ratio",
                        ratio >= 4.5f
                    )
                }
            }
        }
    }
}
