package com.movn.mcode.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.R
import com.movn.mcode.core.designsystem.theme.MCode

/**
 * Official third-party agent brands managed by MCode.
 *
 * Assets, sources, retrieval dates, hashes and usage restrictions are documented in
 * `docs/v1/12-agent-brand-assets.md`. Do not draw approximations or AI-generated substitutes.
 */
enum class AgentBrand(val displayName: String) {
    OPEN_CODE("OpenCode"),
    CODEX("Codex"),
    ANTIGRAVITY("Antigravity"),
}

internal val AgentBrand.iconRes: Int
    get() =
        when (this) {
            AgentBrand.OPEN_CODE -> R.drawable.ic_agent_opencode
            AgentBrand.CODEX -> R.drawable.ic_agent_codex
            AgentBrand.ANTIGRAVITY -> R.drawable.ic_agent_antigravity
        }

/**
 * OpenCode and Codex are official monochrome vector marks, so they follow the MCode ink/paper
 * monochrome palette. Antigravity is an unmodified official full-colour PNG and is never tinted.
 */
internal val AgentBrand.isMonochromeVector: Boolean
    get() = this != AgentBrand.ANTIGRAVITY

/**
 * Renders the real official brand asset for [brand] at [size] (square box).
 *
 * - OpenCode: official mark path from `anomalyco/opencode` (`packages/identity/mark.svg`).
 * - Codex: official OpenAI Blossom mark from OpenAI's official brand logo package (the compact
 *   glyph of the official Codex lockup).
 * - Antigravity: official `antigravity-logo.png` from `antigravity.google` (kept unmodified,
 *   preserving its aspect ratio and colour gradient).
 *
 * For surfaces that need a subtle neutral container in light/dark themes, use [AgentBrandBadge].
 */
@Composable
fun AgentBrandIcon(
    brand: AgentBrand,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    size: Dp = 20.dp,
) {
    val painter = painterResource(id = brand.iconRes)
    if (brand.isMonochromeVector) {
        Icon(
            painter = painter,
            contentDescription = contentDescription,
            tint = MCode.colors.textPrimary,
            modifier = modifier.size(size),
        )
    } else {
        Image(
            painter = painter,
            contentDescription = contentDescription,
            modifier = modifier.size(size),
            contentScale = ContentScale.Fit,
        )
    }
}

/**
 * Puts an [AgentBrandIcon] inside a restrained neutral badge (surfaceMuted + hairline cardBorder)
 * so colour marks stay legible in both light and dark themes and all agent rows share one rhythm.
 */
@Composable
fun AgentBrandBadge(
    brand: AgentBrand,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    size: Dp = 36.dp,
    containerColor: Color? = null,
) {
    val colors = MCode.colors
    val shape = RoundedCornerShape(MCode.radii.sm)
    Box(
        modifier =
            modifier
                .size(size)
                .clip(shape)
                .background(containerColor ?: colors.surfaceMuted)
                .border(1.dp, colors.cardBorder, shape)
                .semantics {
                    contentDescription?.let { this.contentDescription = it }
                },
        contentAlignment = Alignment.Center,
    ) {
        AgentBrandIcon(
            brand = brand,
            contentDescription = null,
            size = size * 0.58f,
        )
    }
}
