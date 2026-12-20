package com.movn.mcode.v1

import android.content.Context
import com.movn.mcode.feature.shell.V1MoreDestination
import com.movn.mcode.feature.shell.V1SearchEntry
import com.movn.mcode.feature.shell.V1SearchEntryCategory
import com.movn.mcode.v1.more.settings.legalDocumentTitle
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.feature.settings.LegalDocument

internal fun moreCardSearchKeywords(destination: V1MoreDestination): String =
    when (destination) {
        V1MoreDestination.PROJECTS ->
            "projects workspaces folders repositories 项目 工作区 仓库 文件夹 项目列表"
        V1MoreDestination.FILES ->
            "files deliverables artifacts documents preview word excel ppt pdf 文件 交付物 产物 预览 文档 表格 演示"
        V1MoreDestination.SUBSCRIPTIONS ->
            "subscriptions accounts providers api key usage quota balance 订阅 账号 提供商 密钥 用量 额度 余额 模型服务"
        V1MoreDestination.AGENTS ->
            "agents runtime opencode codex antigravity models 智能体 运行时 环境 模型"
        V1MoreDestination.TERMINAL ->
            "terminal shell command 终端 命令行 命令"
        V1MoreDestination.GIT ->
            "git worktree branch commit diff repository 分支 提交 差异 仓库 worktree"
        V1MoreDestination.SCHEDULES ->
            "schedules scheduled tasks cron automation 定时 定时任务 计划 任务 自动化 提醒"
        V1MoreDestination.MCP ->
            "mcp skills skill servers tools 技能 服务器 工具 插件"
    }

