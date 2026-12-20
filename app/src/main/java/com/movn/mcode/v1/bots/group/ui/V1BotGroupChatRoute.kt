package com.movn.mcode.v1.bots.group.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MBotAvatar
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MProgressiveComposer
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotGroup
import com.movn.mcode.core.model.BotGroupMessage
import com.movn.mcode.core.model.BotGroupMessageRole
import com.movn.mcode.core.model.BotGroupMessageStatus
import com.movn.mcode.v1.bots.BotRepository
import com.movn.mcode.v1.bots.group.BotGroupMemberRef
import com.movn.mcode.v1.bots.group.BotGroupMentions
import com.movn.mcode.v1.bots.group.BotGroupRepository
import com.movn.mcode.v1.bots.group.BotGroupRunState
import com.movn.mcode.v1.bots.group.BotGroupRunStatus
import com.movn.mcode.v1.bots.group.BotGroupSendResult
import com.movn.mcode.v1.bots.group.BotGroupService
import com.movn.mcode.v1.bots.ui.BotActionText
import com.movn.mcode.v1.bots.ui.BotTextField
import com.movn.mcode.v1.bots.ui.MCodeConfirmDialog
import com.movn.mcode.v1.components.AgentBrandBadge
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.runtime.LocalAgent
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Root-callable multi-Bot group chat screen.
 *
 * Wiring (in the app root's NavHost):
 * - Route `v1/bots/group/chat?groupId={groupId}` → this composable.
 * - `onEditGroup` → navigate to `v1/bots/group/edit?groupId={groupId}`.
 * - `onBack` → pop back stack.
 *
 * The screen observes [BotGroupService] flows directly: timeline messages and statuses, live run
 * state, restart-restored history and store recovery. Sending calls
 * [BotGroupService.sendUserMessage] so every member turn runs on its own real runtime; Stop calls
 * [BotGroupService.cancelGroupRun]; failed/cancelled/pending members can be retried in place.
 */
@Composable
fun V1BotGroupChatRoute(
    app: AndCodeApplication,
    service: BotGroupService,
    groupId: String,
    onBack: () -> Unit,
    onEditGroup: (groupId: String) -> Unit = {},
) {
    val preferences by app.preferences.state.collectAsState()
    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        V1BotGroupChatContent(
            app = app,
            service = service,
            groupId = groupId,
            onBack = onBack,
            onEditGroup = onEditGroup,
        )
    }
}

/**
 * Theme-less group chat content used when the chat is hosted inside the persistent Bots tab shell
 * slot. The shell already owns the MCodeTheme, bottom navigation clearance and IME insets; the
 * screen keeps its own status-bar padding and back handler so it behaves like a first-class Bots
 * conversation while switching tabs preserves its service-backed run and composer state.
 */
