package com.movn.mcode.feature.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.mPressScale

/** Callbacks exposed to each sidebar chat row's overflow menu. */
private data class SidebarChatMenuActions(
    val isPinned: Boolean,
    val onTogglePinned: () -> Unit,
    val onMoveUp: (() -> Unit)?,
    val onMoveDown: (() -> Unit)?,
    val onRename: () -> Unit,
    val onSelect: () -> Unit,
    val onArchive: () -> Unit,
    val onDelete: () -> Unit,
)

/** Callbacks for dragging a row by its manual-order handle; drag amount is vertical pixels. */
private data class SidebarRowDragHandle(
    val onStart: () -> Unit,
    val onDrag: (Float) -> Unit,
    val onEnd: () -> Unit,
    val onCancel: () -> Unit,
)

private data class SidebarRowBounds(
    val top: Float,
    val height: Float,
)

private data class SidebarDragSnapshot(
    val order: List<String>,
    val bounds: Map<String, SidebarRowBounds>,
    val originIndex: Int,
)

private data class SidebarDropSettle(
    val sessionId: String,
    val initialOffsetY: Float,
)

/**
 * Global sidebar for MCode UI 2.0: tab destinations, project filter chips, sortable chat list
 * with pinned section, row action menu / multi-selection, manual drag reordering with accessible
 * move up/down fallback, message/chat search entry and footer destinations.
 */
