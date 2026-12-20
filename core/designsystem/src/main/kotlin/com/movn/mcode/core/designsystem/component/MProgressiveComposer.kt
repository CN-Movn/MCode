package com.movn.mcode.core.designsystem.component

import com.movn.mcode.core.designsystem.theme.MTransitions
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.mPressScale

/** Pure action visibility for the composer's trailing slot. */
data class MComposerActionState(
    val showStop: Boolean,
    val showSend: Boolean,
    val showMic: Boolean,
)

/** Visibility and enabled state of the composer's attachment-only "+" entry. */
data class MComposerAttachEntry(
    val visible: Boolean,
    val enabled: Boolean,
)

/**
 * Pure UI state for [MProgressiveComposer].
 *
 * [expanded] drives the multiline card, [showModelChip] is only true while that card is expanded
 * and a model selector is wired, and [showAttach]/[attachEnabled] describe the attachment-only "+"
 * control.
 */
data class MComposerUiState(
    val expanded: Boolean,
    val showModelChip: Boolean,
    val showAttach: Boolean,
    val attachEnabled: Boolean,
)

/**
 * The "+" control is attachment-only: it exists only when a real attachment handler is supplied
 * and mirrors the composer's enabled state so a disabled runtime never presents a dead action.
 */
fun mComposerAttachEntry(
    hasAttachHandler: Boolean,
    enabled: Boolean,
): MComposerAttachEntry =
    MComposerAttachEntry(
        visible = hasAttachHandler,
        enabled = hasAttachHandler && enabled,
    )

/**
 * Pure composer state machine shared by Home, Chat and Bots.
 *
 * - Editing (focus while enabled) expands the multiline card and reveals the model chip.
 * - Pending content (a non-blank draft or attachments) keeps the card expanded even when focus is
 *   elsewhere, so restored drafts and attachments stay fully visible and are never clipped.
 * - Runtime availability, recovery controls and running generation never force expansion: an idle
 *   disabled or generating composer stays a single-line pill (with Stop while generating and no
 *   model chip).
 * - Losing focus with no draft or attachments collapses back to the pill.
 */
fun mComposerUiState(
    editing: Boolean,
    hasDraft: Boolean,
    hasAttachments: Boolean = false,
    enabled: Boolean = true,
    hasModelChip: Boolean = false,
    hasAttachHandler: Boolean = false,
): MComposerUiState {
    val activeEditing = editing && enabled
    val hasPendingContent = hasDraft || hasAttachments
    val expanded = activeEditing || hasPendingContent
    val attach = mComposerAttachEntry(hasAttachHandler = hasAttachHandler, enabled = enabled)
    return MComposerUiState(
        expanded = expanded,
        showModelChip = expanded && hasModelChip,
        showAttach = attach.visible,
        attachEnabled = attach.enabled,
    )
}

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
 * Unfocused without pending content it is a single-line pill (attachment-only "+" entry,
 * placeholder, send/mic/stop as appropriate). Editing expands it into a multiline card with the
 * model selector chip and the same actions in a bottom row inside the card. Visuals stay neutral:
 * hairline border, no heavy shadow, monochrome send/stop controls, and no accent-colored focus
 * outline.
 */
@Composable
fun MProgressiveComposer(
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
    maxLines: Int = 6,
    hasAttachments: Boolean = false,
    sendContentDescription: String? = null,
    attachmentContentDescription: String? = null,
    micContentDescription: String? = null,
    stopContentDescription: String? = null,
    modelChipLabel: String? = null,
    modelChipMeta: String? = null,
    modelChipContentDescription: String? = null,
    onModelChipClick: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    MProgressiveComposerCore(
        text = value,
        placeholder = placeholder,
        onSend = onSend,
        modifier = modifier,
        onAttach = onAttach,
        onMic = onMic,
        onStop = onStop,
        isRunning = isRunning,
        canSend = canSend,
        enabled = enabled,
        hasAttachments = hasAttachments,
        sendContentDescription = sendContentDescription,
        attachmentContentDescription = attachmentContentDescription,
        micContentDescription = micContentDescription,
        stopContentDescription = stopContentDescription,
        modelChipLabel = modelChipLabel,
        modelChipMeta = modelChipMeta,
        modelChipContentDescription = modelChipContentDescription,
        onModelChipClick = onModelChipClick,
        footer = footer,
        textField = { fieldModifier, fieldEnabled, expanded, keyboardActions, interaction ->
            val colors = MCode.colors
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = fieldModifier.heightIn(max = if (expanded) 124.dp else 26.dp),
                enabled = fieldEnabled,
                textStyle = MCode.typography.body.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.textPrimary),
                singleLine = !expanded,
                maxLines = if (expanded) maxLines else 1,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = keyboardActions,
                interactionSource = interaction,
            )
        },
    )
}

