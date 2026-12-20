package com.movn.mcode.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.theme.MCode

/** Pure action visibility for the composer's trailing slot. */
data class MComposerActionState(
    val showStop: Boolean,
    val showSend: Boolean,
    val showMic: Boolean,
)

/**
 * The composer is expanded while focused, while it already holds content (so a draft is never
 * clipped after focus loss), or while it is disabled but still exposes a way out (model/extension
 * controls) so a connection error never traps the user away from runtime selection.
 */
fun mComposerIsExpanded(
    focused: Boolean,
    hasContent: Boolean,
    enabled: Boolean,
    hasRecoveryControls: Boolean,
): Boolean = focused || hasContent || (!enabled && hasRecoveryControls)

fun mComposerActionState(
    isRunning: Boolean,
    hasStopHandler: Boolean,
    hasContent: Boolean,
    canSend: Boolean,
    hasMicHandler: Boolean,
): MComposerActionState {
    val showStop = isRunning && hasStopHandler
    val showSend = !showStop && (hasContent || canSend)
    val showMic = !showStop && !showSend && hasMicHandler
    return MComposerActionState(showStop = showStop, showSend = showSend, showMic = showMic)
}

/**
 * MCode's shared progressive-disclosure composer.
 *
 * Unfocused it is a single-line pill (extension entry, placeholder, send/mic). Once focused it
 * smoothly expands into a multiline card with the model selector chip and the same actions in a
 * bottom row inside the card. Visuals stay neutral: hairline border, no heavy shadow, monochrome
 * send/stop controls, and no accent-colored focus outline.
 */
@Composable
fun MProgressiveComposer(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenExtensions: (() -> Unit)? = null,
    onMic: (() -> Unit)? = null,
    onStop: (() -> Unit)? = null,
    isRunning: Boolean = false,
    canSend: Boolean = value.isNotBlank(),
    enabled: Boolean = true,
    maxLines: Int = 6,
    sendContentDescription: String? = null,
    extensionContentDescription: String? = null,
    micContentDescription: String? = null,
    stopContentDescription: String? = null,
    modelChipLabel: String? = null,
    modelChipMeta: String? = null,
    modelChipContentDescription: String? = null,
    onModelChipClick: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    val colors = MCode.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val hasModelChip = onModelChipClick != null && !modelChipLabel.isNullOrBlank()
    val expanded =
        mComposerIsExpanded(
            focused = focused,
            hasContent = value.isNotBlank(),
            enabled = enabled,
            hasRecoveryControls = onOpenExtensions != null || hasModelChip,
        )
    val actions =
        mComposerActionState(
            isRunning = isRunning,
            hasStopHandler = onStop != null,
            hasContent = value.isNotBlank(),
            canSend = canSend,
            hasMicHandler = onMic != null,
        )
    val shapeRadius by
        animateDpAsState(
            targetValue = if (expanded) 24.dp else 28.dp,
            animationSpec = tween(MCode.motion.standardMillis),
            label = "composerRadius",
        )
    val borderColor by
        animateColorAsState(
            targetValue =
                if (focused) {
                    colors.textTertiary.copy(alpha = 0.55f)
                } else {
                    colors.cardBorder
                },
            animationSpec = tween(MCode.motion.standardMillis),
            label = "composerBorder",
        )

    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = tween(MCode.motion.standardMillis)),
        shape = RoundedCornerShape(shapeRadius),
        color = colors.surfaceRaised,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = MCode.sizes.composerMinHeight)
                        .padding(
                            start = if (expanded) 14.dp else 6.dp,
                            end = if (expanded) 12.dp else 6.dp,
                            top = if (expanded) 12.dp else 6.dp,
                            bottom = if (expanded) 2.dp else 6.dp,
                        ),
                verticalAlignment = if (expanded) Alignment.Top else Alignment.CenterVertically,
            ) {
                if (!expanded && onOpenExtensions != null) {
                    ComposerIconAction(
                        icon = Icons.Rounded.Add,
                        contentDescription = extensionContentDescription ?: "More options",
                        onClick = onOpenExtensions,
                        size = 40.dp,
                        iconSize = 22.dp,
                        containerColor = Color.Transparent,
                        contentColor = colors.textSecondary,
                    )
                    Spacer(Modifier.width(2.dp))
                }
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .padding(
                                horizontal = if (expanded) 0.dp else 6.dp,
                                vertical = if (expanded) 2.dp else 8.dp,
                            ),
                    contentAlignment = if (expanded) Alignment.TopStart else Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MCode.typography.body,
                            color = colors.textTertiary,
                            maxLines = if (expanded) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = if (expanded) 148.dp else 28.dp),
                        enabled = enabled,
                        textStyle = MCode.typography.body.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.textPrimary),
                        singleLine = !expanded,
                        maxLines = if (expanded) maxLines else 1,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions =
                            KeyboardActions(
                                onSend = {
                                    if (enabled && canSend) onSend()
                                },
                            ),
                        interactionSource = interaction,
                    )
                }
                if (!expanded) {
                    ComposerTrailingAction(
                        actions = actions,
                        enabled = enabled,
                        canSend = canSend,
                        onSend = onSend,
                        onStop = onStop,
                        onMic = onMic,
                        sendContentDescription = sendContentDescription ?: "Send",
                        stopContentDescription = stopContentDescription ?: "Stop",
                        micContentDescription = micContentDescription ?: "Voice input",
                        size = 40.dp,
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter =
                    expandVertically(animationSpec = tween(MCode.motion.standardMillis)) +
                        fadeIn(animationSpec = tween(MCode.motion.fastMillis)),
                exit =
                    shrinkVertically(animationSpec = tween(MCode.motion.fastMillis)) +
                        fadeOut(animationSpec = tween(MCode.motion.fastMillis)),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onOpenExtensions != null) {
                        ComposerIconAction(
                            icon = Icons.Rounded.Add,
                            contentDescription = extensionContentDescription ?: "More options",
                            onClick = onOpenExtensions,
                            size = 40.dp,
                            iconSize = 20.dp,
                            containerColor = colors.surfaceMuted,
                            contentColor = colors.textSecondary,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    if (hasModelChip) {
                        MComposerModelChip(
                            label = modelChipLabel.orEmpty(),
                            meta = modelChipMeta,
                            onClick = onModelChipClick ?: {},
                            contentDescription = modelChipContentDescription,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    ComposerTrailingAction(
                        actions = actions,
                        enabled = enabled,
                        canSend = canSend,
                        onSend = onSend,
                        onStop = onStop,
                        onMic = onMic,
                        sendContentDescription = sendContentDescription ?: "Send",
                        stopContentDescription = stopContentDescription ?: "Stop",
                        micContentDescription = micContentDescription ?: "Voice input",
                        size = 40.dp,
                    )
                }
            }

            if (footer != null) {
                Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) { footer() }
            }
        }
    }
}