@Composable
internal fun V1Sidebar(
    state: V1ShellState,
    selectedTab: V1ShellTab,
    onSelectTab: (V1ShellTab) -> Unit,
    actions: V1ShellActions,
    onOpenSearch: () -> Unit,
    onClose: () -> Unit,
    selectedProjectFilterPath: String?,
    onSelectProjectFilter: (String?) -> Unit,
    sortMode: V1SidebarSortMode,
    onSelectSortMode: (V1SidebarSortMode) -> Unit,
    manualOrder: List<String>,
    onChangeManualOrder: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    val haptics = LocalHapticFeedback.current
    val optionList = remember(state.home.projectOptions) { V1SidebarModel.filterOptions(state.home.projectOptions) }
    val activeFilter = selectedProjectFilterPath?.takeIf { path -> optionList.any { it.path == path } }
    val activeFilterOption = optionList.firstOrNull { it.path == activeFilter }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var deleteConfirmIds by remember { mutableStateOf(emptySet<String>()) }
    var renameTarget by remember { mutableStateOf<V1RecentChat?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val selectionMode = selectedIds.isNotEmpty()

    val sections =
        remember(state.recentChats, activeFilter, sortMode, manualOrder, optionList) {
            V1SidebarModel.sidebarSections(
                chats = state.recentChats,
                projectFilterPath = activeFilter,
                query = "",
                sortMode = sortMode,
                manualOrder = manualOrder,
                options = optionList,
            )
        }
    val allVisibleIds = remember(sections) { sections.all.map { it.id } }

    LaunchedEffect(activeFilter) { selectedIds = emptySet() }
    LaunchedEffect(allVisibleIds) {
        if (selectedIds.isNotEmpty()) {
            selectedIds = V1SidebarModel.retainVisibleSelection(selectedIds, sections.all)
        }
    }

    fun setPinned(ids: Set<String>, pin: Boolean) {
        if (ids.isEmpty()) return
        actions.onSetSessionPinned(ids, pin)
    }

    fun requestArchive(ids: Set<String>) {
        if (ids.isEmpty()) return
        selectedIds = selectedIds - ids
        actions.onArchiveSessions(ids)
    }

    fun requestDelete(ids: Set<String>) {
        if (ids.isEmpty()) return
        if (ids.size == 1) {
            selectedIds = selectedIds - ids
            actions.onDeleteSessions(ids)
        } else {
            deleteConfirmIds = ids
        }
    }

    fun moveInSection(sectionIds: List<String>, sessionId: String, direction: Int) {
        val updated = V1SidebarModel.moveSessionInManualOrder(manualOrder, sectionIds, sessionId, direction, allVisibleIds)
        if (updated != manualOrder) onChangeManualOrder(updated)
    }

    fun menuActionsFor(section: List<V1RecentChat>): (V1RecentChat) -> SidebarChatMenuActions {
        val sectionIds = section.map { it.id }
        return { chat ->
            val index = sectionIds.indexOf(chat.id)
            val movable = sortMode == V1SidebarSortMode.MANUAL && !selectionMode
            SidebarChatMenuActions(
                isPinned = chat.pinned,
                onTogglePinned = { setPinned(setOf(chat.id), !chat.pinned) },
                onMoveUp = if (movable && index > 0) ({ moveInSection(sectionIds, chat.id, -1) }) else null,
                onMoveDown = if (movable && index in 0 until sectionIds.lastIndex) ({ moveInSection(sectionIds, chat.id, 1) }) else null,
                onRename = {
                    renameTarget = chat
                    selectedIds = emptySet()
                },
                onSelect = { selectedIds = setOf(chat.id) },
                onArchive = { requestArchive(setOf(chat.id)) },
                onDelete = { requestDelete(setOf(chat.id)) },
            )
        }
    }

    fun toggleSelection(id: String) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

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
                    .padding(start = 16.dp, end = 14.dp, top = 10.dp, bottom = 12.dp),
        ) {
            Text(
                text = stringResource(R.string.v1_app_name),
                style = MCode.typography.title2,
                color = colors.textPrimary,
                modifier = Modifier.padding(start = 10.dp, top = 2.dp, bottom = 4.dp),
            )
            SidebarDestination(
                icon = Icons.Rounded.Home,
                label = stringResource(R.string.v1_tab_home),
                selected = selectedTab == V1ShellTab.HOME,
                onClick = { onSelectTab(V1ShellTab.HOME) },
            )
            SidebarDestination(
                icon = Icons.Rounded.SmartToy,
                label = stringResource(R.string.v1_tab_bots),
                selected = selectedTab == V1ShellTab.BOTS,
                onClick = { onSelectTab(V1ShellTab.BOTS) },
            )
            SidebarDestination(
                icon = Icons.Rounded.GridView,
                label = stringResource(R.string.v1_tab_more),
                selected = selectedTab == V1ShellTab.MORE,
                onClick = { onSelectTab(V1ShellTab.MORE) },
            )
            if (optionList.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                SidebarProjectFilterRow(
                    options = optionList,
                    selectedPath = activeFilter,
                    onSelect = { path ->
                        onSelectProjectFilter(path)
                        selectedIds = emptySet()
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.v1_drawer_chats),
                    style = MCode.typography.title3,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.v1_drawer_recent),
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                    maxLines = 1,
                )
                Box {
                    IconButton(
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = stringResource(R.string.v1_sidebar_sort),
                            tint = if (sortMode == V1SidebarSortMode.MANUAL) colors.accent else colors.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                        containerColor = colors.surfaceRaised,
                        shape = RoundedCornerShape(14.dp),
                        tonalElevation = 0.dp,
                        shadowElevation = 8.dp,
                    ) {
                        SidebarSortMenuItem(
                            label = stringResource(R.string.v1_sidebar_sort_recent),
                            selected = sortMode == V1SidebarSortMode.RECENT,
                        ) {
                            sortMenuExpanded = false
                            onSelectSortMode(V1SidebarSortMode.RECENT)
                        }
                        SidebarSortMenuItem(
                            label = stringResource(R.string.v1_sidebar_sort_manual),
                            selected = sortMode == V1SidebarSortMode.MANUAL,
                        ) {
                            sortMenuExpanded = false
                            onSelectSortMode(V1SidebarSortMode.MANUAL)
                        }
                    }
                }
            }
            if (selectionMode) {
                val allSelectedPinned = V1SidebarModel.allPinned(selectedIds, sections.all)
                SidebarSelectionBar(
                    selectedCount = selectedIds.size,
                    allSelectedPinned = allSelectedPinned,
                    onCancel = { selectedIds = emptySet() },
                    onRename =
                        selectedIds.singleOrNull()?.let { id ->
                            sections.all.firstOrNull { it.id == id }?.let { chat ->
                                {
                                    renameTarget = chat
                                    selectedIds = emptySet()
                                }
                            }
                        },
                    onTogglePin = {
                        setPinned(selectedIds, !allSelectedPinned)
                        selectedIds = emptySet()
                    },
                    onArchive = {
                        requestArchive(selectedIds)
                        selectedIds = emptySet()
                    },
                    onDelete = {
                        val ids = selectedIds
                        if (ids.size == 1) {
                            selectedIds = emptySet()
                            actions.onDeleteSessions(ids)
                        } else {
                            deleteConfirmIds = ids
                        }
                    },
                )
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    sections.all.isEmpty() -> {
                        Text(
                            text =
                                stringResource(
                                    if (state.recentChats.isEmpty()) R.string.v1_drawer_no_chats else R.string.v1_sidebar_no_chats_filter,
                                ),
                            style = MCode.typography.callout,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 16.dp),
                        )
                    }
                    else -> {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(top = 2.dp, bottom = 6.dp),
                        ) {
                            if (sections.pinned.isNotEmpty()) {
                                SidebarSectionLabel(
                                    icon = Icons.Rounded.PushPin,
                                    text = stringResource(R.string.v1_sidebar_pinned_section),
                                )
                                SidebarChatSection(
                                    sessions = sections.pinned,
                                    allVisibleIds = allVisibleIds,
                                    manualSortActive = sortMode == V1SidebarSortMode.MANUAL,
                                    selectionMode = selectionMode,
                                    selectedIds = selectedIds,
                                    manualOrder = manualOrder,
                                    onChangeManualOrder = onChangeManualOrder,
                                    menuActions = menuActionsFor(sections.pinned),
                                    onOpenSession = { chat ->
                                        onClose()
                                        actions.onOpenRecentChat(chat)
                                    },
                                    onToggleSelection = ::toggleSelection,
                                )
                            }
                            if (sections.pinned.isNotEmpty() && sections.unpinned.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                            }
                            if (sections.unpinned.isNotEmpty()) {
                                SidebarChatSection(
                                    sessions = sections.unpinned,
                                    allVisibleIds = allVisibleIds,
                                    manualSortActive = sortMode == V1SidebarSortMode.MANUAL,
                                    selectionMode = selectionMode,
                                    selectedIds = selectedIds,
                                    manualOrder = manualOrder,
                                    onChangeManualOrder = onChangeManualOrder,
                                    menuActions = menuActionsFor(sections.unpinned),
                                    onOpenSession = { chat ->
                                        onClose()
                                        actions.onOpenRecentChat(chat)
                                    },
                                    onToggleSelection = ::toggleSelection,
                                )
                            }
                        }
                    }
                }
            }
            Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                if (actions.onOpenArchive != null || actions.onOpenInbox != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        actions.onOpenArchive?.let { open ->
                            SidebarFooterLink(
                                icon = Icons.Rounded.Archive,
                                label = stringResource(R.string.v1_sidebar_archive),
                                onClick = {
                                    onClose()
                                    open()
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        actions.onOpenInbox?.let { open ->
                            SidebarFooterLink(
                                icon = Icons.Rounded.Inbox,
                                label = stringResource(R.string.v1_sidebar_inbox),
                                onClick = {
                                    onClose()
                                    open()
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MPrimaryButton(
                        text = stringResource(R.string.v1_drawer_new),
                        onClick = {
                            onClose()
                            val filter = activeFilterOption
                            if (filter != null && actions.onNewChatInProject != null) {
                                actions.onNewChatInProject(filter)
                            } else {
                                actions.onNewChat()
                            }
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
        }
    }

    renameTarget?.let { chat ->
        V1RenameChatDialog(
            chat = chat,
            onDismiss = { renameTarget = null },
            onSave = { title ->
                renameTarget = null
                actions.onRenameSession(chat.id, chat.runtimeId, title)
            },
        )
    }
    if (deleteConfirmIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { deleteConfirmIds = emptySet() },
            containerColor = colors.surfaceRaised,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(stringResource(R.string.v1_sidebar_delete_title)) },
            text = { Text(stringResource(R.string.v1_sidebar_delete_selected_body, deleteConfirmIds.size)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val ids = deleteConfirmIds
                        deleteConfirmIds = emptySet()
                        selectedIds = emptySet()
                        actions.onDeleteSessions(ids)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.v1_sidebar_delete),
                        color = colors.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmIds = emptySet() }) {
                    Text(
                        text = stringResource(R.string.v1_sidebar_cancel),
                        color = colors.textSecondary,
                    )
                }
            },
        )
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
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val containerColor by
        animateColorAsState(
            targetValue =
                when {
                    selected -> colors.accentSoft
                    pressed -> colors.surfaceMuted
                    else -> colors.surfaceRaised.copy(alpha = 0f)
                },
            animationSpec = tween(MCode.motion.fastMillis),
            label = "sidebarDestinationContainer",
        )
    val contentColor by
        animateColorAsState(
            targetValue = if (selected) colors.accent else colors.textPrimary,
            animationSpec = tween(MCode.motion.fastMillis),
            label = "sidebarDestinationContent",
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .mPressScale(interaction, pressedScale = 0.98f)
                .clip(RoundedCornerShape(16.dp))
                .background(containerColor)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Tab,
                    onClick = onClick,
                )
                .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MCode.typography.subhead,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SidebarProjectFilterRow(
    options: List<V1ProjectOption>,
    selectedPath: String?,
    onSelect: (String?) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProjectFilterChip(
            label = stringResource(R.string.v1_sidebar_all_projects),
            selected = selectedPath == null,
            onClick = { onSelect(null) },
        )
        options.forEach { option ->
            val selected = option.path == selectedPath
            ProjectFilterChip(
                label = option.label.ifBlank { option.path },
                selected = selected,
                onClick = { onSelect(if (selected) null else option.path) },
            )
        }
    }
}

@Composable
private fun ProjectFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val containerColor by
        animateColorAsState(
            targetValue =
                when {
                    selected -> colors.accentSoft
                    pressed -> colors.surfaceMuted
                    else -> colors.surfaceRaised
                },
            animationSpec = tween(MCode.motion.fastMillis),
            label = "projectFilterContainer",
        )
    val contentColor by
        animateColorAsState(
            targetValue = if (selected) colors.accent else colors.textSecondary,
            animationSpec = tween(MCode.motion.fastMillis),
            label = "projectFilterContent",
        )
    Box(
        modifier =
            Modifier
                .height(44.dp)
                .mPressScale(interaction, pressedScale = 0.95f)
                .clip(RoundedCornerShape(MCode.radii.full))
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(MCode.radii.full),
            color = containerColor,
            contentColor = contentColor,
            border = BorderStroke(1.dp, if (selected) colors.accent.copy(alpha = 0.35f) else colors.cardBorder),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = if (selected) Icons.Rounded.FolderOpen else Icons.Rounded.Folder,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = label,
                    style = MCode.typography.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SidebarSortMenuItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                style = MCode.typography.callout,
                color = if (selected) colors.accent else colors.textPrimary,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        onClick = onClick,
        modifier = Modifier.semantics { this.selected = selected },
        trailingIcon = {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
        },
    )
}

@Composable
private fun SidebarSelectionBar(
    selectedCount: Int,
    allSelectedPinned: Boolean,
    onCancel: () -> Unit,
    onRename: (() -> Unit)?,
    onTogglePin: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MCode.colors
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.height(48.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.v1_sidebar_cancel),
                    style = MCode.typography.subhead,
                    color = colors.accent,
                )
            }
            Text(
                text = stringResource(R.string.v1_sidebar_selected_count, selectedCount),
                style = MCode.typography.caption,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            onRename?.let { rename ->
                SidebarActionIcon(
                    icon = Icons.Rounded.Edit,
                    description = stringResource(R.string.v1_sidebar_rename),
                    onClick = rename,
                )
            }
            SidebarActionIcon(
                icon = Icons.Rounded.PushPin,
                description = stringResource(if (allSelectedPinned) R.string.v1_sidebar_unpin else R.string.v1_sidebar_pin),
                onClick = onTogglePin,
            )
            SidebarActionIcon(
                icon = Icons.Rounded.Archive,
                description = stringResource(R.string.v1_sidebar_archive),
                onClick = onArchive,
            )
            SidebarActionIcon(
                icon = Icons.Rounded.Delete,
                description = stringResource(R.string.v1_sidebar_delete),
                tint = colors.error,
                onClick = onDelete,
            )
        }
    }
}

