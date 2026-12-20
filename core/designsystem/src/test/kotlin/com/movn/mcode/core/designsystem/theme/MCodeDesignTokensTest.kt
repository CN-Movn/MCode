package com.movn.mcode.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class MCodeDesignTokensTest {
    @Test
    fun `legacy theme keys map onto the confirmed light dark system scope`() {
        assertFalse(mcodeDarkThemeForLegacyPreference("light", systemDark = true))
        assertFalse(mcodeDarkThemeForLegacyPreference("auto", systemDark = false))
        assertTrue(mcodeDarkThemeForLegacyPreference("auto", systemDark = true))
        assertTrue(mcodeDarkThemeForLegacyPreference("dynamic", systemDark = true))
        assertTrue(mcodeDarkThemeForLegacyPreference("dark", systemDark = false))
        assertTrue(mcodeDarkThemeForLegacyPreference("zinc", systemDark = false))
        assertTrue(mcodeDarkThemeForLegacyPreference("midnight", systemDark = false))
        assertTrue(mcodeDarkThemeForLegacyPreference("claude", systemDark = false))
        assertTrue(mcodeDarkThemeForLegacyPreference("ghostty", systemDark = false))
        assertTrue(mcodeDarkThemeForLegacyPreference(null, systemDark = true))
    }

    @Test
    fun `light and dark palettes expose distinct semantic surfaces and primary text`() {
        assertFalse(LightMCodeColors.isDark)
        assertTrue(DarkMCodeColors.isDark)
        assertTrue(LightMCodeColors.canvas != DarkMCodeColors.canvas)
        assertTrue(LightMCodeColors.textPrimary != LightMCodeColors.canvas)
        assertTrue(DarkMCodeColors.textPrimary != DarkMCodeColors.canvas)
        assertTrue(LightMCodeColors.userBubble != LightMCodeColors.assistantBubble)
        assertTrue(DarkMCodeColors.userBubble != DarkMCodeColors.assistantBubble)
        assertTrue(LightMCodeColors.accentSoft != LightMCodeColors.surfaceStrong)
        assertTrue(DarkMCodeColors.accentSoft != DarkMCodeColors.surfaceStrong)
    }

    @Test
    fun `typography scales with the app font preference while staying bounded`() {
        val normal = mcodeTypography(uiFontSize = 16)
        val large = mcodeTypography(uiFontSize = 20)
        assertEquals(16.sp, normal.body.fontSize)
        assertEquals(20.sp, large.body.fontSize)
        assertEquals(32.sp, normal.display.fontSize)

        val clampedLow = mcodeTypography(uiFontSize = 1)
        val clampedHigh = mcodeTypography(uiFontSize = 100)
        assertEquals(12.sp, clampedLow.body.fontSize)
        assertEquals(24.sp, clampedHigh.body.fontSize)
    }

    @Test
    fun `accent system is monochrome and contains no legacy bright blue`() {
        val legacyBlue = Color(0xFF0A84FF)
        listOf(LightMCodeColors, DarkMCodeColors).forEach { colors ->
            val palette = if (colors.isDark) "dark" else "light"
            listOf(
                "accent" to colors.accent,
                "accentPressed" to colors.accentPressed,
                "onAccent" to colors.onAccent,
                "accentSoft" to colors.accentSoft,
                "userBubble" to colors.userBubble,
                "userBubbleText" to colors.userBubbleText,
                "focusRing" to colors.focusRing,
            ).forEach { (name, color) ->
                val channels = listOf(color.red, color.green, color.blue)
                val spread = channels.max() - channels.min()
                assertTrue(
                    "$palette $name should be a neutral monochrome value (RGB spread=$spread)",
                    spread <= 0.04f,
                )
            }
            assertNotEquals("$palette accent must not be legacy blue", legacyBlue, colors.accent)
            assertTrue(
                "$palette accent must not be blue-dominant",
                colors.accent.blue <= colors.accent.red + 0.04f,
            )
            assertTrue("$palette focusRing needs visible alpha", colors.focusRing.alpha >= 0.5f)
        }
        assertTrue("light accent should be near-black", relativeLuminance(LightMCodeColors.accent) < 0.05)
        assertTrue("dark accent should be near-white", relativeLuminance(DarkMCodeColors.accent) > 0.8)
    }

    @Test
    fun `text actions and semantic status pairs meet WCAG AA contrast in both themes`() {
        listOf(LightMCodeColors, DarkMCodeColors).forEach { colors ->
            val palette = if (colors.isDark) "dark" else "light"
            val requiredPairs =
                listOf(
                    "textPrimary/canvas" to (colors.textPrimary to colors.canvas),
                    "textSecondary/canvas" to (colors.textSecondary to colors.canvas),
                    "textTertiary/canvas" to (colors.textTertiary to colors.canvas),
                    "textPrimary/surfaceMuted" to (colors.textPrimary to colors.surfaceMuted),
                    "textSecondary/surfaceMuted" to (colors.textSecondary to colors.surfaceMuted),
                    "textTertiary/surfaceMuted" to (colors.textTertiary to colors.surfaceMuted),
                    "accent/canvas" to (colors.accent to colors.canvas),
                    "onAccent/accent" to (colors.onAccent to colors.accent),
                    "onAccent/accentPressed" to (colors.onAccent to colors.accentPressed),
                    "accent/accentSoft" to (colors.accent to colors.accentSoft),
                    "userBubbleText/userBubble" to (colors.userBubbleText to colors.userBubble),
                    "success/successSoft" to (colors.success to colors.successSoft),
                    "warning/warningSoft" to (colors.warning to colors.warningSoft),
                    "error/errorSoft" to (colors.error to colors.errorSoft),
                    "success/canvas" to (colors.success to colors.canvas),
                    "warning/canvas" to (colors.warning to colors.canvas),
                    "error/canvas" to (colors.error to colors.canvas),
                )
            requiredPairs.forEach { (name, pair) ->
                val ratio = contrastRatio(pair.first, pair.second)
                assertTrue(
                    "$palette $name contrast $ratio is below 4.5",
                    ratio >= 4.5,
                )
            }
        }
    }

    @Test
    fun `semantic status and category colours stay meaningful and accessible`() {
        listOf(LightMCodeColors, DarkMCodeColors).forEach { colors ->
            val palette = if (colors.isDark) "dark" else "light"
            assertNotEquals(colors.success, colors.warning)
            assertNotEquals(colors.warning, colors.error)
            assertNotEquals(colors.success, colors.error)
            assertNotEquals(colors.accent, colors.success)
            assertTrue("$palette success should read green", colors.success.green > colors.success.red)
            assertTrue("$palette warning should read warm", colors.warning.red > colors.warning.blue)
            assertTrue("$palette error should read red", colors.error.red > colors.error.green)

            val categories =
                listOf(
                    "categoryProject" to colors.categoryProject,
                    "categoryFiles" to colors.categoryFiles,
                    "categorySubscription" to colors.categorySubscription,
                    "categoryTerminal" to colors.categoryTerminal,
                    "categoryGit" to colors.categoryGit,
                    "categoryScheduled" to colors.categoryScheduled,
                    "categoryMcp" to colors.categoryMcp,
                )
            assertEquals("$palette category colours must stay distinct", 7, categories.map { it.second }.toSet().size)
            categories.forEach { (name, color) ->
                listOf("canvas" to colors.canvas, "surfaceMuted" to colors.surfaceMuted).forEach { (surfaceName, surface) ->
                    val ratio = contrastRatio(color, surface)
                    assertTrue(
                        "$palette $name/$surfaceName contrast $ratio is below 3.0",
                        ratio >= 3.0,
                    )
                }
            }
        }
    }

    @Test
    fun `material colour scheme maps every slot to monochrome mcode tokens`() {
        val light = mcodeMaterialColorScheme(LightMCodeColors)
        val dark = mcodeMaterialColorScheme(DarkMCodeColors)

        listOf(
            "light" to (LightMCodeColors to light),
            "dark" to (DarkMCodeColors to dark),
        ).forEach { (palette, pair) ->
            val (colors, scheme) = pair
            assertEquals("$palette primary", colors.accent, scheme.primary)
            assertEquals("$palette onPrimary", colors.onAccent, scheme.onPrimary)
            assertEquals("$palette primaryContainer", colors.accentSoft, scheme.primaryContainer)
            assertEquals("$palette onPrimaryContainer", colors.accent, scheme.onPrimaryContainer)
            assertEquals("$palette secondary", colors.textPrimary, scheme.secondary)
            assertEquals("$palette onSecondary", colors.canvas, scheme.onSecondary)
            assertEquals("$palette secondaryContainer", colors.surfaceStrong, scheme.secondaryContainer)
            assertEquals("$palette onSecondaryContainer", colors.textPrimary, scheme.onSecondaryContainer)
            assertEquals("$palette tertiary", colors.accent, scheme.tertiary)
            assertEquals("$palette onTertiary", colors.onAccent, scheme.onTertiary)
            assertEquals("$palette background", colors.canvas, scheme.background)
            assertEquals("$palette surface", colors.surfaceRaised, scheme.surface)
            assertEquals("$palette onSurface", colors.textPrimary, scheme.onSurface)
            assertEquals("$palette surfaceVariant", colors.surfaceStrong, scheme.surfaceVariant)
            assertEquals("$palette onSurfaceVariant", colors.textSecondary, scheme.onSurfaceVariant)
            assertEquals("$palette surfaceTint", colors.surfaceRaised, scheme.surfaceTint)
            assertEquals("$palette error", colors.error, scheme.error)
            assertEquals("$palette onError", colors.onAccent, scheme.onError)
            assertEquals("$palette errorContainer", colors.errorSoft, scheme.errorContainer)
            assertEquals("$palette onErrorContainer", colors.error, scheme.onErrorContainer)
            assertEquals("$palette outline", colors.cardBorder, scheme.outline)
            assertEquals("$palette outlineVariant", colors.divider, scheme.outlineVariant)
            assertEquals("$palette scrim", colors.scrim, scheme.scrim)

            assertNoMaterialDefaultPurpleLeak(palette, scheme)
        }
        assertEquals("dark scheme must use dark palette", DarkMCodeColors.accent, dark.primary)
        assertNotEquals("light and dark schemes differ", light.primary, dark.primary)
    }

    private fun assertNoMaterialDefaultPurpleLeak(palette: String, scheme: ColorScheme) {
        val forbidden =
            setOf(
                Color(0xFF6750A4), // Material baseline purple primary
                Color(0xFFE8DEF8), // Material baseline primaryContainer
                Color(0xFF625B71), // Material baseline secondary
                Color(0xFF7D5260), // Material baseline tertiary
                Color(0xFFD0BCFF), // Material dark primary
                Color(0xFF0A84FF), // legacy MCode blue
                Color(0xFF4DA3FF), // legacy dark MCode blue
            )
        val slots =
            listOf(
                scheme.primary,
                scheme.onPrimary,
                scheme.primaryContainer,
                scheme.onPrimaryContainer,
                scheme.inversePrimary,
                scheme.secondary,
                scheme.onSecondary,
                scheme.secondaryContainer,
                scheme.onSecondaryContainer,
                scheme.tertiary,
                scheme.onTertiary,
                scheme.tertiaryContainer,
                scheme.onTertiaryContainer,
                scheme.background,
                scheme.onBackground,
                scheme.surface,
                scheme.onSurface,
                scheme.surfaceVariant,
                scheme.onSurfaceVariant,
                scheme.surfaceTint,
                scheme.inverseSurface,
                scheme.inverseOnSurface,
                scheme.error,
                scheme.onError,
                scheme.errorContainer,
                scheme.onErrorContainer,
                scheme.outline,
                scheme.outlineVariant,
                scheme.scrim,
                scheme.surfaceBright,
                scheme.surfaceContainer,
                scheme.surfaceContainerHigh,
                scheme.surfaceContainerHighest,
                scheme.surfaceContainerLow,
                scheme.surfaceContainerLowest,
                scheme.surfaceDim,
            )
        slots.forEach { color ->
            assertFalse("$palette Material scheme leaked default palette color $color", color in forbidden)
        }
        assertTrue("$palette primary must be neutral", isNeutral(scheme.primary))
        assertTrue("$palette secondaryContainer must be neutral", isNeutral(scheme.secondaryContainer))
        assertTrue("$palette tertiary must be neutral", isNeutral(scheme.tertiary))
        assertTrue("$palette surfaceTint must be neutral", isNeutral(scheme.surfaceTint))
    }

    private fun isNeutral(color: Color): Boolean {
        val channels = listOf(color.red, color.green, color.blue)
        return (channels.max() - channels.min()) <= 0.04f
    }

    private fun relativeLuminance(color: Color): Double {
        fun linear(channel: Float): Double {
            val value = channel.toDouble()
            return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(color.red) + 0.7152 * linear(color.green) + 0.0722 * linear(color.blue)
    }

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }
}
