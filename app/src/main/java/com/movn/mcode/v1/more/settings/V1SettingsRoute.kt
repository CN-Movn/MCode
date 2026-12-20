package com.movn.mcode.v1.more.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Rule
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.BuildConfig
import com.yugahashimoto.andcode.core.locale.AppLanguage
import com.yugahashimoto.andcode.feature.settings.LegalDocument
import kotlinx.coroutines.delay

private const val UI_FONT_MIN = 12
private const val UI_FONT_MAX = 22
private const val CODE_FONT_MIN = 10
private const val CODE_FONT_MAX = 20

private sealed interface SettingsPage {
    data object Main : SettingsPage

    data object AgentInstructions : SettingsPage

    data object SystemPromptPresets : SettingsPage

    data class Legal(val document: LegalDocument) : SettingsPage
}

private sealed interface SettingsDialog {
    data object Theme : SettingsDialog

    data object Language : SettingsDialog

    data object SendBehavior : SettingsDialog

    data object ToolCallDetail : SettingsDialog

    data object RateLimitDisplay : SettingsDialog

    data object ArchiveDays : SettingsDialog

    data object MaxSessions : SettingsDialog
}

private data class LegalRow(val document: LegalDocument, val icon: ImageVector, val tint: Color)

/**
 * MCode v1.0 Settings screen.
 *
 * Every control is wired to a real [com.yugahashimoto.andcode.data.settings.AppPreferencesRepository]
 * setter (or persisted store) and reflects its collected state; text edits and legal documents are
 * bundled locally with no remote calls.
 */
@Composable
fun V1SettingsRoute(
    app: AndCodeApplication,
    onBack: () -> Unit,
) {
    val preferences by app.preferences.state.collectAsState()
    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        var page by remember { mutableStateOf<SettingsPage>(SettingsPage.Main) }
        when (val current = page) {
            SettingsPage.Main -> {
                V1SettingsMain(
                    app = app,
                    onBack = onBack,
                    onOpenPage = { page = it },
                )
            }
            SettingsPage.AgentInstructions -> {
                V1AgentInstructionsPage(
                    app = app,
                    onBack = { page = SettingsPage.Main },
                )
            }
            SettingsPage.SystemPromptPresets -> {
                V1SystemPromptPresetsPage(
                    app = app,
                    onBack = { page = SettingsPage.Main },
                )
            }
            is SettingsPage.Legal -> {
                V1LegalDocumentPage(
                    document = current.document,
                    onBack = { page = SettingsPage.Main },
                )
            }
        }
    }
}