@Composable
private fun SidebarActionIcon(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: androidx.compose.ui.graphics.Color = MCode.colors.textSecondary,
) {
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics {
                    contentDescription = description
                    role = Role.Button
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun SidebarSectionLabel(
    icon: ImageVector,
    text: String,
) {
    val colors = MCode.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = text,
            style = MCode.typography.caption,
            color = colors.textTertiary,
            maxLines = 1,
        )
    }
}

@Composable
private fun SidebarFooterLink(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    Row(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surfaceMuted)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = MCode.typography.footnote,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SidebarChatSection(
    sessions: List<V1RecentChat>,
    allVisibleIds: List<String>,
    manualSortActive: Boolean,
    selectionMode: Boolean,
    selectedIds: Set<String>,
    manualOrder: List<String>,
    onChangeManualOrder: (List<String>) -> Unit,
    menuActions: (V1RecentChat) -> SidebarChatMenuActions,
    onOpenSession: (V1RecentChat) -> Unit,
    onToggleSelection: (String) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val reorderEnabled = manualSortActive && !selectionMode && sessions.size > 1
    val rowBounds = remember { mutableMapOf<String, SidebarRowBounds>() }
    var dragSnapshot by remember { mutableStateOf<SidebarDragSnapshot?>(null) }
    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dragTargetIndex by remember { mutableIntStateOf(-1) }
    var dropSettle by remember { mutableStateOf<SidebarDropSettle?>(null) }
    var reorderEpoch by remember { mutableIntStateOf(0) }

    LaunchedEffect(reorderEnabled) {
        if (!reorderEnabled) {
            dragSnapshot = null
            draggedId = null
            dragOffsetY = 0f
            dragTargetIndex = -1
            dropSettle = null
        }
    }

    fun startDrag(sessionId: String) {
        if (!reorderEnabled) return
        val order = sessions.map { it.id }
        if (order.size < 2) return
        val bounds = order.mapNotNull { id -> rowBounds[id]?.let { id to it } }.toMap()
        if (bounds.size != order.size) return
        val originIndex = order.indexOf(sessionId)
        if (originIndex < 0) return
        dropSettle = null
        dragSnapshot = SidebarDragSnapshot(order, bounds, originIndex)
        draggedId = sessionId
        dragOffsetY = 0f
        dragTargetIndex = originIndex
    }

    fun updateDrag(sessionId: String, deltaY: Float) {
        val snapshot = dragSnapshot ?: return
        if (draggedId != sessionId) return
        val bounds = snapshot.bounds[sessionId] ?: return
        val order = snapshot.order
        val totalHeight = order.sumOf { (snapshot.bounds[it]?.height ?: 0f).toDouble() }.toFloat()
        val minOffset = -bounds.top - bounds.height
        val maxOffset = totalHeight - bounds.top
        val nextOffset = (dragOffsetY + deltaY).coerceIn(minOffset, maxOffset)
        dragOffsetY = nextOffset
        val visualCenter = bounds.top + bounds.height / 2f + nextOffset
        var target = snapshot.originIndex
        while (target < order.lastIndex) {
            val next = snapshot.bounds[order[target + 1]] ?: break
            if (visualCenter > next.top + next.height / 2f) target++ else break
        }
        while (target > 0) {
            val previous = snapshot.bounds[order[target - 1]] ?: break
            if (visualCenter < previous.top + previous.height / 2f) target-- else break
        }
        dragTargetIndex = target
    }

    fun finishDrag(commit: Boolean) {
        val snapshot = dragSnapshot
        val sessionId = draggedId
        if (snapshot == null || sessionId == null) {
            dragSnapshot = null
            draggedId = null
            dragOffsetY = 0f
            dragTargetIndex = -1
            return
        }
        val bounds = snapshot.bounds[sessionId]
        val target = if (commit) dragTargetIndex.coerceIn(0, snapshot.order.lastIndex) else snapshot.originIndex
        val previewTop =
            bounds?.let {
                V1SidebarModel.previewTops(
                    order = snapshot.order,
                    heights = snapshot.bounds.mapValues { entry -> entry.value.height },
                    originIndex = snapshot.originIndex,
                    targetIndex = target,
                )[sessionId]
            }
        val visualTop = (bounds?.top ?: 0f) + dragOffsetY
        val initialOffset = if (previewTop != null) visualTop - previewTop else 0f
        dragSnapshot = null
        draggedId = null
        dragOffsetY = 0f
        dragTargetIndex = -1
        reorderEpoch++
        dropSettle = if (bounds != null) SidebarDropSettle(sessionId, initialOffset) else null
        if (commit && target != snapshot.originIndex) {
            val updated =
                V1SidebarModel.reorderSessionInManualOrder(
                    currentOrder = manualOrder,
                    groupSessions = snapshot.order,
                    sessionId = sessionId,
                    targetIndex = target,
                    visibleOrder = allVisibleIds,
                )
            if (updated != manualOrder) onChangeManualOrder(updated)
        }
    }

    val previewRowTops =
        remember(dragSnapshot, dragTargetIndex) {
            val snapshot = dragSnapshot
            if (snapshot == null || dragTargetIndex !in snapshot.order.indices) {
                emptyMap()
            } else {
                V1SidebarModel.previewTops(
                    order = snapshot.order,
                    heights = snapshot.bounds.mapValues { entry -> entry.value.height },
                    originIndex = snapshot.originIndex,
                    targetIndex = dragTargetIndex,
                )
            }
        }

    Column(modifier = Modifier.fillMaxWidth()) {
        sessions.forEach { session ->
            key(session.id, reorderEpoch) {
                val snapshot = dragSnapshot
                val targetShift =
                    if (snapshot != null && session.id != draggedId) {
                        val previewTop = previewRowTops[session.id]
                        val currentTop = snapshot.bounds[session.id]?.top
                        if (previewTop != null && currentTop != null) previewTop - currentTop else 0f
                    } else {
                        0f
                    }
                val animatedShift by
                    animateFloatAsState(
                        targetValue = targetShift,
                        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                        label = "sidebarRowReorderShift",
                    )
                val settle = dropSettle?.takeIf { it.sessionId == session.id }
                val settleAnim = remember(settle) { Animatable(settle?.initialOffsetY ?: 0f) }
                LaunchedEffect(settle) {
                    if (settle != null) {
                        settleAnim.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                        )
                        if (dropSettle == settle) dropSettle = null
                    }
                }
                val translationY =
                    when {
                        session.id == draggedId -> dragOffsetY
                        settle != null -> settleAnim.value
                        else -> animatedShift
                    }
                val isDragging = session.id == draggedId || settle != null
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .zIndex(if (session.id == draggedId) 1f else 0f)
                            .graphicsLayer { this.translationY = translationY }
                            .then(
                                if (reorderEnabled) {
                                    Modifier.onGloballyPositioned { coordinates ->
                                        val bounds =
                                            SidebarRowBounds(
                                                top = coordinates.positionInParent().y,
                                                height = coordinates.size.height.toFloat(),
                                            )
                                        if (rowBounds[session.id] != bounds) {
                                            rowBounds[session.id] = bounds
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                ) {
                    SidebarChatRow(
                        chat = session,
                        isSelected = session.id in selectedIds,
                        selectionMode = selectionMode,
                        isDragging = isDragging,
                        showDragHandle = reorderEnabled,
                        dragHandle =
                            if (reorderEnabled) {
                                SidebarRowDragHandle(
                                    onStart = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        startDrag(session.id)
                                    },
                                    onDrag = { deltaY -> updateDrag(session.id, deltaY) },
                                    onEnd = { finishDrag(commit = true) },
                                    onCancel = { finishDrag(commit = false) },
                                )
                            } else {
                                null
                            },
                        menuActions = menuActions(session),
                        onClick = {
                            if (selectionMode) onToggleSelection(session.id) else onOpenSession(session)
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SidebarChatRow(
    chat: V1RecentChat,
    isSelected: Boolean,
    selectionMode: Boolean,
    isDragging: Boolean,
    showDragHandle: Boolean,
    dragHandle: SidebarRowDragHandle?,
    menuActions: SidebarChatMenuActions,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    val haptics = LocalHapticFeedback.current
    val moreLabel = stringResource(R.string.v1_sidebar_chat_actions)
    val dragLabel = stringResource(R.string.v1_sidebar_drag_to_reorder)
    val pinLabel = stringResource(R.string.v1_drawer_pinned)
    val currentDragHandle by rememberUpdatedState(dragHandle)
    var menuExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(selectionMode) {
        if (selectionMode) menuExpanded = false
    }
    val shape = RoundedCornerShape(14.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val rowColor by
        animateColorAsState(
            targetValue =
                when {
                    isDragging -> colors.surfaceStrong
                    isSelected -> colors.accentSoft
                    pressed -> colors.surfaceMuted.copy(alpha = 0.7f)
                    else -> colors.surfaceRaised.copy(alpha = 0f)
                },
            animationSpec = tween(MCode.motion.fastMillis),
            label = "sidebarChatRowColor",
        )
    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 1.dp)) {
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .mPressScale(interaction, enabled = !isDragging, pressedScale = 0.985f)
                    .clip(shape)
                    .combinedClickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick,
                        onLongClick =
                            if (!selectionMode) {
                                {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuExpanded = true
                                }
                            } else {
                                null
                            },
                    ),
            shape = shape,
            color = rowColor,
            contentColor = colors.textPrimary,
            shadowElevation = if (isDragging) 6.dp else 0.dp,
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(start = 8.dp, end = 0.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = null,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Column(modifier = Modifier.weight(1f).padding(vertical = 2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (chat.pinned && !selectionMode) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = pinLabel,
                                tint = colors.accent,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = chat.title,
                            style = MCode.typography.callout,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = chat.timeLabel,
                            style = MCode.typography.caption,
                            color = colors.textTertiary,
                            maxLines = 1,
                        )
                    }
                    val hasSubtitle = !chat.subtitle.isNullOrBlank()
                    if (hasSubtitle || chat.statusLabel != null) {
                        Row(
                            modifier = Modifier.padding(top = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (hasSubtitle) {
                                Text(
                                    text = chat.subtitle.orEmpty(),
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
                if (!selectionMode) {
                    Box(
                        modifier =
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { menuExpanded = true }
                                .semantics {
                                    contentDescription = moreLabel
                                    role = Role.Button
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (showDragHandle && dragHandle != null && !selectionMode) {
                    Box(
                        modifier =
                            Modifier
                                .size(40.dp)
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = { currentDragHandle?.onStart() },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            currentDragHandle?.onDrag(dragAmount.y)
                                        },
                                        onDragEnd = { currentDragHandle?.onEnd() },
                                        onDragCancel = { currentDragHandle?.onCancel() },
                                    )
                                }
                                .semantics {
                                    contentDescription = dragLabel
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragIndicator,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            modifier = Modifier.width(200.dp),
            containerColor = colors.surfaceRaised,
            shape = RoundedCornerShape(14.dp),
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
        ) {
            SidebarMenuItem(
                icon = Icons.Rounded.PushPin,
                label = stringResource(if (menuActions.isPinned) R.string.v1_sidebar_unpin else R.string.v1_sidebar_pin),
            ) {
                menuExpanded = false
                menuActions.onTogglePinned()
            }
            menuActions.onMoveUp?.let { moveUp ->
                SidebarMenuItem(
                    icon = Icons.Rounded.KeyboardArrowUp,
                    label = stringResource(R.string.v1_sidebar_move_up),
                ) {
                    menuExpanded = false
                    moveUp()
                }
            }
            menuActions.onMoveDown?.let { moveDown ->
                SidebarMenuItem(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    label = stringResource(R.string.v1_sidebar_move_down),
                ) {
                    menuExpanded = false
                    moveDown()
                }
            }
            SidebarMenuItem(
                icon = Icons.Rounded.Edit,
                label = stringResource(R.string.v1_sidebar_rename),
            ) {
                menuExpanded = false
                menuActions.onRename()
            }
            SidebarMenuItem(
                icon = Icons.Rounded.Checklist,
                label = stringResource(R.string.v1_sidebar_select),
            ) {
                menuExpanded = false
                menuActions.onSelect()
            }
            SidebarMenuItem(
                icon = Icons.Rounded.Archive,
                label = stringResource(R.string.v1_sidebar_archive),
            ) {
                menuExpanded = false
                menuActions.onArchive()
            }
            SidebarMenuItem(
                icon = Icons.Rounded.Delete,
                label = stringResource(R.string.v1_sidebar_delete),
                destructive = true,
            ) {
                menuExpanded = false
                menuActions.onDelete()
            }
        }
    }
}

@Composable
private fun SidebarMenuItem(
    icon: ImageVector,
    label: String,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    val contentColor = if (destructive) colors.error else colors.textPrimary
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                style = MCode.typography.callout,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        onClick = onClick,
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (destructive) colors.error else colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        },
    )
}

@Composable
private fun V1RenameChatDialog(
    chat: V1RecentChat,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val colors = MCode.colors
    var title by rememberSaveable(chat.id) { mutableStateOf(chat.title) }
    val trimmed = title.trim()
    val canSave = trimmed.isNotEmpty() && trimmed != chat.title
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceRaised,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text(stringResource(R.string.v1_sidebar_rename_title)) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.v1_sidebar_rename_hint)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(trimmed) },
                enabled = canSave,
            ) {
                Text(stringResource(R.string.v1_sidebar_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.v1_sidebar_cancel))
            }
        },
    )
}
