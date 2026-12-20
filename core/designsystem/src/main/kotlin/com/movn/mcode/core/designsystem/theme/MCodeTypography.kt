package com.movn.mcode.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class MCodeTypography(
    val display: TextStyle,
    val title1: TextStyle,
    val title2: TextStyle,
    val title3: TextStyle,
    val body: TextStyle,
    val bodyStrong: TextStyle,
    val callout: TextStyle,
    val subhead: TextStyle,
    val footnote: TextStyle,
    val caption: TextStyle,
    val mono: TextStyle,
)

fun mcodeTypography(uiFontSize: Int = 16, codeFontSize: Int = 13): MCodeTypography {
    val scale = (uiFontSize.coerceIn(12, 24)) / 16f
    val codeScale = (codeFontSize.coerceIn(9, 24)) / 13f
    fun style(size: Float, line: Float, weight: FontWeight): TextStyle =
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = weight,
            fontSize = (size * scale).sp,
            lineHeight = (line * scale).sp,
        )

    return MCodeTypography(
        display = style(32f, 38f, FontWeight.Bold),
        title1 = style(24f, 32f, FontWeight.SemiBold),
        title2 = style(20f, 26f, FontWeight.SemiBold),
        title3 = style(17f, 24f, FontWeight.SemiBold),
        body = style(16f, 24f, FontWeight.Normal),
        bodyStrong = style(16f, 23f, FontWeight.Medium),
        callout = style(15f, 22f, FontWeight.Normal),
        subhead = style(14f, 20f, FontWeight.Medium),
        footnote = style(13f, 19f, FontWeight.Normal),
        caption = style(12f, 16f, FontWeight.Medium),
        mono =
            TextStyle(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Normal,
                fontSize = (13f * codeScale).sp,
                lineHeight = (20f * codeScale).sp,
            ),
    )
}

@Immutable
data class MCodeSpacing(
    val xxs: Dp = 3.dp,
    val xs: Dp = 6.dp,
    val sm: Dp = 10.dp,
    val md: Dp = 14.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 20.dp,
    val xxl: Dp = 28.dp,
    val xxxl: Dp = 34.dp,
    val screenHorizontal: Dp = 16.dp,
    val cardPadding: Dp = 16.dp,
    val cardGap: Dp = 12.dp,
)

@Immutable
data class MCodeRadii(
    val xs: Dp = 8.dp,
    val sm: Dp = 10.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 20.dp,
    val xl: Dp = 24.dp,
    val full: Dp = 999.dp,
)

@Immutable
data class MCodeMotion(
    val fastMillis: Int = 120,
    val standardMillis: Int = 220,
    val emphasizedMillis: Int = 320,
    /** Subtle press scale inspired by FlClash's spring press feedback. */
    val pressScale: Float = 0.96f,
    val pressDampingRatio: Float = 0.72f,
    val pressStiffness: Float = 520f,
    /** Settle/reorder spring used by lightweight transform animations. */
    val settleDampingRatio: Float = 0.82f,
    val settleStiffness: Float = 380f,
    /** Drawer/sheet slide spring; slightly under-damped for a lively but calm settle. */
    val slideDampingRatio: Float = 0.86f,
    val slideStiffness: Float = 360f,
)

@Immutable
data class MCodeSizes(
    val floatingButton: Dp = 40.dp,
    val touchTarget: Dp = 48.dp,
    val chipHeight: Dp = 34.dp,
    val composerMinHeight: Dp = 48.dp,
    val composerMaxHeight: Dp = 136.dp,
    val bottomNavHeight: Dp = 56.dp,
    val moreCardMinHeight: Dp = 96.dp,
    val botRowMinHeight: Dp = 64.dp,
    val botAvatar: Dp = 44.dp,
    val botAvatarLarge: Dp = 48.dp,
    val sidebarMaxWidth: Dp = 344.dp,
    val sidebarMaxFraction: Float = 0.86f,
    val menuElevation: Dp = 3.dp,
    val progressHeight: Dp = 3.dp,
)

internal val MCodeDefaultSpacing = MCodeSpacing()
internal val MCodeDefaultRadii = MCodeRadii()
internal val MCodeDefaultMotion = MCodeMotion()
internal val MCodeDefaultSizes = MCodeSizes()

/** Convenience holder for units that do not need composition-local overrides in v1.0. */
fun TextUnit.pxNoop(): TextUnit = this
