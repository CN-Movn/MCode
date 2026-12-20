package com.movn.mcode.v1.more.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import com.yugahashimoto.andcode.R
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.theme.MCode

internal data class SettingsNotice(val text: String, val tone: MBannerTone)

internal data class SettingsChoice(val key: String, val label: String, val subtitle: String? = null)

@Composable
internal fun V1SettingsTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = MCode.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MFloatingIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.v1_pref_main_back),
            onClick = onBack,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            style = MCode.typography.title2,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
internal fun V1SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MCode.colors
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MCode.typography.subhead,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        MCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
internal fun V1SettingsDivider() {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 52.dp, end = 16.dp)
                .height(0.5.dp)
                .background(MCode.colors.divider),
    )
}

@Composable
internal fun V1SettingsRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MCode.colors
    val clickableModifier =
        if (onClick != null) {
            Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        } else {
            Modifier
        }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .then(clickableModifier)
                .alpha(if (enabled || onClick == null) 1f else 0.55f)
                .defaultMinSize(minHeight = 60.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MIconTile(
            icon = icon,
            tint = if (iconTint == colors.error) iconTint else colors.textSecondary,
            size = 24.dp,
            iconSize = 20.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!value.isNullOrBlank()) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = value,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 156.dp),
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        } else if (onClick != null) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun V1SettingsStepperRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    value: String,
    decrementEnabled: Boolean,
    incrementEnabled: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    val colors = MCode.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MIconTile(
            icon = icon,
            tint = if (iconTint == colors.error) iconTint else colors.textSecondary,
            size = 24.dp,
            iconSize = 20.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepperButton(
                symbol = "−",
                contentDescription = stringResource(R.string.v1_pref_main_decrease, title),
                enabled = decrementEnabled,
                onClick = onDecrement,
            )
            Text(
                text = value,
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.widthIn(min = 46.dp).padding(horizontal = 2.dp),
            )
            StepperButton(
                symbol = "+",
                contentDescription = stringResource(R.string.v1_pref_main_increase, title),
                enabled = incrementEnabled,
                onClick = onIncrement,
            )
        }
    }
}

@Composable
private fun StepperButton(
    symbol: String,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    Box(
        modifier =
            Modifier
                .size(MCode.sizes.touchTarget)
                .alpha(if (enabled) 1f else 0.4f)
                .clip(CircleShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.size(36.dp),
            shape = CircleShape,
            color = if (enabled) colors.surfaceStrong else colors.surfaceMuted,
            contentColor = if (enabled) colors.textPrimary else colors.textTertiary,
            border = BorderStroke(1.dp, colors.cardBorder),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = symbol,
                    style = MCode.typography.title3,
                    color = if (enabled) colors.textPrimary else colors.textTertiary,
                )
            }
        }
    }
}

@Composable
internal fun V1SettingsNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MCode.typography.footnote,
        color = MCode.colors.textTertiary,
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun mcodeSettingsTextFieldColors() =
    OutlinedTextFieldDefaults.colors(
        focusedTextColor = MCode.colors.textPrimary,
        unfocusedTextColor = MCode.colors.textPrimary,
        disabledTextColor = MCode.colors.textTertiary,
        focusedContainerColor = MCode.colors.surfaceRaised,
        unfocusedContainerColor = MCode.colors.surfaceRaised,
        disabledContainerColor = MCode.colors.surfaceMuted,
        cursorColor = MCode.colors.accent,
        focusedBorderColor = MCode.colors.accent,
        unfocusedBorderColor = MCode.colors.cardBorder,
        disabledBorderColor = MCode.colors.divider,
        focusedLabelColor = MCode.colors.accent,
        unfocusedLabelColor = MCode.colors.textSecondary,
        disabledLabelColor = MCode.colors.textTertiary,
        focusedPlaceholderColor = MCode.colors.textTertiary,
        unfocusedPlaceholderColor = MCode.colors.textTertiary,
        focusedSupportingTextColor = MCode.colors.textSecondary,
        unfocusedSupportingTextColor = MCode.colors.textSecondary,
        errorTextColor = MCode.colors.textPrimary,
        errorContainerColor = MCode.colors.surfaceRaised,
        errorCursorColor = MCode.colors.accent,
        errorBorderColor = MCode.colors.error,
        errorLabelColor = MCode.colors.error,
        errorSupportingTextColor = MCode.colors.error,
    )

