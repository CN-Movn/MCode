package com.movn.mcode.core.designsystem.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Subtle, GPU-only press feedback for interactive surfaces. Scale is animated through
 * [graphicsLayer] so pressing never triggers layout or remeasure passes; the spring matches the
 * restrained interaction language we borrowed from FlClash.
 */
@Composable
fun Modifier.mPressScale(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = MCode.motion.pressScale,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by
        animateFloatAsState(
            targetValue = if (enabled && pressed) pressedScale else 1f,
            animationSpec =
                spring(
                    dampingRatio = MCode.motion.pressDampingRatio,
                    stiffness = MCode.motion.pressStiffness,
                ),
            label = "mPressScale",
        )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
