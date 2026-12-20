package com.movn.mcode.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Semantic color tokens for MCode UI 2.0. Screens and components must read these tokens instead of
 * hard-coding palette values, so light/dark parity stays verifiable component by component.
 */
@Immutable
data class MCodeColors(
    val canvas: Color,
    val surfaceMuted: Color,
    val surfaceRaised: Color,
    val surfaceStrong: Color,
    val cardBorder: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentPressed: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val userBubble: Color,
    val userBubbleText: Color,
    val assistantBubble: Color,
    val scrim: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val error: Color,
    val errorSoft: Color,
    val codeSurface: Color,
    val focusRing: Color,
    val categoryProject: Color,
    val categoryFiles: Color,
    val categorySubscription: Color,
    val categoryTerminal: Color,
    val categoryGit: Color,
    val categoryScheduled: Color,
    val categoryMcp: Color,
    val isDark: Boolean,
)

/**
 * v3 monochrome accent system: primary actions, selected states, focus rings and user bubbles are
 * neutral ink/paper values instead of bright blue. Semantic success/warning/error and the category
 * palette remain chromatic so status and grouping still carry meaning.
 */
val LightMCodeColors =
    MCodeColors(
        canvas = Color(0xFFFFFFFF),
        surfaceMuted = Color(0xFFF5F5F7),
        surfaceRaised = Color(0xFFFFFFFF),
        surfaceStrong = Color(0xFFEBEBEF),
        cardBorder = Color(0xFFE6E6EA),
        divider = Color(0xFFECECF0),
        textPrimary = Color(0xFF0D0D10),
        textSecondary = Color(0xFF5E5E66),
        textTertiary = Color(0xFF6F6F77),
        accent = Color(0xFF111114),
        accentPressed = Color(0xFF2C2C32),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFDEDEE3),
        userBubble = Color(0xFFEAEAEE),
        userBubbleText = Color(0xFF0D0D10),
        assistantBubble = Color(0xFFF4F4F6),
        scrim = Color(0x3D000000),
        success = Color(0xFF0E7A3F),
        successSoft = Color(0xFFE7F6EE),
        warning = Color(0xFF9C5200),
        warningSoft = Color(0xFFFFF3E3),
        error = Color(0xFFC0262B),
        errorSoft = Color(0xFFFDECEC),
        codeSurface = Color(0xFFF0F0F3),
        focusRing = Color(0x99111114),
        categoryProject = Color(0xFF2565C7),
        categoryFiles = Color(0xFF995C00),
        categorySubscription = Color(0xFF5F4FD0),
        categoryTerminal = Color(0xFF34343A),
        categoryGit = Color(0xFFB5481C),
        categoryScheduled = Color(0xFF6249D9),
        categoryMcp = Color(0xFF0F766C),
        isDark = false,
    )

val DarkMCodeColors =
    MCodeColors(
        canvas = Color(0xFF0B0B0D),
        surfaceMuted = Color(0xFF161619),
        surfaceRaised = Color(0xFF1C1C20),
        surfaceStrong = Color(0xFF27272C),
        cardBorder = Color(0xFF2C2C32),
        divider = Color(0xFF28282E),
        textPrimary = Color(0xFFF5F5F7),
        textSecondary = Color(0xFFA8A8B0),
        textTertiary = Color(0xFF8A8A93),
        accent = Color(0xFFF5F5F7),
        accentPressed = Color(0xFFD8D8DE),
        onAccent = Color(0xFF0B0B0D),
        accentSoft = Color(0xFF32323A),
        userBubble = Color(0xFF26262B),
        userBubbleText = Color(0xFFF5F5F7),
        assistantBubble = Color(0xFF1B1B1F),
        scrim = Color(0x94000000),
        success = Color(0xFF4CC38A),
        successSoft = Color(0xFF132A20),
        warning = Color(0xFFF0A54A),
        warningSoft = Color(0xFF2F2415),
        error = Color(0xFFFF6B6B),
        errorSoft = Color(0xFF331A1C),
        codeSurface = Color(0xFF111114),
        focusRing = Color(0xB3F5F5F7),
        categoryProject = Color(0xFF5AA8FF),
        categoryFiles = Color(0xFFF5B54A),
        categorySubscription = Color(0xFF9B8DFF),
        categoryTerminal = Color(0xFFD0D0D8),
        categoryGit = Color(0xFFFF8A5C),
        categoryScheduled = Color(0xFFA38FFF),
        categoryMcp = Color(0xFF4CC7B7),
        isDark = true,
    )

internal val LocalMCodeColors = staticCompositionLocalOf { LightMCodeColors }

/** Maps old MCode/AndCode theme preference keys onto the confirmed light/dark/system-only scheme. */
fun mcodeDarkThemeForLegacyPreference(themeKey: String?, systemDark: Boolean): Boolean =
    when (themeKey?.lowercase()) {
        "light" -> false
        "auto", "dynamic", null, "" -> systemDark
        else -> true
    }
