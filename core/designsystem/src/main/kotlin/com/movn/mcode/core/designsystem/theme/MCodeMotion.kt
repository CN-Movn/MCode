package com.movn.mcode.core.designsystem.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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

/** Shared motion recipes. The Compose frame clock applies the platform duration scale. */
object MTransitions {
    val arrive = CubicBezierEasing(0.16f, 0.72f, 0.25f, 1f)
    val leave = CubicBezierEasing(0.35f, 0f, 0.8f, 0.55f)
    val indicator = spring<Float>(dampingRatio = 0.84f, stiffness = 490f, visibilityThreshold = 0.001f)
    val drawer = spring<Float>(dampingRatio = 1f, stiffness = 470f, visibilityThreshold = 0.001f)
    val tab = spring<Float>(dampingRatio = 1f, stiffness = 610f, visibilityThreshold = 0.003f)
    const val tabTravel = 0.045f
    const val tabMinAlpha = 0.78f
    const val selectedScale = 1.05f

    fun pageEnter(direction: Int) =
        fadeIn(tween(MCode.motion.fastMillis)) +
            slideInHorizontally(tween(MCode.motion.standardMillis, easing = arrive)) { direction * it / 10 }

    fun pageExit(direction: Int) =
        fadeOut(tween(MCode.motion.fastMillis, easing = leave)) +
            slideOutHorizontally(tween(MCode.motion.standardMillis, easing = arrive)) { -direction * it / 20 }
}
