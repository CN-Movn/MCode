package com.movn.mcode.v1.more.archive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.movn.mcode.v1.more.settings.V1SettingsTopBar
import com.movn.mcode.v1.more.settings.mcodeSettingsTextFieldColors
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.core.api.PermissionRequest
import com.yugahashimoto.andcode.feature.inbox.InboxApproval
import com.yugahashimoto.andcode.feature.inbox.InboxChat
import com.yugahashimoto.andcode.feature.inbox.InboxFailure
import com.yugahashimoto.andcode.feature.inbox.InboxRun
import com.yugahashimoto.andcode.feature.inbox.InboxViewModel
import com.yugahashimoto.andcode.runtime.PermissionResponse

/**
 * Inbox screen backed by [InboxViewModel] and the real catalog, activity repository and runtime
 * registry: approvals can be answered in place, running chats stopped, finished chats replied to
 * or marked read.
 *
 * @param onOpenSession opens the chat behind an inbox row; root should navigate to that session.
 * @param visibleSessionId root's currently open chat, omitted from the inbox while on screen.
 * @param hiddenSessionIds root's pending-removal/deleted/archived sessions.
 * @param onStopped called when a stop is issued; defaults to cancelling the chat's stall notice.
 */
@Composable
fun V1InboxRoute(
    app: AndCodeApplication,
    onBack: () -> Unit,
    onOpenSession: (sessionId: String, title: String, runtimeId: String?) -> Unit,
    visibleSessionId: String? = null,
    hiddenSessionIds: Set<String> = emptySet(),
    onStopped: (String) -> Unit = { sessionId -> app.notifications.cancelStalled(sessionId) },
) {
    val preferences by app.preferences.state.collectAsState()
    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        V1InboxContent(
            app = app,
            onBack = onBack,
            onOpenSession = onOpenSession,
            visibleSessionId = visibleSessionId,
            hiddenSessionIds = hiddenSessionIds,
            onStopped = onStopped,
        )
    }
}