@Composable
private fun V1SettingsMain(
    app: AndCodeApplication,
    onBack: () -> Unit,
    onOpenPage: (SettingsPage) -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val preferences by app.preferences.state.collectAsState()
    val presets by app.systemPromptStore.presets.collectAsState()
    val selectedPresetId by app.systemPromptStore.selectedId.collectAsState()
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    var notice by remember { mutableStateOf<SettingsNotice?>(null) }

    LaunchedEffect(notice) {
        val current = notice ?: return@LaunchedEffect
        delay(4500)
        if (notice == current) notice = null
    }

    val selectedPresetLabel =
        when {
            selectedPresetId == null -> "未选择"
            else -> {
                val preset = presets.firstOrNull { it.id == selectedPresetId }
                if (preset != null) systemPromptDisplayName(preset) else "预设已不存在"
            }
        }

    val mainLegalRows =
        listOf(
            LegalRow(LegalDocument.PRIVACY_POLICY, Icons.Rounded.Shield, colors.categoryScheduled),
            LegalRow(LegalDocument.TERMS_OF_USE, Icons.Rounded.Gavel, colors.categoryScheduled),
            LegalRow(LegalDocument.THIRD_PARTY_SERVICES, Icons.Rounded.Policy, colors.categoryScheduled),
            LegalRow(LegalDocument.AUTH_DATA_FLOW, Icons.Rounded.Lock, colors.categoryScheduled),
            LegalRow(LegalDocument.OSS_LICENSES, Icons.Rounded.Description, colors.categoryScheduled),
            LegalRow(LegalDocument.NOTICE_AGGREGATE, Icons.Rounded.Description, colors.categoryScheduled),
            LegalRow(LegalDocument.TRADEMARKS, Icons.Rounded.Description, colors.categoryScheduled),
        )
    val licenseRows =
        listOf(
            LegalRow(LegalDocument.LICENSE_GPL_2_0, Icons.Rounded.Description, colors.categoryFiles),
            LegalRow(LegalDocument.LICENSE_GPL_3_0, Icons.Rounded.Description, colors.categoryFiles),
            LegalRow(LegalDocument.LICENSE_LGPL_3_0, Icons.Rounded.Description, colors.categoryFiles),
            LegalRow(LegalDocument.LICENSE_BSD_3_CLAUSE, Icons.Rounded.Description, colors.categoryFiles),
            LegalRow(LegalDocument.LICENSE_APACHE_2_0, Icons.Rounded.Description, colors.categoryFiles),
            LegalRow(LegalDocument.LICENSE_OFL_1_1, Icons.Rounded.Description, colors.categoryFiles),
        )

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            V1SettingsTopBar(title = "设置", onBack = onBack)
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                notice?.let { current ->
                    item(key = "notice") {
                        MInlineBanner(text = current.text, tone = current.tone)
                    }
                }

                item(key = "appearance") {
                    V1SettingsSection("外观") {
                        V1SettingsRow(
                            icon = Icons.Rounded.Palette,
                            iconTint = colors.categoryProject,
                            title = "主题",
                            value = themeDisplayName(preferences.theme),
                            onClick = { dialog = SettingsDialog.Theme },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Translate,
                            iconTint = colors.categoryProject,
                            title = "语言",
                            subtitle = "切换后界面会重新加载以应用语言",
                            value = languageDisplayName(preferences.language),
                            onClick = { dialog = SettingsDialog.Language },
                        )
                        V1SettingsDivider()
                        V1SettingsStepperRow(
                            icon = Icons.Rounded.FormatSize,
                            iconTint = colors.categoryFiles,
                            title = "界面字号",
                            subtitle = "调整界面文字的基础字号（$UI_FONT_MIN–${UI_FONT_MAX}sp）",
                            value = "${preferences.uiFontSize}sp",
                            decrementEnabled = preferences.uiFontSize > UI_FONT_MIN,
                            incrementEnabled = preferences.uiFontSize < UI_FONT_MAX,
                            onDecrement = {
                                app.preferences.setUiFontSize(
                                    (preferences.uiFontSize - 1).coerceIn(UI_FONT_MIN, UI_FONT_MAX),
                                )
                            },
                            onIncrement = {
                                app.preferences.setUiFontSize(
                                    (preferences.uiFontSize + 1).coerceIn(UI_FONT_MIN, UI_FONT_MAX),
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsStepperRow(
                            icon = Icons.Rounded.DataObject,
                            iconTint = colors.categorySubscription,
                            title = "代码字号",
                            subtitle = "调整代码与等宽文本的字号（$CODE_FONT_MIN–${CODE_FONT_MAX}sp）",
                            value = "${preferences.codeFontSize}sp",
                            decrementEnabled = preferences.codeFontSize > CODE_FONT_MIN,
                            incrementEnabled = preferences.codeFontSize < CODE_FONT_MAX,
                            onDecrement = {
                                app.preferences.setCodeFontSize(
                                    (preferences.codeFontSize - 1).coerceIn(CODE_FONT_MIN, CODE_FONT_MAX),
                                )
                            },
                            onIncrement = {
                                app.preferences.setCodeFontSize(
                                    (preferences.codeFontSize + 1).coerceIn(CODE_FONT_MIN, CODE_FONT_MAX),
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Vibration,
                            iconTint = colors.categoryMcp,
                            title = "触感反馈",
                            subtitle = "在按钮和选择操作时提供轻微振动反馈",
                            onClick = { app.preferences.setHapticsEnabled(!preferences.hapticsEnabled) },
                            trailing = {
                                SettingsSwitch(
                                    checked = preferences.hapticsEnabled,
                                    onCheckedChange = { app.preferences.setHapticsEnabled(it) },
                                    contentDescription = "触感反馈",
                                )
                            },
                        )
                    }
                }

                item(key = "chat") {
                    V1SettingsSection("对话与输入") {
                        V1SettingsRow(
                            icon = Icons.AutoMirrored.Rounded.Send,
                            iconTint = colors.categoryProject,
                            title = "发送行为",
                            subtitle = "运行中发送消息时的处理方式",
                            value = sendBehaviorDisplayName(preferences.sendBehavior),
                            onClick = { dialog = SettingsDialog.SendBehavior },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.AutoMirrored.Rounded.KeyboardReturn,
                            iconTint = colors.categoryMcp,
                            title = "回车发送",
                            subtitle = "按 Enter 直接发送消息，Shift+Enter 换行",
                            onClick = { app.preferences.setEnterToSend(!preferences.enterToSend) },
                            trailing = {
                                SettingsSwitch(
                                    checked = preferences.enterToSend,
                                    onCheckedChange = { app.preferences.setEnterToSend(it) },
                                    contentDescription = "回车发送",
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Shield,
                            iconTint = colors.categoryFiles,
                            title = "自动允许工具权限",
                            subtitle = "Agent 请求工具权限时自动批准；可在单个计划中覆盖",
                            onClick = {
                                app.preferences.setAutoAcceptPermissions(!preferences.autoAcceptPermissions)
                            },
                            trailing = {
                                SettingsSwitch(
                                    checked = preferences.autoAcceptPermissions,
                                    onCheckedChange = { app.preferences.setAutoAcceptPermissions(it) },
                                    contentDescription = "自动允许工具权限",
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Psychology,
                            iconTint = colors.categorySubscription,
                            title = "自动展开推理",
                            subtitle = "显示消息时默认展开模型的推理内容",
                            onClick = {
                                app.preferences.setAutoExpandReasoning(!preferences.autoExpandReasoning)
                            },
                            trailing = {
                                SettingsSwitch(
                                    checked = preferences.autoExpandReasoning,
                                    onCheckedChange = { app.preferences.setAutoExpandReasoning(it) },
                                    contentDescription = "自动展开推理",
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Tune,
                            iconTint = colors.categoryProject,
                            title = "工具调用详情",
                            subtitle = "工具调用在对话中的展开程度",
                            value = toolCallDetailDisplayName(preferences.toolCallDetailLevel),
                            onClick = { dialog = SettingsDialog.ToolCallDetail },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Speed,
                            iconTint = colors.categoryMcp,
                            title = "额度显示方式",
                            subtitle = "订阅额度环显示剩余还是已用百分比",
                            value = rateLimitDisplayName(preferences.rateLimitDisplayMode),
                            onClick = { dialog = SettingsDialog.RateLimitDisplay },
                        )
                    }
                }

                item(key = "sessions") {
                    V1SettingsSection("会话与归档") {
                        V1SettingsRow(
                            icon = Icons.Rounded.Archive,
                            iconTint = colors.categoryFiles,
                            title = "自动归档不活跃会话",
                            subtitle = "归档超过指定天数未更新的会话",
                            onClick = {
                                app.preferences.setAutoArchiveStaleEnabled(!preferences.autoArchiveStaleEnabled)
                            },
                            trailing = {
                                SettingsSwitch(
                                    checked = preferences.autoArchiveStaleEnabled,
                                    onCheckedChange = { app.preferences.setAutoArchiveStaleEnabled(it) },
                                    contentDescription = "自动归档不活跃会话",
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Timer,
                            iconTint = colors.categoryFiles,
                            title = "归档阈值",
                            subtitle = "仅在开启自动归档时生效",
                            value = "${preferences.autoArchiveStaleDays} 天",
                            onClick = { dialog = SettingsDialog.ArchiveDays },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Storage,
                            iconTint = colors.categorySubscription,
                            title = "限制活跃会话数",
                            subtitle = "活跃会话超过上限时归档最旧的会话",
                            onClick = {
                                app.preferences.setAutoArchiveMaxSessionsEnabled(
                                    !preferences.autoArchiveMaxSessionsEnabled,
                                )
                            },
                            trailing = {
                                SettingsSwitch(
                                    checked = preferences.autoArchiveMaxSessionsEnabled,
                                    onCheckedChange = { app.preferences.setAutoArchiveMaxSessionsEnabled(it) },
                                    contentDescription = "限制活跃会话数",
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Storage,
                            iconTint = colors.categorySubscription,
                            title = "活跃会话上限",
                            subtitle = "仅在开启上限时生效",
                            value = "${preferences.autoArchiveMaxSessions} 个",
                            onClick = { dialog = SettingsDialog.MaxSessions },
                        )
                    }
                }

                item(key = "agent") {
                    V1SettingsSection("Agent 与规则") {
                        V1SettingsRow(
                            icon = Icons.AutoMirrored.Rounded.Rule,
                            iconTint = colors.categoryProject,
                            title = "共享 Agent 规则",
                            subtitle = "同时提供给 OpenCode、Antigravity 和 Codex 的补充指令",
                            value =
                                if (preferences.agentInstructions.isBlank()) {
                                    "未设置"
                                } else {
                                    "${preferences.agentInstructions.length} 字"
                                },
                            onClick = { onOpenPage(SettingsPage.AgentInstructions) },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.AutoAwesome,
                            iconTint = colors.categoryScheduled,
                            title = "系统提示词预设",
                            subtitle = "在编码、调试、研究或创意等工作方式间切换",
                            value = selectedPresetLabel,
                            onClick = { onOpenPage(SettingsPage.SystemPromptPresets) },
                        )
                    }
                }

                item(key = "privacy") {
                    V1SettingsSection("数据与隐私") {
                        V1SettingsRow(
                            icon = Icons.Rounded.BarChart,
                            iconTint = colors.categorySubscription,
                            title = "匿名使用分析与崩溃报告",
                            subtitle = "默认关闭；开启后发送匿名统计与崩溃报告，不包含代码、提示词或凭据",
                            onClick = {
                                app.preferences.setAnalyticsEnabled(!preferences.analyticsEnabled)
                            },
                            trailing = {
                                SettingsSwitch(
                                    checked = preferences.analyticsEnabled,
                                    onCheckedChange = { app.preferences.setAnalyticsEnabled(it) },
                                    contentDescription = "匿名使用分析与崩溃报告",
                                )
                            },
                        )
                    }
                }

                item(key = "legal") {
                    V1SettingsSection("法律与隐私") {
                        mainLegalRows.forEachIndexed { index, row ->
                            if (index > 0) V1SettingsDivider()
                            V1SettingsRow(
                                icon = row.icon,
                                iconTint = row.tint,
                                title = legalDocumentTitle(row.document),
                                onClick = { onOpenPage(SettingsPage.Legal(row.document)) },
                            )
                        }
                    }
                }

                item(key = "licenses") {
                    V1SettingsSection("许可证全文") {
                        licenseRows.forEachIndexed { index, row ->
                            if (index > 0) V1SettingsDivider()
                            V1SettingsRow(
                                icon = row.icon,
                                iconTint = row.tint,
                                title = legalDocumentTitle(row.document),
                                onClick = { onOpenPage(SettingsPage.Legal(row.document)) },
                            )
                        }
                    }
                }

                item(key = "about") {
                    V1SettingsSection("关于") {
                        V1SettingsRow(
                            icon = Icons.Rounded.Info,
                            iconTint = colors.categoryProject,
                            title = "应用名称",
                            value = "MCode",
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Info,
                            iconTint = colors.categoryProject,
                            title = "版本",
                            value = BuildConfig.VERSION_NAME,
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.DataObject,
                            iconTint = colors.categoryProject,
                            title = "构建号",
                            value = BuildConfig.VERSION_CODE.toString(),
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Info,
                            iconTint = colors.categoryProject,
                            title = "应用包名",
                            value = context.packageName,
                        )
                    }
                }

                item(key = "footer") {
                    V1SettingsNote(
                        "所有设置修改后会立即保存到本机。MCode 的对话、定时任务、Bot 与设置数据均保存在本机应用私有存储中；仅当你主动连接远程运行目标或开启匿名分析时才会与外部通信。",
                    )
                }
            }
        }
    }

    when (val currentDialog = dialog) {
        null -> Unit
        SettingsDialog.Theme -> {
            V1SettingsChoiceDialog(
                title = "选择主题",
                options =
                    listOf(
                        SettingsChoice(key = "light", label = "浅色", subtitle = "始终使用浅色界面"),
                        SettingsChoice(key = "dark", label = "深色", subtitle = "始终使用深色界面"),
                        SettingsChoice(key = "auto", label = "跟随系统", subtitle = "跟随系统的深色模式设置"),
                    ),
                selectedKey = preferences.theme.takeIf { it == "light" || it == "dark" || it == "auto" },
                onSelect = { key ->
                    app.preferences.setTheme(key)
                    dialog = null
                    notice = SettingsNotice("主题已切换为「${themeDisplayName(key)}」。", MBannerTone.SUCCESS)
                },
                onDismiss = { dialog = null },
            )
        }
        SettingsDialog.Language -> {
            V1SettingsChoiceDialog(
                title = "选择语言",
                options =
                    AppLanguage.supported.map { code ->
                        SettingsChoice(
                            key = code,
                            label = languageDisplayName(code),
                            subtitle = if (code == AppLanguage.SYSTEM) "跟随系统语言设置" else code,
                        )
                    },
                selectedKey = preferences.language,
                onSelect = { code ->
                    dialog = null
                    runCatching { app.preferences.setLanguage(code) }
                        .onSuccess {
                            val activity = context.findActivity()
                            if (activity != null) {
                                activity.recreate()
                            } else {
                                notice =
                                    SettingsNotice(
                                        text = "语言已保存为「${languageDisplayName(code)}」，重新打开应用后生效。",
                                        tone = MBannerTone.INFO,
                                    )
                            }
                        }
                        .onFailure {
                            notice = SettingsNotice("保存语言失败：${it.message ?: "未知错误"}", MBannerTone.ERROR)
                        }
                },
                onDismiss = { dialog = null },
            )
        }
        SettingsDialog.SendBehavior -> {
            V1SettingsChoiceDialog(
                title = "选择发送行为",
                options =
                    listOf(
                        SettingsChoice(
                            key = "auto",
                            label = "自动",
                            subtitle = "根据运行时能力选择：支持时优先引导，否则打断当前运行",
                        ),
                        SettingsChoice(
                            key = "steer",
                            label = "引导（Steer）",
                            subtitle = "在运行中继续向当前会话追加输入；不支持时自动改为排队",
                        ),
                        SettingsChoice(
                            key = "queue",
                            label = "排队",
                            subtitle = "当前运行结束后再发送新消息",
                        ),
                        SettingsChoice(
                            key = "interrupt",
                            label = "打断",
                            subtitle = "中断当前运行并立即发送新消息",
                        ),
                    ),
                selectedKey = preferences.sendBehavior,
                onSelect = { key ->
                    app.preferences.setSendBehavior(key)
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
        SettingsDialog.ToolCallDetail -> {
            V1SettingsChoiceDialog(
                title = "选择工具调用详情",
                options =
                    listOf(
                        SettingsChoice(key = "detailed", label = "详细", subtitle = "显示更完整的工具调用与参数信息"),
                        SettingsChoice(key = "overview", label = "概览", subtitle = "仅显示简洁的工具调用摘要"),
                    ),
                selectedKey = preferences.toolCallDetailLevel,
                onSelect = { key ->
                    app.preferences.setToolCallDetailLevel(key)
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
        SettingsDialog.RateLimitDisplay -> {
            V1SettingsChoiceDialog(
                title = "选择额度显示方式",
                options =
                    listOf(
                        SettingsChoice(key = "remaining", label = "剩余额度", subtitle = "额度环显示剩余百分比"),
                        SettingsChoice(key = "used", label = "已用额度", subtitle = "额度环显示已用百分比"),
                    ),
                selectedKey = preferences.rateLimitDisplayMode,
                onSelect = { key ->
                    app.preferences.setRateLimitDisplayMode(key)
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
        SettingsDialog.ArchiveDays -> {
            val days = (listOf(7, 14, 30, 60, 90, 180) + preferences.autoArchiveStaleDays).distinct().sorted()
            V1SettingsChoiceDialog(
                title = "选择归档阈值",
                options = days.map { SettingsChoice(key = it.toString(), label = "$it 天") },
                selectedKey = preferences.autoArchiveStaleDays.toString(),
                onSelect = { key ->
                    key.toIntOrNull()?.let { app.preferences.setAutoArchiveStaleDays(it) }
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
        SettingsDialog.MaxSessions -> {
            val counts = (listOf(10, 20, 30, 50, 100, 200, 500) + preferences.autoArchiveMaxSessions).distinct().sorted()
            V1SettingsChoiceDialog(
                title = "选择活跃会话上限",
                options = counts.map { SettingsChoice(key = it.toString(), label = "$it 个") },
                selectedKey = preferences.autoArchiveMaxSessions.toString(),
                onSelect = { key ->
                    key.toIntOrNull()?.let { app.preferences.setAutoArchiveMaxSessions(it) }
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
    }
}

@Composable
private fun SettingsSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = mcodeSettingsSwitchColors(),
        modifier = Modifier.semantics { this.contentDescription = contentDescription },
    )
}

private fun themeDisplayName(key: String): String =
    when (key) {
        "light" -> "浅色"
        "dark" -> "深色"
        "auto" -> "跟随系统"
        else -> "旧版主题（$key）"
    }

private fun sendBehaviorDisplayName(key: String): String =
    when (key) {
        "auto" -> "自动"
        "steer" -> "引导（Steer）"
        "queue" -> "排队"
        "interrupt" -> "打断"
        else -> key
    }

private fun toolCallDetailDisplayName(level: String): String =
    when (level) {
        "detailed" -> "详细"
        "overview" -> "概览"
        else -> level
    }

private fun rateLimitDisplayName(mode: String): String =
    when (mode) {
        "used" -> "已用额度"
        "remaining" -> "剩余额度"
        else -> mode
    }

private fun languageDisplayName(code: String): String =
    when (code) {
        "system" -> "跟随系统"
        "zh-CN" -> "简体中文"
        "en" -> "English"
        "ja" -> "日本語"
        "ru" -> "Русский"
        "es" -> "Español"
        "fr" -> "Français"
        "pt-BR" -> "Português (Brasil)"
        "ar" -> "العربية"
        "bn" -> "বাংলা"
        "fa" -> "فارسی"
        "tr" -> "Türkçe"
        else -> code
    }

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
