package com.movn.mcode.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

internal val LocalMCodeTypography = staticCompositionLocalOf { mcodeTypography() }

/** Global accessor for MCode design tokens: `MCode.colors`, `MCode.typography`, `MCode.spacing`. */
object MCode {
    val colors: MCodeColors
        @Composable get() = LocalMCodeColors.current

    val typography: MCodeTypography
        @Composable get() = LocalMCodeTypography.current

    val spacing: MCodeSpacing = MCodeDefaultSpacing
    val radii: MCodeRadii = MCodeDefaultRadii
    val motion: MCodeMotion = MCodeDefaultMotion
    val sizes: MCodeSizes = MCodeDefaultSizes
}

private fun MCodeTypography.toMaterialTypography(): Typography =
    Typography(
        displayLarge = display,
        displayMedium = display,
        displaySmall = display,
        headlineLarge = display,
        headlineMedium = title1,
        headlineSmall = title1,
        titleLarge = title2,
        titleMedium = title3,
        titleSmall = subhead,
        bodyLarge = body,
        bodyMedium = callout,
        bodySmall = footnote,
        labelLarge = subhead,
        labelMedium = caption,
        labelSmall = caption,
    )

private fun mcodeShapes() =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )

/**
 * MCode UI 2.0 theme. Only light/dark/system are supported; dynamic color and the legacy multi-theme
 * catalog are intentionally absent. Font sizes follow the app's existing UI/code font preferences.
 */
@Composable
fun MCodeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    uiFontSize: Int = 16,
    codeFontSize: Int = 13,
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkMCodeColors else LightMCodeColors
    val typography = remember(uiFontSize, codeFontSize) { mcodeTypography(uiFontSize, codeFontSize) }
    val materialColors =
        remember(darkTheme) {
            if (darkTheme) {
                darkColorScheme(
                    primary = colors.accent,
                    onPrimary = colors.onAccent,
                    primaryContainer = colors.accentSoft,
                    onPrimaryContainer = colors.accent,
                    secondary = colors.textPrimary,
                    onSecondary = colors.canvas,
                    background = colors.canvas,
                    onBackground = colors.textPrimary,
                    surface = colors.surfaceRaised,
                    onSurface = colors.textPrimary,
                    surfaceVariant = colors.surfaceStrong,
                    onSurfaceVariant = colors.textSecondary,
                    outline = colors.cardBorder,
                    outlineVariant = colors.divider,
                    error = colors.error,
                    onError = colors.canvas,
                    errorContainer = colors.errorSoft,
                    onErrorContainer = colors.error,
                    scrim = colors.scrim,
                )
            } else {
                lightColorScheme(
                    primary = colors.accent,
                    onPrimary = colors.onAccent,
                    primaryContainer = colors.accentSoft,
                    onPrimaryContainer = colors.accent,
                    secondary = colors.textPrimary,
                    onSecondary = colors.canvas,
                    background = colors.canvas,
                    onBackground = colors.textPrimary,
                    surface = colors.surfaceRaised,
                    onSurface = colors.textPrimary,
                    surfaceVariant = colors.surfaceStrong,
                    onSurfaceVariant = colors.textSecondary,
                    outline = colors.cardBorder,
                    outlineVariant = colors.divider,
                    error = colors.error,
                    onError = colors.canvas,
                    errorContainer = colors.errorSoft,
                    onErrorContainer = colors.error,
                    scrim = colors.scrim,
                )
            }
        }
    val materialTypography = remember(typography) { typography.toMaterialTypography() }
    val shapes = remember { mcodeShapes() }

    CompositionLocalProvider(
        LocalMCodeColors provides colors,
        LocalMCodeTypography provides typography,
    ) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = materialTypography,
            shapes = shapes,
            content = content,
        )
    }
}

/** Typography shortcut for optional style emphasis without importing MaterialTheme at call sites. */
@Composable
fun TextStyle.emphasized(weight: androidx.compose.ui.text.font.FontWeight): TextStyle =
    copy(fontWeight = weight)
