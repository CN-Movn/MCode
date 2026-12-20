package com.movn.mcode.v1.more.archive

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.movn.mcode.v1.more.settings.V1SettingsConfirmDialog
import com.movn.mcode.v1.more.settings.V1SettingsTopBar
import com.movn.mcode.v1.more.settings.mcodeSettingsTextFieldColors
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.feature.archive.ArchiveAction
import com.yugahashimoto.andcode.feature.archive.ArchiveFailure
import com.yugahashimoto.andcode.feature.archive.ArchiveOutcome
import com.yugahashimoto.andcode.feature.archive.ArchiveUiState
import com.yugahashimoto.andcode.feature.archive.ArchiveViewModel
import com.yugahashimoto.andcode.feature.archive.ArchivedChat
import com.yugahashimoto.andcode.feature.archive.archivedProjectName
import com.yugahashimoto.andcode.feature.archive.filterArchivedChats

private sealed interface ArchiveDeleteRequest {
    val chats: List<ArchivedChat>

    data class Some(override val chats: List<ArchivedChat>) : ArchiveDeleteRequest

    data class All(override val chats: List<ArchivedChat>) : ArchiveDeleteRequest
}

/**
 * Archive screen backed by the real [ArchiveViewModel]: lists every runtime's archived chats,
 * restores or permanently deletes them on their owning runtime.
 *
 * [onSessionsRestored] and [onSessionsDeleted] let the root (which owns the session overlay sets)
 * update its state; the route also performs the shared app side effects (restore timestamps,
 * catalog refresh/forget, message-search cache cleanup) itself.
 *
 * @param onOpenSession open an archived chat when its row is tapped.
 * @param onOpenAutoArchiveSettings optional shortcut to the settings screen's auto-archive section.
 */
@Composable
fun V1ArchiveRoute(
    app: AndCodeApplication,
    onBack: () -> Unit,
    onOpenSession: (ArchivedChat) -> Unit,
    onSessionsRestored: (Set<String>) -> Unit = {},
    onSessionsDeleted: (Set<String>) -> Unit = {},
    onOpenAutoArchiveSettings: (() -> Unit)? = null,
) {
    val preferences by app.preferences.state.collectAsState()
    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        V1ArchiveContent(
            app = app,
            onBack = onBack,
            onOpenSession = onOpenSession,
            onSessionsRestored = onSessionsRestored,
            onSessionsDeleted = onSessionsDeleted,
            onOpenAutoArchiveSettings = onOpenAutoArchiveSettings,
        )
    }
}