/**
 * TextFieldValue overload used by surfaces that need to place the cursor programmatically (for
 * example inserting an `@member` mention in the group composer). Keeping the selection in the
 * caller's value lets the mention insertion move the caret to the end of the inserted text without
 * breaking IME composition during normal typing.
 */
@Composable
fun MProgressiveComposer(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    onAttach: (() -> Unit)? = null,
    onMic: (() -> Unit)? = null,
    onStop: (() -> Unit)? = null,
    isRunning: Boolean = false,
    canSend: Boolean = value.text.isNotBlank(),
    enabled: Boolean = true,
    maxLines: Int = 6,
    hasAttachments: Boolean = false,
    sendContentDescription: String? = null,
    attachmentContentDescription: String? = null,
    micContentDescription: String? = null,
    stopContentDescription: String? = null,
    modelChipLabel: String? = null,
    modelChipMeta: String? = null,
    modelChipContentDescription: String? = null,
    onModelChipClick: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    MProgressiveComposerCore(
        text = value.text,
        placeholder = placeholder,
        onSend = onSend,
        modifier = modifier,
        onAttach = onAttach,
        onMic = onMic,
        onStop = onStop,
        isRunning = isRunning,
        canSend = canSend,
        enabled = enabled,
        hasAttachments = hasAttachments,
        sendContentDescription = sendContentDescription,
        attachmentContentDescription = attachmentContentDescription,
        micContentDescription = micContentDescription,
        stopContentDescription = stopContentDescription,
        modelChipLabel = modelChipLabel,
        modelChipMeta = modelChipMeta,
        modelChipContentDescription = modelChipContentDescription,
        onModelChipClick = onModelChipClick,
        footer = footer,
        textField = { fieldModifier, fieldEnabled, expanded, keyboardActions, interaction ->
            val colors = MCode.colors
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = fieldModifier.heightIn(max = if (expanded) 124.dp else 26.dp),
                enabled = fieldEnabled,
                textStyle = MCode.typography.body.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.textPrimary),
                singleLine = !expanded,
                maxLines = if (expanded) maxLines else 1,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = keyboardActions,
                interactionSource = interaction,
            )
        },
    )
}

