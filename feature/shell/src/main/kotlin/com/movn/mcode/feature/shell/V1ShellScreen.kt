package com.movn.mcode.feature.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.movn.mcode.core.designsystem.component.MBottomNav
import com.movn.mcode.core.designsystem.component.MBottomNavItem
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.component.MSearchInput
import com.movn.mcode.core.designsystem.theme.MCode

private const val TAB_HOME = 0
private const val TAB_BOTS = 1
private const val TAB_MORE = 2

/** MCode UI 2.0 root shell preview: bottom navigation, global sidebar, search overlay and tabs. */
@Composable
fun V1ShellScreen(
    state: V1ShellState,
    actions: V1ShellActions,
    modifier: Modifier = Modifier,
    openDrawerRequest: Int = 0,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(TAB_HOME) }
    var drawerOpen by rememberSaveable { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val bottomInset: Dp = if (imeVisible) 8.dp else 104.dp

    val navItems =
        listOf(
            MBottomNavItem("home", stringResource(R.string.v1_tab_home), Icons.Rounded.Home),
            MBottomNavItem("bots", stringResource(R.string.v1_tab_bots), Icons.Rounded.SmartToy),
            MBottomNavItem("more", stringResource(R.string.v1_tab_more), Icons.Rounded.GridView),
        )

    // External destinations (e.g. Chat's menu button) can ask the shell to reveal the global sidebar
    // once per request; remember the consumed token so returning from another screen does not reopen it.
    var handledDrawerRequest by rememberSaveable { mutableIntStateOf(openDrawerRequest) }
    androidx.compose.runtime.LaunchedEffect(openDrawerRequest) {
        if (openDrawerRequest > handledDrawerRequest) {
            handledDrawerRequest = openDrawerRequest
            drawerOpen = true
        }
    }

    fun openSearch() {
        drawerOpen = false
        searchOpen = true
    }

    BackHandler(enabled = drawerOpen) { drawerOpen = false }
    BackHandler(enabled = searchOpen) {
        searchOpen = false
        searchQuery = ""
    }

    Box(modifier = modifier.fillMaxSize().background(MCode.colors.canvas)) {
        if (searchOpen) {
            V1SearchOverlay(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                state = state,
                actions = actions,
                onClose = {
                    searchOpen = false
                    searchQuery = ""
                },
            )
        } else {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .imePadding(),
            ) {
                when (selectedTab) {
                    TAB_HOME ->
                        V1HomeScreen(
                            state = state,
                            actions = actions,
                            bottomInset = bottomInset,
                            onOpenDrawer = { drawerOpen = true },
                        )
                    TAB_BOTS ->
                        V1BotsScreen(
                            state = state,
                            actions = actions,
                            bottomInset = bottomInset,
                            onOpenDrawer = { drawerOpen = true },
                        )
                    else ->
                        V1MoreScreen(
                            state = state,
                            actions = actions,
                            bottomInset = bottomInset,
                            onOpenDrawer = { drawerOpen = true },
                            onOpenSearch = ::openSearch,
                        )
                }
            }

            AnimatedVisibility(
                visible = !imeVisible,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(120)),
                modifier = Modifier.align(Alignment.BottomCenter).zIndex(2f),
            ) {
                MBottomNav(
                    items = navItems,
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    modifier =
                        Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }

        // Sidebar overlay is drawn above tabs and bottom navigation. The surface uses the documented
        // high-opacity fallback (backdrop blur is evaluated separately with performance tests).
        AnimatedVisibility(
            visible = drawerOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140)),
            modifier = Modifier.fillMaxSize().zIndex(5f),
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(MCode.colors.scrim)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClickLabel = stringResource(R.string.v1_sheet_close),
                            ) { drawerOpen = false },
                )
                AnimatedVisibility(
                    visible = drawerOpen,
                    enter = slideInHorizontally(tween(300)) { -it },
                    exit = slideOutHorizontally(tween(240)) { -it },
                    modifier = Modifier.align(Alignment.CenterStart),
                ) {
                    V1Sidebar(
                        state = state,
                        selectedTab = selectedTab,
                        onSelectTab = {
                            selectedTab = it
                            drawerOpen = false
                        },
                        actions = actions,
                        onOpenSearch = ::openSearch,
                        onClose = { drawerOpen = false },
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
        )
    }
}