@Composable
private fun ComposerTrailingAction(
    actions: MComposerActionState,
    enabled: Boolean,
    canSend: Boolean,
    onSend: () -> Unit,
    onStop: (() -> Unit)?,
    onMic: (() -> Unit)?,
    sendContentDescription: String,
    stopContentDescription: String,
    micContentDescription: String,
    size: Dp,
) {
    val colors = MCode.colors
    when {
        actions.showStop && onStop != null ->
            ComposerIconAction(
                icon = Icons.Rounded.Stop,
                contentDescription = stopContentDescription,
                onClick = onStop,
                size = size,
                iconSize = 18.dp,
                containerColor = colors.textPrimary,
                contentColor = colors.canvas,
            )
        actions.showSend ->
            ComposerIconAction(
                icon = Icons.Rounded.ArrowUpward,
                contentDescription = sendContentDescription,
                onClick = onSend,
                enabled = enabled && canSend,
                size = size,
                iconSize = 20.dp,
                containerColor =
                    if (enabled && canSend) {
                        colors.textPrimary
                    } else {
                        colors.surfaceStrong
                    },
                contentColor =
                    if (enabled && canSend) {
                        colors.canvas
                    } else {
                        colors.textTertiary
                    },
            )
        actions.showMic && onMic != null ->
            ComposerIconAction(
                icon = Icons.Rounded.Mic,
                contentDescription = micContentDescription,
                onClick = onMic,
                enabled = enabled,
                size = size,
                iconSize = 20.dp,
                containerColor = colors.surfaceStrong,
                contentColor = if (enabled) colors.textPrimary else colors.textTertiary,
            )
    }
}

@Composable
private fun ComposerIconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MCode.colors.surfaceStrong,
    contentColor: Color = MCode.colors.textPrimary,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .size(size)
                .alpha(if (enabled) 1f else 0.5f)
                .semantics {
                    this.contentDescription = contentDescription
                    role = Role.Button
                }
                .clip(CircleShape)
                .background(containerColor, CircleShape)
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(bounded = false),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(iconSize))
    }
}

/** Compact neutral model selector chip rendered inside the expanded composer. */
@Composable
fun MComposerModelChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    meta: String? = null,
    contentDescription: String? = null,
    enabled: Boolean = true,
) {
    val colors = MCode.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(MCode.radii.full)
    Surface(
        modifier =
            modifier
                .clip(shape)
                .semantics {
                    this.contentDescription = contentDescription ?: label
                    role = Role.Button
                }
                .alpha(if (enabled) 1f else 0.5f)
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(bounded = false),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
        shape = shape,
        color = colors.surfaceMuted,
        contentColor = colors.textPrimary,
        border = BorderStroke(1.dp, colors.cardBorder.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier.height(34.dp).padding(start = 10.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MCode.typography.caption,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 132.dp),
            )
            if (!meta.isNullOrBlank()) {
                Text(
                    text = "·",
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Text(
                    text = meta,
                    style = MCode.typography.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 104.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * Legacy capsule entry point kept for compatibility. New surfaces should call
 * [MProgressiveComposer] directly so they can supply the unified model chip and extension menu.
 */
@Composable
fun MComposer(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    onAttach: (() -> Unit)? = null,
    onMic: (() -> Unit)? = null,
    onStop: (() -> Unit)? = null,
    isRunning: Boolean = false,
    canSend: Boolean = value.isNotBlank(),
    enabled: Boolean = true,
    sendContentDescription: String? = null,
    attachContentDescription: String? = null,
    micContentDescription: String? = null,
    stopContentDescription: String? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    MProgressiveComposer(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        onSend = onSend,
        modifier = modifier,
        onOpenExtensions = onAttach,
        onMic = onMic,
        onStop = onStop,
        isRunning = isRunning,
        canSend = canSend,
        enabled = enabled,
        sendContentDescription = sendContentDescription,
        extensionContentDescription = attachContentDescription,
        micContentDescription = micContentDescription,
        stopContentDescription = stopContentDescription,
        footer = footer,
    )
}
