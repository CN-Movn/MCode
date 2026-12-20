package com.movn.mcode.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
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
        extraSmall = RoundedCornerShape(MCode.radii.xs),
        small = RoundedCornerShape(MCode.radii.sm),
        medium = RoundedCornerShape(MCode.radii.md),
        large = RoundedCornerShape(MCode.radii.lg),
        extraLarge = RoundedCornerShape(MCode.radii.xl),
    )

/**
 * Complete Material 3 slot mapping derived from [MCodeColors]. Every slot is filled explicitly so
 * dialogs, switches, text buttons, fields, sheets and ripples inherit MCode's monochrome accent
 * system instead of Material's default blue/purple baseline palette.
 */
internal fun mcodeMaterialColorScheme(colors: MCodeColors): ColorScheme {
    val primary = colors.accent
    val onPrimary = colors.onAccent
    val primaryContainer = colors.accentSoft
    val onPrimaryContainer = colors.accent
    val inversePrimary = colors.accentPressed
    val secondary = colors.textPrimary
    val onSecondary = colors.canvas
    val secondaryContainer = colors.surfaceStrong
    val onSecondaryContainer = colors.textPrimary
    val tertiary = colors.accent
    val onTertiary = colors.onAccent
    val tertiaryContainer = colors.accentSoft
    val onTertiaryContainer = colors.accent
    val background = colors.canvas
    val onBackground = colors.textPrimary
    val surface = colors.surfaceRaised
    val onSurface = colors.textPrimary
    val surfaceVariant = colors.surfaceStrong
    val onSurfaceVariant = colors.textSecondary
    val surfaceTint = colors.surfaceRaised
    val inverseSurface = colors.textPrimary
    val inverseOnSurface = colors.canvas
    val error = colors.error
    val onError = colors.onAccent
    val errorContainer = colors.errorSoft
    val onErrorContainer = colors.error
    val outline = colors.cardBorder
    val outlineVariant = colors.divider
    val scrim = colors.scrim
    return if (colors.isDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            inversePrimary = inversePrimary,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            background = background,
            onBackground = onBackground,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            surfaceTint = surfaceTint,
            inverseSurface = inverseSurface,
            inverseOnSurface = inverseOnSurface,
            error = error,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
            outline = outline,
            outlineVariant = outlineVariant,
            scrim = scrim,
            surfaceBright = colors.surfaceRaised,
            surfaceContainer = colors.surfaceRaised,
            surfaceContainerHigh = colors.surfaceRaised,
            surfaceContainerHighest = colors.surfaceStrong,
            surfaceContainerLow = colors.surfaceMuted,
            surfaceContainerLowest = colors.canvas,
            surfaceDim = colors.canvas,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            inversePrimary = inversePrimary,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            background = background,
            onBackground = onBackground,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            surfaceTint = surfaceTint,
            inverseSurface = inverseSurface,
            inverseOnSurface = inverseOnSurface,
            error = error,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
            outline = outline,
            outlineVariant = outlineVariant,
            scrim = scrim,
            surfaceBright = colors.surfaceRaised,
            surfaceContainer = colors.surfaceRaised,
            surfaceContainerHigh = colors.surfaceRaised,
            surfaceContainerHighest = colors.surfaceStrong,
            surfaceContainerLow = colors.surfaceMuted,
            surfaceContainerLowest = colors.canvas,
            surfaceDim = colors.canvas,
        )
    }
}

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
    val materialColors = remember(darkTheme) { mcodeMaterialColorScheme(colors) }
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