@Composable
private fun V1Sidebar(
    state: V1ShellState,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    actions: V1ShellActions,
    onOpenSearch: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    val interactions = remember { MutableInteractionSource() }
    Row(
        modifier = modifier.fillMaxHeight().fillMaxWidth(0.86f).widthIn(max = MCode.sizes.sidebarMaxWidth),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp))
                    .background(colors.surfaceRaised.copy(alpha = 0.992f))
                    .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Text(
                text = stringResource(R.string.v1_app_name),
                style = MCode.typography.title3,
                color = colors.textSecondary,
                modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 14.dp),
            )
            SidebarDestination(
                icon = Icons.Rounded.Home,
                label = stringResource(R.string.v1_tab_home),
                selected = selectedTab == TAB_HOME,
                onClick = { onSelectTab(TAB_HOME) },
            )
            SidebarDestination(
                icon = Icons.Rounded.SmartToy,
                label = stringResource(R.string.v1_tab_bots),
                selected = selectedTab == TAB_BOTS,
                onClick = { onSelectTab(TAB_BOTS) },
            )
            SidebarDestination(
                icon = Icons.Rounded.GridView,
                label = stringResource(R.string.v1_tab_more),
                selected = selectedTab == TAB_MORE,
                onClick = { onSelectTab(TAB_MORE) },
            )
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.v1_drawer_chats),
                    style = MCode.typography.title2,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.v1_drawer_recent),
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
            }
            val orderedChats =
                remember(state.recentChats) {
                    state.recentChats.sortedByDescending { it.pinned }
                }
            if (orderedChats.isEmpty()) {
                Text(
                    text = stringResource(R.string.v1_drawer_no_chats),
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                )
                Spacer(Modifier.weight(1f))
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(orderedChats, key = { "${it.runtimeId.orEmpty()}:${it.id}" }) { chat ->
                        SidebarChatRow(
                            chat = chat,
                            onClick = {
                                onClose()
                                actions.onOpenRecentChat(chat)
                            },
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MPrimaryButton(
                    text = stringResource(R.string.v1_drawer_new),
                    onClick = {
                        onClose()
                        actions.onNewChat()
                    },
                    leadingIcon = Icons.Rounded.Edit,
                    modifier = Modifier.weight(1f),
                )
                MFloatingIconButton(
                    icon = Icons.Rounded.Search,
                    contentDescription = stringResource(R.string.v1_drawer_open_search),
                    onClick = onOpenSearch,
                    size = 44.dp,
                )
                MFloatingIconButton(
                    icon = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.v1_drawer_open_settings),
                    onClick = {
                        onClose()
                        actions.onOpenSettings()
                    },
                    size = 44.dp,
                )
            }
        }
        // Casting a subtle shadow edge is intentionally left to the elevation of the rounded panel.
        Spacer(Modifier.width(1.dp))
    }
}

