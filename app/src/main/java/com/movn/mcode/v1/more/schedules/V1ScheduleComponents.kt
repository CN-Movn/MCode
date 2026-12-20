package com.movn.mcode.v1.more.schedules

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.data.schedule.CronExpression
import com.yugahashimoto.andcode.data.schedule.Schedule
import com.yugahashimoto.andcode.data.schedule.ScheduleRunStatus
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val SCHEDULE_DATE_LABEL_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.SIMPLIFIED_CHINESE)
internal val SCHEDULE_DATE_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.SIMPLIFIED_CHINESE)

/** One-off feedback shown above the schedule content; tone mirrors [MBannerTone]. */
internal data class ScheduleNotice(val text: String, val tone: MBannerTone)

/** One selectable entry in the shared single-choice dialog. */
internal data class ScheduleChoice(val key: String, val label: String, val subtitle: String? = null)

internal fun formatScheduleDateTime(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(SCHEDULE_DATE_TIME_FORMAT)

internal fun formatScheduleDate(date: LocalDate): String = date.format(SCHEDULE_DATE_LABEL_FORMAT)

internal fun formatScheduleTime(minuteOfDay: Int): String {
    val safe = minuteOfDay.coerceIn(0, 23 * 60 + 59)
    return "%02d:%02d".format(Locale.US, safe / 60, safe % 60)
}

/** Chinese timing summary for a schedule card, derived only from the stored trigger fields. */
internal fun scheduleTimingSummary(schedule: Schedule): String {
    val oneTime = schedule.oneTimeAt
    if (oneTime != null) return "单次 · ${formatScheduleDateTime(oneTime)}"
    val raw = schedule.cron?.trim().orEmpty()
    if (raw.isEmpty()) return "未设置触发时间"
    val cron = CronExpression.parse(raw) ?: return "Cron：$raw（无效）"
    if (cron.hours.size == 1 && cron.minutes.size == 1) {
        val time = "%02d:%02d".format(Locale.US, cron.hours.first(), cron.minutes.first())
        val daily = cron.daysOfMonth == (1..31).toList() && cron.daysOfWeek == (0..6).toList()
        val weekly = cron.daysOfMonth == (1..31).toList() && cron.daysOfWeek.size == 1
        val monthly = cron.daysOfMonth.size == 1 && cron.daysOfWeek == (0..6).toList()
        val weekdayNames = listOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")
        return when {
            daily -> "每天 $time"
            weekly -> "每${weekdayNames[cron.daysOfWeek.first().coerceIn(0, 6)]} $time"
            monthly -> "每月 ${cron.daysOfMonth.first()} 日 $time"
            else -> "Cron：$raw"
        }
    }
    return "Cron：$raw"
}

internal fun scheduleRunStatusLabel(status: ScheduleRunStatus): String =
    when (status) {
        ScheduleRunStatus.PENDING -> "等待中"
        ScheduleRunStatus.RUNNING -> "运行中"
        ScheduleRunStatus.COMPLETED -> "已完成"
        ScheduleRunStatus.FAILED -> "失败"
        ScheduleRunStatus.SKIPPED -> "已跳过"
    }

internal fun runtimeAgentLabel(target: RuntimeTarget): String =
    when (target.agent) {
        LocalAgent.OPEN_CODE -> "OpenCode"
        LocalAgent.ANTIGRAVITY -> "Antigravity"
        LocalAgent.CODEX -> "Codex"
        null -> target.displayName
    }

internal fun runtimeStateLabel(state: RuntimeState): String =
    when (state) {
        RuntimeState.Disconnected -> "未连接"
        RuntimeState.Connecting -> "连接中"
        is RuntimeState.Connected ->
            if (state.version.isBlank()) "已连接" else "已连接（${state.version}）"
        is RuntimeState.Unavailable -> "不可用：${state.reason}"
        is RuntimeState.Failed -> "失败：${state.message}"
    }

@Composable
internal fun runtimeStateOf(target: RuntimeTarget?): RuntimeState {
    if (target == null) return RuntimeState.Disconnected
    val state by target.state.collectAsState()
    return state
}

@Composable
internal fun V1ScheduleTopBar(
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
            contentDescription = "返回",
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
internal fun V1ScheduleSectionLabel(text: String, modifier: Modifier = Modifier) {
    val colors = MCode.colors
    Text(
        text = text,
        style = MCode.typography.subhead,
        color = colors.textSecondary,
        modifier = modifier.padding(horizontal = 2.dp),
    )
}

@Composable
internal fun V1ScheduleDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(MCode.colors.divider))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun mcodeScheduleTextFieldColors() =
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
internal fun mcodeScheduleSwitchColors() =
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
internal fun V1ScheduleFieldButton(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: String? = null,
    leadingIcon: ImageVector? = null,
) {
    val colors = MCode.colors
    val borderColor =
        when {
            isError -> colors.error
            enabled -> colors.cardBorder
            else -> colors.divider
        }
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.55f)
                .clip(RoundedCornerShape(MCode.radii.md))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = "$label：$value" },
        shape = RoundedCornerShape(MCode.radii.md),
        color = colors.surfaceRaised,
        contentColor = colors.textPrimary,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.defaultMinSize(minHeight = 56.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MCode.typography.caption,
                    color = if (isError) colors.error else colors.textSecondary,
                )
                Text(
                    text = value,
                    style = MCode.typography.body,
                    color = if (enabled) colors.textPrimary else colors.textTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!supportingText.isNullOrBlank()) {
                    Text(
                        text = supportingText,
                        style = MCode.typography.footnote,
                        color = if (isError) colors.error else colors.textTertiary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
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
internal fun V1ScheduleChoiceDialog(
    title: String,
    options: List<ScheduleChoice>,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    emptyText: String = "暂无可选项",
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
                            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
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
                                            contentDescription = "已选中",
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
                        MPillButton(text = "关闭", onClick = onDismiss)
                    }
                }
            }
        }
    }
}

@Composable
internal fun V1ScheduleConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
    dismissLabel: String = "取消",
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
                        MPillButton(text = dismissLabel, onClick = onDismiss)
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
