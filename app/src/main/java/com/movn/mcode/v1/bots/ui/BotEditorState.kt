package com.movn.mcode.v1.bots.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotAvatar
import com.movn.mcode.core.model.DEFAULT_BOT_AVATAR_COLOR
import com.movn.mcode.core.model.DEFAULT_BOT_MASCOT_ID
import com.movn.mcode.core.model.ModelSelection
import com.movn.mcode.core.model.canonicalBotAvatarColor
import com.movn.mcode.core.model.canonicalBotMascotId
import com.movn.mcode.core.model.normalizeBotOutfitId
import com.movn.mcode.v1.bots.BotRepository
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget

internal data class BotEditorErrors(
    val name: String? = null,
    val workingDirectory: String? = null,
) {
    val hasErrors: Boolean get() = name != null || workingDirectory != null

    val firstMessage: String?
        get() = name ?: workingDirectory
}

/**
 * Snapshot-backed form state for the Bot editor.
 *
 * It is created once per `botId` and never keyed on the live Bot object: repository writes such as
 * saving memory or pinning update the Bot's `updatedAtMillis` and emit a new object, which must not
 * wipe what the user is currently typing.
 */
internal class BotEditorFormState(
    initialName: String,
    initialRole: String,
    initialTagline: String,
    initialAvatarIconId: String,
    initialAvatarColorId: String,
    initialAvatarCustomImagePath: String?,
    initialAvatarOutfitId: String?,
    initialAgent: AgentKind,
    initialTargetId: String?,
    initialModelSelection: ModelSelection?,
    initialSystemPrompt: String,
    initialWorkingDirectory: String,
    initialMemoryEnabled: Boolean,
) {
    var name by mutableStateOf(initialName)
    var role by mutableStateOf(initialRole)
    var tagline by mutableStateOf(initialTagline)
    var avatarIconId by mutableStateOf(initialAvatarIconId)
    var avatarColorId by mutableStateOf(initialAvatarColorId)
    var avatarCustomImagePath by mutableStateOf(initialAvatarCustomImagePath)
    var avatarOutfitId by mutableStateOf(initialAvatarOutfitId)
    var agent by mutableStateOf(initialAgent)
    var selectedTargetId by mutableStateOf(initialTargetId)
    var providerId by mutableStateOf(initialModelSelection?.providerId)
    var modelId by mutableStateOf(initialModelSelection?.modelId)
    var reasoningEffortId by mutableStateOf(initialModelSelection?.reasoningEffortId)
    var fastMode by mutableStateOf(initialModelSelection?.fastMode)
    var subAgentId by mutableStateOf(initialModelSelection?.agentId)
    var accountId by mutableStateOf(initialModelSelection?.accountId)
    var systemPrompt by mutableStateOf(initialSystemPrompt)
    var workingDirectory by mutableStateOf(initialWorkingDirectory)
    var memoryEnabled by mutableStateOf(initialMemoryEnabled)

    fun clearModelSelection() {
        providerId = null
        modelId = null
        reasoningEffortId = null
        fastMode = null
        subAgentId = null
        accountId = null
    }

    fun selectModel(
        provider: String?,
        model: String?,
    ) {
        providerId = provider
        modelId = model
        reasoningEffortId = null
        fastMode = null
    }

    fun toModelSelection(): ModelSelection? {
        if (
            providerId == null && modelId == null && reasoningEffortId == null &&
            fastMode == null && subAgentId == null && accountId == null
        ) {
            return null
        }
        return ModelSelection(
            accountId = accountId,
            providerId = providerId,
            modelId = modelId,
            reasoningEffortId = reasoningEffortId,
            fastMode = fastMode,
            agentId = subAgentId,
        )
    }

    fun validate(): BotEditorErrors {
        val trimmedName = name.trim()
        val nameError =
            when {
                trimmedName.isEmpty() -> "请输入 Bot 名称"
                trimmedName.length > BotRepository.MAX_NAME_CHARS ->
                    "Bot 名称不能超过 ${BotRepository.MAX_NAME_CHARS} 个字符"
                else -> null
            }
        val trimmedDirectory = workingDirectory.trim()
        val directoryError =
            when {
                trimmedDirectory.isEmpty() -> "请选择或填写工作目录"
                !WorkspaceFolders.isValidWorkspacePath(trimmedDirectory) -> "工作目录不能是根目录 /"
                else -> null
            }
        return BotEditorErrors(name = nameError, workingDirectory = directoryError)
    }

    fun toAvatar(): BotAvatar =
        BotAvatar(
            iconId = canonicalBotMascotId(avatarIconId),
            colorId = canonicalBotAvatarColor(avatarColorId),
            customImageRelativePath = avatarCustomImagePath,
            outfitId = normalizeBotOutfitId(avatarOutfitId),
        )

    fun buildUpdatedBot(
        liveBot: Bot,
        normalizedDirectory: String,
    ): Bot =
        liveBot.copy(
            name = name.trim(),
            role = role.trim().take(BotRepository.MAX_ROLE_CHARS),
            tagline = tagline.trim().takeIf { it.isNotEmpty() }?.take(BotRepository.MAX_TAGLINE_CHARS),
            avatar = toAvatar(),
            agent = agent,
            modelSelection = toModelSelection(),
            systemPrompt = systemPrompt.trim().take(BotRepository.MAX_SYSTEM_PROMPT_CHARS),
            workingDirectory = normalizedDirectory,
            memoryEnabled = memoryEnabled,
        )

    fun applySaved(bot: Bot) {
        name = bot.name
        role = bot.role
        tagline = bot.tagline.orEmpty()
        avatarIconId = canonicalBotMascotId(bot.avatar.iconId)
        avatarColorId = canonicalBotAvatarColor(bot.avatar.colorId)
        avatarCustomImagePath = bot.avatar.customImageRelativePath
        avatarOutfitId = normalizeBotOutfitId(bot.avatar.outfitId)
        agent = bot.agent
        providerId = bot.modelSelection?.providerId
        modelId = bot.modelSelection?.modelId
        reasoningEffortId = bot.modelSelection?.reasoningEffortId
        fastMode = bot.modelSelection?.fastMode
        subAgentId = bot.modelSelection?.agentId
        accountId = bot.modelSelection?.accountId
        systemPrompt = bot.systemPrompt
        workingDirectory = bot.workingDirectory
        memoryEnabled = bot.memoryEnabled
    }

    companion object {
        fun create(
            app: AndCodeApplication,
            bot: Bot?,
        ): BotEditorFormState {
            if (bot != null) {
                val targets = app.runtimeRegistry.targets.value
                val target = targets.firstOrNull { it.agent?.id == bot.agent.id }
                return BotEditorFormState(
                    initialName = bot.name,
                    initialRole = bot.role,
                    initialTagline = bot.tagline.orEmpty(),
                    initialAvatarIconId = canonicalBotMascotId(bot.avatar.iconId),
                    initialAvatarColorId = canonicalBotAvatarColor(bot.avatar.colorId),
                    initialAvatarCustomImagePath = bot.avatar.customImageRelativePath,
                    initialAvatarOutfitId = normalizeBotOutfitId(bot.avatar.outfitId),
                    initialAgent = bot.agent,
                    initialTargetId = target?.id,
                    initialModelSelection = bot.modelSelection,
                    initialSystemPrompt = bot.systemPrompt,
                    initialWorkingDirectory = bot.workingDirectory,
                    initialMemoryEnabled = bot.memoryEnabled,
                )
            }

            val targets = app.runtimeRegistry.targets.value.filter { it.agent != null }
            val selectedId = app.runtimeRegistry.selected.value?.id
            val selectedLocal =
                targets.firstOrNull { it.id == selectedId && runtimeTargetSelectable(it.state.value) }
            val connectedLocal = targets.firstOrNull { it.state.value is RuntimeState.Connected }
            val openCodeTarget = targets.firstOrNull { it.agent == LocalAgent.OPEN_CODE }
            val defaultTarget = selectedLocal ?: connectedLocal ?: openCodeTarget
            val defaultAgent =
                defaultTarget?.agent?.toAgentKind() ?: AgentKind.OPENCODE
            val defaultWorkspace = defaultCreateWorkspace(app, defaultTarget)
            return BotEditorFormState(
                initialName = "",
                initialRole = "",
                initialTagline = "",
                initialAvatarIconId = DEFAULT_BOT_MASCOT_ID,
                initialAvatarColorId = DEFAULT_BOT_AVATAR_COLOR,
                initialAvatarCustomImagePath = null,
                initialAvatarOutfitId = null,
                initialAgent = defaultAgent,
                initialTargetId = defaultTarget?.id,
                initialModelSelection = null,
                initialSystemPrompt = "",
                initialWorkingDirectory = defaultWorkspace,
                initialMemoryEnabled = true,
            )
        }

        private fun defaultCreateWorkspace(
            app: AndCodeApplication,
            defaultTarget: RuntimeTarget?,
        ): String {
            // New Bots always start in the phone's workspace (Download by default), never in the
            // Linux sandbox's internal /workspace mount.
            val settingsDefault = runCatching { app.settings.defaultWorkspacePath }.getOrNull()
            return WorkspaceFolders.sanitizedDefaultWorkspacePath(settingsDefault)
        }
    }
}