@Composable
private fun SidebarDestination(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (selected) colors.accentSoft else colors.surfaceRaised.copy(alpha = 0f))
                .clickable(role = Role.Tab, onClick = onClick)
                .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.accent else colors.textPrimary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MCode.typography.title3,
            color = if (selected) colors.accent else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SidebarChatRow(
    chat: V1RecentChat,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (chat.pinned) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = stringResource(R.string.v1_drawer_pinned),
                    tint = colors.textTertiary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = chat.title,
                style = MCode.typography.callout,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = chat.timeLabel,
                style = MCode.typography.caption,
                color = colors.textTertiary,
                maxLines = 1,
            )
        }
        if (!chat.subtitle.isNullOrBlank() || chat.statusLabel != null) {
            Row(modifier = Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!chat.subtitle.isNullOrBlank()) {
                    Text(
                        text = chat.subtitle,
                        style = MCode.typography.caption,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (chat.statusLabel != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = chat.statusLabel,
                        style = MCode.typography.caption,
                        color = colors.textTertiary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun V1SearchOverlay(
    query: String,
    onQueryChange: (String) -> Unit,
    state: V1ShellState,
    actions: V1ShellActions,
    onClose: () -> Unit,
) {
    val colors = MCode.colors
    BackHandler { onClose() }
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
    ) {
        MSearchInput(
            value = query,
            onValueChange = onQueryChange,
            placeholder = stringResource(R.string.v1_search_hint),
            onBack = onClose,
            backContentDescription = stringResource(R.string.v1_search_back),
            clearContentDescription = stringResource(R.string.v1_search_clear),
        )
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            MEmptyState(
                icon = Icons.Rounded.Search,
                title = stringResource(R.string.v1_search_empty_title),
                body = stringResource(R.string.v1_search_empty_body),
                modifier = Modifier.weight(1f),
            )
            return@Column
        }
        val matchingChats =
            state.recentChats.filter { chat ->
                chat.title.contains(trimmed, ignoreCase = true) ||
                    chat.subtitle?.contains(trimmed, ignoreCase = true) == true
            }
        val matchingBots =
            state.bots.filter { bot ->
                bot.name.contains(trimmed, ignoreCase = true) ||
                    bot.subtitle.contains(trimmed, ignoreCase = true)
            }
        val matchingTools =
            state.moreCards.filter { card ->
                val title = stringResource(card.destination.titleRes)
                title.contains(trimmed, ignoreCase = true) ||
                    card.summary?.contains(trimmed, ignoreCase = true) == true
            }
        if (matchingChats.isEmpty() && matchingBots.isEmpty() && matchingTools.isEmpty()) {
            MEmptyState(
                icon = Icons.Rounded.Search,
                title = stringResource(R.string.v1_search_no_results),
                body = "“$trimmed”",
                modifier = Modifier.weight(1f),
            )
            return@Column
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = MCode.spacing.lg, vertical = MCode.spacing.xs),
        ) {
            if (matchingChats.isNotEmpty()) {
                item(key = "chats-header") { SearchSectionLabel(stringResource(R.string.v1_search_section_chats)) }
                items(matchingChats, key = { "chat:${it.runtimeId}:${it.id}" }) { chat ->
                    SearchResultRow(
                        icon = Icons.Rounded.Home,
                        title = chat.title,
                        subtitle = chat.subtitle ?: chat.timeLabel,
                        onClick = {
                            onClose()
                            actions.onOpenRecentChat(chat)
                        },
                    )
                }
            }
            if (matchingBots.isNotEmpty()) {
                item(key = "bots-header") { SearchSectionLabel(stringResource(R.string.v1_search_section_bots)) }
                items(matchingBots, key = { "bot:${it.id}" }) { bot ->
                    SearchResultRow(
                        icon = Icons.Rounded.SmartToy,
                        title = bot.name,
                        subtitle = bot.subtitle,
                        onClick = {
                            onClose()
                            actions.onOpenBot(bot.id)
                        },
                    )
                }
            }
            if (matchingTools.isNotEmpty()) {
                item(key = "tools-header") { SearchSectionLabel(stringResource(R.string.v1_search_section_tools)) }
                items(matchingTools, key = { "tool:${it.destination.name}" }) { card ->
                    val title = stringResource(card.destination.titleRes)
                    SearchResultRow(
                        icon = Icons.Rounded.GridView,
                        title = title,
                        subtitle = card.summary,
                        enabled = card.enabled,
                        onClick = {
                            onClose()
                            actions.onOpenMoreDestination(card.destination)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchSectionLabel(text: String) {
    Text(
        text = text,
        style = MCode.typography.subhead,
        color = MCode.colors.textSecondary,
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
    )
}

@Composable
private fun SearchResultRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceStrong),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MCode.typography.bodyStrong, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MCode.typography.footnote, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
