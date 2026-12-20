package com.movn.mcode.v1.bots.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBotAvatar
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import java.io.File

/** Collects a target's live runtime state, or null when no target is selected. */
@Composable
internal fun rememberRuntimeState(target: RuntimeTarget?): RuntimeState? =
    if (target == null) null else target.state.collectAsState().value

/** The user-facing name of a runtime target: the agent's product name locally, profile name remotely. */
@Composable
internal fun runtimeTargetDisplayName(target: RuntimeTarget): String {
    val agent = target.agent ?: return target.displayName
    return stringResource(agent.displayNameRes)
}

@Composable
internal fun BotSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    contentPadding: PaddingValues = PaddingValues(MCode.spacing.cardPadding),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MCode.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                MIconTile(
                    icon = icon,
                    tint = iconTint ?: colors.accent,
                    size = 32.dp,
                    iconSize = 18.dp,
                )
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MCode.typography.title3,
                    color = colors.textPrimary,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        MCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = contentPadding,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MCode.spacing.sm),
                content = content,
            )
        }
    }
}

@Composable
internal fun BotTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 8,
    isError: Boolean = false,
    supportingText: String? = null,
    enabled: Boolean = true,
) {
    val colors = MCode.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        isError = isError,
        label = if (label.isNotBlank()) {
            { Text(label, style = MCode.typography.footnote) }
        } else {
            null
        },
        placeholder = if (!placeholder.isNullOrBlank()) {
            { Text(placeholder, style = MCode.typography.callout) }
        } else {
            null
        },
        supportingText = if (supportingText != null) {
            {
                Text(
                    text = supportingText,
                    style = MCode.typography.caption,
                    color = if (isError) colors.error else colors.textTertiary,
                )
            }
        } else {
            null
        },
        textStyle = MCode.typography.callout.copy(color = colors.textPrimary),
        shape = RoundedCornerShape(MCode.radii.md),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary,
            disabledTextColor = colors.textTertiary,
            focusedContainerColor = colors.surfaceRaised,
            unfocusedContainerColor = colors.surfaceRaised,
            disabledContainerColor = colors.surfaceMuted,
            cursorColor = colors.accent,
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.cardBorder,
            disabledBorderColor = colors.divider,
            errorBorderColor = colors.error,
            focusedLabelColor = colors.accent,
            unfocusedLabelColor = colors.textSecondary,
            disabledLabelColor = colors.textTertiary,
            errorLabelColor = colors.error,
            focusedPlaceholderColor = colors.textTertiary,
            unfocusedPlaceholderColor = colors.textTertiary,
            disabledPlaceholderColor = colors.textTertiary,
            focusedSupportingTextColor = colors.textTertiary,
            unfocusedSupportingTextColor = colors.textTertiary,
            errorSupportingTextColor = colors.error,
        ),
    )
}

@Composable
internal fun BotSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val colors = MCode.colors
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MCode.radii.sm))
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                )
                .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MCode.typography.bodyStrong, color = colors.textPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = colors.onAccent,
                    checkedTrackColor = colors.accent,
                    checkedBorderColor = colors.accent,
                    uncheckedThumbColor = colors.textSecondary,
                    uncheckedTrackColor = colors.surfaceStrong,
                    uncheckedBorderColor = colors.cardBorder,
                ),
        )
    }
}

@Composable
internal fun BotActionText(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color? = null,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val colors = MCode.colors
    val tint = (color ?: colors.accent).let { if (enabled) it else it.copy(alpha = 0.38f) }
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = text,
            style = MCode.typography.subhead,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun BotColorOptionChip(
    label: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    val shape = RoundedCornerShape(MCode.radii.full)
    Row(
        modifier =
            modifier
                .height(MCode.sizes.chipHeight)
                .clip(shape)
                .background(if (selected) colors.accentSoft else colors.surfaceStrong)
                .border(1.dp, if (selected) colors.accent else colors.cardBorder, shape)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .semantics { contentDescription = "颜色：$label" }
                .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(color),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MCode.typography.subhead,
            color = if (selected) colors.accent else colors.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
internal fun BotSelectableRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val colors = MCode.colors
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MCode.radii.sm))
                .background(if (selected) colors.accentSoft else Color.Transparent)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MCode.typography.bodyStrong,
                color = if (selected) colors.accent else colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun BotAvatarPreview(
    iconId: String,
    colorId: String,
    imageFile: File?,
    modifier: Modifier = Modifier,
    size: Dp = MCode.sizes.botAvatarLarge,
    contentDescription: String? = "Bot 头像预览",
) {
    val bitmap =
        remember(imageFile?.absolutePath, imageFile?.lastModified(), imageFile?.length()) {
            if (imageFile != null && imageFile.isFile) {
                runCatching { BitmapFactory.decodeFile(imageFile.absolutePath)?.asImageBitmap() }.getOrNull()
            } else {
                null
            }
        }
    val imageContent: (@Composable () -> Unit)? =
        if (bitmap != null) {
            {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            null
        }
    MBotAvatar(
        icon = botAvatarIconFor(iconId),
        modifier = modifier,
        contentDescription = contentDescription,
        size = size,
        containerColor = botAvatarContainerFor(colorId),
        contentColor = botAvatarTintFor(colorId),
        image = imageContent,
    )
}

@Composable
internal fun MCodeConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmColor: Color? = null,
    dismissLabel: String = "取消",
) {
    val colors = MCode.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceRaised,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(MCode.radii.lg),
        tonalElevation = 0.dp,
        title = { Text(text = title, style = MCode.typography.title3, color = colors.textPrimary) },
        text = { Text(text = text, style = MCode.typography.callout, color = colors.textSecondary) },
        confirmButton = {
            BotActionText(
                text = confirmLabel,
                onClick = onConfirm,
                color = confirmColor ?: colors.accent,
            )
        },
        dismissButton = {
            BotActionText(
                text = dismissLabel,
                onClick = onDismiss,
                color = colors.textSecondary,
            )
        },
    )
}

@Composable
internal fun BotEmptyHint(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MCode.radii.md))
                .background(colors.surfaceMuted)
                .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Text(
            text = text,
            style = MCode.typography.footnote,
            color = colors.textSecondary,
        )
    }
}
