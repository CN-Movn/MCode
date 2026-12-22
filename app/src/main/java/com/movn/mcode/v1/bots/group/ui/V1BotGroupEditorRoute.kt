package com.movn.mcode.v1.bots.group.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotGroup
import com.movn.mcode.core.model.BotGroupExecutionMode
import com.movn.mcode.core.model.BotGroupOrchestration
import com.movn.mcode.v1.bots.BotRepository
import com.movn.mcode.v1.bots.group.BotGroupRepository
import com.movn.mcode.v1.bots.group.BotGroupService
import com.movn.mcode.v1.bots.ui.BotEmptyHint
import com.movn.mcode.v1.bots.ui.BotSectionCard
import com.movn.mcode.v1.bots.ui.BotTextField
import com.movn.mcode.v1.bots.ui.MCodeConfirmDialog
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import kotlinx.coroutines.launch

/**
 * Root-callable create/edit screen for a multi-Bot group chat.
 *
 * Wiring (in the app root's NavHost):
 * - Bots tab "+" menu "Create group chat" → `v1/bots/group/edit` (`groupId = null`).
 * - Group row or chat edit button → `v1/bots/group/edit?groupId=...`.
 * - Saving (create or edit) returns to the previous page via [onBack].
 */
@Composable
fun V1BotGroupEditorRoute(
    app: AndCodeApplication,
    service: BotGroupService,
    groupId: String?,
    onBack: () -> Unit,
) {
    val preferences by app.preferences.state.collectAsState()
    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        BotGroupEditorScreen(
            app = app,
            service = service,
            groupId = groupId,
            onBack = onBack,
        )
    }
}

