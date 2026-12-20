package com.movn.mcode.feature.shell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.theme.MCode

@Composable
internal fun V1MoreScreen(
    state: V1ShellState,
    actions: V1ShellActions,
    bottomInset: Dp,
    onOpenDrawer: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val pinLabel = stringResource(R.string.v1_more_pin)
    val unpinLabel = stringResource(R.string.v1_more_unpin)
    val orderedCards =
        remember(state.moreCards) { V1MoreLayout.orderCards(state.moreCards) }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = V1MoreLayout.HORIZONTAL_PADDING),
    ) {
        Spacer(Modifier.height(V1MoreLayout.HEADER_TOP_PADDING))
        MoreHeader(
            onOpenDrawer = onOpenDrawer,
            onOpenSearch = onOpenSearch,
            onOpenSettings = actions.onOpenSettings,
            onVoiceInput = actions.onOpenVoiceInput,
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(top = V1MoreLayout.GRID_GAP)) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                // Account for both the system font scale and the app's in-app UI font-size preference:
                // title3 is 17sp/24sp at the default size, so its rendered line height reveals the
                // effective text scale (e.g. 36dp line height => 1.5x text).
                val titleLineHeight = with(LocalDensity.current) { MCode.typography.title3.lineHeight.toDp() }
                val textScale = (titleLineHeight / 24.dp).coerceAtLeast(1f)
                val metrics =
                    remember(maxHeight, orderedCards.size, textScale) {
                        V1MoreLayout.metrics(
                            availableHeight = maxHeight,
                            cardCount = orderedCards.size,
                            fontScale = textScale,
                        )
                    }
                MoreCardsGrid(
                    cards = orderedCards,
                    metrics = metrics,
                    onClick = { card -> if (card.enabled) actions.onOpenMoreDestination(card.destination) },
                    onLongClick = { card ->
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        actions.onToggleMoreCardPinned(card.destination)
                    },
                    onLongClickLabel = { card -> if (card.pinned) unpinLabel else pinLabel },
                )
            }
        }
        // Reserve the floating bottom navigation's footprint (plus system insets already applied by the shell).
        Spacer(Modifier.height(bottomInset))
    }
}

@Composable
private fun MoreHeader(
    onOpenDrawer: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onVoiceInput: (() -> Unit)?,
) {
    val colors = MCode.colors
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = V1MoreLayout.HEADER_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MFloatingIconButton(
            icon = Icons.Rounded.Menu,
            contentDescription = stringResource(R.string.v1_menu),
            onClick = onOpenDrawer,
        )
        Surface(
            modifier =
                Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(MCode.radii.full))
                    .clickable(role = Role.Button, onClick = onOpenSearch),
            shape = RoundedCornerShape(MCode.radii.full),
            color = colors.surfaceMuted,
            contentColor = colors.textSecondary,
            border = BorderStroke(1.dp, colors.cardBorder),
        ) {
            Row(
                modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.v1_more_search),
                    style = MCode.typography.subhead,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (onVoiceInput != null) {
            MFloatingIconButton(
                icon = Icons.Rounded.Mic,
                contentDescription = stringResource(R.string.v1_more_voice_search),
                onClick = onVoiceInput,
            )
        }
        MFloatingIconButton(
            icon = Icons.Rounded.Settings,
            contentDescription = stringResource(R.string.v1_settings),
            onClick = onOpenSettings,
        )
    }
}

@Composable
private fun MoreCardsGrid(
    cards: List<V1MoreCardState>,
    metrics: V1MoreGridMetrics,
    onClick: (V1MoreCardState) -> Unit,
    onLongClick: (V1MoreCardState) -> Unit,
    onLongClickLabel: (V1MoreCardState) -> String,
) {
    val rows = cards.chunked(V1MoreLayout.COLUMNS)
    val scrollModifier = if (metrics.scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Column(
        modifier = Modifier.fillMaxSize().then(scrollModifier),
        verticalArrangement = Arrangement.spacedBy(metrics.gap, Alignment.CenterVertically),
    ) {
        rows.forEach { rowCards ->
            Row(
                modifier = Modifier.fillMaxWidth().height(metrics.rowHeight),
                horizontalArrangement = Arrangement.spacedBy(metrics.gap),
            ) {
                rowCards.forEach { card ->
                    MoreCard(
                        card = card,
                        metrics = metrics,
                        onClick = { onClick(card) },
                        onLongClick = { onLongClick(card) },
                        onLongClickLabel = onLongClickLabel(card),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowCards.size < V1MoreLayout.COLUMNS) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MoreCard(
    card: V1MoreCardState,
    metrics: V1MoreGridMetrics,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onLongClickLabel: String,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    val title = stringResource(card.destination.titleRes)
    val icon = destinationIcon(card.destination)
    val tint = destinationTint(card.destination)
    val status =
        card.summary?.takeIf { it.isNotBlank() }
            ?: if (!card.enabled) stringResource(R.string.v1_more_coming_later) else null
    val verticalPadding = if (metrics.compact) 8.dp else 12.dp
    val horizontalPadding = if (metrics.compact) 10.dp else 12.dp
    val iconSize = if (metrics.compact) 18.dp else 24.dp
    MCard(
        modifier = modifier.fillMaxWidth().height(metrics.rowHeight).alpha(if (card.enabled) 1f else 0.55f),
        onClick = onClick,
        onLongClick = onLongClick,
        onLongClickLabel = onLongClickLabel,
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = verticalPadding),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(iconSize),
                )
                Spacer(Modifier.weight(1f))
                if (card.pinned) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = stringResource(R.string.v1_more_pinned),
                        tint = colors.accent,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = title,
                style = MCode.typography.title3,
                color = colors.textPrimary,
                maxLines = metrics.textMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (status != null) {
                Spacer(Modifier.height(if (metrics.compact) 2.dp else 4.dp))
                Text(
                    text = status,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = metrics.textMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
        V1MoreDestination.GIT -> Icons.AutoMirrored.Rounded.CallSplit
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
