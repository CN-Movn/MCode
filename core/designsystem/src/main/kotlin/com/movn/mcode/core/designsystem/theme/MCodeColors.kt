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
        textTertiary = Color(0xFF8E8E96),
        accent = Color(0xFF0A84FF),
        accentPressed = Color(0xFF0070E0),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFE7F2FF),
        userBubble = Color(0xFFD7E9F8),
        userBubbleText = Color(0xFF0D0D10),
        assistantBubble = Color(0xFFF4F4F6),
        scrim = Color(0x3D000000),
        success = Color(0xFF168A4A),
        successSoft = Color(0xFFE7F6EE),
        warning = Color(0xFFB25E00),
        warningSoft = Color(0xFFFFF3E3),
        error = Color(0xFFD13438),
        errorSoft = Color(0xFFFDECEC),
        codeSurface = Color(0xFFF0F0F3),
        focusRing = Color(0x990A84FF),
        categoryProject = Color(0xFF2F8CFF),
        categoryFiles = Color(0xFFF0A020),
        categorySubscription = Color(0xFF6B5BD6),
        categoryTerminal = Color(0xFF34343A),
        categoryGit = Color(0xFFF06A3A),
        categoryScheduled = Color(0xFF7B61FF),
        categoryMcp = Color(0xFF1F9E8F),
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
        textTertiary = Color(0xFF77777F),
        accent = Color(0xFF4DA3FF),
        accentPressed = Color(0xFF78B8FF),
        onAccent = Color(0xFF06131F),
        accentSoft = Color(0xFF132B42),
        userBubble = Color(0xFF17344C),
        userBubbleText = Color(0xFFF1F7FF),
        assistantBubble = Color(0xFF1B1B1F),
        scrim = Color(0x94000000),
        success = Color(0xFF4CC38A),
        successSoft = Color(0xFF132A20),
        warning = Color(0xFFF0A54A),
        warningSoft = Color(0xFF2F2415),
        error = Color(0xFFFF6B6B),
        errorSoft = Color(0xFF331A1C),
        codeSurface = Color(0xFF111114),
        focusRing = Color(0xB34DA3FF),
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
