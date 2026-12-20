package com.movn.mcode.v1.more.schedules

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.data.schedule.Schedule
import com.yugahashimoto.andcode.data.schedule.ScheduleRun
import com.yugahashimoto.andcode.data.schedule.ScheduleRunStatus
import com.yugahashimoto.andcode.feature.schedule.ScheduleViewModel
import com.yugahashimoto.andcode.feature.schedule.exactAlarmSettingsIntents
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import java.time.Instant
import kotlinx.coroutines.delay

/**
 * MCode v1.0 Schedules screen.
 *
 * Lists every persisted schedule with real enable/disable, run-now, edit, delete and run-history
 * actions. All timing, target, bot and run data comes from the app repositories.
 */
@Composable
fun V1SchedulesRoute(
    app: AndCodeApplication,
    onBack: () -> Unit,
    onOpenChat: (sessionId: String, runtimeId: String) -> Unit = { _, _ -> },
) {
    val preferences by app.preferences.state.collectAsState()
    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        V1SchedulesContent(app = app, onBack = onBack, onOpenChat = onOpenChat)
    }
}

@Composable
private fun V1SchedulesContent(
    app: AndCodeApplication,
    onBack: () -> Unit,
    onOpenChat: (sessionId: String, runtimeId: String) -> Unit,
) {
    var editorOpen by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<Schedule?>(null) }
    var notice by remember { mutableStateOf<ScheduleNotice?>(null) }

    LaunchedEffect(notice) {
        val current = notice ?: return@LaunchedEffect
        delay(4500)
        if (notice == current) notice = null
    }

    if (editorOpen) {
        V1ScheduleEditorScreen(
            app = app,
            existing = editingSchedule,
            onBack = {
                editorOpen = false
                editingSchedule = null
            },
            onSaved = { saved, wasEdit ->
                editorOpen = false
                editingSchedule = null
                notice =
                    ScheduleNotice(
                        text =
                            if (wasEdit) {
                                "已更新计划「${saved.displayName}」并重新安排提醒。"
                            } else {
                                "已创建计划「${saved.displayName}」并安排提醒。"
                            },
                        tone = MBannerTone.SUCCESS,
                    )
            },
        )
    } else {
        V1ScheduleListScreen(
            app = app,
            notice = notice,
            onNotice = { notice = it },
            onBack = onBack,
            onNew = {
                editingSchedule = null
                editorOpen = true
            },
            onEdit = { schedule ->
                editingSchedule = schedule
                editorOpen = true
            },
            onOpenChat = onOpenChat,
        )
    }
}