internal fun buildV1SearchEntries(context: Context): List<V1SearchEntry> {
    val entries = mutableListOf<V1SearchEntry>()
    fun add(
        id: String,
        category: V1SearchEntryCategory,
        title: String,
        subtitle: String?,
        keywords: String,
    ) {
        entries += V1SearchEntry(id = id, category = category, title = title, subtitle = subtitle?.takeIf { it.isNotBlank() }, keywords = keywords)
    }

    // Shortcuts / More destinations that are not cards on the More grid.
    add(
        "more:environment",
        V1SearchEntryCategory.MORE,
        context.getString(R.string.v1_pref_main_environment),
        context.getString(R.string.v1_pref_main_runtime),
        "environment runtime 运行环境 本地运行时 安装 修复 更新 清理 opencode codex antigravity",
    )
    add(
        "more:archive",
        V1SearchEntryCategory.MORE,
        context.getString(R.string.v1_sessions_archive_row),
        context.getString(R.string.v1_sessions_archive_subtitle),
        "archive archived 归档 已归档 会话 聊天 恢复 永久删除",
    )
    add(
        "more:inbox",
        V1SearchEntryCategory.MORE,
        context.getString(R.string.v1_sessions_inbox_row),
        context.getString(R.string.v1_sessions_inbox_subtitle),
        "inbox 收件箱 通知 待批准 运行中 已完成",
    )
    add(
        "more:message-search",
        V1SearchEntryCategory.MORE,
        context.getString(R.string.v1_sessions_search_row),
        context.getString(R.string.v1_sessions_search_subtitle),
        "search messages 消息搜索 全文搜索 聊天记录 搜索消息 会话",
    )
    add(
        "more:create-bot",
        V1SearchEntryCategory.MORE,
        "新建 Bot",
        "创建带独立指令、记忆与会话的 Bot",
        "new bot create bot 新建 创建 机器人 助手",
    )
    add(
        "more:create-bot-group",
        V1SearchEntryCategory.MORE,
        "创建群聊",
        "创建多 Bot 群聊并 @ 提及成员",
        "new group chat create 群聊 多 bot 群组 创建",
    )

    // Settings pages & rows.
    add(
        "settings:dialog:theme",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_theme),
        "外观：浅色、深色或跟随系统",
        "theme appearance dark light system 主题 外观 深色模式 浅色模式 夜间模式 跟随系统",
    )
    add(
        "settings:dialog:language",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_language),
        context.getString(R.string.v1_pref_main_language_hint),
        "language english chinese japanese 语言 中文 英文 日本語 语言切换",
    )
    add(
        "settings:section:appearance:font",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_size),
        context.getString(R.string.v1_pref_main_size_hint, 12, 22),
        "font size ui text 字体 字号 界面字体 大小 显示",
    )
    add(
        "settings:section:appearance:codeFont",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_code_size),
        context.getString(R.string.v1_pref_main_code_size_hint, 10, 20),
        "code font size mono 代码字体 等宽字体 字号",
    )
    add(
        "settings:section:appearance:haptics",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_haptics),
        context.getString(R.string.v1_pref_main_haptics_hint),
        "haptics vibration 触感 振动 震动 反馈",
    )
    add(
        "settings:dialog:syntaxTheme",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_syntax_theme_title),
        context.getString(R.string.v1_syntax_theme_subtitle),
        "syntax highlighting theme monokai 语法主题 代码高亮 配色",
    )
    add(
        "settings:dialog:sendBehavior",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_behavior),
        context.getString(R.string.v1_pref_main_behavior_hint),
        "send behavior steer queue interrupt 发送行为 排队 中断 引导",
    )
    add(
        "settings:section:chat:enter",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_enter),
        context.getString(R.string.v1_pref_main_enter_hint),
        "enter keyboard send 回车发送 键盘 输入",
    )
    add(
        "settings:section:chat:allow",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_allow),
        context.getString(R.string.v1_pref_main_allow_hint),
        "auto accept permissions yolo 自动接受权限 权限 批准 允许",
    )
    add(
        "settings:section:chat:reasoning",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_reasoning),
        context.getString(R.string.v1_pref_main_reasoning_hint),
        "expand reasoning thinking 思考过程 推理 自动展开",
    )
    add(
        "settings:dialog:toolCallDetail",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_details),
        context.getString(R.string.v1_pref_main_details_hint),
        "tool call detail 工具调用 详情 显示",
    )
    add(
        "settings:dialog:rateLimitDisplay",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_usage),
        context.getString(R.string.v1_pref_main_usage_hint),
        "rate limit usage quota 用量 额度 配额 显示方式 订阅",
    )
    add(
        "settings:section:sessions:stale",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_stale),
        context.getString(R.string.v1_pref_main_stale_hint),
        "auto archive stale 自动归档 闲置会话 会话归档",
    )
    add(
        "settings:dialog:archiveDays",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_days_limit),
        context.getString(R.string.v1_pref_main_days_hint),
        "archive days 归档阈值 天数",
    )
    add(
        "settings:section:sessions:limit",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_limit),
        context.getString(R.string.v1_pref_main_limit_hint),
        "max active sessions 活跃会话 数量限制",
    )
    add(
        "settings:dialog:maxSessions",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_max),
        context.getString(R.string.v1_pref_main_max_hint),
        "archive max sessions 活跃会话 上限 数量",
    )
    add(
        "settings:page:archive",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_sessions_archive_row),
        context.getString(R.string.v1_sessions_archive_subtitle),
        "archive sessions 归档 已归档 会话 恢复 删除",
    )
    add(
        "settings:page:inbox",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_sessions_inbox_row),
        context.getString(R.string.v1_sessions_inbox_subtitle),
        "inbox 收件箱 通知 待批准 会话",
    )
    add(
        "settings:page:message-search",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_sessions_search_row),
        context.getString(R.string.v1_sessions_search_subtitle),
        "message search 消息搜索 全文搜索 聊天记录",
    )
    add(
        "settings:page:agent-instructions",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_shared),
        context.getString(R.string.v1_pref_main_shared_hint),
        "agent instructions rules 共享指令 智能体指令 全局规则 提示词",
    )
    add(
        "settings:page:system-prompt-presets",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_presets),
        context.getString(R.string.v1_pref_main_presets_hint),
        "system prompt presets 系统提示词 预设 模板 计划 审查",
    )
    add(
        "settings:page:model-visibility",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_model_vis_page_title),
        context.getString(R.string.v1_model_vis_intro),
        "model visibility hide show providers 模型可见性 隐藏模型 显示模型 提供商",
    )
    add(
        "settings:page:project-actions",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_project_actions_page_title),
        context.getString(R.string.v1_project_actions_row_subtitle),
        "project actions actions.json 项目动作 自动化 脚本 动作",
    )
    add(
        "settings:page:voice",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_voice_settings_row),
        context.getString(R.string.v1_voice_settings_subtitle),
        "voice speech tts wake word 语音 朗读 唤醒词 语音输入 合成 音色",
    )
    add(
        "settings:page:github",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_github_settings_row),
        context.getString(R.string.v1_github_settings_subtitle),
        "github account login token 账号 登录 令牌 私有仓库",
    )
    add(
        "settings:section:devices:androidControl",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_android_device_control_title),
        context.getString(R.string.v1_android_device_control_subtitle),
        "android device control accessibility notifications adb 设备控制 无障碍 通知监听 控制手机",
    )
    add(
        "settings:section:devices:browser",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_guest_browser_agent_control_title),
        context.getString(R.string.v1_guest_browser_agent_control_subtitle),
        "guest browser agent control 浏览器控制 访客浏览器 网页 点击 输入",
    )
    add(
        "settings:section:devices:floatingTodo",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_floating_todo_title),
        context.getString(R.string.v1_floating_todo_subtitle),
        "floating todo overlay 悬浮待办 悬浮窗 待办事项 浮窗",
    )
    add(
        "settings:page:adb",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_adb_row_title),
        context.getString(R.string.v1_android_apk_install_subtitle),
        "adb wireless debugging 无线调试 调试 端口 配对",
    )
    add(
        "settings:page:diagnostics",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_diagnostics_row),
        context.getString(R.string.v1_diagnostics_row_subtitle),
        "diagnostics logs crash report 诊断 日志 崩溃 报告 设备信息",
    )
    add(
        "settings:section:privacy:analytics",
        V1SearchEntryCategory.SETTINGS,
        context.getString(R.string.v1_pref_main_analytics),
        context.getString(R.string.v1_pref_main_analytics_hint),
        "analytics crash reporting privacy telemetry 分析 崩溃上报 隐私 统计 遥测",
    )

    val legalDocs =
        listOf(
            LegalDocument.PRIVACY_POLICY,
            LegalDocument.TERMS_OF_USE,
            LegalDocument.THIRD_PARTY_SERVICES,
            LegalDocument.AUTH_DATA_FLOW,
            LegalDocument.OSS_LICENSES,
            LegalDocument.NOTICE_AGGREGATE,
            LegalDocument.TRADEMARKS,
        )
    legalDocs.forEach { doc ->
        add(
            "settings:page:legal/${doc.name}",
            V1SearchEntryCategory.SETTINGS,
            legalDocumentTitle(doc),
            "法务与隐私文档",
            "legal privacy terms license open source 法务 隐私政策 条款 许可 开源 商标",
        )
    }
    return entries
}