@Composable
private fun V1ArchiveContent(
    app: AndCodeApplication,
    onBack: () -> Unit,
    onOpenSession: (ArchivedChat) -> Unit,
    onSessionsRestored: (Set<String>) -> Unit,
    onSessionsDeleted: (Set<String>) -> Unit,
    onOpenAutoArchiveSettings: (() -> Unit)?,
) {
    val colors = MCode.colors
    val onRestoredState = rememberUpdatedState(onSessionsRestored)
    val onDeletedState = rememberUpdatedState(onSessionsDeleted)
    val archiveViewModel: ArchiveViewModel =
        viewModel(
            key = "v1-archive",
            factory =
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        ArchiveViewModel(
                            targets = { app.runtimeRegistry.targets.value },
                            onRestored = { chats ->
                                val ids = chats.mapTo(HashSet()) { it.session.id }
                                runCatching { app.preferences.markSessionsRestored(ids) }
                                runCatching { app.catalogRepository.refreshSessionsOnly() }
                                onRestoredState.value(ids)
                            },
                            onDeleted = { chats ->
                                val ids = chats.mapTo(HashSet()) { it.session.id }
                                runCatching { app.catalogRepository.forgetSessions(ids) }
                                ids.forEach { id -> runCatching { app.messageSearch.forget(id) } }
                                onDeletedState.value(ids)
                            },
                        ) as T
                },
        )
    val state by archiveViewModel.state.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var selectedKeys by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var menuOpen by remember { mutableStateOf(false) }
    var deleteRequest by remember { mutableStateOf<ArchiveDeleteRequest?>(null) }

    val visible = filterArchivedChats(state.chats, query)
    val selected = state.chats.filter { it.key in selectedKeys }
    val selectionMode = selected.isNotEmpty()

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            V1SettingsTopBar(
                title =
                    if (selectionMode) {
                        stringResource(R.string.v1_archive_selected_count, selected.size)
                    } else {
                        stringResource(R.string.v1_archive_title)
                    },
                onBack = {
                    if (selectionMode) selectedKeys = emptyList() else onBack()
                },
                actions = {
                    if (selectionMode) {
                        MFloatingIconButton(
                            icon = Icons.Rounded.Unarchive,
                            contentDescription = stringResource(R.string.v1_archive_restore),
                            enabled = !state.busy,
                            onClick = {
                                archiveViewModel.restore(selected)
                                selectedKeys = emptyList()
                            },
                        )
                        Spacer(Modifier.width(8.dp))
                        MFloatingIconButton(
                            icon = Icons.Rounded.DeleteForever,
                            contentDescription = stringResource(R.string.v1_archive_delete_forever),
                            enabled = !state.busy,
                            onClick = { deleteRequest = ArchiveDeleteRequest.Some(selected) },
                        )
                    } else if (state.chats.isNotEmpty()) {
                        Box {
                            MFloatingIconButton(
                                icon = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.v1_archive_more_actions),
                                onClick = { menuOpen = true },
                            )
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                                containerColor = colors.surfaceRaised,
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.v1_archive_delete_all)) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.DeleteForever,
                                            contentDescription = null,
                                            tint = colors.error,
                                        )
                                    },
                                    enabled = !state.busy,
                                    onClick = {
                                        menuOpen = false
                                        deleteRequest = ArchiveDeleteRequest.All(state.chats)
                                    },
                                )
                            }
                        }
                    }
                },
            )
            when {
                state.loading && state.chats.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(color = colors.accent, strokeWidth = 3.dp)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.v1_archive_loading),
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                    }
                }
                state.chats.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        state.outcome?.let { outcome ->
                            MInlineBanner(
                                text = archiveOutcomeText(outcome),
                                tone = outcomeTone(outcome),
                                actionLabel = stringResource(R.string.v1_common_close),
                                onAction = archiveViewModel::consumeOutcome,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            )
                        }
                        MEmptyState(
                            icon = Icons.Rounded.Archive,
                            title = stringResource(R.string.v1_archive_empty_title),
                            body = stringResource(R.string.v1_archive_empty_body),
                            actionLabel =
                                if (onOpenAutoArchiveSettings != null) {
                                    stringResource(R.string.v1_archive_auto_settings)
                                } else {
                                    null
                                },
                            onAction = onOpenAutoArchiveSettings,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 28.dp),
                    ) {
                        state.outcome?.let { outcome ->
                            item(key = "outcome") {
                                MInlineBanner(
                                    text = archiveOutcomeText(outcome),
                                    tone = outcomeTone(outcome),
                                    actionLabel = stringResource(R.string.v1_common_close),
                                    onAction = archiveViewModel::consumeOutcome,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                                )
                            }
                        }
                        item(key = "search") {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { newQuery ->
                                    query = newQuery
                                    // A bulk action only reaches chats still on screen.
                                    val shown =
                                        filterArchivedChats(state.chats, newQuery)
                                            .mapTo(HashSet()) { it.key }
                                    selectedKeys = selectedKeys.filter { it in shown }
                                },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                                placeholder = { Text(stringResource(R.string.v1_archive_search_hint)) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Search, contentDescription = null)
                                },
                                trailingIcon = {
                                    if (query.isNotEmpty()) {
                                        IconButton(onClick = { query = "" }) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.v1_message_search_clear),
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                colors = mcodeSettingsTextFieldColors(),
                            )
                        }
                        if (visible.isEmpty()) {
                            item(key = "no-results") {
                                Text(
                                    text = stringResource(R.string.v1_archive_search_no_results),
                                    style = MCode.typography.callout,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                                )
                            }
                        }
                        items(visible, key = { it.key }) { chat ->
                            ArchivedChatRow(
                                chat = chat,
                                relativeLabel =
                                    chat.session.time.archived?.let { archivedAt ->
                                        stringResource(
                                            R.string.v1_archive_archived_ago,
                                            relativeTimeLabel(archivedAt),
                                        )
                                    } ?: relativeTimeLabel(
                                        chat.session.time.updated ?: chat.session.time.created,
                                    ),
                                selected = chat.key in selectedKeys,
                                selectionMode = selectionMode,
                                enabled = !state.busy,
                                onClick = {
                                    if (selectionMode) {
                                        selectedKeys =
                                            if (chat.key in selectedKeys) {
                                                selectedKeys - chat.key
                                            } else {
                                                selectedKeys + chat.key
                                            }
                                    } else {
                                        onOpenSession(chat)
                                    }
                                },
                                onLongClick = {
                                    if (!selectionMode) selectedKeys = listOf(chat.key)
                                },
                                onRestore = { archiveViewModel.restore(listOf(chat)) },
                                onDelete = { deleteRequest = ArchiveDeleteRequest.Some(listOf(chat)) },
                            )
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .height(1.dp)
                                    .background(colors.divider),
                            )
                        }
                    }
                }
            }
        }
    }

    deleteRequest?.let { request ->
        val title =
            when {
                request is ArchiveDeleteRequest.All ->
                    stringResource(R.string.v1_archive_delete_title_all)
                request.chats.size == 1 ->
                    stringResource(
                        R.string.v1_archive_delete_title_one,
                        request.chats.first().session.title.ifBlank {
                            stringResource(R.string.v1_common_untitled_chat)
                        },
                    )
                else ->
                    stringResource(R.string.v1_archive_delete_title_many, request.chats.size)
            }
        V1SettingsConfirmDialog(
            title = title,
            body = stringResource(R.string.v1_archive_delete_body),
            confirmLabel = stringResource(R.string.v1_archive_delete_forever),
            danger = true,
            onConfirm = {
                archiveViewModel.deleteForever(request.chats)
                selectedKeys = emptyList()
                deleteRequest = null
            },
            onDismiss = { deleteRequest = null },
        )
    }
}

