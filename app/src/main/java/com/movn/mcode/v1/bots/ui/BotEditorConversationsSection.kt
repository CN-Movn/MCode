package com.movn.mcode.v1.bots.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SmartToy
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotConversationMeta
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.runtime.RuntimeTarget

@Composable
internal fun BotConversationsSection(
    app: AndCodeApplication,
    bot: Bot,
    onOpenSession: (botId: String, conversationId: String, runtimeId: String, title: String, workspacePath: String) -> Unit,
    onMessage: (String) -> Unit,
) {
    val colors = MCode.colors
    val allConversations by app.bots.conversations.collectAsState()
    val runtimeTargets by app.runtimeRegistry.targets.collectAsState()
    val conversations =
        remember(allConversations, bot.id) {
            allConversations.filter { it.botId == bot.id }.sortedByDescending { it.updatedAtMillis }
        }
    var pendingRemove by remember(bot.id) { mutableStateOf<BotConversationMeta?>(null) }

    BotSectionCard(
        title = "会话记录",
        subtitle = "与这个 Bot 关联的运行时会话；点击可继续查看",
        icon = Icons.Rounded.SmartToy,
    ) {
        val lastConversationId = bot.lastConversationId
        if (lastConversationId != null) {
            val lastMeta = conversations.firstOrNull { it.conversationId == lastConversationId }
            val lastTitle =
                bot.lastConversationTitle?.takeIf { it.isNotBlank() }
                    ?: lastMeta?.title?.takeIf { it.isNotBlank() }
                    ?: lastConversationId.value
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(MCode.radii.md))
                        .background(colors.accentSoft)
                        .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MBadge(
                        text = "上次对话",
                        tint = colors.accent,
                        container = colors.surfaceRaised,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = runtimeLabelFor(bot.lastRuntimeId, runtimeTargets),
                        style = MCode.typography.caption,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = lastTitle,
                    style = MCode.typography.bodyStrong,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (lastMeta != null) {
                    BotActionText(
                        text = "继续上次对话",
                        onClick = {
                            onOpenSession(
                                bot.id,
                                lastMeta.conversationId.value,
                                lastMeta.runtimeId,
                                lastMeta.title,
                                lastMeta.workspacePath,
                            )
                        },
                        icon = Icons.Rounded.PlayArrow,
                        color = colors.accent,
                    )
                } else {
                    Text(
                        text = "该会话的关联记录已移除或不存在",
                        style = MCode.typography.caption,
                        color = colors.textSecondary,
                    )
                }
            }
        }

        if (conversations.isEmpty()) {
            BotEmptyHint(
                "还没有会话记录。点击「开始对话」与 Bot 对话后，关联会话会出现在这里。",
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                conversations.forEach { meta ->
                    ConversationRow(
                        meta = meta,
                        runtimeLabel = runtimeLabelFor(meta.runtimeId, runtimeTargets),
                        onOpen = {
                            onOpenSession(
                                bot.id,
                                meta.conversationId.value,
                                meta.runtimeId,
                                meta.title,
                                meta.workspacePath,
                            )
                        },
                        onRemove = { pendingRemove = meta },
                    )
                }
            }
        }
    }

    pendingRemove?.let { meta ->
        MCodeConfirmDialog(
            title = "移除记录关联",
            text = "仅移除 Bot 与此会话的关联记录，不会删除运行时中的会话内容。",
            confirmLabel = "移除",
            confirmColor = colors.error,
            onConfirm = {
                val removed = app.bots.removeConversation(bot.id, meta.conversationId.value)
                pendingRemove = null
                onMessage(if (removed) "已移除记录关联" else "关联记录不存在")
            },
            onDismiss = { pendingRemove = null },
        )
    }
}

@Composable
private fun ConversationRow(
    meta: BotConversationMeta,
    runtimeLabel: String,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = MCode.colors
    val shape = RoundedCornerShape(MCode.radii.md)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.surfaceMuted)
                .clickable(role = Role.Button, onClick = onOpen)
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = meta.title.ifBlank { "未命名会话" },
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatRelativeTime(meta.updatedAtMillis),
                style = MCode.typography.caption,
                color = colors.textTertiary,
            )
        }
        Text(
            text = meta.lastMessagePreview?.takeIf { it.isNotBlank() } ?: "暂无消息预览",
            style = MCode.typography.footnote,
            color = if (meta.lastMessagePreview.isNullOrBlank()) colors.textTertiary else colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val metaLine =
            listOfNotNull(
                runtimeLabel,
                meta.workspacePath.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
        Text(
            text = metaLine,
            style = MCode.typography.caption,
            color = colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.weight(1f))
            BotActionText(
                text = "移除记录关联",
                onClick = onRemove,
                icon = Icons.Rounded.Delete,
                color = colors.error,
            )
        }
    }
}

@Composable
private fun runtimeLabelFor(
    runtimeId: String?,
    targets: List<RuntimeTarget>,
): String {
    if (runtimeId.isNullOrBlank()) return "未知运行时"
    val target = targets.firstOrNull { it.id == runtimeId } ?: return runtimeId
    return runtimeTargetDisplayName(target)
}
