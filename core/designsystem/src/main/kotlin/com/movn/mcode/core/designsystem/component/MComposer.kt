package com.movn.mcode.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.theme.MCode

/** Capsule input field used by the Home and Bot conversations. */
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
    val colors = MCode.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = colors.surfaceRaised,
        border = BorderStroke(1.dp, if (focused) colors.accent else colors.cardBorder),
        shadowElevation = 2.dp,
    ) {
        androidx.compose.foundation.layout.Column {
            Row(
                modifier =
                    Modifier
                        .defaultMinSize(minHeight = MCode.sizes.composerMinHeight)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onAttach != null) {
                    ComposerCircleAction(
                        icon = Icons.Rounded.Add,
                        contentDescription = attachContentDescription ?: "Attach",
                        onClick = onAttach,
                        enabled = enabled,
                    )
                    Spacer(Modifier.width(2.dp))
                } else {
                    Spacer(Modifier.width(10.dp))
                }
                Box(
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MCode.typography.body,
                            color = colors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 120.dp),
                        enabled = enabled,
                        textStyle = MCode.typography.body.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accent),
                        maxLines = 6,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { if (canSend && enabled) onSend() }),
                        interactionSource = interaction,
                    )
                }
                when {
                    isRunning && onStop != null ->
                        ComposerCircleAction(
                            icon = Icons.Rounded.Stop,
                            contentDescription = stopContentDescription ?: "Stop",
                            onClick = onStop,
                            containerColor = colors.textPrimary,
                            contentColor = colors.canvas,
                        )
                    value.isNotBlank() || canSend ->
                        ComposerCircleAction(
                            icon = Icons.Rounded.ArrowUpward,
                            contentDescription = sendContentDescription ?: "Send",
                            onClick = onSend,
                            enabled = enabled && canSend,
                            containerColor = if (enabled && canSend) colors.accent else colors.surfaceStrong,
                            contentColor = if (enabled && canSend) colors.onAccent else colors.textTertiary,
                        )
                    onMic != null ->
                        ComposerCircleAction(
                            icon = Icons.Rounded.Mic,
                            contentDescription = micContentDescription ?: "Voice input",
                            onClick = onMic,
                            enabled = enabled,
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
private fun ComposerCircleAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: androidx.compose.ui.graphics.Color? = null,
    contentColor: androidx.compose.ui.graphics.Color? = null,
) {
    val colors = MCode.colors
    val bg = containerColor ?: colors.surfaceRaised
    val fg = contentColor ?: colors.textPrimary
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .size(44.dp)
                .semantics {
                    this.contentDescription = contentDescription
                    role = Role.Button
                }
                .background(bg, CircleShape)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
    }
}

/** Tappable capsule used on the More page and in empty-state search entry points. */
@Composable
fun MSearchCapsule(
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMicClick: (() -> Unit)? = null,
    micContentDescription: String? = null,
) {
    val colors = MCode.colors
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics { role = Role.Button }
                .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(MCode.radii.full),
        color = colors.surfaceRaised,
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.defaultMinSize(minHeight = 52.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = placeholder,
                style = MCode.typography.body,
                color = colors.textTertiary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (onMicClick != null) {
                Box(
                    modifier =
                        Modifier
                            .size(44.dp)
                            .semantics {
                                contentDescription = micContentDescription ?: "Voice search"
                                role = Role.Button
                            }
                            .clickable(role = Role.Button, onClick = onMicClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

/** Search input used on the unified search page. */
@Composable
fun MSearchInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backContentDescription: String? = null,
    clearContentDescription: String? = null,
) {
    val colors = MCode.colors
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = MCode.spacing.sm, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MFloatingIconButton(
            icon = Icons.Rounded.Close,
            contentDescription = backContentDescription ?: "Back",
            onClick = onBack,
        )
        Spacer(Modifier.width(8.dp))
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(MCode.radii.full),
            color = colors.surfaceRaised,
            border = BorderStroke(1.dp, colors.cardBorder),
        ) {
            Row(
                modifier = Modifier.defaultMinSize(minHeight = 52.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = MCode.typography.body, color = colors.textTertiary)
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MCode.typography.body.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accent),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    )
                }
                if (value.isNotEmpty()) {
                    Box(
                        modifier =
                            Modifier
                                .size(40.dp)
                                .semantics {
                                    contentDescription = clearContentDescription ?: "Clear"
                                    role = Role.Button
                                }
                                .clickable(role = Role.Button) { onValueChange("") },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}
