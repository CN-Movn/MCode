package com.movn.mcode.feature.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.movn.mcode.core.designsystem.theme.MTransitions
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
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

/**
 * Layout and persistence constants for the persistent application shell.
 *
 * The shell composes exactly one tab (overview/list or its active chat slot) at a time so chat
 * back handlers never intercept input while another tab is visible. Each tab slot is wrapped in a
 * `SaveableStateProvider` keyed by one of these stable keys, so `rememberSaveable` state inside a
 * chat or list (composer drafts, scroll position, transient pickers) survives tab switches and
 * comes back unchanged. A chat slot's saved state is dropped once the chat closes back to its
 * overview/list, so the next chat start begins with a clean slot.
 */
internal object V1ShellLayout {
    /** Bottom clearance above the IME when the floating nav is hidden. */
    val IME_BOTTOM_INSET: Dp = 8.dp

    const val HOME_OVERVIEW_STATE_KEY = "shell:home:overview"
    const val HOME_CHAT_STATE_KEY = "shell:home:chat"
    const val BOTS_LIST_STATE_KEY = "shell:bots:list"
    const val BOTS_CHAT_STATE_KEY = "shell:bots:chat"
    const val MORE_STATE_KEY = "shell:more"

    /** Bottom clearance the active tab/chat slot must leave for the shell chrome. */
    fun bottomInset(
        imeVisible: Boolean,
        navClearance: Dp = V1MoreLayout.BOTTOM_NAV_CLEARANCE,
    ): Dp = if (imeVisible) IME_BOTTOM_INSET else navClearance

    /** The floating bottom navigation is hidden only while the IME covers it. */
    fun bottomNavVisible(imeVisible: Boolean): Boolean = !imeVisible
}

/**
 * MCode UI 2.0 root shell: persistent bottom navigation, global sidebar, search overlay and tabs.
 *
 * The selected tab is hoisted ([selectedTab]/[onSelectTab]) so the app root can switch tabs for
 * deep links, notifications and sidebar actions while the shell keeps its own sidebar/search state.
 * Home and Bots tabs accept optional chat slots ([homeChatContent]/[botsChatContent]): when
 * non-null the slot replaces the tab's overview/list with the live chat surface while the bottom
 * navigation stays visible. The slot receives the current bottom clearance (nav capsule height
 * normally, small inset while the IME is open and the nav is hidden) so the chat composer is not
 * covered by the floating navigation.
 */
