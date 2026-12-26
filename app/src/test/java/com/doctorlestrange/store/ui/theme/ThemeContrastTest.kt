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
}
