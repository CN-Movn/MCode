package com.movn.mcode.v1.bots.group.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.ui.text.font.FontWeight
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
import com.movn.mcode.core.designsystem.component.MPrimaryButton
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
import com.movn.mcode.v1.bots.group.BotGroupRecipientPlan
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

    var input by rememberSaveable(groupId) { mutableStateOf("") }
    var broadcastRequested by rememberSaveable(groupId) { mutableStateOf(false) }
    var overflowOpen by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    val plan: BotGroupRecipientPlan? =
        remember(input, memberRefs, broadcastRequested) {
            if (memberRefs.isEmpty()) {
                null
            } else {
                BotGroupMentions.resolveRecipients(
                    text = input,
                    members = memberRefs,
                    broadcastRequested = broadcastRequested,
                )
            }
        }

    val canSend = !isRunning && input.isNotBlank() && members.size >= 2
    fun sendCurrent() {
        val text = input.trim()
        if (text.isEmpty() || isRunning) return
        when (val result = service.sendUserMessage(groupId, text, broadcast = broadcastRequested)) {
            is BotGroupSendResult.Accepted -> {
                input = ""
                broadcastRequested = false
            }
            is BotGroupSendResult.Rejected -> {
                notify(context.getString(R.string.v1_bot_group_chat_send_rejected, result.reason))
            }
        }
    }

    fun appendMention(botName: String) {
        val token = "@${botName.trim()} "
        input =
            when {
                input.isEmpty() -> token
                input.endsWith(" ") || input.endsWith("\n") -> input + token
                else -> "$input $token"
            }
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
                                size = 40.dp,
                            )
                            Spacer(Modifier.width(6.dp))
                            Box {
                                MFloatingIconButton(
                                    icon = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.v1_bot_group_chat_menu_cd),
                                    onClick = { overflowOpen = true },
                                    size = 40.dp,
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
                LaunchedEffect(messages.size, isRunning) {
                    if (messages.isNotEmpty()) {
                        listState.animateScrollToItem(messages.lastIndex)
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
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = MCode.spacing.screenHorizontal, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(messages, key = { it.id }) { message ->
                            when (message.role) {
                                BotGroupMessageRole.USER ->
                                    GroupUserMessageCard(message = message, memberNames = members.associate { it.id to it.name })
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
                            .background(colors.surfaceRaised)
                            .padding(horizontal = MCode.spacing.screenHorizontal, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (runState != null && (isRunning || runState.status == BotGroupRunStatus.FAILED)) {
                        BotGroupRunStateRow(
                            state = runState,
                            modifier = Modifier.fillMaxWidth(),
                            nameForBot = { id -> botsById[id]?.name ?: id },
                        )
                    }
                    GroupComposerPreview(
                        plan = plan,
                        memberNames = members.associate { it.id to it.name },
                        broadcastRequested = broadcastRequested,
                        onToggleBroadcast = { broadcastRequested = !broadcastRequested },
                    )
                    if (members.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            members.forEach { bot ->
                                MPillButton(
                                    text = "@${bot.name}",
                                    onClick = { appendMention(bot.name) },
                                    contentDescription = stringResource(R.string.v1_bot_group_chat_mention_chip_cd, bot.name),
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BotTextField(
                            value = input,
                            onValueChange = { input = it.take(BotGroupRepository.MAX_MESSAGE_CHARS) },
                            label = "",
                            placeholder = stringResource(R.string.v1_bot_group_chat_input_placeholder),
                            singleLine = false,
                            minLines = 1,
                            maxLines = 4,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        if (isRunning) {
                            MPrimaryButton(
                                text = stringResource(R.string.v1_bot_group_chat_stop),
                                onClick = { service.cancelGroupRun(groupId) },
                                leadingIcon = Icons.Rounded.Stop,
                            )
                        } else {
                            MPrimaryButton(
                                text = stringResource(R.string.v1_bot_group_chat_send),
                                onClick = ::sendCurrent,
                                enabled = canSend,
                                leadingIcon = Icons.AutoMirrored.Rounded.Send,
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.v1_bot_group_chat_composer_hint),
                        style = MCode.typography.caption,
                        color = colors.textTertiary,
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
private fun GroupComposerPreview(
    plan: BotGroupRecipientPlan?,
    memberNames: Map<String, String>,
    broadcastRequested: Boolean,
    onToggleBroadcast: () -> Unit,
) {
    val colors = MCode.colors
    val recipientsText =
        when {
            plan == null -> ""
            plan.recipientBotIds.isEmpty() -> stringResource(R.string.v1_bot_group_members_error_min)
            plan.broadcast -> {
                if (plan.defaultedToAllMembers) {
                    stringResource(R.string.v1_bot_group_chat_recipients_default)
                } else {
                    stringResource(R.string.v1_bot_group_chat_recipients_broadcast)
                }
            }
            else -> plan.recipientBotIds.joinToString(" · ") { id -> memberNames[id] ?: id }
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MCode.radii.md))
                .background(colors.surfaceMuted)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.v1_bot_group_chat_recipients_label),
                style = MCode.typography.caption,
                color = colors.textSecondary,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = recipientsText,
                style = MCode.typography.caption.copy(fontWeight = FontWeight.Medium),
                color = if (plan?.broadcast == true) colors.accent else colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            MPillButton(
                text = stringResource(R.string.v1_bot_group_chat_broadcast_toggle),
                onClick = onToggleBroadcast,
                selected = broadcastRequested,
            )
        }
    }
}

@Composable
private fun GroupUserMessageCard(
    message: BotGroupMessage,
    memberNames: Map<String, String>,
) {
    val colors = MCode.colors
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(bottom = 4.dp),
        ) {
            if (message.broadcast) {
                MBadge(
                    text = stringResource(R.string.v1_bot_group_chat_broadcast_badge),
                    tint = colors.accent,
                    container = colors.accentSoft,
                )
            }
            if (message.mentions.isNotEmpty()) {
                Text(
                    text = message.mentions.joinToString(" ") { id -> "@${memberNames[id] ?: id}" },
                    style = MCode.typography.caption,
                    color = colors.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = stringResource(R.string.v1_bot_group_chat_user_sender),
                style = MCode.typography.caption,
                color = colors.textSecondary,
            )
            Text(
                text = groupTimestampLabel(message.timestampMillis),
                style = MCode.typography.caption,
                color = colors.textTertiary,
            )
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth(0.88f)
                    .clip(RoundedCornerShape(MCode.radii.lg))
                    .background(colors.userBubble)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                text = message.text,
                style = MCode.typography.body,
                color = colors.userBubbleText,
            )
        }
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
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (senderBot != null) {
                BotGroupAvatar(app, senderBot, size = 34.dp)
            } else if (senderAgentBrand != null) {
                AgentBrandBadge(
                    agent = senderAgentBrand,
                    contentDescription = null,
                    size = 34.dp,
                )
            } else {
                MBotAvatar(
                    icon = Icons.Rounded.SmartToy,
                    size = 34.dp,
                    containerColor = colors.accentSoft,
                    contentColor = colors.accent,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = message.senderName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.v1_bot_group_bot_unknown),
                        style = MCode.typography.bodyStrong,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    message.durationMillis?.takeIf { it > 0 }?.let { ms ->
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = String.format(Locale.US, "%.1fs", ms / 1000.0),
                            style = MCode.typography.caption,
                            color = colors.textTertiary,
                        )
                    }
                }
                Text(
                    text =
                        listOfNotNull(
                            message.senderAgent?.takeIf { it.isNotBlank() },
                            message.senderModel?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.v1_bot_group_default_model),
                        ).joinToString(" · "),
                    style = MCode.typography.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            GroupMessageStatusBadge(status = message.status)
        }
        Spacer(Modifier.height(6.dp))
        Surface(
            modifier = Modifier.fillMaxWidth().padding(start = 42.dp),
            shape = RoundedCornerShape(MCode.radii.lg),
            color = colors.assistantBubble,
            contentColor = colors.textPrimary,
            border = BorderStroke(1.dp, colors.cardBorder),
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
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
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = groupTimestampLabel(message.timestampMillis),
                        style = MCode.typography.caption,
                        color = colors.textTertiary,
                    )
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
