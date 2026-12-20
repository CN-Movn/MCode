package com.movn.mcode.v1.more.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.feature.settings.LegalDocument
import com.yugahashimoto.andcode.runtime.local.MAX_SYSTEM_PROMPT_LENGTH
import com.yugahashimoto.andcode.runtime.local.SystemPromptPreset
import com.yugahashimoto.andcode.runtime.local.SystemPromptPresets
import com.yugahashimoto.andcode.runtime.local.sanitizeSystemPrompt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val BUNDLED_AGENT_CONTEXT_ASSET = "and-code-agent-context.md"

@Composable
internal fun V1AgentInstructionsPage(
    app: AndCodeApplication,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val preferences by app.preferences.state.collectAsState()
    var draft by rememberSaveable { mutableStateOf(preferences.agentInstructions) }
    var notice by remember { mutableStateOf<SettingsNotice?>(null) }
    var bundledContext by remember { mutableStateOf<String?>(null) }
    var bundledFailed by remember { mutableStateOf(false) }
    var bundledReload by remember { mutableIntStateOf(0) }

    LaunchedEffect(bundledReload) {
        bundledFailed = false
        runCatching {
            withContext(Dispatchers.IO) {
                context.assets.open(BUNDLED_AGENT_CONTEXT_ASSET).bufferedReader().use { it.readText() }
            }
        }.onSuccess { bundledContext = it }.onFailure { bundledFailed = true }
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
            V1SettingsTopBar(title = "共享 Agent 规则", onBack = onBack)
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "这些补充指令会同时提供给 OpenCode、Antigravity 和 Codex，并在对应 Agent 下次启动时生效。",
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
                notice?.let { current ->
                    MInlineBanner(text = current.text, tone = current.tone)
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("你的补充规则") },
                    placeholder = { Text("例如：回答尽量简短，并在完成前运行测试。") },
                    minLines = 6,
                    maxLines = 12,
                    supportingText = {
                        Text(
                            text = "${draft.length} 字",
                            color = colors.textSecondary,
                        )
                    },
                    colors = mcodeSettingsTextFieldColors(),
                )
                MPrimaryButton(
                    text = "保存规则",
                    onClick = {
                        runCatching { app.preferences.setAgentInstructions(draft) }
                            .onSuccess {
                                notice =
                                    SettingsNotice(
                                        text = "已保存，新规则将在 Agent 下次启动时生效。",
                                        tone = MBannerTone.SUCCESS,
                                    )
                            }
                            .onFailure {
                                notice =
                                    SettingsNotice(
                                        text = "保存失败：${it.message ?: "未知错误"}",
                                        tone = MBannerTone.ERROR,
                                    )
                            }
                    },
                    enabled = draft != preferences.agentInstructions,
                    modifier = Modifier.fillMaxWidth(),
                )
                V1SettingsSection("内置 MCode 上下文（只读）") {
                    when {
                        bundledFailed -> {
                            MInlineBanner(
                                text = "无法加载内置上下文文件。",
                                tone = MBannerTone.ERROR,
                                actionLabel = "重试",
                                onAction = { bundledReload += 1 },
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                        bundledContext == null -> {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = colors.accent,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "正在加载内置上下文…",
                                    style = MCode.typography.footnote,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                        else -> {
                            SelectionContainer {
                                Text(
                                    text = bundledContext.orEmpty(),
                                    style = MCode.typography.mono,
                                    color = colors.textSecondary,
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun V1SystemPromptPresetsPage(
    app: AndCodeApplication,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val presets by app.systemPromptStore.presets.collectAsState()
    val selectedId by app.systemPromptStore.selectedId.collectAsState()
    var notice by remember { mutableStateOf<SettingsNotice?>(null) }
    var editingPreset by remember { mutableStateOf<SystemPromptPreset?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var editorError by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<SystemPromptPreset?>(null) }

    fun selectPreset(preset: SystemPromptPreset?) {
        runCatching { app.systemPromptStore.select(preset?.id) }
            .onSuccess {
                notice =
                    SettingsNotice(
                        text =
                            if (preset == null) {
                                "已恢复为不选择预设（使用 Agent 默认系统提示词）。"
                            } else {
                                "已选择预设「${systemPromptDisplayName(preset)}」。"
                            },
                        tone = MBannerTone.SUCCESS,
                    )
            }
            .onFailure {
                notice = SettingsNotice("切换预设失败：${it.message ?: "未知错误"}", MBannerTone.ERROR)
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
        Column(Modifier.fillMaxSize()) {
            V1SettingsTopBar(
                title = "系统提示词预设",
                onBack = onBack,
                actions = {
                    MFloatingIconButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "新建预设",
                        onClick = {
                            editingPreset = null
                            editorError = null
                            showEditor = true
                        },
                    )
                },
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "caption") {
                    Text(
                        text = "预设会叠加在 Agent 自身系统提示词之上，用于在编码、调试、研究或创意工作之间切换。OpenCode 会把所选预设应用到它的全部会话。",
                        style = MCode.typography.callout,
                        color = colors.textSecondary,
                    )
                }
                notice?.let { current ->
                    item(key = "notice") {
                        MInlineBanner(text = current.text, tone = current.tone)
                    }
                }
                item(key = "none-preset") {
                    PresetCard(
                        name = "不选择（使用 Agent 默认）",
                        subtitle = "不叠加任何额外的系统提示词预设",
                        selected = selectedId == null,
                        builtIn = false,
                        onClick = { selectPreset(null) },
                        onEdit = null,
                        onDelete = null,
                    )
                }
                items(presets, key = { it.id }) { preset ->
                    val preview =
                        if (preset.builtIn) {
                            "内置预设（只读）"
                        } else {
                            preset.prompt.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().ifBlank { "自定义预设" }
                        }
                    PresetCard(
                        name = systemPromptDisplayName(preset),
                        subtitle = preview,
                        selected = preset.id == selectedId,
                        builtIn = preset.builtIn,
                        onClick = { selectPreset(preset) },
                        onEdit =
                            if (preset.builtIn) {
                                null
                            } else {
                                {
                                    editingPreset = preset
                                    editorError = null
                                    showEditor = true
                                }
                            },
                        onDelete =
                            if (preset.builtIn) {
                                null
                            } else {
                                { pendingDelete = preset }
                            },
                    )
                }
            }
        }
    }

    if (showEditor) {
        PresetEditorDialog(
            initial = editingPreset,
            externalError = editorError,
            onSave = { name, prompt ->
                val wasEdit = editingPreset != null
                runCatching { app.systemPromptStore.save(name, prompt, editingPreset?.id) }
                    .onSuccess { saved ->
                        showEditor = false
                        editingPreset = null
                        editorError = null
                        notice =
                            SettingsNotice(
                                text =
                                    if (!wasEdit) {
                                        "已创建预设「${saved.name}」。"
                                    } else {
                                        "已更新预设「${saved.name}」。"
                                    },
                                tone = MBannerTone.SUCCESS,
                            )
                    }
                    .onFailure {
                        editorError = "保存预设失败：${it.message ?: "未知错误"}"
                    }
            },
            onDismiss = {
                showEditor = false
                editingPreset = null
                editorError = null
            },
        )
    }

    pendingDelete?.let { preset ->
        V1SettingsConfirmDialog(
            title = "删除预设？",
            body =
                if (preset.id == selectedId) {
                    "将永久删除「${preset.name}」，并恢复为不选择任何预设。此操作无法撤销。"
                } else {
                    "将永久删除「${preset.name}」。此操作无法撤销。"
                },
            confirmLabel = "删除",
            danger = true,
            onConfirm = {
                pendingDelete = null
                runCatching { app.systemPromptStore.delete(preset.id) }
                    .onSuccess { deleted ->
                        notice =
                            SettingsNotice(
                                text = if (deleted) "已删除预设「${preset.name}」。" else "内置预设不可删除。",
                                tone = if (deleted) MBannerTone.SUCCESS else MBannerTone.WARNING,
                            )
                    }
                    .onFailure {
                        notice = SettingsNotice("删除预设失败：${it.message ?: "未知错误"}", MBannerTone.ERROR)
                    }
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun PresetCard(
    name: String,
    subtitle: String,
    selected: Boolean,
    builtIn: Boolean,
    onClick: () -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    val colors = MCode.colors
    MCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = name,
                            style = MCode.typography.bodyStrong,
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (builtIn) {
                            MBadge(text = "内置", tint = colors.accent, container = colors.accentSoft)
                        }
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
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
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            if (onEdit != null || onDelete != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onEdit != null) {
                        MPillButton(
                            text = "编辑",
                            onClick = onEdit,
                            leadingIcon = Icons.Rounded.Edit,
                        )
                    }
                    if (onDelete != null) {
                        MPillButton(
                            text = "删除",
                            onClick = onDelete,
                            leadingIcon = Icons.Rounded.Delete,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetEditorDialog(
    initial: SystemPromptPreset?,
    externalError: String?,
    onSave: (name: String, prompt: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MCode.colors
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var prompt by remember(initial?.id) { mutableStateOf(initial?.prompt.orEmpty()) }
    var localError by remember(initial?.id) { mutableStateOf<String?>(null) }
    val error = externalError ?: localError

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
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = if (initial == null) "新建系统提示词预设" else "编辑系统提示词预设",
                        style = MCode.typography.title3,
                        color = colors.textPrimary,
                    )
                    error?.let {
                        MInlineBanner(text = it, tone = MBannerTone.ERROR)
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            localError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("名称") },
                        placeholder = { Text("例如：代码审查") },
                        colors = mcodeSettingsTextFieldColors(),
                    )
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = {
                            prompt = sanitizeSystemPrompt(it)
                            localError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("系统提示词") },
                        placeholder = { Text("描述该预设希望 Agent 遵循的工作方式") },
                        minLines = 4,
                        maxLines = 8,
                        supportingText = {
                            Text(
                                text = "${prompt.length} / $MAX_SYSTEM_PROMPT_LENGTH 字",
                                color =
                                    if (prompt.length >= MAX_SYSTEM_PROMPT_LENGTH - MAX_SYSTEM_PROMPT_LENGTH / 10) {
                                        colors.warning
                                    } else {
                                        colors.textSecondary
                                    },
                            )
                        },
                        colors = mcodeSettingsTextFieldColors(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MPillButton(text = "取消", onClick = onDismiss)
                        MPrimaryButton(
                            text = "保存",
                            onClick = {
                                when {
                                    name.isBlank() -> localError = "请输入预设名称。"
                                    prompt.isBlank() -> localError = "请输入系统提示词。"
                                    else -> {
                                        localError = null
                                        onSave(name.trim(), prompt.trim())
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

internal fun systemPromptDisplayName(preset: SystemPromptPreset): String =
    if (!preset.builtIn) {
        preset.name
    } else {
        when (preset.id) {
            SystemPromptPresets.CODING -> "编码"
            SystemPromptPresets.DEBUG -> "调试"
            SystemPromptPresets.RESEARCH -> "研究"
            SystemPromptPresets.CREATIVE -> "创意"
            else -> preset.name
        }
    }

internal fun legalDocumentTitle(document: LegalDocument): String =
    when (document) {
        LegalDocument.PRIVACY_POLICY -> "隐私政策"
        LegalDocument.TERMS_OF_USE -> "使用条款"
        LegalDocument.THIRD_PARTY_SERVICES -> "第三方服务"
        LegalDocument.AUTH_DATA_FLOW -> "认证与数据流"
        LegalDocument.OSS_LICENSES -> "开源许可总览"
        LegalDocument.NOTICE_AGGREGATE -> "第三方 NOTICE 汇总"
        LegalDocument.TRADEMARKS -> "商标声明"
        LegalDocument.LICENSE_GPL_2_0 -> "GPL-2.0 许可证全文"
        LegalDocument.LICENSE_GPL_3_0 -> "GPL-3.0 许可证全文"
        LegalDocument.LICENSE_LGPL_3_0 -> "LGPL-3.0 许可证全文"
        LegalDocument.LICENSE_BSD_3_CLAUSE -> "BSD-3-Clause 许可证全文（libandroid-shmem）"
        LegalDocument.LICENSE_APACHE_2_0 -> "Apache License 2.0 全文"
        LegalDocument.LICENSE_OFL_1_1 -> "SIL Open Font License 1.1 全文（JetBrains Mono）"
    }

private sealed interface LegalDocState {
    data object Loading : LegalDocState

    data class Loaded(val lines: List<String>) : LegalDocState

    data object Failed : LegalDocState
}

@Composable
internal fun V1LegalDocumentPage(
    document: LegalDocument,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val languageTag = context.resources.configuration.locales[0].language
    var reloadToken by remember(document) { mutableIntStateOf(0) }
    var state by remember(document) { mutableStateOf<LegalDocState>(LegalDocState.Loading) }

    LaunchedEffect(document, languageTag, reloadToken) {
        state = LegalDocState.Loading
        state =
            runCatching {
                withContext(Dispatchers.IO) {
                    context.assets.open(document.assetPathFor(languageTag)).bufferedReader().use { it.readText() }
                }
            }.fold(
                onSuccess = { text -> LegalDocState.Loaded(text.lines()) },
                onFailure = { LegalDocState.Failed },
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
            V1SettingsTopBar(
                title = legalDocumentTitle(document),
                onBack = onBack,
            )
            when (val current = state) {
                LegalDocState.Loading -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(color = colors.accent, strokeWidth = 3.dp)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "正在加载文档…",
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                    }
                }
                LegalDocState.Failed -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        MInlineBanner(
                            title = "无法加载文档",
                            text = "无法从本机安装包读取该文档，请重试。",
                            tone = MBannerTone.ERROR,
                        )
                        Spacer(Modifier.height(16.dp))
                        MPillButton(
                            text = "重试",
                            onClick = { reloadToken += 1 },
                            leadingIcon = Icons.Rounded.Refresh,
                        )
                    }
                }
                is LegalDocState.Loaded -> {
                    SelectionContainer {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(current.lines) { line ->
                                LegalDocumentLine(line)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegalDocumentLine(line: String) {
    val colors = MCode.colors
    when {
        line.startsWith("# ") ->
            Text(
                text = line.removePrefix("# "),
                style = MCode.typography.title2,
                color = colors.textPrimary,
                modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
            )
        line.startsWith("## ") ->
            Text(
                text = line.removePrefix("## "),
                style = MCode.typography.title3,
                color = colors.textPrimary,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            )
        line.startsWith("### ") ->
            Text(
                text = line.removePrefix("### "),
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
            )
        line.startsWith("- ") || line.startsWith("* ") ->
            Text(
                text = "•  ${line.drop(2)}",
                style = MCode.typography.callout,
                color = colors.textSecondary,
            )
        line.isBlank() -> Spacer(Modifier.height(6.dp))
        else ->
            Text(
                text = line,
                style = MCode.typography.callout,
                color = colors.textSecondary,
            )
    }
}
