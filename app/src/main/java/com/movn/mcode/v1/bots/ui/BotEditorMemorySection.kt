package com.movn.mcode.v1.bots.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.model.BotMemoryRevision
import com.movn.mcode.core.model.BotMemorySource
import com.movn.mcode.v1.bots.BotRepository
import com.yugahashimoto.andcode.AndCodeApplication

@Composable
internal fun BotMemorySection(
    app: AndCodeApplication,
    botId: String,
    memoryEnabled: Boolean,
    onMessage: (String) -> Unit,
) {
    val colors = MCode.colors
    val memories by app.bots.memories.collectAsState()
    val memory = memories[botId]
    var draft by remember(botId) { mutableStateOf(memory?.content.orEmpty()) }

    // Follow repository updates (save, restore, external agent tidy) without resetting the field on
    // every recomposition while the user is typing.
    LaunchedEffect(botId, memory?.updatedAtMillis) {
        draft = memory?.content.orEmpty()
    }

    val currentContent = memory?.content.orEmpty()
    val dirty = draft.trim() != currentContent
    val revisions = remember(memory?.revisions) {
        memory?.revisions.orEmpty().sortedByDescending { it.createdAtMillis }
    }

    BotSectionCard(
        title = "长期记忆",
        subtitle = "记忆内容会随每轮对话注入 Bot 上下文，并保留可恢复的历史版本",
        icon = Icons.Rounded.Book,
    ) {
        if (!memoryEnabled) {
            MInlineBanner(
                title = "长期记忆未启用",
                text = "当前 Bot 的长期记忆已关闭，记忆内容不会被注入对话。保存设置并开启「长期记忆」后才会生效。",
                tone = MBannerTone.WARNING,
            )
        }
        if (memory == null) {
            BotEmptyHint("无法读取该 Bot 的记忆数据，可能 Bot 已被删除。")
            return@BotSectionCard
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "当前记忆",
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "更新于 ${formatDateTime(memory.updatedAtMillis)}",
                style = MCode.typography.caption,
                color = colors.textTertiary,
            )
        }
        if (memory.content.isBlank() && draft.isBlank()) {
            BotEmptyHint(
                "还没有长期记忆。你可以在对话后记录重要偏好、项目背景或约定，Bot 会在后续对话中参考。",
            )
        }
        BotTextField(
            value = draft,
            onValueChange = { draft = it.take(BotRepository.MAX_MEMORY_CHARS) },
            label = "记忆内容",
            placeholder = "记录 Bot 需要长期记住的偏好、约定、项目背景等…",
            singleLine = false,
            minLines = 4,
            maxLines = 10,
            supportingText = "${draft.length} / ${BotRepository.MAX_MEMORY_CHARS} 字",
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MPillButton(
                text = "保存记忆",
                onClick = {
                    val saved = app.bots.saveMemory(botId, draft, BotMemorySource.USER)
                    if (saved != null) {
                        draft = saved.content
                        onMessage("记忆已保存")
                    } else {
                        onMessage("保存记忆失败：Bot 不存在")
                    }
                },
                selected = true,
                enabled = dirty,
                leadingIcon = Icons.Rounded.Check,
            )
            Spacer(Modifier.width(8.dp))
            if (dirty) {
                BotActionText(
                    text = "撤销修改",
                    onClick = { draft = memory.content },
                    color = colors.textSecondary,
                )
            }
        }

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.divider),
        )
        Text(
            text = "历史版本（${revisions.size}）",
            style = MCode.typography.subhead,
            color = colors.textSecondary,
        )
        if (revisions.isEmpty()) {
            BotEmptyHint("暂无历史版本。保存记忆后会自动记录版本。")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                revisions.forEach { revision ->
                    MemoryRevisionRow(
                        revision = revision,
                        isCurrent = revision.content == memory.content,
                        onRestore = {
                            val restored = app.bots.restoreMemoryRevision(botId, revision.id)
                            if (restored != null) {
                                draft = restored.content
                                onMessage("已恢复该记忆版本")
                            } else {
                                onMessage("恢复失败：记忆版本不存在")
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryRevisionRow(
    revision: BotMemoryRevision,
    isCurrent: Boolean,
    onRestore: () -> Unit,
) {
    val colors = MCode.colors
    val (badgeTint, badgeContainer) =
        when (revision.source) {
            BotMemorySource.USER -> colors.accent to colors.accentSoft
            BotMemorySource.AGENT_TIDY -> colors.categorySubscription to colors.surfaceStrong
            BotMemorySource.CREATED -> colors.textSecondary to colors.surfaceStrong
            BotMemorySource.RESTORED -> colors.success to colors.successSoft
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MCode.radii.md))
                .background(colors.surfaceMuted)
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MBadge(
                text = memorySourceLabel(revision.source),
                tint = badgeTint,
                container = badgeContainer,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = formatDateTime(revision.createdAtMillis),
                style = MCode.typography.caption,
                color = colors.textTertiary,
            )
        }
        Text(
            text = revision.content.ifBlank { "（空记忆）" },
            style = MCode.typography.footnote,
            color = if (revision.content.isBlank()) colors.textTertiary else colors.textSecondary,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
        if (isCurrent) {
            MBadge(
                text = "当前内容",
                tint = colors.success,
                container = colors.successSoft,
            )
        } else {
            BotActionText(
                text = "恢复此版本",
                onClick = onRestore,
                icon = Icons.Rounded.Refresh,
                color = colors.accent,
            )
        }
    }
}
