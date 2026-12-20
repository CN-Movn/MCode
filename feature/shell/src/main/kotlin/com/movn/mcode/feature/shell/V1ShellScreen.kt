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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.movn.mcode.core.designsystem.component.MSearchInput
import com.movn.mcode.core.designsystem.theme.MCode
import kotlinx.coroutines.delay

internal const val TAB_HOME = 0
internal const val TAB_BOTS = 1
internal const val TAB_MORE = 2

/** MCode UI 2.0 root shell: bottom navigation, global sidebar, search overlay and tabs. */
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
    val bottomInset: Dp = if (imeVisible) 8.dp else V1MoreLayout.BOTTOM_NAV_CLEARANCE

    // Sidebar state survives closing the drawer and tab switches in this process; every change is
    // also reported through V1ShellActions so the root can persist it. Initial values come from the
    // root-owned state fields when it wires persistence.
    var sidebarFilterPath by rememberSaveable { mutableStateOf(state.selectedProjectFilter) }
    var sidebarSortModeName by rememberSaveable { mutableStateOf(state.sidebarSortMode.key) }
    var sidebarManualOrder by rememberSaveable { mutableStateOf(ArrayList(state.sidebarManualOrder)) }
    val sidebarSortMode = V1SidebarSortMode.fromKey(sidebarSortModeName)

    val navItems =
        listOf(
            MBottomNavItem("home", stringResource(R.string.v1_tab_home), Icons.Rounded.Home),
            MBottomNavItem("bots", stringResource(R.string.v1_tab_bots), Icons.Rounded.SmartToy),
            MBottomNavItem("more", stringResource(R.string.v1_tab_more), Icons.Rounded.GridView),
        )

    // External destinations (e.g. Chat's menu button) can ask the shell to reveal the global sidebar
    // once per request; remember the consumed token so returning from another screen does not reopen it.
    var handledDrawerRequest by rememberSaveable { mutableIntStateOf(openDrawerRequest) }
    LaunchedEffect(openDrawerRequest) {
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
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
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
                        selectedProjectFilterPath = sidebarFilterPath,
                        onSelectProjectFilter = { path ->
                            sidebarFilterPath = path
                            actions.onSelectProjectFilter(path)
                        },
                        sortMode = sidebarSortMode,
                        onSelectSortMode = { mode ->
                            sidebarSortModeName = mode.key
                            if (mode == V1SidebarSortMode.MANUAL && sidebarManualOrder.isEmpty()) {
                                val seeded = V1SidebarModel.initialManualOrder(state.recentChats)
                                if (seeded.isNotEmpty()) {
                                    sidebarManualOrder = ArrayList(seeded)
                                    actions.onChangeSidebarManualOrder(seeded)
                                }
                            }
                            actions.onSelectSidebarSortMode(mode)
                        },
                        manualOrder = sidebarManualOrder,
                        onChangeManualOrder = { order ->
                            sidebarManualOrder = ArrayList(order)
                            actions.onChangeSidebarManualOrder(order)
                        },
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
private fun V1SearchOverlay(
    query: String,
    onQueryChange: (String) -> Unit,
    state: V1ShellState,
    actions: V1ShellActions,
    onClose: () -> Unit,
) {
    val colors = MCode.colors
    BackHandler { onClose() }
    val trimmed = query.trim()
    val latestSearchCallback = rememberUpdatedState(actions.onSearchMessages)
    val messageSearchWired = actions.onSearchMessages != null
    LaunchedEffect(trimmed) {
        val callback = latestSearchCallback.value ?: return@LaunchedEffect
        if (trimmed.isEmpty()) {
            callback("")
            return@LaunchedEffect
        }
        delay(250L)
        callback(trimmed)
    }
    DisposableEffect(messageSearchWired) {
        onDispose {
            if (messageSearchWired) latestSearchCallback.value?.invoke("")
        }
    }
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
            remember(state.recentChats, state.home.projectOptions, trimmed) {
                V1SidebarModel.filterChatsByQuery(state.recentChats, trimmed, state.home.projectOptions)
            }
        val messageState = state.messageSearch
        val messageQueryCurrent = messageState.query == trimmed
        val messageHits = if (messageQueryCurrent) messageState.hits else emptyList()
        val messageSearchPending = messageSearchWired && (!messageQueryCurrent || messageState.searching)
        val matchingBots =
            remember(state.bots, trimmed) {
                state.bots.filter { bot ->
                    bot.name.contains(trimmed, ignoreCase = true) ||
                        bot.subtitle.contains(trimmed, ignoreCase = true)
                }
            }
        val toolTitles =
            state.moreCards.map { card -> card to stringResource(card.destination.titleRes) }.toMap()
        val matchingTools =
            state.moreCards.filter { card ->
                val title = toolTitles[card]
                title?.contains(trimmed, ignoreCase = true) == true ||
                    card.summary?.contains(trimmed, ignoreCase = true) == true
            }
        if (
            matchingChats.isEmpty() &&
            messageHits.isEmpty() &&
            !messageSearchPending &&
            matchingBots.isEmpty() &&
            matchingTools.isEmpty()
        ) {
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
                    val subtitle =
                        listOfNotNull(chat.subtitle?.takeIf { it.isNotBlank() }, chat.timeLabel.takeIf { it.isNotBlank() })
                            .distinct()
                            .joinToString(" · ")
                            .ifBlank { null }
                    SearchResultRow(
                        icon = Icons.Rounded.Home,
                        title = chat.title,
                        subtitle = subtitle,
                        onClick = {
                            onClose()
                            actions.onOpenRecentChat(chat)
                        },
                    )
                }
            }
            if (messageHits.isNotEmpty() || messageSearchPending) {
                item(key = "messages-header") { SearchSectionLabel(stringResource(R.string.v1_search_section_messages)) }
                if (messageSearchPending) {
                    item(key = "messages-searching") {
                        Text(
                            text = stringResource(R.string.v1_search_messages_searching),
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
                itemsIndexed(
                    items = messageHits,
                    key = { index, hit -> "message:$index:${hit.runtimeId}:${hit.sessionId}" },
                ) { _, hit ->
                    val targetChat =
                        state.recentChats.firstOrNull { chat ->
                            chat.id == hit.sessionId && (hit.runtimeId == null || chat.runtimeId == hit.runtimeId)
                        } ?: state.recentChats.firstOrNull { it.id == hit.sessionId }
                    val openOverride = actions.onOpenMessageSearchHit
                    val onClick: (() -> Unit)? =
                        when {
                            openOverride != null -> {
                                {
                                    onClose()
                                    openOverride(hit)
                                }
                            }
                            targetChat != null -> {
                                {
                                    onClose()
                                    actions.onOpenRecentChat(targetChat)
                                }
                            }
                            else -> null
                        }
                    if (onClick != null) {
                        val title = hit.title.ifBlank { targetChat?.title ?: hit.sessionId }
                        val subtitle =
                            hit.snippet?.takeIf { it.isNotBlank() }
                                ?: when {
                                    hit.matchCount > 0 -> stringResource(R.string.v1_search_message_match_count, hit.matchCount)
                                    else -> targetChat?.subtitle
                                }
                        SearchResultRow(
                            icon = Icons.Rounded.ChatBubble,
                            title = title,
                            subtitle = subtitle,
                            subtitleMaxLines = 2,
                            onClick = onClick,
                        )
                    }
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
                    val title = toolTitles[card].orEmpty()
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
    subtitleMaxLines: Int = 1,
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
                Text(
                    text = subtitle,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
