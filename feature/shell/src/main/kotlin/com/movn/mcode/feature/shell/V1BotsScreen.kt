package com.movn.mcode.feature.shell

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBotAvatar
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MDivider
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.theme.MCode

@Composable
internal fun V1BotsScreen(
    state: V1ShellState,
    actions: V1ShellActions,
    bottomInset: Dp,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    val bots = state.bots
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = MCode.spacing.screenHorizontal),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MFloatingIconButton(
                icon = Icons.Rounded.Menu,
                contentDescription = stringResource(R.string.v1_menu),
                onClick = onOpenDrawer,
            )
            Spacer(Modifier.weight(1f))
            if (actions.onCreateBot != null) {
                MFloatingIconButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.v1_bots_new),
                    onClick = actions.onCreateBot,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = stringResource(R.string.v1_bots_title),
                style = MCode.typography.title2,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (bots.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.v1_bots_count, bots.size),
                    style = MCode.typography.footnote,
                    color = colors.textTertiary,
                )
            }
        }
        if (bots.isEmpty()) {
            MEmptyState(
                icon = Icons.Rounded.SmartToy,
                title = stringResource(R.string.v1_bots_empty_title),
                body = state.previewNotice?.text ?: stringResource(R.string.v1_bots_empty_body),
                modifier = Modifier.weight(1f),
                actionLabel = if (actions.onCreateBot != null) stringResource(R.string.v1_bots_new) else null,
                onAction = actions.onCreateBot,
                actionIcon = if (actions.onCreateBot != null) Icons.Rounded.Add else null,
            )
        } else {
            val ordered = bots.sortedByDescending { it.pinned }
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "bots-card") {
                    MCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        Column {
                            ordered.forEachIndexed { index, bot ->
                                BotRow(
                                    bot = bot,
                                    onClick = { actions.onOpenBot(bot.id) },
                                    onSettings = { actions.onOpenBotSettings(bot.id) },
                                )
                                if (index != ordered.lastIndex) MDivider()
                            }
                            if (actions.onCreateBot != null) {
                                MDivider()
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable(role = Role.Button, onClick = actions.onCreateBot)
                                            .padding(vertical = 16.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.v1_bots_new), style = MCode.typography.subhead, color = colors.accent)
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(bottomInset))
    }
}

@Composable
private fun BotRow(
    bot: V1BotSummary,
    onClick: () -> Unit,
    onSettings: () -> Unit,
) {
    val colors = MCode.colors
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MBotAvatar(
            icon = botAvatarIcon(bot.avatarIconKey),
            contentDescription = stringResource(R.string.v1_cd_bot_avatar),
            containerColor = botAvatarColor(bot.avatarColorKey),
            contentColor = botAvatarTint(bot.avatarColorKey),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (bot.pinned) {
                    Icon(
                        Icons.Rounded.PushPin,
                        contentDescription = stringResource(R.string.v1_drawer_pinned),
                        tint = colors.textTertiary,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = bot.name,
                    style = MCode.typography.title3,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = bot.subtitle,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (!bot.statusLabel.isNullOrBlank()) {
                Text(
                    text = bot.statusLabel,
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (bot.statusLabel == null) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.v1_settings),
                tint = colors.textTertiary,
                modifier = Modifier.size(20.dp).clickable(role = Role.Button, onClick = onSettings),
            )
            Spacer(Modifier.width(6.dp))
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(20.dp),
        )
    }
}

private fun botAvatarIcon(key: String): ImageVector =
    when (key.lowercase()) {
        "shield", "review" -> Icons.Rounded.Shield
        "book", "research" -> Icons.Rounded.Book
        "layers", "ops" -> Icons.Rounded.Layers
        "terminal" -> Icons.Rounded.Terminal
        "search" -> Icons.Rounded.Search
        "edit" -> Icons.Rounded.Edit
        else -> Icons.Rounded.Code
    }

@Composable
private fun botAvatarColor(key: String): Color {
    val colors = MCode.colors
    val alpha = if (colors.isDark) 0.20f else 0.14f
    return when (key.lowercase()) {
        "green" -> colors.success.copy(alpha = alpha)
        "amber" -> colors.warning.copy(alpha = alpha)
        "purple" -> colors.categorySubscription.copy(alpha = alpha)
        "teal" -> colors.categoryMcp.copy(alpha = alpha)
        "orange" -> colors.categoryGit.copy(alpha = alpha)
        else -> colors.accent.copy(alpha = alpha)
    }
}

@Composable
private fun botAvatarTint(key: String): Color {
    val colors = MCode.colors
    return when (key.lowercase()) {
        "green" -> colors.success
        "amber" -> colors.warning
        "purple" -> colors.categorySubscription
        "teal" -> colors.categoryMcp
        "orange" -> colors.categoryGit
        else -> colors.accent
    }
}