@Composable
fun V1ShellScreen(
    state: V1ShellState,
    actions: V1ShellActions,
    modifier: Modifier = Modifier,
    selectedTab: V1ShellTab = V1ShellTab.HOME,
    onSelectTab: (V1ShellTab) -> Unit = {},
    openDrawerRequest: Int = 0,
    homeChatContent: (@Composable (Dp) -> Unit)? = null,
    botsChatContent: (@Composable (Dp) -> Unit)? = null,
) {
    var drawerOpen by rememberSaveable { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }
    val saveableStateHolder = rememberSaveableStateHolder()
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val imeVisible by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val drawer = remember { Animatable(if (drawerOpen) 1f else 0f) }
    var dragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableFloatStateOf(0f) }
    var releaseVelocity by remember { mutableFloatStateOf(0f) }
    var released by remember { mutableStateOf(false) }
    var gesture by remember { mutableIntStateOf(0) }
    val progress by remember {
        derivedStateOf { if (dragging || released) dragPosition else drawer.value.coerceIn(0f, 1f) }
    }
    val drawerVisible by remember { derivedStateOf { drawerOpen || dragging || progress > 0f } }
    LaunchedEffect(drawerOpen, dragging, gesture) {
        if (dragging) return@LaunchedEffect
        val velocity = if (released) releaseVelocity else drawer.velocity
        if (released) {
            drawer.snapTo(dragPosition)
            released = false
        }
        val target = if (drawerOpen) 1f else 0f
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) {
            drawer.snapTo(target)
        } else {
            drawer.animateTo(target, MTransitions.drawer, initialVelocity = velocity)
        }
    }
    val bottomInset: Dp = V1ShellLayout.bottomInset(imeVisible)
    val bottomNavVisible = V1ShellLayout.bottomNavVisible(imeVisible)

    // Sidebar state survives closing the drawer and tab switches in this process; every change is
    // also reported through V1ShellActions so the root can persist it. Initial values come from the
    // root-owned state fields when it wires persistence.
    var sidebarFilterPath by rememberSaveable { mutableStateOf(state.selectedProjectFilter) }
    var sidebarSortModeName by rememberSaveable { mutableStateOf(state.sidebarSortMode.key) }
    var sidebarManualOrder by rememberSaveable { mutableStateOf(ArrayList(state.sidebarManualOrder)) }
    val sidebarSortMode = V1SidebarSortMode.fromKey(sidebarSortModeName)

    val navItems =
        listOf(
            MBottomNavItem(V1ShellTab.HOME.key, stringResource(R.string.v1_tab_home), Icons.Rounded.Home),
            MBottomNavItem(V1ShellTab.BOTS.key, stringResource(R.string.v1_tab_bots), Icons.Rounded.SmartToy),
            MBottomNavItem(V1ShellTab.MORE.key, stringResource(R.string.v1_tab_more), Icons.Rounded.GridView),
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

    // Let vertical scrolling and nested horizontal filters claim their gestures first.
    val drawerGesture = Modifier.pointerInput(direction, searchOpen) {
        if (searchOpen) return@pointerInput
        val edge = 44.dp.toPx()
        val fling = 540.dp.toPx()
        try {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val fromStart = if (direction > 0) down.position.x else size.width - down.position.x
                if (!drawerVisible && fromStart > edge) return@awaitEachGesture
                val track = VelocityTracker()
                track.addPosition(down.uptimeMillis, down.position)
                var over = 0f
                val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, delta ->
                    if (drawerVisible || direction * delta > 0f) {
                        change.consume()
                        over = delta
                    }
                } ?: return@awaitEachGesture
                val width = (size.width * MCode.sizes.sidebarMaxFraction).coerceAtLeast(1f)
                track.addPosition(start.uptimeMillis, start.position)
                dragPosition = (progress + over * direction / width).coerceIn(0f, 1f)
                dragging = true
                val completed = horizontalDrag(start.id) { change ->
                    track.addPosition(change.uptimeMillis, change.position)
                    dragPosition = (dragPosition + change.positionChange().x * direction / width).coerceIn(0f, 1f)
                    change.consume()
                }
                val speed = if (completed) track.calculateVelocity().x * direction else 0f
                releaseVelocity = (speed / width).coerceIn(-5f, 5f)
                if (completed) drawerOpen = drawerTarget(dragPosition, speed, fling)
                released = true
                gesture++
                dragging = false
            }
        } finally {
            if (dragging) {
                released = true
                releaseVelocity = 0f
                gesture++
                dragging = false
            }
        }
    }
    Box(modifier = modifier.fillMaxSize().background(MCode.colors.canvas).then(drawerGesture)) {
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
                        // Reserve max(nav + capsule, IME + gap) through the entire IME animation.
                        .windowInsetsPadding(
                            WindowInsets.navigationBars.add(
                                WindowInsets(bottom = V1ShellLayout.bottomInset(false) - bottomInset),
                            ).union(ime),
                        ),
            ) {
                // A single live slot prevents outgoing chat handlers and focus from persisting.
                val tab = selectedTab
                val offset = remember { Animatable(0f) }
                var previous by remember { mutableStateOf(tab) }
                LaunchedEffect(tab) {
                    if (previous != tab) {
                        val sign = if (tab.ordinal > previous.ordinal) 1f else -1f
                        previous = tab
                        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) {
                            offset.snapTo(0f)
                            return@LaunchedEffect
                        }
                        offset.snapTo((offset.value + sign).coerceIn(-1f, 1f))
                        offset.animateTo(0f, MTransitions.tab)
                    }
                }
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        translationX = direction * size.width * MTransitions.tabTravel * offset.value
                        alpha = 1f - (1f - MTransitions.tabMinAlpha) * kotlin.math.abs(offset.value)
                    },
                ) {
                    when (tab) {
                        V1ShellTab.HOME ->
                            if (homeChatContent != null) {
                                saveableStateHolder.SaveableStateProvider(V1ShellLayout.HOME_CHAT_STATE_KEY) {
                                    homeChatContent(bottomInset)
                                }
                            } else {
                                saveableStateHolder.SaveableStateProvider(V1ShellLayout.HOME_OVERVIEW_STATE_KEY) {
                                    V1HomeScreen(
                                        state = state,
                                        actions = actions,
                                        bottomInset = bottomInset,
                                        onOpenDrawer = { drawerOpen = true },
                                    )
                                }
                            }
                        V1ShellTab.BOTS ->
                            if (botsChatContent != null) {
                                saveableStateHolder.SaveableStateProvider(V1ShellLayout.BOTS_CHAT_STATE_KEY) {
                                    botsChatContent(bottomInset)
                                }
                            } else {
                                saveableStateHolder.SaveableStateProvider(V1ShellLayout.BOTS_LIST_STATE_KEY) {
                                    V1BotsScreen(
                                        state = state,
                                        actions = actions,
                                        bottomInset = bottomInset,
                                        onOpenDrawer = { drawerOpen = true },
                                    )
                                }
                            }
                        V1ShellTab.MORE ->
                            saveableStateHolder.SaveableStateProvider(V1ShellLayout.MORE_STATE_KEY) {
                                V1MoreScreen(
                                    state = state,
                                    actions = actions,
                                    bottomInset = bottomInset,
                                    onOpenDrawer = { drawerOpen = true },
                                    onOpenSearch = ::openSearch,
                                )
                            }
                    }
                }
            }

            AnimatedVisibility(
                visible = bottomNavVisible,
                enter =
                    fadeIn(tween(MCode.motion.fastMillis)) +
                        slideInVertically(
                            animationSpec = tween(MCode.motion.standardMillis, easing = FastOutSlowInEasing),
                        ) { height -> height / 3 },
                exit =
                    fadeOut(tween(MCode.motion.fastMillis)) +
                        slideOutVertically(
                            animationSpec = tween(MCode.motion.fastMillis, easing = FastOutSlowInEasing),
                        ) { height -> height / 3 },
                modifier = Modifier.align(Alignment.BottomCenter).zIndex(2f),
            ) {
                MBottomNav(
                    items = navItems,
                    selectedIndex = selectedTab.ordinal,
                    onSelect = { index ->
                        onSelectTab(V1ShellTab.entries.getOrElse(index) { V1ShellTab.HOME })
                    },
                    modifier =
                        Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }

        // Sidebar overlay is drawn above tabs and bottom navigation. The surface uses the documented
        // high-opacity fallback (backdrop blur is evaluated separately with performance tests).
        if (drawerVisible) {
            Box(Modifier.fillMaxSize().zIndex(5f)) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = progress }
                            .background(MCode.colors.scrim)
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null,
                                onClickLabel = stringResource(R.string.v1_sheet_close),
                            ) { drawerOpen = false },
                )
                Box(
                    Modifier.align(Alignment.CenterStart).graphicsLayer {
                        translationX = direction * (progress - 1f) * size.width
                    },
                ) {
                    V1Sidebar(
                        state = state,
                        selectedTab = selectedTab,
                        onSelectTab = { tab ->
                            onSelectTab(tab)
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

    // Chat slot content registers its own BackHandler (back to the tab's overview/list). Register
    // the shell-level handlers after the tab content so the drawer/search overlay consumes back
    // first while it is open, and the active chat only receives back once the overlay is closed.
    BackHandler(enabled = searchOpen) {
        searchOpen = false
        searchQuery = ""
    }
    BackHandler(enabled = !searchOpen && drawerOpen) { drawerOpen = false }

    // Drop a closed chat slot's saved state so the next chat starts clean (tab switches keep it).
    val homeChatOpen = homeChatContent != null
    val botsChatOpen = botsChatContent != null
    LaunchedEffect(selectedTab, homeChatOpen, botsChatOpen) {
        if (selectedTab == V1ShellTab.HOME && !homeChatOpen) {
            saveableStateHolder.removeState(V1ShellLayout.HOME_CHAT_STATE_KEY)
        }
        if (selectedTab == V1ShellTab.BOTS && !botsChatOpen) {
            saveableStateHolder.removeState(V1ShellLayout.BOTS_CHAT_STATE_KEY)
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
                    v1SearchMatches(listOfNotNull(bot.name, bot.subtitle).joinToString(" "), trimmed)
                }
            }
        val matchingBotGroups =
            remember(state.botGroups, trimmed) {
                state.botGroups.filter { group ->
                    v1SearchMatches(listOfNotNull(group.name, group.subtitle, "群聊 group chat").joinToString(" "), trimmed)
                }
            }
        val toolTitles =
            state.moreCards.map { card -> card to stringResource(card.destination.titleRes) }.toMap()
        val matchingTools =
            state.moreCards.filter { card ->
                val haystack =
                    listOfNotNull(toolTitles[card], card.summary, card.searchKeywords).joinToString(" ")
                v1SearchMatches(haystack, trimmed)
            }
        val matchingMoreEntries =
            remember(state.searchEntries, trimmed) {
                state.searchEntries.filter { entry ->
                    entry.category == V1SearchEntryCategory.MORE &&
                        v1SearchMatches(listOfNotNull(entry.title, entry.subtitle, entry.keywords).joinToString(" "), trimmed)
                }
            }
        val matchingSettingsEntries =
            remember(state.searchEntries, trimmed) {
                state.searchEntries.filter { entry ->
                    entry.category == V1SearchEntryCategory.SETTINGS &&
                        v1SearchMatches(listOfNotNull(entry.title, entry.subtitle, entry.keywords).joinToString(" "), trimmed)
                }
            }
        if (
            matchingChats.isEmpty() &&
            messageHits.isEmpty() &&
            !messageSearchPending &&
            matchingBots.isEmpty() &&
            matchingBotGroups.isEmpty() &&
            matchingTools.isEmpty() &&
            matchingMoreEntries.isEmpty() &&
            matchingSettingsEntries.isEmpty()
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
            if (matchingBots.isNotEmpty() || matchingBotGroups.isNotEmpty()) {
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
                items(matchingBotGroups, key = { "bot-group:${it.id}" }) { group ->
                    SearchResultRow(
                        icon = Icons.Rounded.SmartToy,
                        title = group.name,
                        subtitle =
                            if (group.memberCount > 0) {
                                listOfNotNull(group.subtitle.takeIf { it.isNotBlank() }, "${group.memberCount} 个 Bot").joinToString(" · ")
                            } else {
                                group.subtitle
                            },
                        onClick = {
                            onClose()
                            actions.onOpenBotGroup(group.id)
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
            if (matchingMoreEntries.isNotEmpty()) {
                item(key = "more-entries-header") {
                    SearchSectionLabel(stringResource(R.string.v1_search_section_more))
                }
                items(matchingMoreEntries, key = { "more-entry:${it.id}" }) { entry ->
                    SearchResultRow(
                        icon = Icons.Rounded.GridView,
                        title = entry.title,
                        subtitle = entry.subtitle,
                        onClick = {
                            onClose()
                            actions.onOpenSearchEntry?.invoke(entry)
                        },
                    )
                }
            }
            if (matchingSettingsEntries.isNotEmpty()) {
                item(key = "settings-entries-header") {
                    SearchSectionLabel(stringResource(R.string.v1_search_section_settings))
                }
                items(matchingSettingsEntries, key = { "settings-entry:${it.id}" }) { entry ->
                    SearchResultRow(
                        icon = Icons.Rounded.Settings,
                        title = entry.title,
                        subtitle = entry.subtitle,
                        onClick = {
                            onClose()
                            actions.onOpenSearchEntry?.invoke(entry)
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

internal fun drawerTarget(progress: Float, velocity: Float, flingThreshold: Float): Boolean =
    when {
        velocity >= flingThreshold -> true
        velocity <= -flingThreshold -> false
        else -> progress >= 0.5f
    }