@Composable
fun V1BotGroupChatContent(
    app: AndCodeApplication,
    service: BotGroupService,
    groupId: String,
    onBack: () -> Unit,
    onEditGroup: (groupId: String) -> Unit = {},
) {
    BotGroupChatScreen(
        app = app,
        service = service,
        groupId = groupId,
        onBack = onBack,
        onEditGroup = onEditGroup,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BotGroupChatScreen(
    app: AndCodeApplication,
    service: BotGroupService,
    groupId: String,
    onBack: () -> Unit,
    onEditGroup: (groupId: String) -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val groups by service.groups.collectAsState()
    val allBots by app.bots.bots.collectAsState()
    val messagesByGroup by service.messages.collectAsState()
    val runStates by service.runStates.collectAsState()
    val loadError by service.loadError.collectAsState()

    val group: BotGroup? = groups.firstOrNull { it.id == groupId }
    val messages = messagesByGroup[groupId].orEmpty()
    val runState: BotGroupRunState? = runStates[groupId]
    val isRunning = runState?.status == BotGroupRunStatus.RUNNING
    val members =
        remember(group?.memberBotIds, allBots) {
            group?.memberBotIds?.mapNotNull { id -> allBots.firstOrNull { it.id == id } }.orEmpty()
        }
    val memberRefs = remember(members) { members.map { BotGroupMemberRef(it.id, it.name) } }
    val botsById = remember(allBots) { allBots.associateBy { it.id } }

    var input by rememberSaveable(groupId, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    var overflowOpen by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    val mentionQuery =
        remember(input.text) {
            if (memberRefs.isEmpty()) null else BotGroupMentions.mentionQueryAtEnd(input.text)
        }
    val mentionCandidates =
        remember(mentionQuery, memberRefs) {
            if (mentionQuery == null) {
                emptyList()
            } else {
                BotGroupMentions.filterMentionMembers(memberRefs, mentionQuery)
            }
        }
    val mentionBotsById = remember(members) { members.associateBy { it.id } }

    val canSend = !isRunning && input.text.isNotBlank() && members.size >= 2
    fun sendCurrent() {
        val text = input.text.trim()
        if (text.isEmpty() || isRunning) return
        when (val result = service.sendUserMessage(groupId, text)) {
            is BotGroupSendResult.Accepted -> {
                input = TextFieldValue("")
            }
            is BotGroupSendResult.Rejected -> {
                notify(context.getString(R.string.v1_bot_group_chat_send_rejected, result.reason))
            }
        }
    }

    fun insertMention(botName: String) {
        val inserted =
            BotGroupMentions.insertMention(input.text, botName)
                .take(BotGroupRepository.MAX_MESSAGE_CHARS)
        // Move the caret to the end of the inserted mention instead of leaving it after `@`.
        input = TextFieldValue(text = inserted, selection = TextRange(inserted.length))
    }

    BackHandler(onBack = onBack)

    Box(modifier = Modifier.fillMaxSize().background(colors.canvas)) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
        ) {
            val subtitle =
                group?.let {
                    val count = stringResource(R.string.v1_bot_group_chat_members_count, members.size)
                    if (members.isEmpty()) count else "$count · ${members.joinToString(" · ") { bot -> bot.name }}"
                }
            BotGroupTopBar(
                title = group?.name ?: stringResource(R.string.v1_bot_group_chat_title_fallback),
                subtitle = subtitle,
                onBack = onBack,
                actions = {
                    if (group != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MFloatingIconButton(
                                icon = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.v1_bot_group_chat_edit_group),
                                onClick = { onEditGroup(groupId) },
                                size = 36.dp,
                            )
                            Spacer(Modifier.width(4.dp))
                            Box {
                                MFloatingIconButton(
                                    icon = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.v1_bot_group_chat_menu_cd),
                                    onClick = { overflowOpen = true },
                                    size = 36.dp,
                                )
                                DropdownMenu(
                                    expanded = overflowOpen,
                                    onDismissRequest = { overflowOpen = false },
                                    containerColor = colors.surfaceRaised,
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(R.string.v1_bot_group_chat_menu_edit),
                                                style = MCode.typography.body,
                                                color = colors.textPrimary,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Edit, null, tint = colors.accent, modifier = Modifier.size(20.dp))
                                        },
                                        onClick = {
                                            overflowOpen = false
                                            onEditGroup(groupId)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(R.string.v1_bot_group_chat_menu_rename),
                                                style = MCode.typography.body,
                                                color = colors.textPrimary,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Edit, null, tint = colors.accent, modifier = Modifier.size(20.dp))
                                        },
                                        onClick = {
                                            overflowOpen = false
                                            renameDraft = group.name
                                            showRenameDialog = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(R.string.v1_bot_group_chat_menu_reload),
                                                style = MCode.typography.body,
                                                color = colors.textPrimary,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Refresh, null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                                        },
                                        onClick = {
                                            overflowOpen = false
                                            service.reloadFromDisk()
                                            notify(context.getString(R.string.v1_bot_group_chat_reloaded))
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(R.string.v1_bot_group_chat_menu_delete),
                                                style = MCode.typography.body,
                                                color = colors.error,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Delete, null, tint = colors.error, modifier = Modifier.size(20.dp))
                                        },
                                        onClick = {
                                            overflowOpen = false
                                            showDeleteDialog = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            )

            if (!loadError.isNullOrBlank()) {
                MInlineBanner(
                    title = stringResource(R.string.v1_bot_group_chat_store_error_title),
                    text = loadError.orEmpty(),
                    tone = MBannerTone.WARNING,
                    actionLabel = stringResource(R.string.v1_bot_group_chat_reload_store),
                    onAction = { service.reloadFromDisk() },
                    modifier = Modifier.padding(horizontal = MCode.spacing.screenHorizontal, vertical = 4.dp),
                )
            }

            if (group == null) {
                MEmptyState(
                    icon = Icons.Rounded.Groups,
                    title = stringResource(R.string.v1_bot_group_group_missing_title),
                    body = stringResource(R.string.v1_bot_group_group_missing_body),
                    actionLabel = stringResource(R.string.v1_bot_group_back),
                    onAction = onBack,
                    modifier = Modifier.weight(1f),
                )
            } else {
                val listState = rememberLazyListState()
                val atBottom by remember {
                    derivedStateOf {
                        val info = listState.layoutInfo
                        val last = info.visibleItemsInfo.lastOrNull()
                        last == null ||
                            (
                                last.index >= info.totalItemsCount - 1 &&
                                    last.offset + last.size <= info.viewportEndOffset + 48
                            )
                    }
                }
                var initialScrollDone by remember(groupId) { mutableStateOf(false) }
                LaunchedEffect(groupId, messages.size) {
                    if (messages.isEmpty()) {
                        initialScrollDone = false
                        return@LaunchedEffect
                    }
                    val firstRun = !initialScrollDone
                    initialScrollDone = true
                    val last = messages.last()
                    val shouldFollow =
                        firstRun || last.role == BotGroupMessageRole.USER || atBottom
                    if (shouldFollow) {
                        if (firstRun) {
                            listState.scrollToItem(messages.lastIndex)
                        } else {
                            listState.animateScrollToItem(messages.lastIndex)
                        }
                    }
                }
                if (messages.isEmpty()) {
                    MEmptyState(
                        icon = Icons.Rounded.Groups,
                        title = stringResource(R.string.v1_bot_group_chat_empty_title),
                        body = stringResource(R.string.v1_bot_group_chat_empty_body),
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(messages, key = { it.id }) { message ->
                            when (message.role) {
                                BotGroupMessageRole.USER ->
                                    GroupUserMessageCard(message = message)
                                BotGroupMessageRole.BOT ->
                                    GroupBotMessageCard(
                                        app = app,
                                        message = message,
                                        senderBot = message.senderBotId?.let { botsById[it] },
                                        isGroupRunning = isRunning,
                                        onRetry = {
                                            if (!service.retryMessage(groupId, message.id)) {
                                                notify(context.getString(R.string.v1_bot_group_chat_retry_unavailable))
                                            }
                                        },
                                    )
                                BotGroupMessageRole.SYSTEM,
                                BotGroupMessageRole.TASK ->
                                    GroupSystemMessageCard(
                                        message = message,
                                        label = stringResource(R.string.v1_bot_group_chat_system_sender),
                                    )
                            }
                        }
                    }
                }

                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp)
                            .padding(top = 2.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (runState != null && (isRunning || runState.status == BotGroupRunStatus.FAILED)) {
                        BotGroupRunStateRow(
                            state = runState,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                            nameForBot = { id -> botsById[id]?.name ?: id },
                        )
                    }
                    AnimatedVisibility(
                        visible = mentionQuery != null && mentionCandidates.isNotEmpty(),
                        enter =
                            expandVertically(animationSpec = tween(MCode.motion.standardMillis)) +
                                fadeIn(animationSpec = tween(MCode.motion.fastMillis)),
                        exit =
                            shrinkVertically(animationSpec = tween(MCode.motion.fastMillis)) +
                                fadeOut(animationSpec = tween(MCode.motion.fastMillis)),
                    ) {
                        GroupMentionPicker(
                            app = app,
                            candidates = mentionCandidates.mapNotNull { ref -> mentionBotsById[ref.botId] },
                            onSelect = { bot -> insertMention(bot.name) },
                        )
                    }
                    MProgressiveComposer(
                        value = input,
                        onValueChange = { updated ->
                            val clipped = updated.text.take(BotGroupRepository.MAX_MESSAGE_CHARS)
                            input =
                                if (clipped.length == updated.text.length) {
                                    updated
                                } else {
                                    updated.copy(
                                        text = clipped,
                                        selection =
                                            TextRange(
                                                updated.selection.start.coerceAtMost(clipped.length),
                                                updated.selection.end.coerceAtMost(clipped.length),
                                            ),
                                        composition = null,
                                    )
                                }
                        },
                        placeholder = stringResource(R.string.v1_bot_group_chat_input_placeholder),
                        onSend = ::sendCurrent,
                        modifier = Modifier.fillMaxWidth(),
                        onStop = { service.cancelGroupRun(groupId) },
                        isRunning = isRunning,
                        canSend = canSend,
                        enabled = members.size >= 2,
                        sendContentDescription = stringResource(R.string.v1_bot_group_chat_send_cd),
                        stopContentDescription = stringResource(R.string.v1_bot_group_chat_stop_cd),
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp),
        )

        if (showRenameDialog && group != null) {
            val trimmed = renameDraft.trim()
            val error =
                when {
                    trimmed.isEmpty() -> stringResource(R.string.v1_bot_group_chat_rename_error_empty)
                    trimmed.length > BotGroupRepository.MAX_GROUP_NAME_CHARS ->
                        stringResource(R.string.v1_bot_group_chat_rename_error_long)
                    else -> null
                }
            AlertDialog(
                onDismissRequest = { showRenameDialog = false },
                containerColor = colors.surfaceRaised,
                titleContentColor = colors.textPrimary,
                textContentColor = colors.textSecondary,
                shape = RoundedCornerShape(MCode.radii.lg),
                tonalElevation = 0.dp,
                title = {
                    Text(
                        text = stringResource(R.string.v1_bot_group_chat_rename_title),
                        style = MCode.typography.title3,
                        color = colors.textPrimary,
                    )
                },
                text = {
                    BotTextField(
                        value = renameDraft,
                        onValueChange = { renameDraft = it.take(BotGroupRepository.MAX_GROUP_NAME_CHARS) },
                        label = stringResource(R.string.v1_bot_group_chat_rename_label),
                        isError = error != null,
                        supportingText = error,
                    )
                },
                confirmButton = {
                    BotActionText(
                        text = stringResource(R.string.v1_bot_group_chat_rename_confirm),
                        onClick = {
                            if (error == null) {
                                val renamed = service.renameGroup(groupId, trimmed)
                                showRenameDialog = false
                                if (renamed == null) {
                                    notify(context.getString(R.string.v1_bot_group_group_missing_body))
                                } else {
                                    notify(context.getString(R.string.v1_bot_group_chat_renamed))
                                }
                            }
                        },
                        color = if (error == null) colors.accent else colors.textTertiary,
                    )
                },
                dismissButton = {
                    BotActionText(
                        text = stringResource(R.string.v1_bot_group_cancel),
                        onClick = { showRenameDialog = false },
                        color = colors.textSecondary,
                    )
                },
            )
        }

        if (showDeleteDialog && group != null) {
            MCodeConfirmDialog(
                title = stringResource(R.string.v1_bot_group_chat_delete_confirm_title),
                text = stringResource(R.string.v1_bot_group_chat_delete_confirm_text, group.name),
                confirmLabel = stringResource(R.string.v1_bot_group_chat_menu_delete),
                confirmColor = colors.error,
                dismissLabel = stringResource(R.string.v1_bot_group_cancel),
                onConfirm = {
                    val deleted = service.deleteGroup(groupId)
                    showDeleteDialog = false
                    if (deleted) {
                        notify(context.getString(R.string.v1_bot_group_chat_deleted))
                        onBack()
                    } else {
                        notify(context.getString(R.string.v1_bot_group_delete_failed))
                    }
                },
                onDismiss = { showDeleteDialog = false },
            )
        }
    }
}

@Composable
private fun GroupMentionPicker(
    app: AndCodeApplication,
    candidates: List<Bot>,
    onSelect: (Bot) -> Unit,
) {
    val colors = MCode.colors
    Surface(
        modifier = Modifier.fillMaxWidth().heightIn(max = 216.dp),
        shape = RoundedCornerShape(MCode.radii.md),
        color = colors.surfaceRaised,
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = 2.dp,
    ) {
        LazyColumn(contentPadding = PaddingValues(vertical = 4.dp)) {
            items(candidates, key = { "mention-${it.id}" }) { bot ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onSelect(bot) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BotGroupAvatar(app = app, bot = bot, size = 28.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = bot.name,
                        style = MCode.typography.subhead,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = bot.agent.displayName,
                        style = MCode.typography.caption,
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupUserMessageCard(message: BotGroupMessage) {
    val colors = MCode.colors
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.86f),
            shape =
                RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 6.dp,
                ),
            color = colors.userBubble,
            contentColor = colors.userBubbleText,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = message.text,
                    style = MCode.typography.body,
                    color = colors.userBubbleText,
                )
            }
        }
        Text(
            text = groupTimestampLabel(message.timestampMillis),
            style = MCode.typography.caption,
            color = colors.textTertiary,
            modifier = Modifier.padding(top = 2.dp, end = 4.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupBotMessageCard(
    app: AndCodeApplication,
    message: BotGroupMessage,
    senderBot: Bot?,
    isGroupRunning: Boolean,
    onRetry: () -> Unit,
) {
    val colors = MCode.colors
    val senderAgentBrand: LocalAgent? =
        remember(message.senderAgent) {
            when (message.senderAgent?.trim()?.lowercase()) {
                "opencode" -> LocalAgent.OPEN_CODE
                "codex" -> LocalAgent.CODEX
                "antigravity" -> LocalAgent.ANTIGRAVITY
                else -> null
            }
        }
    val retryable =
        message.status == BotGroupMessageStatus.FAILED ||
            message.status == BotGroupMessageStatus.CANCELLED ||
            message.status == BotGroupMessageStatus.PENDING_APPROVAL
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        if (senderBot != null) {
            BotGroupAvatar(app, senderBot, size = 30.dp)
        } else if (senderAgentBrand != null) {
            AgentBrandBadge(
                agent = senderAgentBrand,
                contentDescription = null,
                size = 30.dp,
            )
        } else {
            MBotAvatar(
                icon = Icons.Rounded.SmartToy,
                size = 30.dp,
                containerColor = colors.accentSoft,
                contentColor = colors.accent,
            )
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            modifier = Modifier.weight(1f),
            shape =
                RoundedCornerShape(
                    topStart = 6.dp,
                    topEnd = 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 18.dp,
                ),
            color = colors.assistantBubble,
            contentColor = colors.textPrimary,
            border = BorderStroke(1.dp, colors.cardBorder),
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = message.senderName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.v1_bot_group_bot_unknown),
                            style = MCode.typography.bodyStrong,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text =
                                listOfNotNull(
                                    message.senderAgent?.takeIf { it.isNotBlank() },
                                    message.senderModel?.takeIf { it.isNotBlank() }
                                        ?: stringResource(R.string.v1_bot_group_default_model),
                                    groupTimestampLabel(message.timestampMillis),
                                ).joinToString(" · "),
                            style = MCode.typography.caption,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    message.durationMillis?.takeIf { it > 0 }?.let { ms ->
                        Text(
                            text = String.format(Locale.US, "%.1fs", ms / 1000.0),
                            style = MCode.typography.caption,
                            color = colors.textTertiary,
                        )
                    }
                    GroupMessageStatusBadge(status = message.status)
                }
                if (message.round > 0 || message.mentions.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (message.round > 0) {
                            MBadge(
                                text = stringResource(R.string.v1_bot_group_chat_followup_badge, message.round),
                                tint = colors.categorySubscription,
                                container = colors.surfaceStrong,
                            )
                        }
                        if (message.mentions.isNotEmpty()) {
                            Text(
                                text = message.mentions.joinToString(" ") { "@$it" },
                                style = MCode.typography.caption,
                                color = colors.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (message.text.isNotBlank()) {
                    Text(
                        text = message.text,
                        style = MCode.typography.body,
                        color = colors.textPrimary,
                    )
                } else if (
                    message.status == BotGroupMessageStatus.QUEUED ||
                    message.status == BotGroupMessageStatus.RUNNING
                ) {
                    Text(
                        text = groupMessageStatusLabel(message.status),
                        style = MCode.typography.callout,
                        color = colors.textSecondary,
                    )
                }
                if (message.toolSummary.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.v1_bot_group_chat_tools_title),
                            style = MCode.typography.caption,
                            color = colors.textSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            message.toolSummary.take(3).forEach { tool ->
                                MBadge(
                                    text = listOfNotNull(tool.name, tool.status.takeIf { it.isNotBlank() }).joinToString(" · "),
                                    tint = colors.textSecondary,
                                    container = colors.surfaceStrong,
                                )
                            }
                            if (message.toolSummary.size > 3) {
                                MBadge(
                                    text = stringResource(R.string.v1_bot_group_chat_tools_more, message.toolSummary.size - 3),
                                    tint = colors.textTertiary,
                                    container = colors.surfaceMuted,
                                )
                            }
                        }
                    }
                }
                val errorText = message.error
                if (errorText != null && errorText.isNotBlank()) {
                    val tone =
                        when (message.status) {
                            BotGroupMessageStatus.FAILED -> MBannerTone.ERROR
                            BotGroupMessageStatus.PENDING_APPROVAL -> MBannerTone.WARNING
                            else -> MBannerTone.INFO
                        }
                    MInlineBanner(
                        text = errorText,
                        tone = tone,
                    )
                }
                if (retryable) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MPillButton(
                            text = stringResource(R.string.v1_bot_group_chat_retry),
                            onClick = onRetry,
                            enabled = !isGroupRunning,
                            leadingIcon = Icons.Rounded.Refresh,
                            contentDescription =
                                stringResource(
                                    R.string.v1_bot_group_chat_retry_cd,
                                    message.senderName ?: stringResource(R.string.v1_bot_group_bot_unknown),
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupSystemMessageCard(
    message: BotGroupMessage,
    label: String,
) {
    val colors = MCode.colors
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 320.dp)
                    .clip(RoundedCornerShape(MCode.radii.md))
                    .background(colors.surfaceMuted)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            MBadge(
                text = label,
                tint = colors.textSecondary,
                container = colors.surfaceStrong,
            )
            Text(
                text = message.text,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}