@Composable
internal fun mcodeSettingsSwitchColors() =
    SwitchDefaults.colors(
        checkedThumbColor = MCode.colors.onAccent,
        checkedTrackColor = MCode.colors.accent,
        checkedBorderColor = MCode.colors.accent,
        uncheckedThumbColor = MCode.colors.textSecondary,
        uncheckedTrackColor = MCode.colors.surfaceStrong,
        uncheckedBorderColor = MCode.colors.cardBorder,
        disabledCheckedThumbColor = MCode.colors.onAccent.copy(alpha = 0.5f),
        disabledCheckedTrackColor = MCode.colors.accent.copy(alpha = 0.4f),
        disabledUncheckedThumbColor = MCode.colors.textTertiary,
        disabledUncheckedTrackColor = MCode.colors.surfaceMuted,
    )

@Composable
internal fun V1SettingsChoiceDialog(
    title: String,
    options: List<SettingsChoice>,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    emptyText: String = stringResource(R.string.v1_pref_main_options),
) {
    val colors = MCode.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().imePadding().padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
                shape = RoundedCornerShape(MCode.radii.xl),
                color = colors.surfaceRaised,
                contentColor = colors.textPrimary,
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Column(Modifier.padding(vertical = 16.dp)) {
                    Text(
                        text = title,
                        style = MCode.typography.title3,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                    if (options.isEmpty()) {
                        Text(
                            text = emptyText,
                            style = MCode.typography.callout,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                        ) {
                            items(options, key = { it.key }) { option ->
                                val selected = option.key == selectedKey
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = MCode.sizes.touchTarget)
                                            .clickable(role = Role.Button) { onSelect(option.key) }
                                            .padding(horizontal = 20.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = option.label,
                                            style = MCode.typography.body,
                                            color = if (selected) colors.accent else colors.textPrimary,
                                        )
                                        if (!option.subtitle.isNullOrBlank()) {
                                            Text(
                                                text = option.subtitle,
                                                style = MCode.typography.footnote,
                                                color = colors.textSecondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (selected) {
                                        Spacer(Modifier.width(8.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = stringResource(R.string.v1_pref_main_selected),
                                            tint = colors.accent,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        MPillButton(text = stringResource(R.string.v1_pref_main_close), onClick = onDismiss)
                    }
                }
            }
        }
    }
}

@Composable
internal fun V1SettingsConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
) {
    val colors = MCode.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().imePadding().padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp),
                shape = RoundedCornerShape(MCode.radii.xl),
                color = colors.surfaceRaised,
                contentColor = colors.textPrimary,
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(text = title, style = MCode.typography.title3, color = colors.textPrimary)
                    Text(text = body, style = MCode.typography.callout, color = colors.textSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MPillButton(text = stringResource(R.string.v1_pref_main_cancel), onClick = onDismiss)
                        Surface(
                            modifier =
                                Modifier
                                    .defaultMinSize(minHeight = MCode.sizes.touchTarget)
                                    .clip(RoundedCornerShape(MCode.radii.full))
                                    .clickable(role = Role.Button, onClick = onConfirm)
                                    .semantics { contentDescription = confirmLabel },
                            shape = RoundedCornerShape(MCode.radii.full),
                            color = if (danger) colors.error else colors.accent,
                            contentColor = colors.onAccent,
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(text = confirmLabel, style = MCode.typography.bodyStrong)
                            }
                        }
                    }
                }
            }
        }
    }
}
