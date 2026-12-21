package com.movn.mcode.feature.shell

import com.yugahashimoto.andcode.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBotAvatar
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.mPressScale

/**
 * Bots tab: one top-right "+" opens the only creation entry (Create Bot / Create group chat).
 * Existing Bot rows keep their open/settings behavior; multi-Bot groups are listed in their own
 * section above the Bots list. There is no duplicate create row or empty-state action button.
 */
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
    val ordered = remember(bots) { bots.sortedByDescending { it.pinned } }
    val groups = state.botGroups
    var plusMenuOpen by remember { mutableStateOf(false) }
    val hasCreateAction = actions.onCreateBot != null || actions.onCreateBotGroup != null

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
            if (hasCreateAction) {
                Box {
                    MFloatingIconButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.v1_bots_add_cd),
                        onClick = { plusMenuOpen = true },
                    )
                    DropdownMenu(
                        expanded = plusMenuOpen,
                        onDismissRequest = { plusMenuOpen = false },
                        containerColor = colors.surfaceRaised,
                    ) {
                        actions.onCreateBot?.let { createBot ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.v1_bots_menu_create_bot),
                                        style = MCode.typography.body,
                                        color = colors.textPrimary,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.SmartToy,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = {
                                    plusMenuOpen = false
                                    createBot()
                                },
                            )
                        }
                        actions.onCreateBotGroup?.let { createGroup ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.v1_bots_menu_create_group),
                                        style = MCode.typography.body,
                                        color = colors.textPrimary,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Groups,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = {
                                    plusMenuOpen = false
                                    createGroup()
                                },
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = stringResource(R.string.v1_bots_page_title),
                style = MCode.typography.title2,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
        }
        if (bots.isEmpty() && groups.isEmpty()) {
            MEmptyState(
                icon = Icons.Rounded.SmartToy,
                title = stringResource(R.string.v1_bots_empty_title_plus),
                body = stringResource(R.string.v1_bots_empty_body_plus),
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (groups.isNotEmpty()) {
                    item(key = "groups-header") {
                        Text(
                            text = stringResource(R.string.v1_bots_groups_section),
                            style = MCode.typography.subhead,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
                        )
                    }
                    items(groups, key = { "group-${it.id}" }, contentType = { "group" }) { group ->
                        Box(Modifier.animateItem()) {
                            BotGroupRow(
                                group = group,
                                onClick = { actions.onOpenBotGroup(group.id) },
                            )
                        }
                    }
                }
                if (bots.isNotEmpty()) {
                    item(key = "bots-header") {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = 4.dp,
                                        top = if (groups.isNotEmpty()) 14.dp else 0.dp,
                                        bottom = 2.dp,
                                    ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.v1_bots_title),
                                style = MCode.typography.subhead,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(R.string.v1_bots_count, bots.size),
                                style = MCode.typography.footnote,
                                color = colors.textTertiary,
                            )
                        }
                    }
                    items(ordered, key = { "bot-${it.id}" }, contentType = { "bot" }) { bot ->
                        Box(Modifier.animateItem()) {
                            BotRow(
                                bot = bot,
                                onClick = { actions.onOpenBot(bot.id) },
                                onSettings = { actions.onOpenBotSettings(bot.id) },
                            )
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
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressBackground by
        animateColorAsState(
            targetValue = if (pressed) colors.surfaceMuted else Color.Transparent,
            animationSpec = tween(MCode.motion.fastMillis),
            label = "botRowPressBackground",
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .mPressScale(interaction, pressedScale = 0.985f)
                .clip(RoundedCornerShape(12.dp))
                .background(pressBackground)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 4.dp, vertical = 10.dp),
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
                    style = MCode.typography.bodyStrong,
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
        Icon(
            imageVector = Icons.Rounded.MoreVert,
            contentDescription = stringResource(R.string.v1_settings),
            tint = colors.textSecondary,
            modifier = Modifier.size(48.dp).clickable(role = Role.Button, onClickLabel = bot.name, onClick = onSettings).padding(13.dp),
        )
    }
}

@Composable
private fun BotGroupRow(
    group: V1BotGroupSummary,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressBackground by
        animateColorAsState(
            targetValue = if (pressed) colors.surfaceMuted else Color.Transparent,
            animationSpec = tween(MCode.motion.fastMillis),
            label = "botGroupRowPressBackground",
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .mPressScale(interaction, pressedScale = 0.985f)
                .clip(RoundedCornerShape(12.dp))
                .background(pressBackground)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MBotAvatar(
            icon = Icons.Rounded.Groups,
            containerColor = colors.surfaceMuted,
            contentColor = colors.textPrimary,
            contentDescription = stringResource(R.string.v1_bots_group_avatar_cd),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (group.pinned) {
                    Icon(
                        Icons.Rounded.PushPin,
                        contentDescription = stringResource(R.string.v1_drawer_pinned),
                        tint = colors.textTertiary,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = group.name,
                    style = MCode.typography.bodyStrong,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val subtitle =
                group.subtitle.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.v1_bots_group_members, group.memberCount)
            Text(
                text = subtitle,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (!group.statusLabel.isNullOrBlank()) {
                Text(
                    text = group.statusLabel,
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(6.dp))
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
