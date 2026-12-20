package com.movn.mcode.v1.more.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.BuildConfig
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.feature.androidcontrol.AndroidControlStatus

/** Settings row whose whole row and trailing switch persist one boolean preference. */
@Composable
internal fun V1SettingsToggleRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    V1SettingsRow(
        icon = icon,
        iconTint = iconTint,
        title = title,
        subtitle = subtitle,
        modifier = modifier,
        enabled = enabled,
        onClick = { onCheckedChange(!checked) },
        trailing = {
            SettingsSwitch(
                checked = checked,
                enabled = enabled,
                contentDescription = title,
                onCheckedChange = onCheckedChange,
            )
        },
    )
}

@Composable
internal fun V1SettingsSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueText: String,
    onValueChange: (Float) -> Unit,
    supportingText: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MCode.typography.subhead,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = valueText,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                textAlign = TextAlign.End,
            )
        }
        Slider(
            value = value.coerceIn(valueRange),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!supportingText.isNullOrBlank()) {
            Text(
                text = supportingText,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
internal fun V1SettingsOutlinedField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    secret: Boolean = false,
    isError: Boolean = false,
    supportingText: String? = null,
    minLines: Int = 1,
    maxLines: Int = 1,
    textStyle: TextStyle = MCode.typography.body,
) {
    val colors = MCode.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = minLines == 1 && maxLines == 1,
        minLines = minLines,
        maxLines = maxLines,
        isError = isError,
        textStyle = textStyle,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions =
            KeyboardOptions(
                keyboardType = if (secret) KeyboardType.Password else KeyboardType.Text,
            ),
        supportingText =
            supportingText?.let {
                {
                    Text(
                        text = it,
                        color = if (isError) colors.error else colors.textSecondary,
                    )
                }
            },
        colors = mcodeSettingsTextFieldColors(),
    )
}

@Composable
internal fun V1SettingsMetricRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MCode.typography.footnote,
            color = colors.textSecondary,
            modifier = Modifier.weight(0.45f),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = value,
            style = MCode.typography.footnote,
            color = colors.textPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.55f),
        )
    }
}

@Composable
internal fun V1SettingsInfoNote(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MCode.typography.footnote,
        color = MCode.colors.textSecondary,
        modifier = modifier.fillMaxWidth(),
    )
}

/** Opens a system settings screen, adding NEW_TASK only when called with a non-Activity context. */
internal fun openV1AndroidSettingsScreen(
    context: Context,
    action: String,
    uri: Uri? = null,
): Boolean =
    runCatching {
        val intent =
            Intent(action).apply {
                if (uri != null) data = uri
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

internal fun openV1OverlayPermissionSettings(context: Context): Boolean =
    openV1AndroidSettingsScreen(
        context = context,
        action = Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        uri = Uri.parse("package:${context.packageName}"),
    )

@Composable
internal fun V1AndroidControlSetupDialog(
    status: AndroidControlStatus,
    onOpenAccessibility: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onOpenAdb: () -> Unit,
    onDismiss: () -> Unit,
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
                modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
                shape = RoundedCornerShape(MCode.radii.xl),
                color = colors.surfaceRaised,
                contentColor = colors.textPrimary,
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.v1_android_setup_title),
                        style = MCode.typography.title3,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = stringResource(R.string.v1_android_setup_description),
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                    MCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            if (!BuildConfig.IS_PLAY_DISTRIBUTION) {
                                V1SettingsRow(
                                    icon = Icons.Rounded.Build,
                                    iconTint = colors.categoryProject,
                                    title = stringResource(R.string.v1_android_setup_accessibility),
                                    value =
                                        stringResource(
                                            if (status.accessibilityGranted) {
                                                R.string.v1_status_granted
                                            } else {
                                                R.string.v1_status_not_granted
                                            },
                                        ),
                                    onClick = onOpenAccessibility,
                                )
                                V1SettingsDivider()
                                V1SettingsRow(
                                    icon = Icons.Rounded.Notifications,
                                    iconTint = colors.categoryScheduled,
                                    title = stringResource(R.string.v1_android_setup_notifications),
                                    value =
                                        stringResource(
                                            if (status.notificationAccessGranted) {
                                                R.string.v1_status_granted
                                            } else {
                                                R.string.v1_status_not_granted
                                            },
                                        ),
                                    onClick = onOpenNotificationAccess,
                                )
                                V1SettingsDivider()
                            } else {
                                Text(
                                    text = stringResource(R.string.v1_android_setup_play_limited),
                                    style = MCode.typography.footnote,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(14.dp),
                                )
                                V1SettingsDivider()
                            }
                            V1SettingsRow(
                                icon = Icons.Rounded.Terminal,
                                iconTint = colors.categoryTerminal,
                                title = stringResource(R.string.v1_android_setup_adb),
                                value =
                                    stringResource(
                                        if (status.adbConnected) {
                                            R.string.v1_status_connected
                                        } else {
                                            R.string.v1_status_not_connected
                                        },
                                    ),
                                onClick = onOpenAdb,
                            )
                        }
                    }
                    MPrimaryButton(
                        text = stringResource(R.string.v1_android_setup_done),
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