@Composable
private fun relativeTimeLabel(timestampMillis: Long): String =
    when (val relative = v1RelativeTime(System.currentTimeMillis(), timestampMillis)) {
        V1RelativeTime.JustNow -> stringResource(R.string.v1_time_just_now)
        is V1RelativeTime.Minutes -> stringResource(R.string.v1_time_minutes_ago, relative.value)
        is V1RelativeTime.Hours -> stringResource(R.string.v1_time_hours_ago, relative.value)
        is V1RelativeTime.Days -> stringResource(R.string.v1_time_days_ago, relative.value)
    }

@Composable
private fun archiveOutcomeText(outcome: ArchiveOutcome): String {
    val reason =
        when (outcome.failure) {
            ArchiveFailure.UNSUPPORTED -> stringResource(R.string.v1_archive_reason_unsupported)
            ArchiveFailure.ERROR, null ->
                outcome.errorMessage?.takeIf(String::isNotBlank)
                    ?: stringResource(R.string.v1_archive_reason_generic)
        }
    return when {
        outcome.failed == 0 ->
            if (outcome.action == ArchiveAction.RESTORE) {
                stringResource(R.string.v1_archive_restored_count, outcome.succeeded)
            } else {
                stringResource(R.string.v1_archive_deleted_count, outcome.succeeded)
            }
        outcome.succeeded == 0 ->
            if (outcome.action == ArchiveAction.RESTORE) {
                stringResource(R.string.v1_archive_restore_failed, outcome.failed, reason)
            } else {
                stringResource(R.string.v1_archive_delete_failed, outcome.failed, reason)
            }
        else ->
            stringResource(
                R.string.v1_archive_partial_success,
                outcome.succeeded,
                outcome.failed,
                reason,
            )
    }
}

private fun outcomeTone(outcome: ArchiveOutcome): MBannerTone =
    if (outcome.failed == 0) MBannerTone.SUCCESS else MBannerTone.ERROR

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArchivedChatRow(
    chat: ArchivedChat,
    relativeLabel: String,
    selected: Boolean,
    selectionMode: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MCode.colors
    var rowMenuOpen by remember { mutableStateOf(false) }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    enabled = enabled,
                    onClick = onClick,
                    onLongClick = if (selectionMode) null else onLongClick,
                )
                .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (selectionMode) {
            Checkbox(checked = selected, onCheckedChange = { onClick() }, enabled = enabled)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = chat.session.title.ifBlank {
                    chat.session.slug?.takeIf(String::isNotBlank)
                        ?: stringResource(R.string.v1_common_untitled_chat)
                },
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                chat.agent?.let { agent ->
                    Icon(
                        painter = painterResource(agent.iconRes),
                        contentDescription = stringResource(agent.displayNameRes),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text =
                        listOfNotNull(
                            archivedProjectName(chat),
                            relativeLabel,
                        ).joinToString(" · "),
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!selectionMode) {
            Box {
                IconButton(enabled = enabled, onClick = { rowMenuOpen = true }) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.v1_archive_more_actions),
                        tint = colors.textSecondary,
                    )
                }
                DropdownMenu(
                    expanded = rowMenuOpen,
                    onDismissRequest = { rowMenuOpen = false },
                    containerColor = colors.surfaceRaised,
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.v1_archive_restore)) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Unarchive, contentDescription = null)
                        },
                        onClick = {
                            rowMenuOpen = false
                            onRestore()
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.v1_archive_delete_forever),
                                color = colors.error,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.DeleteForever,
                                contentDescription = null,
                                tint = colors.error,
                            )
                        },
                        onClick = {
                            rowMenuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}
