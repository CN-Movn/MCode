package com.movn.mcode.feature.shell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.core.api.OpenCodeCommand
import com.yugahashimoto.andcode.core.api.OpenCodeSkill
import com.yugahashimoto.andcode.runtime.LocalAgent

internal data class SlashItem(val name: String, val hint: String, val skill: Boolean = false)

internal fun slashItems(
    agent: LocalAgent?,
    commands: List<OpenCodeCommand>,
    skills: List<OpenCodeSkill>,
    inChat: Boolean,
    attach: Boolean,
): List<SlashItem> = buildList {
    val openCode = agent == null || agent == LocalAgent.OPEN_CODE
    if (inChat && (openCode || agent == LocalAgent.CODEX)) add(SlashItem("compact", "压缩会话上下文"))
    add(SlashItem(if (openCode) "models" else "model", "切换模型和推理强度"))
    if (openCode) add(SlashItem("init", "生成项目指引 AGENTS.md"))
    if (agent == LocalAgent.CODEX) add(SlashItem("review", "审查未提交的改动，或指定审查要求"))
    if (agent == LocalAgent.ANTIGRAVITY) add(SlashItem("effort", "调整推理强度"))
    add(SlashItem(if (openCode) "sessions" else "resume", "浏览并继续历史会话"))
    if (inChat) {
        add(SlashItem(if (agent == LocalAgent.ANTIGRAVITY) "context" else "status", "查看模型、目录和上下文用量"))
        add(SlashItem("diff", "查看最近一轮文件改动"))
        add(SlashItem("new", "新建会话"))
    }
    add(SlashItem("mcp", "管理 MCP 服务"))
    if (agent != LocalAgent.OPEN_CODE && agent != null) add(SlashItem("permissions", "打开模型与权限设置"))
    if (skills.isNotEmpty()) add(SlashItem("skills", "浏览可用技能"))
    add(SlashItem("workspace", "选择项目目录"))
    if (attach) add(SlashItem("attach", "从手机添加附件"))
    commands.forEach { cmd ->
        val name = cmd.name.removePrefix("/")
        if (name.isBlank() || (!inChat && name == "compact")) return@forEach
        val hint = when (name) {
            "init" -> "生成项目指引 AGENTS.md"
            "compact" -> "压缩会话上下文"
            "plan" -> "规划任务步骤"
            "review" -> "审查代码改动"
            "customize-opencode" -> "配置 OpenCode、插件与 MCP 服务"
            else -> cmd.description?.takeIf { it.isNotBlank() } ?: "运行命令"
        }
        add(SlashItem(name, hint))
    }
    skills.forEach {
        add(SlashItem(it.name, if (it.name == "customize-opencode") "配置 OpenCode、插件与 MCP 服务" else it.description ?: "使用技能", true))
    }
}.distinctBy { it.name }.map { item ->
    if (skills.any { it.name == item.name }) item.copy(skill = true) else item
}

internal fun slashQuery(value: String): String? =
    value.takeIf { it.startsWith('/') && it.none(Char::isWhitespace) && '/' !in it.drop(1) }?.drop(1)

@Composable
internal fun SlashMenu(
    value: String,
    agent: LocalAgent?,
    entries: List<SlashItem>,
    refresh: () -> Unit,
    modifier: Modifier = Modifier,
    select: (SlashItem) -> Unit,
) {
    val skillsOnly = value.startsWith("/skills ")
    val query = if (skillsOnly) value.drop(8) else slashQuery(value) ?: return
    LaunchedEffect(agent) { refresh() }
    val rows = entries.filter { !skillsOnly || it.skill }.filter { it.name.startsWith(query, true) || (query.isNotEmpty() && it.hint.contains(query, true)) }
        .sortedBy { !it.name.startsWith(query, true) }
    if (rows.isEmpty()) return
    val colors = MCode.colors
    Surface(
        modifier = modifier.fillMaxWidth().padding(bottom = 6.dp),
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceRaised,
        border = BorderStroke(1.dp, colors.cardBorder),
    ) {
        Column {
            Row(Modifier.fillMaxWidth().height(34.dp).padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                val active = agent ?: LocalAgent.OPEN_CODE
                Icon(painterResource(active.iconRes), null, Modifier.size(15.dp), tint = colors.textSecondary)
                Spacer(Modifier.width(7.dp))
                Text(stringResource(active.displayNameRes), style = MCode.typography.caption, color = colors.textSecondary)
                Spacer(Modifier.weight(1f))
                Text("${rows.size} 项", style = MCode.typography.caption, color = colors.textTertiary)
            }
            key(query, agent) {
                LazyColumn(Modifier.heightIn(max = 208.dp)) {
                    items(rows, key = { it.name }) { row ->
                        Row(
                            Modifier.fillMaxWidth().clickable { select(row) }.heightIn(min = 52.dp).padding(horizontal = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val icon = when (row.name) {
                                "compact" -> Icons.Rounded.Compress
                                "model", "models", "effort" -> Icons.Rounded.Tune
                                "sessions", "resume" -> Icons.Rounded.History
                                "mcp" -> Icons.Rounded.Extension
                                "status", "context" -> Icons.Rounded.Info
                                "permissions" -> Icons.Rounded.Lock
                                "new" -> Icons.Rounded.Add
                                "diff" -> Icons.Rounded.Difference
                                "workspace" -> Icons.Rounded.Folder
                                "attach" -> Icons.Rounded.AttachFile
                                "review" -> Icons.Rounded.RateReview
                                "skills" -> Icons.Rounded.AutoAwesome
                                else -> if (row.skill) Icons.Rounded.AutoAwesome else Icons.Rounded.Terminal
                            }
                            Icon(icon, null, Modifier.size(20.dp), tint = colors.textSecondary)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("/" + row.name, style = MCode.typography.bodyStrong, fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(row.hint, style = MCode.typography.caption, color = colors.textSecondary,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.Rounded.NorthWest, null, Modifier.size(16.dp), tint = colors.textTertiary)
                        }
                    }
                }
            }
        }
    }
}
