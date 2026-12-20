package com.movn.mcode.feature.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
                val textScale = (titleLineHeight / V1MoreLayout.TITLE_LINE_HEIGHT).coerceAtLeast(1f)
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
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = V1MoreLayout.HEADER_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MoreHeaderIconButton(
            icon = Icons.Rounded.Menu,
            contentDescription = stringResource(R.string.v1_menu),
            onClick = onOpenDrawer,
        )
        MoreSearchPill(
            onClick = onOpenSearch,
            modifier = Modifier.weight(1f),
        )
        if (onVoiceInput != null) {
            MoreHeaderIconButton(
                icon = Icons.Rounded.Mic,
                contentDescription = stringResource(R.string.v1_more_voice_search),
                onClick = onVoiceInput,
            )
        }
        MoreHeaderIconButton(
            icon = Icons.Rounded.Settings,
            contentDescription = stringResource(R.string.v1_settings),
            onClick = onOpenSettings,
        )
    }
}

/** Minimal 48dp-touch header action; only the pressed state shows a soft circular surface. */
@Composable
private fun MoreHeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val containerColor by animateColorAsState(
        targetValue = if (pressed) colors.surfaceMuted else Color.Transparent,
        animationSpec = tween(durationMillis = MCode.motion.fastMillis),
        label = "moreHeaderButtonContainer",
    )
    Box(
        modifier =
            modifier
                .size(MCode.sizes.touchTarget)
                .clip(CircleShape)
                .background(containerColor)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = colors.textPrimary.copy(alpha = 0.08f)),
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** Compact search capsule matching the calm, borderless surface language of the More header. */
@Composable
private fun MoreSearchPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val containerColor by animateColorAsState(
        targetValue = if (pressed) colors.surfaceStrong else colors.surfaceMuted,
        animationSpec = tween(durationMillis = MCode.motion.fastMillis),
        label = "moreSearchContainer",
    )
    val shape = RoundedCornerShape(MCode.radii.full)
    Row(
        modifier =
            modifier
                .height(MCode.sizes.touchTarget)
                .clip(shape)
                .background(containerColor)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = colors.textPrimary.copy(alpha = 0.08f)),
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp),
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

@Composable
private fun MoreCardsGrid(
    cards: List<V1MoreCardState>,
    metrics: V1MoreGridMetrics,
    onClick: (V1MoreCardState) -> Unit,
    onLongClick: (V1MoreCardState) -> Unit,
    onLongClickLabel: (V1MoreCardState) -> String,
) {
    val rows = cards.chunked(V1MoreLayout.COLUMNS)
    val columnModifier =
        if (metrics.scrollable) {
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        } else {
            Modifier.fillMaxSize()
        }
    val arrangement =
        if (metrics.scrollable) {
            Arrangement.spacedBy(metrics.gap, Alignment.Top)
        } else {
            Arrangement.spacedBy(metrics.gap, Alignment.CenterVertically)
        }
    Column(
        modifier = columnModifier,
        verticalArrangement = arrangement,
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

@OptIn(ExperimentalFoundationApi::class)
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
    val categoryTint = destinationTint(card.destination)
    val enabled = card.enabled
    val status =
        card.summary?.takeIf { it.isNotBlank() }
            ?: if (!enabled) stringResource(R.string.v1_more_coming_later) else null
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec =
            spring(
                dampingRatio = MCode.motion.pressDampingRatio,
                stiffness = MCode.motion.pressStiffness,
            ),
        label = "moreCardPressScale",
    )
    val containerColor by animateColorAsState(
        targetValue =
            when {
                pressed -> colors.surfaceMuted
                !enabled -> colors.surfaceMuted
                else -> colors.surfaceRaised
            },
        animationSpec = tween(durationMillis = MCode.motion.fastMillis),
        label = "moreCardContainerColor",
    )
    val shape = RoundedCornerShape(MCode.radii.lg)
    val tileTint = if (enabled) categoryTint else colors.textTertiary
    val tileContainer =
        if (enabled) {
            tileTint.copy(alpha = if (colors.isDark) 0.18f else 0.11f)
        } else {
            colors.surfaceStrong
        }
    val borderColor = if (enabled) colors.cardBorder else colors.divider

    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .height(metrics.rowHeight)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                },
        shape = shape,
        color = containerColor,
        contentColor = colors.textPrimary,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 1.dp,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = ripple(color = colors.textPrimary.copy(alpha = 0.08f)),
                        role = Role.Button,
                        onLongClickLabel = onLongClickLabel,
                        onLongClick = onLongClick,
                        onClick = onClick,
                    ),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(
                            horizontal = metrics.cardPaddingHorizontal,
                            vertical = metrics.cardPaddingVertical,
                        ),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(metrics.iconTileSize)
                                .clip(RoundedCornerShape(V1MoreLayout.ICON_TILE_CORNER))
                                .background(tileContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = tileTint,
                            modifier = Modifier.size(metrics.iconSize),
                        )
                    }
                    if (card.pinned) {
                        Box(
                            modifier =
                                Modifier
                                    .size(V1MoreLayout.PIN_BADGE_SIZE)
                                    .clip(CircleShape)
                                    .background(if (enabled) colors.accentSoft else colors.surfaceStrong),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = stringResource(R.string.v1_more_pinned),
                                tint = if (enabled) colors.accent else colors.textTertiary,
                                modifier = Modifier.size(V1MoreLayout.PIN_ICON_SIZE),
                            )
                        }
                    }
                }
                // Content-driven grouping: icon tile, title and optional status stay together with
                // compact spacing; leftover height stays below the text instead of splitting the card.
                Spacer(Modifier.height(metrics.iconTitleGap))
                Text(
                    text = title,
                    style = MCode.typography.title3,
                    color = if (enabled) colors.textPrimary else colors.textSecondary,
                    maxLines = metrics.textMaxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (status != null) {
                    Spacer(Modifier.height(metrics.statusGap))
                    Text(
                        text = status,
                        style = MCode.typography.footnote,
                        color = if (enabled) colors.textSecondary else colors.textTertiary,
                        maxLines = metrics.statusMaxLines,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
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
