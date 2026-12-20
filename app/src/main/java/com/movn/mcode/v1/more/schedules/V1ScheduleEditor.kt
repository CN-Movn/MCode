package com.movn.mcode.v1.more.schedules

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.core.api.OpenCodeAgent
import com.yugahashimoto.andcode.core.api.OpenCodeProvider
import com.yugahashimoto.andcode.core.api.selectablePrimaryAgents
import com.yugahashimoto.andcode.data.schedule.CronExpression
import com.yugahashimoto.andcode.data.schedule.Schedule
import com.yugahashimoto.andcode.feature.schedule.ScheduleViewModel
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun V1ScheduleEditorScreen(
    app: AndCodeApplication,
    existing: Schedule?,
    onBack: () -> Unit,
    onSaved: (Schedule, Boolean) -> Unit,
) {
    val colors = MCode.colors
    val targets by app.runtimeRegistry.targets.collectAsState()
    val selectedRuntime by app.runtimeRegistry.selected.collectAsState()
    val catalog by app.catalogRepository.state.collectAsState()
    val bots by app.bots.bots.collectAsState()
    val viewModel = remember(app) { ScheduleViewModel(app.scheduleRepository, app.scheduleManager) }
    val selectedRuntimeId = selectedRuntime?.id

    val initialOnceDate =
        remember(existing?.id) {
            existing?.oneTimeAt
                ?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
                ?: LocalDate.now().plusDays(1)
        }
    val initialOnceTime =
        remember(existing?.id) {
            existing?.oneTimeAt
                ?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime() }
                ?: LocalTime.of(9, 0)
        }
    val initialRuntimeId =
        remember(existing?.id) {
            existing?.runtimeId?.takeIf { it.isNotBlank() }
                ?: selectedRuntime?.id
                ?: targets.firstOrNull()?.id.orEmpty()
        }

    var modeKey by rememberSaveable(existing?.id) { mutableStateOf(if (existing?.oneTimeAt != null) "once" else "cron") }
    var name by rememberSaveable(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var prompt by rememberSaveable(existing?.id) { mutableStateOf(existing?.prompt.orEmpty()) }
    var runtimeId by rememberSaveable(existing?.id) { mutableStateOf(initialRuntimeId) }
    var workspacePath by rememberSaveable(existing?.id) { mutableStateOf(existing?.workspacePath.orEmpty()) }
    var providerId by rememberSaveable(existing?.id) { mutableStateOf(existing?.providerId.orEmpty()) }
    var modelId by rememberSaveable(existing?.id) { mutableStateOf(existing?.modelId.orEmpty()) }
    var agentId by rememberSaveable(existing?.id) { mutableStateOf(existing?.agentId.orEmpty()) }
    var autoAcceptKey by rememberSaveable(existing?.id) {
        mutableStateOf(
            when (existing?.autoAcceptPermissions) {
                true -> "always"
                false -> "never"
                null -> "default"
            },
        )
    }
    var cronText by rememberSaveable(existing?.id) { mutableStateOf(existing?.cron ?: "0 9 * * *") }
    var onceDateEpochDay by rememberSaveable(existing?.id) { mutableLongStateOf(initialOnceDate.toEpochDay()) }
    var onceMinuteOfDay by rememberSaveable(existing?.id) {
        mutableIntStateOf(initialOnceTime.hour * 60 + initialOnceTime.minute)
    }

    var attempted by remember { mutableStateOf(false) }
    var persistError by remember { mutableStateOf<String?>(null) }
    var showRuntimeDialog by remember { mutableStateOf(false) }
    var showWorkspaceDialog by remember { mutableStateOf(false) }
    var showProviderDialog by remember { mutableStateOf(false) }
    var showModelDialog by remember { mutableStateOf(false) }
    var showAgentDialog by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    // If the runtime list arrives after the screen opened, pick a default for a brand-new schedule.
    LaunchedEffect(targets) {
        if (runtimeId.isBlank() && targets.isNotEmpty()) runtimeId = targets.first().id
    }

    // Options for a non-selected runtime target are fetched from that target directly; the selected
    // target's catalogue is already tracked by RuntimeCatalogRepository.
    var remoteProviders by remember { mutableStateOf<List<OpenCodeProvider>>(emptyList()) }
    var remoteAgents by remember { mutableStateOf<List<OpenCodeAgent>>(emptyList()) }
    var remoteWorkspaces by remember { mutableStateOf<List<WorkspaceRef>>(emptyList()) }
    var loadingTargetOptions by remember { mutableStateOf(false) }
    var targetOptionsError by remember { mutableStateOf<String?>(null) }
    val targetIds = targets.map { it.id }

    LaunchedEffect(runtimeId, selectedRuntimeId, targetIds) {
        val target = targets.firstOrNull { it.id == runtimeId }
        remoteProviders = emptyList()
        remoteAgents = emptyList()
        remoteWorkspaces = emptyList()
        targetOptionsError = null
        loadingTargetOptions = false
        if (target == null || target.id == selectedRuntimeId) return@LaunchedEffect

        loadingTargetOptions = true
        val connected = runCatching { target.connect() }.getOrNull()?.isSuccess == true
        if (connected) {
            val providersResult = runCatching { target.listProviders() }
            remoteProviders =
                providersResult
                    .getOrNull()
                    ?.let { catalogResult -> catalogResult.all.filter { it.id in catalogResult.connected } }
                    .orEmpty()
            remoteAgents = runCatching { target.listAgents() }.getOrDefault(emptyList())
            remoteWorkspaces = runCatching { target.listWorkspaces() }.getOrDefault(emptyList())
            providersResult.exceptionOrNull()?.let {
                targetOptionsError = "无法读取该运行目标的模型目录：${it.message ?: "未知错误"}"
            }
        } else {
            targetOptionsError = "该运行目标当前未连接，暂时无法读取模型与子代理列表；仍可使用运行目标默认配置。"
        }
        loadingTargetOptions = false
    }

    val catalogMatchesRuntime = selectedRuntimeId == runtimeId && catalog.runtime?.id == runtimeId
    val providerOptions = if (catalogMatchesRuntime) catalog.providers.all.filter { it.id in catalog.providers.connected } else remoteProviders
    val agentOptions = if (catalogMatchesRuntime) catalog.agents else remoteAgents
    val runtimeWorkspaces = if (catalogMatchesRuntime) catalog.workspaces else remoteWorkspaces

    val selectedTarget = targets.firstOrNull { it.id == runtimeId }
    val localTargetSelected = selectedTarget?.type != RuntimeType.REMOTE
    val fallbackWorkspacePaths =
        remember(app) {
            buildList {
                WorkspaceFolders.sanitizedDefaultWorkspacePath(
                    runCatching { app.settings.defaultWorkspacePath }.getOrNull(),
                ).let(::add)
                runCatching { app.settings.projectPaths }
                    .getOrDefault(emptyList())
                    .filter(String::isNotBlank)
                    .forEach(::add)
            }
        }
    val workspaceOptions =
        remember(runtimeWorkspaces, catalog.workspaces, fallbackWorkspacePaths, localTargetSelected) {
            val base =
                if (runtimeWorkspaces.isNotEmpty()) {
                    runtimeWorkspaces
                } else {
                    catalog.workspaces
                }
            val filteredBase =
                if (localTargetSelected) {
                    base.filter { WorkspaceFolders.isPhoneStoragePath(it.path) }
                } else {
                    base
                }
            val fallbackRefs =
                fallbackWorkspacePaths
                    .filter { path -> !localTargetSelected || WorkspaceFolders.isPhoneStoragePath(path) }
                    .map { path ->
                        WorkspaceFolders.defaultWorkspaceRef(path)
                    }
            val defaultRefs =
                if (localTargetSelected) {
                    listOf(
                        WorkspaceFolders.defaultWorkspaceRef(
                            WorkspaceFolders.sanitizedDefaultWorkspacePath(fallbackWorkspacePaths.firstOrNull()),
                        ),
                    )
                } else {
                    emptyList()
                }
            (defaultRefs + filteredBase + fallbackRefs).distinctBy { it.path }
        }

    val selectedTargetState = runtimeStateOf(selectedTarget)
    val provider = providerOptions.firstOrNull { it.id == providerId }
    val linkedBotId = existing?.botId?.takeIf { it.isNotBlank() }

    val onceDate = LocalDate.ofEpochDay(onceDateEpochDay)
    val onceTime = LocalTime.of((onceMinuteOfDay / 60).coerceIn(0, 23), (onceMinuteOfDay % 60).coerceIn(0, 59))
    val onceMillis =
        remember(onceDateEpochDay, onceMinuteOfDay) {
            LocalDateTime.of(onceDate, onceTime).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
    val onceInFuture = onceMillis > System.currentTimeMillis()
    val cronTrimmed = cronText.trim()
    val cronParsed = remember(cronTrimmed) { CronExpression.parse(cronTrimmed) }
    val cronNextFire =
        remember(cronParsed) {
            cronParsed?.nextAfter(System.currentTimeMillis(), ZoneId.systemDefault())
        }
    val cronError =
        when {
            cronTrimmed.isEmpty() -> "请输入 Cron 表达式"
            cronParsed == null -> "Cron 表达式无效，需为 5 段：分 时 日 月 周"
            cronNextFire == null -> "该表达式未来不会触发，请调整表达式"
            else -> null
        }

    val validationErrors =
        buildList {
            if (prompt.isBlank()) add("请输入提示词后再保存。")
            if (selectedTarget == null) add("请选择可用的运行目标后再保存。")
            if (modeKey == "once") {
                if (!onceInFuture) add("单次运行时间必须晚于当前时间。")
            } else if (cronError != null) {
                add("$cronError。")
            }
        }
    val bannerError = persistError ?: if (attempted) validationErrors.firstOrNull() else null

    val runtimeChoices =
        targets.map { target ->
            ScheduleChoice(
                key = target.id,
                label = runtimeAgentLabel(target),
                subtitle = "运行目标 ID：${target.id}",
            )
        }
    val workspaceChoices =
        buildList {
            add(ScheduleChoice(key = "", label = "跟随默认工作区", subtitle = "使用运行目标默认工作区"))
            workspaceOptions.forEach { workspace ->
                add(ScheduleChoice(key = workspace.path, label = workspace.name, subtitle = workspace.path))
            }
            if (workspacePath.isNotBlank() && workspaceOptions.none { it.path == workspacePath }) {
                add(ScheduleChoice(key = workspacePath, label = workspacePath, subtitle = "当前输入的工作区路径"))
            }
        }
    val providerChoices =
        buildList {
            add(ScheduleChoice(key = "", label = "跟随运行目标默认", subtitle = "不覆盖提供方与模型"))
            providerOptions.forEach { option ->
                add(ScheduleChoice(key = option.id, label = option.name.ifBlank { option.id }, subtitle = option.id))
            }
            if (providerId.isNotBlank() && providerOptions.none { it.id == providerId }) {
                add(ScheduleChoice(key = providerId, label = providerId, subtitle = "当前值（未在可用提供方列表中）"))
            }
        }
    val modelChoices =
        buildList {
            add(ScheduleChoice(key = "", label = "跟随提供方默认", subtitle = "使用提供方的默认模型"))
            provider?.models?.values?.sortedBy { it.name }?.forEach { model ->
                add(ScheduleChoice(key = model.id, label = model.name.ifBlank { model.id }, subtitle = model.id))
            }
            if (modelId.isNotBlank() && provider?.models?.containsKey(modelId) != true) {
                add(ScheduleChoice(key = modelId, label = modelId, subtitle = "当前值（未在可用模型列表中）"))
            }
        }
    val agentChoices =
        buildList {
            add(ScheduleChoice(key = "", label = "跟随运行目标默认", subtitle = "使用运行目标的默认子代理"))
            val listed = agentOptions.selectablePrimaryAgents().ifEmpty { agentOptions }
            listed.distinctBy { it.name }.forEach { agent ->
                add(
                    ScheduleChoice(
                        key = agent.name,
                        label = agent.name,
                        subtitle = agent.description?.takeIf { it.isNotBlank() } ?: (agent.mode?.takeIf { it.isNotBlank() } ?: "子代理"),
                    ),
                )
            }
            if (agentId.isNotBlank() && listed.none { it.name == agentId }) {
                add(ScheduleChoice(key = agentId, label = agentId, subtitle = "当前值（未在可用子代理列表中）"))
            }
        }

    fun saveSchedule() {
        attempted = true
        persistError = null
        if (validationErrors.isNotEmpty()) return
        val target = selectedTarget ?: return
        val base = existing ?: Schedule()
        val candidate =
            base.copy(
                name = name.trim(),
                runtimeId = target.id,
                workspacePath = workspacePath.trim(),
                providerId = providerId.trim().takeIf { it.isNotEmpty() },
                modelId = modelId.trim().takeIf { it.isNotEmpty() },
                agentId = agentId.trim().takeIf { it.isNotEmpty() },
                prompt = prompt.trim(),
                oneTimeAt = if (modeKey == "once") onceMillis else null,
                cron = if (modeKey == "cron") cronTrimmed else null,
                autoAcceptPermissions =
                    when (autoAcceptKey) {
                        "always" -> true
                        "never" -> false
                        else -> null
                    },
            )
        runCatching {
            if (existing == null) viewModel.create(candidate) else viewModel.update(candidate)
        }.onSuccess {
            onSaved(candidate, existing != null)
        }.onFailure {
            persistError = "保存计划失败：${it.message ?: "未知错误"}"
        }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize().imePadding()) {
            V1ScheduleTopBar(
                title = if (existing == null) "新建计划" else "编辑计划",
                onBack = onBack,
            )
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                bannerError?.let {
                    MInlineBanner(
                        title = "无法保存计划",
                        text = it,
                        tone = MBannerTone.ERROR,
                    )
                }

                if (existing != null) {
                    V1ScheduleSectionLabel("所属 Bot", Modifier.padding(top = 4.dp))
                    val botName = linkedBotId?.let { id -> bots.firstOrNull { it.id == id }?.name }
                    MCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MIconTile(
                                icon = Icons.Rounded.SmartToy,
                                tint = if (linkedBotId == null || botName != null) colors.accent else colors.warning,
                                size = 36.dp,
                                iconSize = 20.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                when {
                                    linkedBotId == null -> {
                                        Text(
                                            text = "普通对话计划",
                                            style = MCode.typography.bodyStrong,
                                            color = colors.textPrimary,
                                        )
                                        Text(
                                            text = "不属于任何 Bot，运行时使用上方选择的运行目标与工作区。",
                                            style = MCode.typography.footnote,
                                            color = colors.textSecondary,
                                        )
                                    }
                                    botName != null -> {
                                        Text(
                                            text = "Bot · $botName",
                                            style = MCode.typography.bodyStrong,
                                            color = colors.textPrimary,
                                        )
                                        Text(
                                            text = "保存后会保留与该 Bot 的关联；运行时优先使用 Bot 的工作目录与模型配置。",
                                            style = MCode.typography.footnote,
                                            color = colors.textSecondary,
                                        )
                                    }
                                    else -> {
                                        Text(
                                            text = "关联的 Bot 已不存在",
                                            style = MCode.typography.bodyStrong,
                                            color = colors.warning,
                                        )
                                        Text(
                                            text = "Bot ID：$linkedBotId。保存会保留该关联，但计划运行时会被跳过。",
                                            style = MCode.typography.footnote,
                                            color = colors.warning,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                V1ScheduleSectionLabel("基本信息", Modifier.padding(top = 4.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("名称（可选）") },
                    placeholder = { Text("留空时使用提示词首行") },
                    colors = mcodeScheduleTextFieldColors(),
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("提示词") },
                    placeholder = { Text("每次运行时希望 Agent 做什么") },
                    minLines = 4,
                    maxLines = 8,
                    isError = attempted && prompt.isBlank(),
                    supportingText = {
                        Text(
                            text = if (attempted && prompt.isBlank()) "请输入提示词" else "${prompt.length} 字",
                            color = if (attempted && prompt.isBlank()) colors.error else colors.textSecondary,
                        )
                    },
                    colors = mcodeScheduleTextFieldColors(),
                )

                V1ScheduleSectionLabel("运行目标", Modifier.padding(top = 4.dp))
                V1ScheduleFieldButton(
                    label = "运行目标",
                    value =
                        selectedTarget?.let { target ->
                            if (target.displayName == runtimeAgentLabel(target)) {
                                runtimeAgentLabel(target)
                            } else {
                                "${runtimeAgentLabel(target)} · ${target.displayName}"
                            }
                        } ?: if (runtimeId.isBlank()) "未选择" else "已失效的运行目标：$runtimeId",
                    onClick = { showRuntimeDialog = true },
                    isError = attempted && selectedTarget == null,
                    supportingText =
                        when {
                            selectedTarget != null -> runtimeStateLabel(selectedTargetState)
                            targets.isEmpty() -> "当前没有可用的运行目标，请先在环境中配置运行时。"
                            else -> "请选择一个仍存在的运行目标。"
                        },
                )
                if (loadingTargetOptions) {
                    Text(
                        text = "正在读取该运行目标的模型与子代理列表…",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                targetOptionsError?.let { message ->
                    Text(
                        text = message,
                        style = MCode.typography.footnote,
                        color = colors.warning,
                    )
                }
                V1ScheduleFieldButton(
                    label = "提供方（可选）",
                    value = providerId.ifBlank { "跟随运行目标默认" },
                    onClick = { showProviderDialog = true },
                    supportingText =
                        if (!loadingTargetOptions && targetOptionsError == null && providerOptions.isEmpty()) {
                            "未读取到已连接的提供方；保存后使用运行目标默认模型。"
                        } else {
                            null
                        },
                )
                V1ScheduleFieldButton(
                    label = "模型（可选）",
                    value =
                        when {
                            providerId.isBlank() && modelId.isBlank() -> "跟随运行目标默认"
                            providerId.isBlank() -> modelId
                            modelId.isBlank() -> "跟随提供方默认"
                            else -> modelId
                        },
                    onClick = { showModelDialog = true },
                    enabled = providerId.isNotBlank(),
                    supportingText = if (providerId.isBlank()) "先选择提供方后可指定模型；跟随默认时无需指定。" else null,
                )
                V1ScheduleFieldButton(
                    label = "子代理（可选）",
                    value = agentId.ifBlank { "跟随运行目标默认" },
                    onClick = { showAgentDialog = true },
                )
                V1ScheduleFieldButton(
                    label = "工作区（可选）",
                    value =
                        when {
                            workspacePath.isBlank() -> "跟随默认工作区"
                            else -> workspaceOptions.firstOrNull { it.path == workspacePath }?.let { "${it.name} · ${it.path}" } ?: workspacePath
                        },
                    onClick = { showWorkspaceDialog = true },
                    supportingText = if (workspacePath.isBlank()) "使用运行目标默认工作区" else null,
                )

                V1ScheduleSectionLabel("触发时间", Modifier.padding(top = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MPillButton(
                        text = "单次运行",
                        onClick = { modeKey = "once" },
                        selected = modeKey == "once",
                        leadingIcon = Icons.Rounded.Schedule,
                    )
                    MPillButton(
                        text = "周期（Cron）",
                        onClick = { modeKey = "cron" },
                        selected = modeKey == "cron",
                        leadingIcon = Icons.Rounded.CalendarMonth,
                    )
                }
                if (modeKey == "once") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        V1ScheduleFieldButton(
                            label = "日期",
                            value = formatScheduleDate(onceDate),
                            onClick = { showDatePicker = true },
                            modifier = Modifier.weight(1f),
                            leadingIcon = Icons.Rounded.CalendarMonth,
                        )
                        V1ScheduleFieldButton(
                            label = "时间",
                            value = formatScheduleTime(onceMinuteOfDay),
                            onClick = { showTimePicker = true },
                            modifier = Modifier.weight(1f),
                            leadingIcon = Icons.Rounded.Schedule,
                        )
                    }
                    Text(
                        text =
                            if (onceInFuture) {
                                "将在 ${formatScheduleDateTime(onceMillis)} 运行（设备本地时区）。"
                            } else {
                                "该时间已过去，请选择晚于当前时间的日期与时间。"
                            },
                        style = MCode.typography.footnote,
                        color = if (onceInFuture) colors.textSecondary else colors.error,
                    )
                } else {
                    OutlinedTextField(
                        value = cronText,
                        onValueChange = { cronText = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Cron 表达式（分 时 日 月 周）") },
                        placeholder = { Text("例如：0 9 * * 1-5") },
                        isError = cronError != null && (cronTrimmed.isNotEmpty() || attempted),
                        supportingText = {
                            val supporting =
                                when {
                                    cronTrimmed.isEmpty() -> "格式：分 时 日 月 周（例如 0 9 * * 1-5 表示工作日 09:00）"
                                    cronError != null -> cronError
                                    cronNextFire != null -> "下次运行：${formatScheduleDateTime(cronNextFire)}（设备本地时区）"
                                    else -> "设备本地时区"
                                }
                            Text(
                                text = supporting,
                                color =
                                    if (cronError != null && (cronTrimmed.isNotEmpty() || attempted)) {
                                        colors.error
                                    } else {
                                        colors.textSecondary
                                    },
                            )
                        },
                        colors = mcodeScheduleTextFieldColors(),
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val presets =
                            listOf(
                                "每天 09:00" to "0 9 * * *",
                                "工作日 09:00" to "0 9 * * 1-5",
                                "每周一 09:00" to "0 9 * * 1",
                                "每小时" to "0 * * * *",
                            )
                        presets.forEach { (label, expression) ->
                            MPillButton(
                                text = label,
                                onClick = { cronText = expression },
                                selected = cronTrimmed == expression,
                            )
                        }
                    }
                    Text(
                        text = "周期任务按设备本地时区计算触发时间。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }

                V1ScheduleSectionLabel("权限与运行状态", Modifier.padding(top = 4.dp))
                Text(
                    text = "自动批准工具权限",
                    style = MCode.typography.bodyStrong,
                    color = colors.textPrimary,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MPillButton(
                        text = if (linkedBotId != null) "跟随 Bot 默认" else "跟随应用设置",
                        onClick = { autoAcceptKey = "default" },
                        selected = autoAcceptKey == "default",
                    )
                    MPillButton(
                        text = "始终允许",
                        onClick = { autoAcceptKey = "always" },
                        selected = autoAcceptKey == "always",
                    )
                    MPillButton(
                        text = "始终拒绝",
                        onClick = { autoAcceptKey = "never" },
                        selected = autoAcceptKey == "never",
                    )
                }
                Text(
                    text =
                        if (linkedBotId != null) {
                            "仅对本计划生效；Bot 默认权限为“完全访问”（自动允许工具权限），也可在此显式改为始终拒绝。"
                        } else {
                            "仅对本计划生效；选择“跟随应用设置”时使用“设置 → 自动允许工具权限”的当前值。"
                        },
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
                if (existing?.enabled == false) {
                    MInlineBanner(
                        text = "该计划当前为未启用状态。保存修改后仍保持未启用，可在列表中手动启用。",
                        tone = MBannerTone.INFO,
                    )
                }

                Spacer(Modifier.size(4.dp))
                MPrimaryButton(
                    text = if (existing == null) "创建计划" else "保存修改",
                    onClick = ::saveSchedule,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showRuntimeDialog) {
        V1ScheduleChoiceDialog(
            title = "选择运行目标",
            options = runtimeChoices,
            selectedKey = runtimeId,
            onSelect = { key ->
                if (key != runtimeId) {
                    runtimeId = key
                    // Model ids belong to one runtime's catalogue.
                    providerId = ""
                    modelId = ""
                    agentId = ""
                }
                showRuntimeDialog = false
            },
            onDismiss = { showRuntimeDialog = false },
            emptyText = "当前没有可用的运行目标，请先在环境中配置运行时。",
        )
    }

    if (showWorkspaceDialog) {
        V1ScheduleChoiceDialog(
            title = "选择工作区",
            options = workspaceChoices,
            selectedKey = workspacePath,
            onSelect = { key ->
                workspacePath = key
                showWorkspaceDialog = false
            },
            onDismiss = { showWorkspaceDialog = false },
            emptyText = "没有可用的工作区选项。",
        )
    }

    if (showProviderDialog) {
        V1ScheduleChoiceDialog(
            title = "选择提供方",
            options = providerChoices,
            selectedKey = providerId,
            onSelect = { key ->
                if (key != providerId) {
                    providerId = key
                    modelId = ""
                }
                showProviderDialog = false
            },
            onDismiss = { showProviderDialog = false },
            emptyText = "暂无可选提供方。",
        )
    }

    if (showModelDialog) {
        V1ScheduleChoiceDialog(
            title = "选择模型",
            options = modelChoices,
            selectedKey = modelId,
            onSelect = { key ->
                modelId = key
                showModelDialog = false
            },
            onDismiss = { showModelDialog = false },
            emptyText = "该提供方暂无可选模型。",
        )
    }

    if (showAgentDialog) {
        V1ScheduleChoiceDialog(
            title = "选择子代理",
            options = agentChoices,
            selectedKey = agentId,
            onSelect = { key ->
                agentId = key
                showAgentDialog = false
            },
            onDismiss = { showAgentDialog = false },
            emptyText = "暂无可选子代理。",
        )
    }

    if (showDatePicker) {
        val datePickerState =
            rememberDatePickerState(initialSelectedDateMillis = onceDateEpochDay * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            onceDateEpochDay =
                                Instant.ofEpochMilli(millis)
                                    .atZone(ZoneOffset.UTC)
                                    .toLocalDate()
                                    .toEpochDay()
                        }
                        showDatePicker = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.accent),
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.textSecondary),
                ) {
                    Text("取消")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState =
            rememberTimePickerState(
                initialHour = (onceMinuteOfDay / 60).coerceIn(0, 23),
                initialMinute = (onceMinuteOfDay % 60).coerceIn(0, 59),
                is24Hour = true,
            )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = {
                Text(
                    text = "选择时间",
                    style = MCode.typography.title3,
                    color = colors.textPrimary,
                )
            },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onceMinuteOfDay = timePickerState.hour * 60 + timePickerState.minute
                        showTimePicker = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.accent),
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showTimePicker = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.textSecondary),
                ) {
                    Text("取消")
                }
            },
            containerColor = colors.surfaceRaised,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
        )
    }
}
