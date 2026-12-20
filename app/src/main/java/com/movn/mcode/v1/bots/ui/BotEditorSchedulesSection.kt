package com.movn.mcode.v1.bots.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.model.Bot
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.data.schedule.Schedule
import com.yugahashimoto.andcode.data.schedule.ScheduleRun
import com.yugahashimoto.andcode.feature.schedule.ScheduleRuntimeCandidate
import com.yugahashimoto.andcode.feature.schedule.exactAlarmSettingsIntents
import com.yugahashimoto.andcode.feature.schedule.resolveBotScheduleRuntimeId
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import java.time.LocalDate

private enum class BotScheduleMode { ONE_TIME, CRON }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BotSchedulesSection(
    app: AndCodeApplication,
    bot: Bot,
    onMessage: (String) -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val schedules by app.scheduleRepository.schedules.collectAsState()
    val runs by app.scheduleRepository.runs.collectAsState()
    val runtimeTargets by app.runtimeRegistry.targets.collectAsState()
    val botSchedules =
        remember(schedules, bot.id) {
            schedules.filter { it.botId == bot.id }.sortedByDescending { it.updatedAt }
        }
    val resolvedTarget =
        remember(runtimeTargets, bot.agent) {
            val candidates =
                runtimeTargets.map { target ->
                    val state = target.state.value
                    ScheduleRuntimeCandidate(
                        id = target.id,
                        agentId = target.agent?.id,
                        connected = state is RuntimeState.Connected,
                        unavailable = state is RuntimeState.Unavailable,
                    )
                }
            resolveBotScheduleRuntimeId(bot.agent.id, null, candidates)
                ?.let { resolvedId -> runtimeTargets.firstOrNull { it.id == resolvedId } }
        }
    val resolvedTargetState = rememberRuntimeState(resolvedTarget)
    var alarmsAllowed by remember(bot.id) { mutableStateOf(app.scheduleManager.exactAlarmsAllowed()) }
    val alarmSettingsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            alarmsAllowed = app.scheduleManager.exactAlarmsAllowed()
        }
    var showCreateForm by remember(bot.id) { mutableStateOf(false) }
    var pendingDelete by remember(bot.id) { mutableStateOf<Schedule?>(null) }

    BotSectionCard(
        title = "定时任务",
        subtitle = "按计划自动以这个 Bot 的身份运行任务，运行产生的会话会关联回 Bot",
        icon = Icons.Rounded.Schedule,
    ) {
        if (!alarmsAllowed) {
            MInlineBanner(
                title = "需要精确闹钟权限",
                text = "未授予精确闹钟权限时，系统可能拒绝启动定时任务，任务可能无法按时运行。",
                tone = MBannerTone.WARNING,
                actionLabel = "去授权",
                onAction = {
                    var launched = false
                    for (intent in exactAlarmSettingsIntents(context)) {
                        if (runCatching { alarmSettingsLauncher.launch(intent) }.isSuccess) {
                            launched = true
                            break
                        }
                    }
                    if (!launched) onMessage("无法打开精确闹钟设置页面")
                },
            )
        }

        val targetLabel =
            resolvedTarget?.let { runtimeTargetDisplayName(it) } ?: "${bot.agent.displayName}（未找到运行时）"
        Text(
            text = "运行时：$targetLabel · 工作目录：${bot.workingDirectory} · 模型与 Agent 沿用已保存的 Bot 配置",
            style = MCode.typography.caption,
            color = colors.textTertiary,
        )

        if (botSchedules.isEmpty()) {
            BotEmptyHint("还没有为这个 Bot 创建定时任务。")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                botSchedules.forEach { schedule ->
                    val scheduleRuns = runs.filter { it.scheduleId == schedule.id }
                    val activeRun = scheduleRuns.firstOrNull { it.isActive }
                    val lastRun = scheduleRuns.maxByOrNull { it.startedAt }
                    val nextFireAt = app.scheduleManager.nextFireAt(schedule)
                    BotScheduleCard(
                        schedule = schedule,
                        activeRun = activeRun,
                        lastRun = lastRun,
                        nextFireAtMillis = nextFireAt?.toEpochMilli(),
                        runtimeExists = resolvedTarget != null,
                        onToggleEnabled = { enabled ->
                            app.scheduleRepository.setEnabled(schedule.id, enabled)
                            app.scheduleManager.rescheduleAll()
                        },
                        onRunNow = {
                            val started = app.scheduleManager.runNow(schedule.id)
                            onMessage(if (started) "已启动定时任务" else "无法启动定时任务，请检查系统后台限制")
                        },
                        onDelete = { pendingDelete = schedule },
                    )
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MPillButton(
                text = if (showCreateForm) "收起新建表单" else "添加定时任务",
                onClick = { showCreateForm = !showCreateForm },
                selected = showCreateForm,
                leadingIcon = if (showCreateForm) Icons.Rounded.Close else Icons.Rounded.Add,
            )
        }

        if (showCreateForm) {
            BotScheduleCreateForm(
                bot = bot,
                resolvedTarget = resolvedTarget,
                resolvedTargetState = resolvedTargetState,
                onCancel = { showCreateForm = false },
                onCreate = { schedule ->
                    app.scheduleRepository.upsert(schedule)
                    app.scheduleManager.rescheduleAll()
                    showCreateForm = false
                    onMessage("已创建定时任务")
                },
            )
        }
    }

    pendingDelete?.let { schedule ->
        MCodeConfirmDialog(
            title = "删除定时任务",
            text = "确定删除「${schedule.displayName}」吗？其运行记录也会一并清除。",
            confirmLabel = "删除",
            confirmColor = colors.error,
            onConfirm = {
                app.scheduleRepository.delete(schedule.id)
                app.scheduleManager.cancel(schedule.id)
                app.scheduleManager.rescheduleAll()
                pendingDelete = null
                onMessage("已删除定时任务")
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BotScheduleCard(
    schedule: Schedule,
    activeRun: ScheduleRun?,
    lastRun: ScheduleRun?,
    nextFireAtMillis: Long?,
    runtimeExists: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onRunNow: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MCode.colors
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MCode.radii.md))
                .background(colors.surfaceMuted)
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BotSwitchRow(
            title = schedule.displayName,
            subtitle = scheduleTimingLabel(schedule),
            checked = schedule.enabled,
            onCheckedChange = onToggleEnabled,
        )
        if (!runtimeExists) {
            Text(
                text = "运行时目标已不存在，任务无法执行",
                style = MCode.typography.caption,
                color = colors.error,
            )
        }
        if (activeRun != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MBadge(
                    text = "运行中",
                    tint = colors.accent,
                    container = colors.accentSoft,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "开始于 ${formatDateTime(activeRun.startedAt)}",
                    style = MCode.typography.caption,
                    color = colors.textSecondary,
                )
            }
        }
        val nextLine =
            when {
                !schedule.enabled -> "已停用，不会自动运行"
                nextFireAtMillis != null -> "下次运行：${formatDateTime(nextFireAtMillis)}"
                else -> "没有后续触发时间"
            }
        Text(
            text = nextLine,
            style = MCode.typography.footnote,
            color = if (schedule.enabled && nextFireAtMillis == null) colors.warning else colors.textSecondary,
        )
        if (lastRun != null) {
            Text(
                text = "上次运行：${scheduleRunStatusLabel(lastRun.status)} · ${formatDateTime(lastRun.startedAt)}",
                style = MCode.typography.caption,
                color = colors.textTertiary,
            )
            if (!lastRun.error.isNullOrBlank()) {
                Text(
                    text = lastRun.error,
                    style = MCode.typography.caption,
                    color = colors.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(
                text = "尚未运行过",
                style = MCode.typography.caption,
                color = colors.textTertiary,
            )
        }
        if (!schedule.enabled) {
            Text(
                text = "任务已停用，启用后才能立即运行。",
                style = MCode.typography.caption,
                color = colors.textTertiary,
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MPillButton(
                text = "立即运行",
                onClick = onRunNow,
                leadingIcon = Icons.Rounded.PlayArrow,
                enabled = schedule.enabled && activeRun == null,
            )
            MPillButton(
                text = "删除",
                onClick = onDelete,
                leadingIcon = Icons.Rounded.Delete,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BotScheduleCreateForm(
    bot: Bot,
    resolvedTarget: RuntimeTarget?,
    resolvedTargetState: RuntimeState?,
    onCancel: () -> Unit,
    onCreate: (Schedule) -> Unit,
) {
    val colors = MCode.colors
    var name by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(BotScheduleMode.ONE_TIME) }
    var dateText by remember { mutableStateOf(LocalDate.now().plusDays(1).toString()) }
    var timeText by remember { mutableStateOf("09:00") }
    var cronText by remember { mutableStateOf("0 9 * * *") }
    var attempted by remember { mutableStateOf(false) }

    val runtimeMissing = resolvedTarget == null
    val workingDirectoryMissing = bot.workingDirectory.isBlank()
    val blocked = runtimeMissing || workingDirectoryMissing
    val promptError = if (attempted && prompt.isBlank()) "请输入任务提示词" else null
    val triggerValidation =
        if (mode == BotScheduleMode.ONE_TIME) {
            validateOneTimeTrigger(dateText, timeText)
        } else {
            validateCronTrigger(cronText)
        }
    val triggerError = (triggerValidation as? TriggerValidation.Invalid)?.message

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MCode.radii.md))
                .background(colors.surfaceMuted)
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "新建定时任务",
            style = MCode.typography.bodyStrong,
            color = colors.textPrimary,
        )
        if (resolvedTarget == null) {
            MInlineBanner(
                title = "无法创建定时任务",
                text = "未找到 ${bot.agent.displayName} 运行时目标。请先安装并配置对应运行时，再回来创建定时任务。",
                tone = MBannerTone.ERROR,
            )
        } else {
            val stateLabel = resolvedTargetState?.let { runtimeStateLabel(it) } ?: "状态未知"
            val stateWarning =
                resolvedTargetState is RuntimeState.Unavailable || resolvedTargetState is RuntimeState.Failed
            if (stateWarning) {
                MInlineBanner(
                    title = "运行时当前不可用",
                    text = "${runtimeTargetDisplayName(resolvedTarget)} 当前状态：$stateLabel。任务仍可创建，但需运行时恢复可用后才能执行。",
                    tone = MBannerTone.WARNING,
                )
            }
            Text(
                text = "将使用运行时：${runtimeTargetDisplayName(resolvedTarget)}（$stateLabel） · 工作目录：${bot.workingDirectory}",
                style = MCode.typography.caption,
                color = colors.textSecondary,
            )
        }
        if (workingDirectoryMissing) {
            MInlineBanner(
                title = "工作目录为空",
                text = "Bot 的工作目录为空，请先保存有效的工作目录后再创建定时任务。",
                tone = MBannerTone.ERROR,
            )
        }

        BotTextField(
            value = name,
            onValueChange = { name = it },
            label = "任务名称（可选）",
            placeholder = "例如：每日代码巡检",
            supportingText = "留空则使用提示词首行作为名称",
        )
        BotTextField(
            value = prompt,
            onValueChange = { prompt = it },
            label = "任务提示词",
            placeholder = "例如：检查昨天的提交并总结风险",
            singleLine = false,
            minLines = 3,
            maxLines = 6,
            isError = promptError != null,
            supportingText = promptError ?: "将作为用户任务发送给这个 Bot",
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MPillButton(
                text = "单次",
                selected = mode == BotScheduleMode.ONE_TIME,
                onClick = {
                    mode = BotScheduleMode.ONE_TIME
                    attempted = false
                },
            )
            MPillButton(
                text = "Cron 重复",
                selected = mode == BotScheduleMode.CRON,
                onClick = {
                    mode = BotScheduleMode.CRON
                    attempted = false
                },
            )
        }
        if (mode == BotScheduleMode.ONE_TIME) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BotTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = "日期",
                    placeholder = "YYYY-MM-DD",
                    modifier = Modifier.weight(1f),
                )
                BotTextField(
                    value = timeText,
                    onValueChange = { timeText = it },
                    label = "时间",
                    placeholder = "HH:mm",
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            BotTextField(
                value = cronText,
                onValueChange = { cronText = it },
                label = "Cron 表达式",
                placeholder = "0 9 * * *",
                isError = cronText.isNotBlank() && triggerValidation is TriggerValidation.Invalid,
                supportingText =
                    if (cronText.isNotBlank() && triggerValidation is TriggerValidation.Invalid) {
                        triggerError
                    } else {
                        "五段式：分 时 日 月 周，例如 0 9 * * * 表示每天 09:00"
                    },
            )
        }
        if (triggerValidation is TriggerValidation.Invalid) {
            val showError =
                when (mode) {
                    BotScheduleMode.CRON -> cronText.isNotBlank() || attempted
                    BotScheduleMode.ONE_TIME ->
                        (dateText.isNotBlank() && timeText.isNotBlank()) || attempted
                }
            if (showError) {
                Text(
                    text = triggerValidation.message,
                    style = MCode.typography.caption,
                    color = colors.error,
                )
            }
        } else if (triggerValidation is TriggerValidation.Valid) {
            val next = triggerValidation.nextFireAtMillis
            if (next != null) {
                Text(
                    text =
                        if (mode == BotScheduleMode.ONE_TIME) {
                            "将于 ${formatDateTime(next)} 执行"
                        } else {
                            "下次触发：${formatDateTime(next)}"
                        },
                    style = MCode.typography.caption,
                    color = colors.success,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MPrimaryButton(
                text = "创建任务",
                onClick = {
                    attempted = true
                    if (!blocked && prompt.isNotBlank()) {
                        val validation = triggerValidation
                        if (validation is TriggerValidation.Valid) {
                            onCreate(
                                Schedule(
                                    name = name.trim(),
                                    runtimeId = resolvedTarget.id,
                                    botId = bot.id,
                                    workspacePath = bot.workingDirectory,
                                    providerId = bot.modelSelection?.providerId,
                                    modelId = bot.modelSelection?.modelId,
                                    agentId = bot.modelSelection?.agentId,
                                    prompt = prompt.trim(),
                                    oneTimeAt = validation.oneTimeAt,
                                    cron = validation.cron,
                                    enabled = true,
                                ),
                            )
                        }
                    }
                },
                enabled = !blocked,
                leadingIcon = Icons.Rounded.Add,
            )
            Spacer(Modifier.width(8.dp))
            MPillButton(
                text = "取消",
                onClick = onCancel,
            )
        }
    }
}
