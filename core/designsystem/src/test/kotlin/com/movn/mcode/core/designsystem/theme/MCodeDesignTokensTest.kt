package com.movn.mcode.core.designsystem.theme

import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