@Composable
private fun MProgressiveComposerCore(
    text: String,
    placeholder: String,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    onAttach: (() -> Unit)? = null,
    onMic: (() -> Unit)? = null,
    onStop: (() -> Unit)? = null,
    isRunning: Boolean = false,
    canSend: Boolean = text.isNotBlank(),
    enabled: Boolean = true,
    hasAttachments: Boolean = false,
    sendContentDescription: String? = null,
    attachmentContentDescription: String? = null,
    micContentDescription: String? = null,
    stopContentDescription: String? = null,
    modelChipLabel: String? = null,
    modelChipMeta: String? = null,
    modelChipContentDescription: String? = null,
    onModelChipClick: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    textField: @Composable (
        modifier: Modifier,
        enabled: Boolean,
        expanded: Boolean,
        keyboardActions: KeyboardActions,
        interactionSource: MutableInteractionSource,
    ) -> Unit,
) {
    val colors = MCode.colors
    val focusManager = LocalFocusManager.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    // Collapse only after this field actually opened the IME. A hardware keyboard may never
    // show one. Keep focus and selection for pending drafts and attachment-only messages.
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val empty = text.isEmpty() && !hasAttachments
    LaunchedEffect(focused, empty, ime, density) {
        if (!focused || !empty) return@LaunchedEffect
        var wasVisible = false
        snapshotFlow { ime.getBottom(density) > 0 }.collect { visible ->
            if (wasVisible && !visible) focusManager.clearFocus()
            wasVisible = visible
        }
    }
    val hasModelChip = onModelChipClick != null && !modelChipLabel.isNullOrBlank()
    val uiState =
        mComposerUiState(
            editing = focused,
            hasDraft = text.isNotBlank(),
            hasAttachments = hasAttachments,
            enabled = enabled,
            hasModelChip = hasModelChip,
            hasAttachHandler = onAttach != null,
        )
    val expanded = uiState.expanded
    val actions =
        mComposerActionState(
            isRunning = isRunning,
            hasStopHandler = onStop != null,
            hasContent = text.isNotBlank(),
            canSend = canSend,
            hasMicHandler = onMic != null,
        )
    // A disabled runtime must never keep the keyboard/focus held by a now-disabled field.
    LaunchedEffect(enabled, focused) {
        if (!enabled && focused) focusManager.clearFocus()
    }
    val performSend: () -> Unit = {
        if (enabled && canSend) {
            focusManager.clearFocus()
            onSend()
        }
    }
    val handleModelChipClick: () -> Unit = {
        focusManager.clearFocus()
        onModelChipClick?.invoke()
    }
    val shapeRadius by
        animateDpAsState(
            targetValue = if (expanded) MCode.radii.lg else 26.dp,
            animationSpec = tween(MCode.motion.standardMillis, easing = MTransitions.arrive),
            label = "composerRadius",
        )
    val borderColor by
        animateColorAsState(
            targetValue =
                if (focused && enabled) {
                    colors.textTertiary.copy(alpha = 0.55f)
                } else {
                    colors.cardBorder
                },
            animationSpec = tween(MCode.motion.standardMillis, easing = MTransitions.arrive),
            label = "composerBorder",
        )

    Surface(
        modifier =
            modifier
                .fillMaxWidth(),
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
                            start = if (expanded) 12.dp else 4.dp,
                            end = if (expanded) 10.dp else 4.dp,
                            top = if (expanded) 10.dp else 4.dp,
                            bottom = if (expanded) 2.dp else 4.dp,
                        ),
                verticalAlignment = if (expanded) Alignment.Top else Alignment.CenterVertically,
            ) {
                if (!expanded && uiState.showAttach) {
                    ComposerIconAction(
                        icon = Icons.Rounded.Add,
                        contentDescription = attachmentContentDescription ?: "Add attachment",
                        onClick = { onAttach?.invoke() },
                        enabled = uiState.attachEnabled,
                        size = 36.dp,
                        iconSize = 20.dp,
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
                    if (text.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MCode.typography.body,
                            color = colors.textTertiary,
                            maxLines = if (expanded) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    textField(
                        Modifier.fillMaxWidth(),
                        enabled,
                        expanded,
                        KeyboardActions(onSend = { performSend() }),
                        interaction,
                    )
                }
                if (!expanded) {
                    ComposerTrailingAction(
                        actions = actions,
                        enabled = enabled,
                        canSend = canSend,
                        onSend = performSend,
                        onStop = onStop,
                        onMic = onMic,
                        sendContentDescription = sendContentDescription ?: "Send",
                        stopContentDescription = stopContentDescription ?: "Stop",
                        micContentDescription = micContentDescription ?: "Voice input",
                        size = 36.dp,
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter =
                    expandVertically(animationSpec = tween(MCode.motion.standardMillis, easing = MTransitions.arrive)) +
                        fadeIn(animationSpec = tween(MCode.motion.fastMillis)),
                exit =
                    shrinkVertically(animationSpec = tween(MCode.motion.fastMillis, easing = MTransitions.leave)) +
                        fadeOut(animationSpec = tween(MCode.motion.fastMillis)),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (uiState.showAttach) {
                        ComposerIconAction(
                            icon = Icons.Rounded.Add,
                            contentDescription = attachmentContentDescription ?: "Add attachment",
                            onClick = { onAttach?.invoke() },
                            enabled = uiState.attachEnabled,
                            size = 36.dp,
                            iconSize = 18.dp,
                            containerColor = colors.surfaceMuted,
                            contentColor = colors.textSecondary,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    if (uiState.showModelChip) {
                        MComposerModelChip(
                            label = modelChipLabel.orEmpty(),
                            meta = modelChipMeta,
                            onClick = handleModelChipClick,
                            contentDescription = modelChipContentDescription,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    ComposerTrailingAction(
                        actions = actions,
                        enabled = enabled,
                        canSend = canSend,
                        onSend = performSend,
                        onStop = onStop,
                        onMic = onMic,
                        sendContentDescription = sendContentDescription ?: "Send",
                        stopContentDescription = stopContentDescription ?: "Stop",
                        micContentDescription = micContentDescription ?: "Voice input",
                        size = 36.dp,
                    )
                }
            }

            if (footer != null) {
                Box(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp)) { footer() }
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
    val animatedContainer by
        animateColorAsState(
            targetValue = containerColor,
            animationSpec = tween(MCode.motion.fastMillis),
            label = "composerActionContainer",
        )
    val animatedContent by
        animateColorAsState(
            targetValue = contentColor,
            animationSpec = tween(MCode.motion.fastMillis),
            label = "composerActionContent",
        )
    Box(
        modifier =
            modifier
                .size(size)
                .mPressScale(interaction, enabled = enabled, pressedScale = 0.9f)
                .alpha(if (enabled) 1f else 0.5f)
                .semantics {
                    this.contentDescription = contentDescription
                    role = Role.Button
                }
                .clip(CircleShape)
                .background(animatedContainer, CircleShape)
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(bounded = false),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = animatedContent, modifier = Modifier.size(iconSize))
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
                .mPressScale(interaction, enabled = enabled, pressedScale = 0.96f)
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
            modifier = Modifier.height(30.dp).padding(start = 8.dp, end = 6.dp),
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
 * [MProgressiveComposer] directly so they can supply the unified model chip and attachment action.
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
        onAttach = onAttach,
        onMic = onMic,
        onStop = onStop,
        isRunning = isRunning,
        canSend = canSend,
        enabled = enabled,
        sendContentDescription = sendContentDescription,
        attachmentContentDescription = attachContentDescription,
        micContentDescription = micContentDescription,
        stopContentDescription = stopContentDescription,
        footer = footer,
    )
}
