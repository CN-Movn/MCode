package com.movn.mcode.v1.bots.group.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotGroupMessageStatus
import com.movn.mcode.v1.bots.group.BotGroupRunStatus
import com.movn.mcode.v1.bots.group.botGroupModelAttribution
import com.movn.mcode.v1.bots.ui.BotAvatarPreview
import com.movn.mcode.v1.bots.ui.formatDateTime
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun BotGroupAvatar(
    app: AndCodeApplication,
    bot: Bot,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    BotAvatarPreview(
        iconId = bot.avatar.iconId,
        colorId = bot.avatar.colorId,
        imageFile = bot.avatar.customImageRelativePath?.let { relative -> File(app.filesDir, relative) },
        modifier = modifier,
        size = size,
        contentDescription = null,
    )
}

@Composable
internal fun botModelLabel(bot: Bot): String =
    botGroupModelAttribution(bot) ?: stringResource(R.string.v1_bot_group_default_model)

@Composable
internal fun botAgentModelMeta(bot: Bot): String =
    stringResource(R.string.v1_bot_group_agent_model, bot.agent.displayName, botModelLabel(bot))

@Composable
internal fun groupMessageStatusLabel(status: BotGroupMessageStatus): String =
    when (status) {
        BotGroupMessageStatus.QUEUED -> stringResource(R.string.v1_bot_group_status_queued)
        BotGroupMessageStatus.RUNNING -> stringResource(R.string.v1_bot_group_status_running)
        BotGroupMessageStatus.COMPLETED -> stringResource(R.string.v1_bot_group_status_completed)
        BotGroupMessageStatus.FAILED -> stringResource(R.string.v1_bot_group_status_failed)
        BotGroupMessageStatus.CANCELLED -> stringResource(R.string.v1_bot_group_status_cancelled)
        BotGroupMessageStatus.PENDING_APPROVAL -> stringResource(R.string.v1_bot_group_status_pending_approval)
    }

@Composable
internal fun runStatusLabel(status: BotGroupRunStatus): String =
    when (status) {
        BotGroupRunStatus.RUNNING -> stringResource(R.string.v1_bot_group_run_running)
        BotGroupRunStatus.COMPLETED -> stringResource(R.string.v1_bot_group_run_completed)
        BotGroupRunStatus.FAILED -> stringResource(R.string.v1_bot_group_run_failed)
        BotGroupRunStatus.CANCELLED -> stringResource(R.string.v1_bot_group_run_cancelled)
    }

@Composable
internal fun GroupMessageStatusBadge(
    status: BotGroupMessageStatus,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    val (tint, container) =
        when (status) {
            BotGroupMessageStatus.QUEUED ->
                colors.textSecondary to colors.surfaceStrong
            BotGroupMessageStatus.RUNNING ->
                colors.accent to colors.accentSoft
            BotGroupMessageStatus.COMPLETED ->
                colors.success to colors.successSoft
            BotGroupMessageStatus.FAILED ->
                colors.error to colors.errorSoft
            BotGroupMessageStatus.CANCELLED ->
                colors.textTertiary to colors.surfaceStrong
            BotGroupMessageStatus.PENDING_APPROVAL ->
                colors.warning to colors.warningSoft
        }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (status == BotGroupMessageStatus.RUNNING) {
            CircularProgressIndicator(
                modifier = Modifier.size(11.dp),
                color = tint,
                strokeWidth = 1.5.dp,
            )
        } else {
            val icon =
                when (status) {
                    BotGroupMessageStatus.QUEUED -> Icons.Rounded.HourglassTop
                    BotGroupMessageStatus.COMPLETED -> Icons.Rounded.Circle
                    BotGroupMessageStatus.FAILED -> Icons.Rounded.ErrorOutline
                    BotGroupMessageStatus.CANCELLED -> Icons.Rounded.Circle
                    BotGroupMessageStatus.PENDING_APPROVAL -> Icons.Rounded.HourglassTop
                    BotGroupMessageStatus.RUNNING -> Icons.Rounded.PlayArrow
                }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(11.dp),
            )
        }
        MBadge(
            text = groupMessageStatusLabel(status),
            tint = tint,
            container = container,
        )
    }
}

internal fun groupTimestampLabel(epochMillis: Long): String =
    DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(Date(epochMillis))

internal fun groupDateTimeLabel(epochMillis: Long): String = formatDateTime(epochMillis)

internal fun groupMemberSubtitle(
    bot: Bot,
    modelLabel: String,
): String =
    listOfNotNull(
        bot.role.trim().takeIf { it.isNotEmpty() },
        bot.tagline?.trim()?.takeIf { it.isNotEmpty() },
        bot.agent.displayName,
        modelLabel,
    ).distinct().joinToString(" · ")

@Composable
internal fun BotGroupRunStateRow(
    state: com.movn.mcode.v1.bots.group.BotGroupRunState,
    modifier: Modifier = Modifier,
    nameForBot: (String) -> String,
) {
    val colors = MCode.colors
    val isRunning = state.status == BotGroupRunStatus.RUNNING
    val tint =
        when (state.status) {
            BotGroupRunStatus.RUNNING -> colors.accent
            BotGroupRunStatus.COMPLETED -> colors.success
            BotGroupRunStatus.FAILED -> colors.error
            BotGroupRunStatus.CANCELLED -> colors.textTertiary
        }
    val activeNames =
        (state.activeBotIds + state.queuedBotIds).map(nameForBot).distinct()
    val text =
        if (isRunning) {
            if (activeNames.isNotEmpty()) {
                stringResource(R.string.v1_bot_group_chat_running_banner, state.round, activeNames.joinToString(" · "))
            } else {
                runStatusLabel(state.status)
            }
        } else {
            val base = runStatusLabel(state.status)
            state.error?.takeIf { it.isNotBlank() }?.let { error -> "$base · $error" } ?: base
        }
    Row(
        modifier = modifier.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isRunning) {
            CircularProgressIndicator(
                modifier = Modifier.size(12.dp),
                color = tint,
                strokeWidth = 1.6.dp,
            )
        } else {
            Icon(
                imageVector =
                    when (state.status) {
                        BotGroupRunStatus.COMPLETED -> Icons.Rounded.Circle
                        BotGroupRunStatus.FAILED -> Icons.Rounded.ErrorOutline
                        else -> Icons.Rounded.Circle
                    },
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(10.dp),
            )
        }
        Text(
            text = text,
            style = MCode.typography.caption,
            color = tint,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}