@Composable
private fun V1ScheduleListScreen(
    app: AndCodeApplication,
    notice: ScheduleNotice?,
    onNotice: (ScheduleNotice?) -> Unit,
    onBack: () -> Unit,
    onNew: () -> Unit,
    onEdit: (Schedule) -> Unit,
    onOpenChat: (sessionId: String, runtimeId: String) -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val schedules by app.scheduleRepository.schedules.collectAsState()
    val runs by app.scheduleRepository.runs.collectAsState()
    val targets by app.runtimeRegistry.targets.collectAsState()
    val bots by app.bots.bots.collectAsState()
    val viewModel = remember(app) { ScheduleViewModel(app.scheduleRepository, app.scheduleManager) }

    var alarmsAllowed by remember { mutableStateOf(app.scheduleManager.exactAlarmsAllowed()) }
    var pendingDelete by remember { mutableStateOf<Schedule?>(null) }
    var expandedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Re-read the exact-alarm grant when returning from the system settings screen.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    val allowed = app.scheduleManager.exactAlarmsAllowed()
                    if (allowed && !alarmsAllowed) {
                        runCatching { app.scheduleManager.rescheduleAll() }
                        onNotice(
                            ScheduleNotice(
                                text = "已获得精确闹钟权限，并已重新安排提醒。",
                                tone = MBannerTone.SUCCESS,
                            ),
                        )
                    }
                    alarmsAllowed = allowed
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Keeps "next run" labels current while the screen stays open.
    var clockTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            clockTick = System.currentTimeMillis()
        }
    }

    val runsBySchedule = remember(runs) { runs.groupBy { it.scheduleId } }
    val enabledSchedules =
        remember(schedules, clockTick) {
            schedules
                .filter { it.enabled }
                .sortedWith(
                    compareBy<Schedule> { app.scheduleManager.nextFireAt(it)?.toEpochMilli() ?: Long.MAX_VALUE }
                        .thenByDescending { it.updatedAt },
                )
        }
    val disabledSchedules = remember(schedules, clockTick) { schedules.filterNot { it.enabled }.sortedByDescending { it.updatedAt } }
    val enabledCount = schedules.count { it.enabled }

    fun openExactAlarmSettings() {
        val opened =
            exactAlarmSettingsIntents(context).any { raw ->
                val intent =
                    if (context is Activity) raw else Intent(raw).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }.isSuccess
            }
        if (!opened) {
            onNotice(
                ScheduleNotice(
                    text = "无法打开系统闹钟权限设置，请在系统设置中手动允许“闹钟和提醒”。",
                    tone = MBannerTone.ERROR,
                ),
            )
        }
    }

    fun refreshScheduleState() {
        val result = runCatching { app.scheduleManager.rescheduleAll() }
        alarmsAllowed = app.scheduleManager.exactAlarmsAllowed()
        onNotice(
            result.fold(
                onSuccess = {
                    when {
                        !alarmsAllowed ->
                            ScheduleNotice(
                                text = "已重新安排提醒，但仍缺少精确闹钟权限；Android 可能阻止后台运行。",
                                tone = MBannerTone.WARNING,
                            )
                        else ->
                            ScheduleNotice(
                                text = "已重新检查精确闹钟权限并重新安排全部提醒。",
                                tone = MBannerTone.SUCCESS,
                            )
                    }
                },
                onFailure = {
                    ScheduleNotice(
                        text = "重新安排提醒失败：${it.message ?: "未知错误"}",
                        tone = MBannerTone.ERROR,
                    )
                },
            ),
        )
    }

    fun toggleEnabled(schedule: Schedule, enabled: Boolean) {
        runCatching { viewModel.setEnabled(schedule.id, enabled) }
            .onSuccess {
                alarmsAllowed = app.scheduleManager.exactAlarmsAllowed()
                val hasNext = enabled && app.scheduleManager.nextFireAt(schedule.copy(enabled = true)) != null
                onNotice(
                    when {
                        !enabled ->
                            ScheduleNotice(
                                text = "已停用「${schedule.displayName}」，不会再自动运行。",
                                tone = MBannerTone.INFO,
                            )
                        !hasNext ->
                            ScheduleNotice(
                                text = "已启用「${schedule.displayName}」，但该计划没有后续触发时间。",
                                tone = MBannerTone.WARNING,
                            )
                        !alarmsAllowed ->
                            ScheduleNotice(
                                text = "已启用「${schedule.displayName}」，但缺少精确闹钟权限，后台运行可能被系统阻止。",
                                tone = MBannerTone.WARNING,
                            )
                        else ->
                            ScheduleNotice(
                                text = "已启用「${schedule.displayName}」并重新安排提醒。",
                                tone = MBannerTone.SUCCESS,
                            )
                    },
                )
            }
            .onFailure {
                onNotice(
                    ScheduleNotice(
                        text = "更新启用状态失败：${it.message ?: "未知错误"}",
                        tone = MBannerTone.ERROR,
                    ),
                )
            }
    }

    fun runNow(schedule: Schedule) {
        if (app.scheduleRepository.hasActiveRun(schedule.id)) {
            onNotice(
                ScheduleNotice(
                    text = "「${schedule.displayName}」正在运行中，请等待当前运行结束。",
                    tone = MBannerTone.WARNING,
                ),
            )
            return
        }
        val started = runCatching { app.scheduleManager.runNow(schedule.id) }.getOrDefault(false)
        onNotice(
            if (started) {
                ScheduleNotice(
                    text = "已启动「${schedule.displayName}」的运行，稍后可在运行记录中查看结果。",
                    tone = MBannerTone.SUCCESS,
                )
            } else {
                ScheduleNotice(
                    text = "无法启动「${schedule.displayName}」：系统拒绝了前台服务启动。",
                    tone = MBannerTone.ERROR,
                )
            },
        )
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            V1ScheduleTopBar(
                title = "已安排",
                onBack = onBack,
                actions = {
                    MFloatingIconButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "新建计划",
                        onClick = onNew,
                    )
                },
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!alarmsAllowed) {
                    item(key = "exact-alarm-banner") {
                        MInlineBanner(
                            title = "需要精确闹钟权限",
                            text = "尚未允许“闹钟和提醒”。没有该权限时，Android 会阻止已安排的运行在后台启动。",
                            tone = MBannerTone.WARNING,
                            actionLabel = "去授权",
                            onAction = ::openExactAlarmSettings,
                        )
                    }
                }
                notice?.let { current ->
                    item(key = "notice") {
                        MInlineBanner(
                            text = current.text,
                            tone = current.tone,
                        )
                    }
                }
                item(key = "summary") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text =
                                    if (schedules.isEmpty()) {
                                        "共 0 项"
                                    } else {
                                        "共 ${schedules.size} 项 · $enabledCount 项已启用"
                                    },
                                style = MCode.typography.subhead,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "已启用任务按下次运行时间排序，未启用任务按更新时间排序。",
                                style = MCode.typography.footnote,
                                color = colors.textTertiary,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        MPillButton(
                            text = "重新检查",
                            onClick = ::refreshScheduleState,
                            leadingIcon = Icons.Rounded.Refresh,
                        )
                    }
                }
                if (schedules.isEmpty()) {
                    item(key = "empty") {
                        MEmptyState(
                            icon = Icons.Rounded.CalendarMonth,
                            title = "还没有已安排的计划",
                            body = "创建单次或周期任务，让 Agent 在指定时间自动运行提示词。定时运行需要精确闹钟权限，并受系统后台限制影响。",
                            actionLabel = "新建计划",
                            actionIcon = Icons.Rounded.Add,
                            onAction = onNew,
                        )
                    }
                } else {
                    if (enabledSchedules.isNotEmpty()) {
                        item(key = "enabled-header") {
                            V1ScheduleSectionLabel("已启用（${enabledSchedules.size}）")
                        }
                        items(enabledSchedules, key = { it.id }) { schedule ->
                            val botId = schedule.botId?.takeIf { it.isNotBlank() }
                            val botName = botId?.let { id -> bots.firstOrNull { it.id == id }?.name }
                            ScheduleCard(
                                schedule = schedule,
                                scheduleRuns = runsBySchedule[schedule.id].orEmpty(),
                                targets = targets,
                                botId = botId,
                                botName = botName,
                                nextFireAt = app.scheduleManager.nextFireAt(schedule),
                                expanded = schedule.id in expandedIds,
                                onToggleExpanded = {
                                    expandedIds =
                                        if (schedule.id in expandedIds) {
                                            expandedIds - schedule.id
                                        } else {
                                            expandedIds + schedule.id
                                        }
                                },
                                onToggleEnabled = { enabled -> toggleEnabled(schedule, enabled) },
                                onEdit = { onEdit(schedule) },
                                onDelete = { pendingDelete = schedule },
                                onRunNow = { runNow(schedule) },
                                onOpenChat = onOpenChat,
                            )
                        }
                    }
                    if (disabledSchedules.isNotEmpty()) {
                        item(key = "disabled-header") {
                            V1ScheduleSectionLabel(
                                text = "未启用（${disabledSchedules.size}）",
                                modifier = Modifier.padding(top = if (enabledSchedules.isEmpty()) 0.dp else 8.dp),
                            )
                        }
                        items(disabledSchedules, key = { it.id }) { schedule ->
                            val botId = schedule.botId?.takeIf { it.isNotBlank() }
                            val botName = botId?.let { id -> bots.firstOrNull { it.id == id }?.name }
                            ScheduleCard(
                                schedule = schedule,
                                scheduleRuns = runsBySchedule[schedule.id].orEmpty(),
                                targets = targets,
                                botId = botId,
                                botName = botName,
                                nextFireAt = app.scheduleManager.nextFireAt(schedule),
                                expanded = schedule.id in expandedIds,
                                onToggleExpanded = {
                                    expandedIds =
                                        if (schedule.id in expandedIds) {
                                            expandedIds - schedule.id
                                        } else {
                                            expandedIds + schedule.id
                                        }
                                },
                                onToggleEnabled = { enabled -> toggleEnabled(schedule, enabled) },
                                onEdit = { onEdit(schedule) },
                                onDelete = { pendingDelete = schedule },
                                onRunNow = { runNow(schedule) },
                                onOpenChat = onOpenChat,
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { schedule ->
        V1ScheduleConfirmDialog(
            title = "删除计划？",
            body = "将删除「${schedule.displayName}」及其全部运行历史，并取消已安排的提醒。此操作无法撤销。",
            confirmLabel = "删除",
            danger = true,
            onConfirm = {
                pendingDelete = null
                runCatching { viewModel.delete(schedule.id) }
                    .onSuccess {
                        onNotice(
                            ScheduleNotice(
                                text = "已删除计划「${schedule.displayName}」。",
                                tone = MBannerTone.SUCCESS,
                            ),
                        )
                    }
                    .onFailure {
                        onNotice(
                            ScheduleNotice(
                                text = "删除计划失败：${it.message ?: "未知错误"}",
                                tone = MBannerTone.ERROR,
                            ),
                        )
                    }
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleCard(
    schedule: Schedule,
    scheduleRuns: List<ScheduleRun>,
    targets: List<RuntimeTarget>,
    botId: String?,
    botName: String?,
    nextFireAt: Instant?,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onRunNow: () -> Unit,
    onOpenChat: (sessionId: String, runtimeId: String) -> Unit,
) {
    val colors = MCode.colors
    val target = targets.firstOrNull { it.id == schedule.runtimeId }
    val targetState = runtimeStateOf(target)
    val activeRun = scheduleRuns.firstOrNull { it.isActive }
    val latestRun = scheduleRuns.firstOrNull()
    val hasActiveRun = activeRun != null
    val nextFireText =
        when {
            !schedule.enabled -> "未启用，不会自动触发"
            nextFireAt != null -> "下次运行：${formatScheduleDateTime(nextFireAt.toEpochMilli())}"
            schedule.oneTimeAt != null -> "单次运行时间已过"
            else -> "Cron 表达式无效或没有后续触发时间"
        }
    val targetText =
        if (target != null) {
            "运行目标：${runtimeAgentLabel(target)} · ${runtimeStateLabel(targetState)}"
        } else {
            "运行目标不可用：${schedule.runtimeId.ifBlank { "未设置" }}"
        }
    val modelSummary =
        listOfNotNull(
            schedule.providerId?.takeIf { it.isNotBlank() }?.let { provider ->
                val model = schedule.modelId?.takeIf { it.isNotBlank() }
                if (model != null) "$provider / $model" else provider
            },
            schedule.modelId?.takeIf { it.isNotBlank() }?.takeIf { schedule.providerId.isNullOrBlank() },
            schedule.agentId?.takeIf { it.isNotBlank() }?.let { "子代理：$it" },
        ).joinToString(" · ")

    MCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = schedule.displayName,
                        style = MCode.typography.title3,
                        color = if (schedule.enabled) colors.textPrimary else colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (schedule.isRecurring) {
                            MBadge(text = "周期", tint = colors.accent, container = colors.accentSoft)
                        } else {
                            MBadge(text = "单次", tint = colors.textSecondary, container = colors.surfaceStrong)
                        }
                        if (!schedule.enabled) {
                            MBadge(text = "未启用", tint = colors.textSecondary, container = colors.surfaceStrong)
                        }
                        if (botId != null) {
                            MBadge(
                                text = if (botName != null) "Bot · $botName" else "Bot 已删除",
                                tint = if (botName != null) colors.accent else colors.warning,
                                container = if (botName != null) colors.accentSoft else colors.warningSoft,
                            )
                        }
                        when (schedule.autoAcceptPermissions) {
                            true ->
                                MBadge(
                                    text = "自动允许权限",
                                    tint = colors.success,
                                    container = colors.successSoft,
                                )
                            false ->
                                MBadge(
                                    text = "不自动允许权限",
                                    tint = colors.warning,
                                    container = colors.warningSoft,
                                )
                            null -> Unit
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = schedule.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = mcodeScheduleSwitchColors(),
                    modifier =
                        Modifier.semantics {
                            contentDescription = if (schedule.enabled) "停用计划 ${schedule.displayName}" else "启用计划 ${schedule.displayName}"
                        },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = scheduleTimingSummary(schedule),
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = nextFireText,
                    style = MCode.typography.footnote,
                    color =
                        when {
                            !schedule.enabled -> colors.textTertiary
                            nextFireAt != null -> colors.textPrimary
                            else -> colors.warning
                        },
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(MCode.radii.sm),
                color = colors.surfaceMuted,
                contentColor = colors.textPrimary,
            ) {
                Text(
                    text = schedule.prompt,
                    style = MCode.typography.callout,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = targetText,
                    style = MCode.typography.footnote,
                    color = if (target == null) colors.error else colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (schedule.workspacePath.isNotBlank()) {
                    Text(
                        text = "工作区：${schedule.workspacePath}",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (modelSummary.isNotBlank()) {
                    Text(
                        text = "模型与代理：$modelSummary",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            when {
                activeRun != null -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = colors.accent,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "正在运行 · 开始于 ${formatScheduleDateTime(activeRun.startedAt)}",
                            style = MCode.typography.footnote,
                            color = colors.accent,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                latestRun != null -> {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MBadge(
                                text = scheduleRunStatusLabel(latestRun.status),
                                tint = scheduleRunStatusTint(latestRun.status),
                                container = scheduleRunStatusContainer(latestRun.status),
                            )
                            Text(
                                text = "上次运行：${formatScheduleDateTime(latestRun.startedAt)}",
                                style = MCode.typography.footnote,
                                color = colors.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        val error = latestRun.error?.takeIf { it.isNotBlank() }
                        if (error != null) {
                            Text(
                                text = "原因：$error",
                                style = MCode.typography.footnote,
                                color = colors.error,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                else -> {
                    Text(
                        text = "尚无运行记录",
                        style = MCode.typography.footnote,
                        color = colors.textTertiary,
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MPillButton(
                    text = if (hasActiveRun) "运行中…" else "立即运行",
                    onClick = onRunNow,
                    enabled = !hasActiveRun,
                    leadingIcon = Icons.Rounded.PlayArrow,
                )
                MPillButton(
                    text = "编辑",
                    onClick = onEdit,
                    leadingIcon = Icons.Rounded.Edit,
                )
                MPillButton(
                    text = "删除",
                    onClick = onDelete,
                    leadingIcon = Icons.Rounded.Delete,
                )
                if (scheduleRuns.isNotEmpty()) {
                    MPillButton(
                        text = if (expanded) "收起记录" else "运行记录 (${scheduleRuns.size})",
                        onClick = onToggleExpanded,
                        trailingIcon = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    )
                }
            }

            if (expanded && scheduleRuns.isNotEmpty()) {
                V1ScheduleDivider()
                Text(
                    text = "最近运行记录（最多显示 3 条）",
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
                scheduleRuns.take(3).forEachIndexed { index, run ->
                    if (index > 0) V1ScheduleDivider()
                    ScheduleRunRow(
                        run = run,
                        runtimeExists = targets.any { it.id == run.runtimeId },
                        onOpenChat = onOpenChat,
                    )
                }
                if (scheduleRuns.size > 3) {
                    Text(
                        text = "共 ${scheduleRuns.size} 条记录，仅显示最近 3 条。",
                        style = MCode.typography.caption,
                        color = colors.textTertiary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScheduleRunRow(
    run: ScheduleRun,
    runtimeExists: Boolean,
    onOpenChat: (sessionId: String, runtimeId: String) -> Unit,
) {
    val colors = MCode.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MBadge(
                        text = scheduleRunStatusLabel(run.status),
                        tint = scheduleRunStatusTint(run.status),
                        container = scheduleRunStatusContainer(run.status),
                    )
                    Text(
                        text = formatScheduleDateTime(run.startedAt),
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val finishedAt = run.finishedAt
                if (finishedAt != null) {
                    Text(
                        text = "结束：${formatScheduleDateTime(finishedAt)}",
                        style = MCode.typography.caption,
                        color = colors.textTertiary,
                    )
                }
                val error = run.error?.takeIf { it.isNotBlank() }
                if (error != null) {
                    Text(
                        text = "原因：$error",
                        style = MCode.typography.footnote,
                        color = colors.error,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            when {
                run.sessionId.isBlank() -> {
                    Text(
                        text = "无会话",
                        style = MCode.typography.caption,
                        color = colors.textTertiary,
                    )
                }
                !runtimeExists -> {
                    Text(
                        text = "运行时不可用",
                        style = MCode.typography.caption,
                        color = colors.textTertiary,
                    )
                }
                else -> {
                    MPillButton(
                        text = "打开对话",
                        onClick = { onOpenChat(run.sessionId, run.runtimeId) },
                        leadingIcon = Icons.Rounded.PlayArrow,
                    )
                }
            }
        }
    }
}

@Composable
private fun scheduleRunStatusTint(status: ScheduleRunStatus): Color {
    val colors = MCode.colors
    return when (status) {
        ScheduleRunStatus.PENDING, ScheduleRunStatus.RUNNING -> colors.accent
        ScheduleRunStatus.COMPLETED -> colors.success
        ScheduleRunStatus.FAILED -> colors.error
        ScheduleRunStatus.SKIPPED -> colors.warning
    }
}

@Composable
private fun scheduleRunStatusContainer(status: ScheduleRunStatus): Color {
    val colors = MCode.colors
    return when (status) {
        ScheduleRunStatus.PENDING, ScheduleRunStatus.RUNNING -> colors.accentSoft
        ScheduleRunStatus.COMPLETED -> colors.successSoft
        ScheduleRunStatus.FAILED -> colors.errorSoft
        ScheduleRunStatus.SKIPPED -> colors.warningSoft
    }
}
