package com.movn.mcode.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.mPressScale

/** Compact circular floating action with a full-size touch target. */
@Composable
fun MFloatingIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    containerColor: Color? = null,
    contentColor: Color? = null,
    size: Dp = MCode.sizes.floatingButton,
) {
    val colors = MCode.colors
    val resolvedContainer = containerColor ?: if (selected) colors.accentSoft else colors.surfaceRaised
    val resolvedContent = contentColor ?: if (selected) colors.accent else colors.textPrimary
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = MCode.sizes.touchTarget, minHeight = MCode.sizes.touchTarget)
            .mPressScale(interaction, enabled = enabled, pressedScale = 0.93f)
            .semantics { this.contentDescription = contentDescription; role = Role.Button }
            .alpha(if (enabled) 1f else 0.38f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.size(size),
            shape = CircleShape,
            color = resolvedContainer,
            contentColor = resolvedContent,
            border = BorderStroke(1.dp, colors.cardBorder),
            shadowElevation = 1.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(size * 0.5f),
                )
            }
        }
    }
}

@Composable
fun MPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
) {
    val colors = MCode.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val containerColor by
        animateColorAsState(
            targetValue = if (pressed && enabled && !loading) colors.accentPressed else colors.accent,
            animationSpec = tween(MCode.motion.fastMillis),
            label = "primaryButtonContainer",
        )
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = MCode.sizes.touchTarget)
            .mPressScale(interaction, enabled = enabled && !loading, pressedScale = 0.97f)
            .alpha(if (enabled || loading) 1f else 0.38f)
            .clip(RoundedCornerShape(MCode.radii.full))
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                enabled = enabled && !loading,
                role = Role.Button,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(MCode.radii.full),
        color = containerColor,
        contentColor = colors.onAccent,
    ) {
        Row(
            modifier = Modifier.padding(contentPadding).defaultMinSize(minHeight = MCode.sizes.touchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = colors.onAccent,
                    strokeWidth = 2.dp,
                )
            } else if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            if (loading || leadingIcon != null) {
                Box(Modifier.size(width = 8.dp, height = 1.dp))
            }
            Text(
                text = text,
                style = MCode.typography.bodyStrong,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun MPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    contentDescription: String? = null,
) {
    val colors = MCode.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val background by
        animateColorAsState(
            targetValue =
                when {
                    selected -> colors.accentSoft
                    pressed -> colors.surfaceMuted
                    else -> colors.surfaceStrong
                },
            animationSpec = tween(MCode.motion.fastMillis),
            label = "pillButtonBackground",
        )
    val foreground by
        animateColorAsState(
            targetValue = if (selected) colors.accent else colors.textPrimary,
            animationSpec = tween(MCode.motion.fastMillis),
            label = "pillButtonForeground",
        )
    Surface(
        modifier = modifier
            .height(MCode.sizes.chipHeight)
            .mPressScale(interaction, enabled = enabled, pressedScale = 0.95f)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(MCode.radii.full))
            .semantics {
                this.selected = selected
                contentDescription?.let { this.contentDescription = it }
                role = Role.Button
            }
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(MCode.radii.full),
        color = background,
        contentColor = foreground,
        border = if (selected) null else BorderStroke(1.dp, colors.cardBorder.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                Box(Modifier.size(width = 5.dp, height = 1.dp))
            }
            Text(
                text = text,
                style = MCode.typography.subhead,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (trailingIcon != null) {
                Box(Modifier.size(width = 4.dp, height = 1.dp))
                Icon(trailingIcon, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/**
 * Rounded 24dp card with hairline border and optional click. Avoids heavy shadows to keep the
 * interface calm in both light and dark themes.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun MCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    contentPadding: PaddingValues = PaddingValues(MCode.spacing.cardPadding),
    shape: RoundedCornerShape = RoundedCornerShape(MCode.radii.lg),
    containerColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val colors = MCode.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed =
        if (onClick != null) {
            interaction.collectIsPressedAsState().value
        } else {
            false
        }
    val animatedContainer by
        animateColorAsState(
            targetValue =
                when {
                    pressed && onClick != null && containerColor == null -> colors.surfaceMuted
                    else -> containerColor ?: colors.surfaceRaised
                },
            animationSpec = tween(MCode.motion.fastMillis),
            label = "cardContainer",
        )
    val clickModifier =
        when {
            onClick != null && onLongClick != null ->
                Modifier
                    .mPressScale(interaction, pressedScale = 0.985f)
                    .clip(shape)
                    .combinedClickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onLongClickLabel = onLongClickLabel,
                        onLongClick = onLongClick,
                        onClick = onClick,
                    )
            onClick != null ->
                Modifier
                    .mPressScale(interaction, pressedScale = 0.985f)
                    .clip(shape)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
            else -> Modifier
        }
    Surface(
        modifier = modifier.then(clickModifier),
        shape = shape,
        color = animatedContainer,
        contentColor = colors.textPrimary,
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = 0.dp,
    ) {
        Box(Modifier.padding(contentPadding)) {
            content()
        }
    }
}

@Composable
fun MListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MCode.colors
    val rowModifier =
        if (onClick != null) {
            Modifier.clickable(role = Role.Button, onClick = onClick)
        } else {
            Modifier
        }
    Row(
        modifier =
            modifier
                .then(rowModifier)
                .defaultMinSize(minHeight = 50.dp)
                .padding(horizontal = MCode.spacing.md, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Box(Modifier.size(width = 12.dp, height = 1.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MCode.typography.bodyStrong, color = colors.textPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MCode.typography.footnote, color = colors.textSecondary)
            }
        }
        if (trailing != null) {
            Box(Modifier.size(width = 8.dp, height = 1.dp))
            trailing()
        }
    }
}

@Composable
fun MIconTile(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 22.dp,
    contentDescription: String? = null,
) {
    Box(
        modifier =
            modifier
                .size(size)
                .clip(RoundedCornerShape(14.dp))
                .background(tint.copy(alpha = if (MCode.colors.isDark) 0.18f else 0.11f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun MDivider(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .padding(horizontal = MCode.spacing.md)
                .height(1.dp)
                .background(MCode.colors.divider),
    )
}

@Composable
fun RowScope.MSpacer(width: Dp) {
    Box(Modifier.size(width = width, height = 1.dp))
}

@Composable
fun MVerticalSpacer(height: Dp) {
    Box(Modifier.size(width = 1.dp, height = height))
}

@Composable
fun MBadge(
    text: String,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    container: Color? = null,
) {
    val colors = MCode.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(MCode.radii.full),
        color = container ?: colors.surfaceStrong,
        contentColor = tint ?: colors.textSecondary,
    ) {
        Text(
            text = text,
            style = MCode.typography.caption,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            maxLines = 1,
        )
    }
}

@Composable
fun MHairlineBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = MCode.colors
    Box(
        modifier =
            modifier
                .border(1.dp, colors.cardBorder, RoundedCornerShape(MCode.radii.lg)),
    ) {
        content()
    }
}

@Suppress("unused")
@Composable
private fun UnusedWidthInPreview() {
    Box(Modifier.widthIn(min = 1.dp))
}