@Composable
private fun V1InboxContent(
    app: AndCodeApplication,
    onBack: () -> Unit,
    onOpenSession: (sessionId: String, title: String, runtimeId: String?) -> Unit,
    visibleSessionId: String?,
    hiddenSessionIds: Set<String>,
    onStopped: (String) -> Unit,
) {
    val colors = MCode.colors
    val stoppedState = rememberUpdatedState(onStopped)
    val inboxViewModel: InboxViewModel =
        viewModel(
            key = "v1-inbox",
            factory =
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        InboxViewModel(
                            catalog = app.catalogRepository,
                            activity = app.activityRepository,
                            registry = app.runtimeRegistry,
                            onStopped = { sessionId -> stoppedState.value(sessionId) },
                        ) as T
                },
        )
    val state by inboxViewModel.state.collectAsState()
    LaunchedEffect(hiddenSessionIds) { inboxViewModel.setHidden(hiddenSessionIds) }
    LaunchedEffect(visibleSessionId) { inboxViewModel.setVisibleSession(visibleSessionId) }

    val failureText =
        when (state.failure) {
            InboxFailure.APPROVAL -> stringResource(R.string.v1_inbox_failed_approval)
            InboxFailure.STOP -> stringResource(R.string.v1_inbox_failed_stop)
            InboxFailure.REPLY -> stringResource(R.string.v1_inbox_failed_reply)
            null -> null
        }
    val content = state.content

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize().imePadding()) {
            V1SettingsTopBar(
                title = stringResource(R.string.v1_inbox_title),
                onBack = onBack,
                actions = {
                    if (content.finished.isNotEmpty()) {
                        MFloatingIconButton(
                            icon = Icons.Rounded.DoneAll,
                            contentDescription = stringResource(R.string.v1_inbox_mark_all_read),
                            onClick = inboxViewModel::markAllRead,
                        )
                    }
                },
            )
            if (failureText != null) {
                MInlineBanner(
                    text = failureText,
                    tone = MBannerTone.ERROR,
                    actionLabel = stringResource(R.string.v1_inbox_dismiss_error),
                    onAction = inboxViewModel::consumeFailure,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }
            if (content.isEmpty) {
                MEmptyState(
                    icon = Icons.Rounded.Inbox,
                    title = stringResource(R.string.v1_inbox_empty_title),
                    body = stringResource(R.string.v1_inbox_empty_body),
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding =
                        PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (content.approvals.isNotEmpty()) {
                        item(key = "h-approvals") {
                            InboxSectionHeader(
                                title = stringResource(R.string.v1_inbox_section_needs_you),
                                count = content.approvals.size,
                                accent = colors.warning,
                            )
                        }
                        items(content.approvals, key = { "a-${it.request.id}" }) { approval ->
                            ApprovalCard(
                                approval = approval,
                                busy = approval.request.id in state.answeringIds,
                                onOpen = {
                                    onOpenSession(
                                        approval.chat.sessionId,
                                        approval.chat.title,
                                        approval.chat.runtimeId,
                                    )
                                },
                                onRespond = { response, remember ->
                                    inboxViewModel.respond(approval.request, response, remember)
                                },
                            )
                        }
                    }
                    if (content.running.isNotEmpty()) {
                        item(key = "h-running") {
                            InboxSectionHeader(
                                title = stringResource(R.string.v1_inbox_section_running),
                                count = content.running.size,
                                accent = colors.accent,
                            )
                        }
                        items(content.running, key = { "r-${it.chat.sessionId}" }) { run ->
                            RunningRow(
                                run = run,
                                stopping = run.chat.sessionId in state.stoppingIds,
                                onOpen = {
                                    onOpenSession(run.chat.sessionId, run.chat.title, run.chat.runtimeId)
                                },
                                onStop = { inboxViewModel.stop(run.chat) },
                            )
                        }
                    }
                    if (content.finished.isNotEmpty()) {
                        item(key = "h-finished") {
                            InboxSectionHeader(
                                title = stringResource(R.string.v1_inbox_section_finished),
                                count = content.finished.size,
                                accent = colors.categoryScheduled,
                            )
                        }
                        items(content.finished, key = { "f-${it.sessionId}" }) { chat ->
                            FinishedRow(
                                chat = chat,
                                sending = chat.sessionId in state.sendingIds,
                                replyFailed = chat.sessionId in state.failedReplyIds,
                                onOpen = { onOpenSession(chat.sessionId, chat.title, chat.runtimeId) },
                                onReply = { text -> inboxViewModel.reply(chat, text) },
                                onMarkRead = { inboxViewModel.markRead(chat) },
                                onReplyFailureHandled = { inboxViewModel.consumeReplyFailure(chat.sessionId) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InboxSectionHeader(
    title: String,
    count: Int,
    accent: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MCode.typography.subhead,
            color = MCode.colors.textPrimary,
        )
        MBadge(
            text = count.toString(),
            tint = accent,
            container = accent.copy(alpha = 0.14f),
        )
    }
}

@Composable
private fun chatTitle(chat: InboxChat): String =
    chat.title.ifBlank { stringResource(R.string.v1_common_untitled_chat) }

@Composable
private fun ChatLine(
    chat: InboxChat,
    onOpen: () -> Unit,
) {
    val colors = MCode.colors
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        chat.agent?.let { agent ->
            Icon(
                painter = painterResource(agent.iconRes),
                contentDescription = stringResource(agent.displayNameRes),
                tint = colors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = chatTitle(chat),
            style = MCode.typography.subhead,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ApprovalCard(
    approval: InboxApproval,
    busy: Boolean,
    onOpen: () -> Unit,
    onRespond: (PermissionResponse, Boolean) -> Unit,
) {
    val colors = MCode.colors
    val summary = remember(approval.request.id) { v1PermissionSummary(approval.request) }
    MCard(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChatLine(chat = approval.chat, onOpen = onOpen)
            Text(
                text = summary.tag,
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (summary.details.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    summary.details.take(4).forEach { detail ->
                        Text(
                            text = detail,
                            style = MCode.typography.mono,
                            color = colors.textSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (busy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = colors.accent,
                        strokeWidth = 2.dp,
                    )
                    Text(
                        text = stringResource(R.string.v1_inbox_answering),
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MPillButton(
                    text = stringResource(R.string.v1_inbox_reject),
                    onClick = { onRespond(PermissionResponse.REJECT, false) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                )
                if (approval.request.canAlwaysAllow) {
                    MPillButton(
                        text = stringResource(R.string.v1_inbox_always_allow),
                        onClick = { onRespond(PermissionResponse.ALWAYS, true) },
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            MPrimaryButton(
                text = stringResource(R.string.v1_inbox_allow_once),
                onClick = { onRespond(PermissionResponse.ONCE, false) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun RunningRow(
    run: InboxRun,
    stopping: Boolean,
    onOpen: () -> Unit,
    onStop: () -> Unit,
) {
    val colors = MCode.colors
    MCard(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    run.chat.agent?.let { agent ->
                        Icon(
                            painter = painterResource(agent.iconRes),
                            contentDescription = stringResource(agent.displayNameRes),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = chatTitle(run.chat),
                        style = MCode.typography.bodyStrong,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = stringResource(R.string.v1_inbox_working),
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            }
            if (stopping) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = colors.accent,
                    strokeWidth = 2.dp,
                )
            } else {
                IconButton(onClick = onStop) {
                    Icon(
                        Icons.Rounded.Stop,
                        contentDescription = stringResource(R.string.v1_inbox_stop),
                        tint = colors.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun FinishedRow(
    chat: InboxChat,
    sending: Boolean,
    replyFailed: Boolean,
    onOpen: () -> Unit,
    onReply: (String) -> Unit,
    onMarkRead: () -> Unit,
    onReplyFailureHandled: () -> Unit,
) {
    val colors = MCode.colors
    var replying by rememberSaveable(chat.sessionId) { mutableStateOf(false) }
    var draft by rememberSaveable(chat.sessionId) { mutableStateOf("") }
    // A reply that went out moves the chat to Running in the same frame, so the row is gone before
    // it could see the send finish; keep the in-flight text only to restore it on failure.
    var inFlight by rememberSaveable(chat.sessionId) { mutableStateOf("") }
    val send = {
        if (draft.isNotBlank() && !sending) {
            inFlight = draft
            draft = ""
            replying = false
            onReply(inFlight)
        }
    }
    LaunchedEffect(sending, replyFailed) {
        if (sending || inFlight.isEmpty()) return@LaunchedEffect
        if (replyFailed) {
            draft = inFlight
            replying = true
            onReplyFailureHandled()
        }
        inFlight = ""
    }
    MCard(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = chatTitle(chat),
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
                            text = relativeInboxTime(chat.updatedAt),
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                    }
                }
                if (sending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = colors.accent,
                        strokeWidth = 2.dp,
                    )
                } else {
                    IconButton(
                        onClick = {
                            if (chat.canReply) replying = !replying else onOpen()
                        },
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Reply,
                            contentDescription =
                                stringResource(
                                    if (chat.canReply) {
                                        R.string.v1_inbox_reply
                                    } else {
                                        R.string.v1_inbox_open_to_reply
                                    },
                                ),
                            tint = colors.textSecondary,
                        )
                    }
                }
                IconButton(onClick = onMarkRead, enabled = !sending) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.v1_inbox_mark_read),
                        tint = colors.textSecondary,
                    )
                }
            }
            if (replying) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.v1_inbox_reply_hint)) },
                    enabled = !sending,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                    colors = mcodeSettingsTextFieldColors(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    MPillButton(
                        text = stringResource(R.string.v1_inbox_send),
                        onClick = send,
                        enabled = draft.isNotBlank() && !sending,
                        leadingIcon = Icons.AutoMirrored.Rounded.Send,
                    )
                }
            }
        }
    }
}

@Composable
private fun relativeInboxTime(timestampMillis: Long): String =
    when (val relative = v1RelativeTime(System.currentTimeMillis(), timestampMillis)) {
        V1RelativeTime.JustNow -> stringResource(R.string.v1_time_just_now)
        is V1RelativeTime.Minutes -> stringResource(R.string.v1_time_minutes_ago, relative.value)
        is V1RelativeTime.Hours -> stringResource(R.string.v1_time_hours_ago, relative.value)
        is V1RelativeTime.Days -> stringResource(R.string.v1_time_days_ago, relative.value)
    }
