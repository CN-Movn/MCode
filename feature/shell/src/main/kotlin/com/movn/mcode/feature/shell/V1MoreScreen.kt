package com.movn.mcode.feature.shell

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MSearchCapsule
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.component.MDivider

@Composable
internal fun V1MoreScreen(
    state: V1ShellState,
    actions: V1ShellActions,
    bottomInset: Dp,
    onOpenDrawer: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    val haptics = LocalHapticFeedback.current
    val pinLabel = stringResource(R.string.v1_more_pin)
    val unpinLabel = stringResource(R.string.v1_more_unpin)
    val orderedCards =
        remember(state.moreCards) {
            state.moreCards.withIndex()
                .sortedWith(compareByDescending<IndexedValue<V1MoreCardState>> { it.value.pinned }.thenBy { it.index })
                .map { it.value }
        }
    val hasPinned = orderedCards.any { it.pinned }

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
            Text(
                text = if (hasPinned) stringResource(R.string.v1_more_pinned) else stringResource(R.string.v1_more_hint),
                style = MCode.typography.footnote,
                color = colors.textTertiary,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            MFloatingIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = stringResource(R.string.v1_settings),
                onClick = actions.onOpenSettings,
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 76.dp),
                horizontalArrangement = Arrangement.spacedBy(MCode.spacing.cardGap),
                verticalArrangement = Arrangement.spacedBy(MCode.spacing.cardGap),
            ) {
                items(orderedCards, key = { it.destination.name }) { card ->
                    MoreCard(
                        card = card,
                        onClick = { if (card.enabled) actions.onOpenMoreDestination(card.destination) },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            actions.onToggleMoreCardPinned(card.destination)
                        },
                        onLongClickLabel = if (card.pinned) unpinLabel else pinLabel,
                    )
                }
            }
            MSearchCapsule(
                placeholder = stringResource(R.string.v1_more_search),
                onClick = onOpenSearch,
                onMicClick = actions.onOpenVoiceInput,
                micContentDescription = stringResource(R.string.v1_more_voice_search),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
            )
        }
        Spacer(Modifier.height(bottomInset))
    }
}

@Composable
private fun MoreCard(
    card: V1MoreCardState,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onLongClickLabel: String,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    val title = stringResource(card.destination.titleRes)
    val icon = destinationIcon(card.destination)
    val tint = destinationTint(card.destination)
    MCard(
        modifier = modifier.fillMaxWidth().height(124.dp).alpha(if (card.enabled) 1f else 0.55f),
        onClick = onClick,
        onLongClick = onLongClick,
        onLongClickLabel = onLongClickLabel,
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MCode.typography.title3,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (card.pinned) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = stringResource(R.string.v1_more_pinned),
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            val summary = card.summary?.takeIf { it.isNotBlank() } ?: if (!card.enabled) stringResource(R.string.v1_more_coming_later) else null
            if (summary != null) {
                Text(
                    text = summary,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

private fun destinationIcon(destination: V1MoreDestination): ImageVector =
    when (destination) {
        V1MoreDestination.PROJECTS -> Icons.Rounded.Folder
        V1MoreDestination.FILES -> Icons.Rounded.FolderOpen
        V1MoreDestination.SUBSCRIPTIONS -> Icons.Rounded.BarChart
        V1MoreDestination.AGENTS -> Icons.Rounded.SmartToy
        V1MoreDestination.TERMINAL -> Icons.Rounded.Terminal
        V1MoreDestination.GIT -> Icons.Rounded.CallSplit
        V1MoreDestination.SCHEDULES -> Icons.Rounded.Schedule
        V1MoreDestination.MCP -> Icons.Rounded.Extension
        V1MoreDestination.ENVIRONMENT -> Icons.Rounded.Dns
        V1MoreDestination.SETTINGS -> Icons.Rounded.Settings
    }

@Composable
private fun destinationTint(destination: V1MoreDestination): Color {
    val colors = MCode.colors
    return when (destination) {
        V1MoreDestination.PROJECTS, V1MoreDestination.ENVIRONMENT -> colors.categoryProject
        V1MoreDestination.FILES -> colors.categoryFiles
        V1MoreDestination.SUBSCRIPTIONS -> colors.categorySubscription
        V1MoreDestination.AGENTS, V1MoreDestination.TERMINAL, V1MoreDestination.SETTINGS -> colors.categoryTerminal
        V1MoreDestination.GIT -> colors.categoryGit
        V1MoreDestination.SCHEDULES -> colors.categoryScheduled
        V1MoreDestination.MCP -> colors.categoryMcp
    }
}