private class BotGroupEditorFormState(
    initialName: String,
    initialMemberIds: List<String>,
    initialOrchestration: BotGroupOrchestration,
) {
    var name by mutableStateOf(initialName)
    var memberIds by mutableStateOf(initialMemberIds)
    var mode by mutableStateOf(initialOrchestration.mode)
    var coordinatorBotId by mutableStateOf(
        initialOrchestration.coordinatorBotId?.takeIf { it in initialMemberIds }
            ?: initialMemberIds.firstOrNull(),
    )
    var timeoutMillis by mutableLongStateOf(initialOrchestration.turnTimeoutMillis)

    fun toOrchestration(): BotGroupOrchestration =
        BotGroupOrchestration(
            mode = mode,
            coordinatorBotId = coordinatorBotId?.takeIf { it in memberIds } ?: memberIds.firstOrNull(),
            turnTimeoutMillis = timeoutMillis,
        )

    fun toggleMember(botId: String) {
        val updated =
            when {
                botId in memberIds -> memberIds.filterNot { it == botId }
                memberIds.size >= BotGroupOrchestration.MAX_MEMBERS -> memberIds
                else -> memberIds + botId
            }
        memberIds = updated
        coordinatorBotId = coordinatorBotId?.takeIf { it in updated } ?: updated.firstOrNull()
    }

    fun setCoordinator(botId: String) {
        if (botId in memberIds) coordinatorBotId = botId
    }

    fun moveMember(botId: String, delta: Int) {
        val index = memberIds.indexOf(botId)
        if (index < 0) return
        val target = index + delta
        if (target !in memberIds.indices) return
        val mutable = memberIds.toMutableList()
        val moved = mutable.removeAt(index)
        mutable.add(target, moved)
        memberIds = mutable
    }

    fun applySaved(group: BotGroup) {
        name = group.name
        memberIds = group.memberBotIds
        mode = group.orchestration.mode
        coordinatorBotId =
            group.orchestration.coordinatorBotId?.takeIf { it in group.memberBotIds }
                ?: group.memberBotIds.firstOrNull()
        timeoutMillis = group.orchestration.turnTimeoutMillis
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BotGroupEditorScreen(
    app: AndCodeApplication,
    service: BotGroupService,
    groupId: String?,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val groups by service.groups.collectAsState()
    val allBots by app.bots.bots.collectAsState()
    val loadError by service.loadError.collectAsState()
    val bootGroup = remember(groupId) { groupId?.let { service.group(it) } }
    val liveGroup = groupId?.let { id -> groups.firstOrNull { it.id == id } }
    val initialGroup = liveGroup ?: bootGroup
    val groupMissing = groupId != null && liveGroup == null
    val form =
        remember(groupId) {
            BotGroupEditorFormState(
                initialName = initialGroup?.name.orEmpty(),
                initialMemberIds = initialGroup?.memberBotIds.orEmpty(),
                initialOrchestration = initialGroup?.orchestration ?: BotGroupOrchestration(),
            )
        }
    var validationAttempted by remember(groupId) { mutableStateOf(false) }
    var showDeleteDialog by remember(groupId) { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    val trimmedName = form.name.trim()
    val nameError =
        when {
            trimmedName.isEmpty() -> context.getString(R.string.v1_bot_group_name_error_empty)
            trimmedName.length > BotGroupRepository.MAX_GROUP_NAME_CHARS ->
                context.getString(R.string.v1_bot_group_name_error_long, BotGroupRepository.MAX_GROUP_NAME_CHARS)
            else -> null
        }
    val membersError =
        when {
            form.memberIds.size < BotGroupOrchestration.MIN_MEMBERS ->
                context.getString(R.string.v1_bot_group_members_error_min)
            form.memberIds.size > BotGroupOrchestration.MAX_MEMBERS ->
                context.getString(R.string.v1_bot_group_members_error_max, BotGroupOrchestration.MAX_MEMBERS)
            form.memberIds.distinct().size != form.memberIds.size ->
                context.getString(R.string.v1_bot_group_members_error_min)
            else -> null
        }
    val mentionTokens = form.memberIds.mapNotNull { id -> allBots.firstOrNull { it.id == id } }.map { "@${it.name.trim()}" }
    val availableBots =
        allBots
            .filterNot { it.id in form.memberIds }
            .sortedWith(compareBy<Bot> { it.archived }.thenBy { it.name.lowercase() })

    fun saveCurrent(): BotGroup? {
        validationAttempted = true
        val nameProblem = nameError
        if (nameProblem != null) {
            notify(nameProblem)
            return null
        }
        val membersProblem = membersError
        if (membersProblem != null) {
            notify(membersProblem)
            return null
        }
        return try {
            if (groupId == null) {
                val created = service.createGroup(trimmedName, form.memberIds, form.toOrchestration())
                form.applySaved(created)
                created
            } else {
                val saved = service.updateGroup(groupId, trimmedName, form.memberIds, form.toOrchestration())
                if (saved == null) {
                    notify(context.getString(R.string.v1_bot_group_group_missing_body))
                    null
                } else {
                    form.applySaved(saved)
                    saved
                }
            }
        } catch (error: Exception) {
            val detail = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
            notify(context.getString(R.string.v1_bot_group_save_failed, detail))
            null
        }
    }

    val saveAction: () -> Unit = {
        if (saveCurrent() != null) {
            onBack()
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
            BotGroupTopBar(
                title =
                    stringResource(
                        if (groupId == null) {
                            R.string.v1_bot_group_editor_title_create
                        } else {
                            R.string.v1_bot_group_editor_title_edit
                        },
                    ),
                onBack = onBack,
                actions = {
                    if (!groupMissing) {
                        MPrimaryButton(
                            text = stringResource(R.string.v1_bot_group_save),
                            onClick = saveAction,
                            leadingIcon = Icons.Rounded.Check,
                        )
                    }
                },
            )
            if (groupMissing) {
                MEmptyState(
                    icon = Icons.Rounded.Groups,
                    title = stringResource(R.string.v1_bot_group_group_missing_title),
                    body = stringResource(R.string.v1_bot_group_group_missing_body),
                    actionLabel = stringResource(R.string.v1_bot_group_back),
                    onAction = onBack,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = MCode.spacing.screenHorizontal)
                            .padding(top = 4.dp, bottom = MCode.spacing.xxl),
                    verticalArrangement = Arrangement.spacedBy(MCode.spacing.lg),
                ) {
                    if (!loadError.isNullOrBlank()) {
                        MInlineBanner(
                            title = stringResource(R.string.v1_bot_group_chat_store_error_title),
                            text = loadError.orEmpty(),
                            tone = MBannerTone.WARNING,
                            actionLabel = stringResource(R.string.v1_bot_group_chat_reload_store),
                            onAction = { service.reloadFromDisk() },
                        )
                    }
                    if (groupId == null) {
                        MInlineBanner(
                            title = stringResource(R.string.v1_bot_group_new_group_info_title),
                            text = stringResource(R.string.v1_bot_group_new_group_info_body),
                            tone = MBannerTone.INFO,
                        )
                    }

                    if (liveGroup != null) {
                        BotSectionCard(
                            title = stringResource(R.string.v1_bot_group_actions_title),
                            subtitle = stringResource(R.string.v1_bot_group_actions_subtitle),
                            icon = Icons.Rounded.Settings,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MPillButton(
                                    text =
                                        stringResource(
                                            if (liveGroup.pinned) {
                                                R.string.v1_bot_group_unpin
                                            } else {
                                                R.string.v1_bot_group_pin
                                            },
                                        ),
                                    onClick = {
                                        val next = !liveGroup.pinned
                                        val ok = service.setPinned(liveGroup.id, next)
                                        notify(
                                            context.getString(
                                                when {
                                                    !ok -> R.string.v1_bot_group_action_failed
                                                    next -> R.string.v1_bot_group_pinned
                                                    else -> R.string.v1_bot_group_unpinned
                                                },
                                            ),
                                        )
                                    },
                                    selected = liveGroup.pinned,
                                    leadingIcon = Icons.Rounded.PushPin,
                                    modifier = Modifier.weight(1f),
                                    height = 44.dp,
                                    horizontalPadding = 4.dp,
                                    borderColor = if (liveGroup.pinned) colors.accent else colors.cardBorder,
                                )
                                MPillButton(
                                    text =
                                        stringResource(
                                            if (liveGroup.archived) {
                                                R.string.v1_bot_group_unarchive
                                            } else {
                                                R.string.v1_bot_group_archive
                                            },
                                        ),
                                    onClick = {
                                        val next = !liveGroup.archived
                                        val ok = service.setArchived(liveGroup.id, next)
                                        notify(
                                            context.getString(
                                                when {
                                                    !ok -> R.string.v1_bot_group_action_failed
                                                    next -> R.string.v1_bot_group_archived
                                                    else -> R.string.v1_bot_group_unarchived
                                                },
                                            ),
                                        )
                                    },
                                    selected = liveGroup.archived,
                                    leadingIcon = Icons.Rounded.Archive,
                                    modifier = Modifier.weight(1f),
                                    height = 44.dp,
                                    horizontalPadding = 4.dp,
                                    borderColor = if (liveGroup.archived) colors.accent else colors.cardBorder,
                                )
                                MPillButton(
                                    text = stringResource(R.string.v1_bot_group_delete),
                                    onClick = { showDeleteDialog = true },
                                    leadingIcon = Icons.Rounded.Delete,
                                    modifier = Modifier.weight(1f),
                                    height = 44.dp,
                                    horizontalPadding = 4.dp,
                                    containerColor = colors.error,
                                    contentColor = colors.onAccent,
                                    borderColor = colors.error,
                                )
                            }
                            Text(
                                text = stringResource(R.string.v1_bot_group_actions_hint),
                                style = MCode.typography.caption,
                                color = colors.textTertiary,
                            )
                        }
                    }

                    BotSectionCard(
                        title = stringResource(R.string.v1_bot_group_name_label),
                        icon = Icons.Rounded.Groups,
                    ) {
                        BotTextField(
                            value = form.name,
                            onValueChange = { form.name = it.take(BotGroupRepository.MAX_GROUP_NAME_CHARS) },
                            label = stringResource(R.string.v1_bot_group_name_label),
                            placeholder = stringResource(R.string.v1_bot_group_name_placeholder),
                            isError = validationAttempted && nameError != null,
                            supportingText =
                                (if (validationAttempted) nameError else null)
                                    ?: stringResource(
                                        R.string.v1_bot_group_name_counter,
                                        form.name.length,
                                        BotGroupRepository.MAX_GROUP_NAME_CHARS,
                                    ),
                        )
                    }

                    BotSectionCard(
                        title = stringResource(R.string.v1_bot_group_members_title),
                        subtitle = stringResource(R.string.v1_bot_group_members_subtitle),
                        icon = Icons.Rounded.Groups,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.v1_bot_group_selected_title),
                                style = MCode.typography.subhead,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            MBadge(
                                text = stringResource(R.string.v1_bot_group_members_count, form.memberIds.size),
                                tint = colors.accent,
                                container = colors.accentSoft,
                            )
                        }
                        if (validationAttempted && membersError != null) {
                            Text(
                                text = membersError,
                                style = MCode.typography.footnote,
                                color = colors.error,
                            )
                        }
                        if (form.memberIds.isEmpty()) {
                            BotEmptyHint(stringResource(R.string.v1_bot_group_selected_empty))
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                form.memberIds.forEachIndexed { index, botId ->
                                    val bot = allBots.firstOrNull { it.id == botId }
                                    if (bot != null) {
                                        GroupSelectedMemberRow(
                                            app = app,
                                            bot = bot,
                                            index = index,
                                            isCoordinator = form.coordinatorBotId == botId,
                                            canMoveUp = index > 0,
                                            canMoveDown = index < form.memberIds.lastIndex,
                                            onMoveUp = { form.moveMember(bot.id, -1) },
                                            onMoveDown = { form.moveMember(bot.id, +1) },
                                            onRemove = { form.toggleMember(bot.id) },
                                        )
                                    } else {
                                        GroupMissingMemberRow(
                                            index = index,
                                            canMoveUp = index > 0,
                                            canMoveDown = index < form.memberIds.lastIndex,
                                            onMoveUp = { form.moveMember(botId, -1) },
                                            onMoveDown = { form.moveMember(botId, +1) },
                                            onRemove = { form.toggleMember(botId) },
                                        )
                                    }
                                }
                            }
                        }

                        if (form.memberIds.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.v1_bot_group_coordinator_label),
                                style = MCode.typography.subhead,
                                color = colors.textSecondary,
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                form.memberIds.forEach { botId ->
                                    val bot = allBots.firstOrNull { it.id == botId } ?: return@forEach
                                    MPillButton(
                                        text = bot.name.trim().ifBlank { stringResource(R.string.v1_bot_group_bot_unknown) },
                                        onClick = { form.setCoordinator(botId) },
                                        selected = form.coordinatorBotId == botId,
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.v1_bot_group_coordinator_desc),
                                style = MCode.typography.footnote,
                                color = colors.textSecondary,
                            )
                        }

                        MInlineBanner(
                            title = stringResource(R.string.v1_bot_group_mention_hint_title),
                            text = stringResource(R.string.v1_bot_group_mention_hint_body),
                            tone = MBannerTone.INFO,
                        )
                        if (mentionTokens.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                mentionTokens.forEach { token ->
                                    MBadge(
                                        text = token,
                                        tint = colors.accent,
                                        container = colors.accentSoft,
                                    )
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.v1_bot_group_add_member),
                            style = MCode.typography.subhead,
                            color = colors.textSecondary,
                        )
                        if (availableBots.isEmpty()) {
                            BotEmptyHint(
                                stringResource(
                                    if (allBots.isEmpty()) {
                                        R.string.v1_bot_group_no_bots
                                    } else {
                                        R.string.v1_bot_group_all_bots_added
                                    },
                                ),
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                availableBots.forEach { bot ->
                                    GroupAvailableMemberRow(
                                        app = app,
                                        bot = bot,
                                        canAdd = form.memberIds.size < BotGroupOrchestration.MAX_MEMBERS,
                                        onAdd = { form.toggleMember(bot.id) },
                                    )
                                }
                            }
                        }
                    }

                    BotSectionCard(
                        title = stringResource(R.string.v1_bot_group_orchestration_title),
                        subtitle = stringResource(R.string.v1_bot_group_orchestration_subtitle),
                        icon = Icons.Rounded.Tune,
                    ) {
                        Text(
                            text = stringResource(R.string.v1_bot_group_mode_label),
                            style = MCode.typography.subhead,
                            color = colors.textSecondary,
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MPillButton(
                                text = stringResource(R.string.v1_bot_group_mode_sequential),
                                onClick = { form.mode = BotGroupExecutionMode.SEQUENTIAL },
                                selected = form.mode == BotGroupExecutionMode.SEQUENTIAL,
                            )
                            MPillButton(
                                text = stringResource(R.string.v1_bot_group_mode_parallel),
                                onClick = { form.mode = BotGroupExecutionMode.PARALLEL },
                                selected = form.mode == BotGroupExecutionMode.PARALLEL,
                            )
                        }
                        Text(
                            text =
                                stringResource(
                                    if (form.mode == BotGroupExecutionMode.PARALLEL) {
                                        R.string.v1_bot_group_mode_parallel_desc
                                    } else {
                                        R.string.v1_bot_group_mode_sequential_desc
                                    },
                                ),
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                        Text(
                            text = stringResource(R.string.v1_bot_group_rounds_hint),
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                        GroupNumberStepper(
                            title = stringResource(R.string.v1_bot_group_timeout_label),
                            description = stringResource(R.string.v1_bot_group_timeout_desc),
                            valueText =
                                stringResource(
                                    R.string.v1_bot_group_timeout_value,
                                    (form.timeoutMillis / 1_000L).coerceAtLeast(1L).toInt(),
                                ),
                            canDecrease = form.timeoutMillis > TIMEOUT_STEP_MILLIS,
                            canIncrease = form.timeoutMillis < BotGroupOrchestration.MAX_TURN_TIMEOUT_MILLIS,
                            onDecrease = {
                                form.timeoutMillis =
                                    (form.timeoutMillis - TIMEOUT_STEP_MILLIS)
                                        .coerceAtLeast(TIMEOUT_STEP_MILLIS)
                            },
                            onIncrease = {
                                form.timeoutMillis =
                                    (form.timeoutMillis + TIMEOUT_STEP_MILLIS)
                                        .coerceAtMost(BotGroupOrchestration.MAX_TURN_TIMEOUT_MILLIS)
                            },
                        )
                    }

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

        if (showDeleteDialog && liveGroup != null) {
            MCodeConfirmDialog(
                title = stringResource(R.string.v1_bot_group_delete_confirm_title),
                text = stringResource(R.string.v1_bot_group_delete_confirm_text, liveGroup.name),
                confirmLabel = stringResource(R.string.v1_bot_group_delete_confirm_action),
                confirmColor = colors.error,
                dismissLabel = stringResource(R.string.v1_bot_group_cancel),
                onConfirm = {
                    val deleted = service.deleteGroup(liveGroup.id)
                    showDeleteDialog = false
                    if (deleted) {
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
private fun GroupSelectedMemberRow(
    app: AndCodeApplication,
    bot: Bot,
    index: Int,
    isCoordinator: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = MCode.colors
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MCode.radii.md))
                .background(colors.surfaceMuted)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(MCode.radii.md))
                .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = (index + 1).toString(),
                style = MCode.typography.caption,
                color = colors.accent,
            )
        }
        Spacer(Modifier.width(8.dp))
        BotGroupAvatar(bot, size = 38.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = bot.name,
                    style = MCode.typography.bodyStrong,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isCoordinator) {
                    MBadge(
                        text = stringResource(R.string.v1_bot_group_coordinator_badge),
                        tint = colors.accent,
                        container = colors.accentSoft,
                    )
                }
            }
            Text(
                text = listOfNotNull(bot.role.takeIf { it.isNotBlank() }, botAgentModelMeta(bot)).joinToString(" · "),
                style = MCode.typography.caption,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        GroupIconAction(
            icon = Icons.Rounded.KeyboardArrowUp,
            contentDescription = stringResource(R.string.v1_bot_group_move_up),
            onClick = onMoveUp,
            enabled = canMoveUp,
        )
        GroupIconAction(
            icon = Icons.Rounded.KeyboardArrowDown,
            contentDescription = stringResource(R.string.v1_bot_group_move_down),
            onClick = onMoveDown,
            enabled = canMoveDown,
        )
        GroupIconAction(
            icon = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.v1_bot_group_remove_member),
            onClick = onRemove,
            tint = colors.error,
        )
    }
}

@Composable
private fun GroupMissingMemberRow(
    index: Int,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = MCode.colors
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MCode.radii.md))
                .background(colors.errorSoft)
                .border(1.dp, colors.error, RoundedCornerShape(MCode.radii.md))
                .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.surfaceStrong),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = (index + 1).toString(),
                style = MCode.typography.caption,
                color = colors.textSecondary,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.v1_bot_group_bot_unknown),
                style = MCode.typography.bodyStrong,
                color = colors.error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        GroupIconAction(
            icon = Icons.Rounded.KeyboardArrowUp,
            contentDescription = stringResource(R.string.v1_bot_group_move_up),
            onClick = onMoveUp,
            enabled = canMoveUp,
        )
        GroupIconAction(
            icon = Icons.Rounded.KeyboardArrowDown,
            contentDescription = stringResource(R.string.v1_bot_group_move_down),
            onClick = onMoveDown,
            enabled = canMoveDown,
        )
        GroupIconAction(
            icon = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.v1_bot_group_remove_member),
            onClick = onRemove,
            tint = colors.error,
        )
    }
}

@Composable
private fun GroupAvailableMemberRow(
    app: AndCodeApplication,
    bot: Bot,
    canAdd: Boolean,
    onAdd: () -> Unit,
) {
    val colors = MCode.colors
    val shape = RoundedCornerShape(MCode.radii.md)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Color.Transparent)
                .border(1.dp, colors.cardBorder, shape)
                .clickable(enabled = canAdd, onClick = onAdd)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BotGroupAvatar(bot, size = 38.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = bot.name,
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = groupMemberSubtitle(bot, botModelLabel(bot)),
                style = MCode.typography.caption,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        GroupIconAction(
            icon = Icons.Rounded.Add,
            contentDescription = stringResource(R.string.v1_bot_group_add_member),
            onClick = onAdd,
            enabled = canAdd,
            tint = colors.accent,
        )
    }
}

private const val TIMEOUT_STEP_MILLIS = 15_000L
