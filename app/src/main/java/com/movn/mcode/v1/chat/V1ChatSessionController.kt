package com.movn.mcode.v1.chat

import com.yugahashimoto.andcode.core.api.OpenCodeAgent
import com.yugahashimoto.andcode.core.api.PromptAttachment
import com.yugahashimoto.andcode.data.repository.PreviewCatalog
import com.yugahashimoto.andcode.data.repository.RuntimeCatalogRepository
import com.yugahashimoto.andcode.data.settings.DraftStore
import com.yugahashimoto.andcode.feature.chat.MODEL_SWITCH_WHILE_RUNNING_MESSAGE
import com.yugahashimoto.andcode.feature.chat.ChatContinuation
import com.yugahashimoto.andcode.feature.chat.ChatUiState
import com.yugahashimoto.andcode.feature.chat.ChatViewModel
import com.yugahashimoto.andcode.feature.chat.SupersededSession
import com.yugahashimoto.andcode.feature.chat.V1ChatModelConfig
import com.yugahashimoto.andcode.feature.chat.continuationSupersededSessions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** A carried conversation waiting for the target runtime's chat ViewModel to receive it. */
data class PendingChatContinuation(
    val targetRuntimeId: String,
    val continuation: ChatContinuation,
    val config: V1ChatModelConfig? = null,
    val createdAt: Long = 0L,
)

/** The staged model picker configuration; nothing here is committed until confirmation succeeds. */
data class V1ChatPickerDraft(
    val targetRuntimeId: String? = null,
    val config: V1ChatModelConfig = V1ChatModelConfig(),
)

data class V1ChatSessionControllerState(
    val committedRuntimeId: String? = null,
    val committedConfig: V1ChatModelConfig? = null,
    val draft: V1ChatPickerDraft? = null,
    val pendingContinuations: Map<String, PendingChatContinuation> = emptyMap(),
    val previews: Map<String, PreviewCatalog> = emptyMap(),
    val lastResult: V1ChatConfirmationResult? = null,
)

sealed interface V1ChatConfirmationResult {
    data class Applied(
        val runtimeId: String,
        val config: V1ChatModelConfig,
    ) : V1ChatConfirmationResult

    data class Switched(
        val runtimeId: String,
        val pendingContinuation: PendingChatContinuation,
    ) : V1ChatConfirmationResult

    data class Failed(
        val message: String,
    ) : V1ChatConfirmationResult
}

/**
 * Testable coordinator for model/configuration changes and cross-runtime conversation handoff.
 *
 * The picker only stages a [V1ChatPickerDraft]. [confirm] is the single commit point:
 * - same runtime: [ChatViewModel.applyModelConfiguration] validates and applies atomically;
 * - another runtime: a [PendingChatContinuation] is captured and queued for that runtime while the
 *   root switches selection, so the visible conversation follows the user instead of resetting;
 * - a reply in flight rejects the change without touching the ViewModel or the in-flight task.
 *
 * The controller has no Compose dependency. Callers wire [consumeAndApply] when the selected
 * runtime's ChatViewModel becomes active, and pass [refreshRuntime]'s callback to perform the
 * actual runtime selection.
 */
class V1ChatSessionController(
    private val previewRepository: RuntimeCatalogRepository? = null,
    private val previewLoader: (suspend (String) -> Result<PreviewCatalog>)? = null,
    private val draftStore: DraftStore? = null,
    private val runtimeLabel: (String) -> String = { it },
    private val directoryForSwitch: (ChatUiState, String?, String) -> String? = { state, _, _ ->
        state.sessionDirectory ?: state.selectedWorkspacePath
    },
    private val now: () -> Long = { System.currentTimeMillis() },
    initialRuntimeId: String? = null,
    initialConfig: V1ChatModelConfig? = null,
) {
    private val _state =
        MutableStateFlow(
            V1ChatSessionControllerState(
                committedRuntimeId = initialRuntimeId,
                committedConfig = initialConfig,
            ),
        )
    val state: StateFlow<V1ChatSessionControllerState> = _state.asStateFlow()

    /** Live preview catalogues owned by the repository, when one is wired. */
    val previewCatalogs: StateFlow<Map<String, PreviewCatalog>>?
        get() = previewRepository?.previewCatalogs

    fun syncCommitted(
        runtimeId: String?,
        config: V1ChatModelConfig,
    ) {
        _state.update { current ->
            current.copy(
                committedRuntimeId = runtimeId ?: current.committedRuntimeId,
                committedConfig = config.normalized(),
            )
        }
    }

    fun beginPicker(
        targetRuntimeId: String? = _state.value.committedRuntimeId,
        config: V1ChatModelConfig? = _state.value.committedConfig,
    ): V1ChatPickerDraft {
        val draft =
            V1ChatPickerDraft(
                targetRuntimeId = targetRuntimeId,
                config = (config ?: V1ChatModelConfig()).normalized(),
            )
        _state.update { it.copy(draft = draft, lastResult = null) }
        return draft
    }

    fun chooseRuntime(runtimeId: String) {
        _state.update { current ->
            val draft =
                current.draft
                    ?: V1ChatPickerDraft(
                        targetRuntimeId = runtimeId,
                        config = current.committedConfig ?: V1ChatModelConfig(),
                    )
            current.copy(draft = draft.copy(targetRuntimeId = runtimeId), lastResult = null)
        }
    }

    fun chooseConfig(config: V1ChatModelConfig) {
        _state.update { current ->
            val draft =
                current.draft
                    ?: V1ChatPickerDraft(
                        targetRuntimeId = current.committedRuntimeId,
                        config = current.committedConfig ?: V1ChatModelConfig(),
                    )
            current.copy(draft = draft.copy(config = config.normalized()), lastResult = null)
        }
    }

    /**
     * Discards the staged picker draft without touching the committed configuration, any pending
     * continuation, the ViewModel, or the active runtime selection.
     */
    fun cancelPicker() {
        _state.update { it.copy(draft = null, lastResult = null) }
    }

    fun previewFor(runtimeId: String): PreviewCatalog? =
        previewRepository?.previewCatalogs?.value?.get(runtimeId) ?: _state.value.previews[runtimeId]

    /**
     * Loads [runtimeId]'s preview catalogue without selecting it. On failure the previous preview
     * data is retained and the error is exposed on the preview state.
     */
    suspend fun refreshPreview(runtimeId: String): Result<PreviewCatalog> {
        val result =
            try {
                when {
                    previewLoader != null -> previewLoader.invoke(runtimeId)
                    previewRepository != null -> previewRepository.previewCatalog(runtimeId)
                    else -> Result.failure(IllegalStateException("未配置模型目录预览加载器"))
                }
            } catch (cancellation: kotlinx.coroutines.CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                Result.failure(error)
            }
        result
            .onSuccess { preview -> _state.update { it.copy(previews = it.previews + (runtimeId to preview)) } }
            .onFailure { error ->
                val repositoryPreview = previewRepository?.previewCatalogs?.value?.get(runtimeId)
                val fallback =
                    repositoryPreview
                        ?: (_state.value.previews[runtimeId] ?: PreviewCatalog(runtimeId = runtimeId)).copy(
                            loading = false,
                            providersLoading = false,
                            agentsLoading = false,
                            providersError =
                                _state.value.previews[runtimeId]?.providersError
                                    ?: error.message?.takeIf { it.isNotBlank() }
                                    ?: "无法加载模型目录",
                        )
                _state.update { it.copy(previews = it.previews + (runtimeId to fallback)) }
            }
        return result
    }

    /**
     * Pure validation of a configuration against internal consistency and, when available, a
     * target runtime's [PreviewCatalog]. Returns a human-readable failure message or null.
     */
    fun validateConfiguration(
        config: V1ChatModelConfig,
        preview: PreviewCatalog? = previewForCurrentDraft()?.takeIf { it.loadedOrPartiallyLoaded() },
    ): String? {
        val normalized = config.normalized()
        if ((normalized.providerId == null) != (normalized.modelId == null)) {
            return "模型选择不完整：请同时选择服务与模型"
        }
        if (normalized.variant != null && (normalized.providerId == null || normalized.modelId == null)) {
            return "未选择模型时无法设置思考强度"
        }
        if (preview != null && preview.providers.all.isNotEmpty() && normalized.providerId != null && normalized.modelId != null) {
            val provider =
                preview.providers.all.firstOrNull { it.id == normalized.providerId }
                    ?: return "所选服务不在目标运行环境的模型目录中"
            val model =
                provider.models[normalized.modelId]
                    ?: return "所选模型不在目标运行环境的模型目录中"
            if (normalized.variant != null) {
                if (model.variants.isEmpty()) return "所选模型不支持思考强度"
                if (normalized.variant !in model.variants.keys) return "所选模型不支持该思考强度"
            }
            val fastTier = normalized.fastServiceTier ?: model.codexFastServiceTier
            if (normalized.fastMode == true && fastTier.isNullOrBlank()) return "所选模型不支持快速模式"
        }
        if (
            preview != null &&
            preview.agents.isNotEmpty() &&
            normalized.agentId != null &&
            preview.agents.none { it.name == normalized.agentId }
        ) {
            return "所选智能体不在目标运行环境的可用列表中"
        }
        return null
    }

    private fun previewForCurrentDraft(): PreviewCatalog? =
        _state.value.draft?.targetRuntimeId?.let(::previewFor)

    private fun PreviewCatalog.loadedOrPartiallyLoaded(): Boolean =
        providersLoaded || agentsLoaded || providers.all.isNotEmpty() || agents.isNotEmpty()

    /**
     * Captures the visible conversation from [ChatViewModel] as a continuation for
     * [targetRuntimeId], merging any earlier unconsumed handoff chain so repeated switches before
     * the first send still supersede every origin session once.
     */
    fun captureContinuation(
        chatViewModel: ChatViewModel,
        targetRuntimeId: String,
        draftText: String? = null,
        config: V1ChatModelConfig? = null,
    ): PendingChatContinuation {
        val chatState = chatViewModel.uiState.value
        val sourceRuntimeId = chatViewModel.runtimeId ?: _state.value.committedRuntimeId
        val sourceLabel =
            chatViewModel.carriedContinuationSourceLabel(runtimeLabel(sourceRuntimeId.orEmpty()))
        return captureContinuation(
            chatState = chatState,
            sourceRuntimeId = sourceRuntimeId,
            targetRuntimeId = targetRuntimeId,
            draftText = draftText,
            config = config,
            pendingSupersededSessions = chatViewModel.pendingSupersededSessions(),
            sourceLabelOverride = sourceLabel,
        )
    }

    fun captureContinuation(
        chatState: ChatUiState,
        sourceRuntimeId: String?,
        targetRuntimeId: String,
        draftText: String? = null,
        config: V1ChatModelConfig? = null,
        pendingSupersededSessions: List<SupersededSession> = emptyList(),
        sourceLabelOverride: String? = null,
    ): PendingChatContinuation {
        val existingPending = sourceRuntimeId?.let { _state.value.pendingContinuations[it] }
        val existingContinuation = existingPending?.continuation
        val messages = chatState.messages.ifEmpty { existingContinuation?.messages.orEmpty() }
        val earlySuperseded =
            buildList {
                addAll(pendingSupersededSessions)
                addAll(continuationSupersededSessions(existingContinuation))
                addAll(existingContinuation?.supersededSessions.orEmpty())
                chatState.sessionId
                    ?.takeIf { it.isNotBlank() }
                    ?.let { add(SupersededSession(sourceRuntimeId, it)) }
            }.filter { it.sessionId.isNotBlank() }.distinctBy { it.sessionId }
        val carriedSourceSessionId = chatState.sessionId?.takeIf { it.isNotBlank() }
        val carriedSourceRuntimeId =
            if (carriedSourceSessionId != null) {
                sourceRuntimeId
            } else {
                existingContinuation?.sourceRuntimeId ?: sourceRuntimeId
            }
        val sourceLabel =
            sourceLabelOverride?.takeIf { it.isNotBlank() }
                ?: existingContinuation?.sourceLabel?.takeIf { it.isNotBlank() }
                ?: runtimeLabel(sourceRuntimeId.orEmpty())
        val title = chatState.sessionTitle.ifBlank { existingContinuation?.title.orEmpty() }
        val directory =
            directoryForSwitch(chatState, sourceRuntimeId, targetRuntimeId)
                ?: existingContinuation?.directory
        val draft =
            draftText?.takeIf { it.isNotBlank() }
                ?: chatState.restoredDraft?.takeIf { it.isNotBlank() }
                ?: chatState.sessionId?.let { id -> draftStore?.load(id)?.text?.takeIf { it.isNotBlank() } }
                ?: existingContinuation?.draft?.takeIf { it.isNotBlank() }
        val attachments: List<PromptAttachment> =
            chatState.attachments.ifEmpty { existingContinuation?.attachments.orEmpty() }
        val imagePreviews =
            chatState.imagePreviews.ifEmpty { existingContinuation?.imagePreviews.orEmpty() }
        val continuation =
            ChatContinuation(
                messages = messages,
                sourceLabel = sourceLabel,
                title = title,
                directory = directory,
                sourceSessionId = carriedSourceSessionId,
                sourceRuntimeId = carriedSourceRuntimeId,
                supersededSessions = earlySuperseded,
                draft = draft,
                attachments = attachments,
                imagePreviews = imagePreviews,
            )
        return PendingChatContinuation(
            targetRuntimeId = targetRuntimeId,
            continuation = continuation,
            config = config?.normalized(),
            createdAt = now(),
        )
    }

    fun storePendingContinuation(pending: PendingChatContinuation) {
        _state.update { current ->
            current.copy(pendingContinuations = current.pendingContinuations + (pending.targetRuntimeId to pending))
        }
    }

    fun pendingContinuation(runtimeId: String): PendingChatContinuation? =
        _state.value.pendingContinuations[runtimeId]

    /** Removes and returns the queued continuation for [runtimeId], if any. */
    fun consumeContinuation(runtimeId: String): PendingChatContinuation? {
        val pending = _state.value.pendingContinuations[runtimeId] ?: return null
        _state.update { it.copy(pendingContinuations = it.pendingContinuations - runtimeId) }
        return pending
    }

    fun discardPendingContinuation(runtimeId: String): PendingChatContinuation? =
        consumeContinuation(runtimeId)

    /**
     * Commits the staged picker draft. Cross-runtime confirmation queues a continuation and calls
     * [switchRuntime]; the actual continuation is delivered by [consumeAndApply] once the target
     * runtime's ViewModel is active. Failed validation or a failed switch leaves the committed
     * configuration and the active conversation untouched.
     */
    suspend fun confirm(
        chatViewModel: ChatViewModel,
        switchRuntime: (String) -> Boolean = { true },
        draftText: String? = null,
    ): V1ChatConfirmationResult {
        val snapshot = _state.value
        val draft = snapshot.draft ?: return fail("未选择模型配置")
        val targetRuntimeId =
            draft.targetRuntimeId?.takeIf { it.isNotBlank() }
                ?: snapshot.committedRuntimeId
                ?: chatViewModel.runtimeId
                ?: return fail("未选择运行环境")
        val sourceRuntimeId = chatViewModel.runtimeId ?: snapshot.committedRuntimeId
        if (chatViewModel.uiState.value.isRunning) {
            return fail(MODEL_SWITCH_WHILE_RUNNING_MESSAGE)
        }
        val config = draft.config.normalized()
        validateConfiguration(config, preview = null)?.let { return fail(it) }
        if (targetRuntimeId == sourceRuntimeId) {
            val preview =
                snapshot.previews[targetRuntimeId]
                    ?: previewRepository?.previewCatalogs?.value?.get(targetRuntimeId)
            if (preview != null) {
                validateConfiguration(config, preview)?.let { return fail(it) }
            }
            val result = chatViewModel.applyModelConfiguration(config)
            if (result.isFailure) {
                return fail(result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() } ?: "切换模型失败")
            }
            val applied = V1ChatConfirmationResult.Applied(targetRuntimeId, config)
            _state.update {
                it.copy(
                    committedRuntimeId = targetRuntimeId,
                    committedConfig = config,
                    draft = null,
                    lastResult = applied,
                )
            }
            return applied
        }
        var preview =
            snapshot.previews[targetRuntimeId]
                ?: previewRepository?.previewCatalogs?.value?.get(targetRuntimeId)
        val needsPreviewLoad =
            preview == null ||
                (preview.error != null && preview.providers.all.isEmpty() && preview.agents.isEmpty())
        if (needsPreviewLoad && (previewLoader != null || previewRepository != null)) {
            val loaded = refreshPreview(targetRuntimeId)
            if (loaded.isFailure) {
                return fail(
                    loaded.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                        ?: preview?.error?.takeIf { it.isNotBlank() }
                        ?: "无法加载目标运行环境的模型目录",
                )
            }
            preview = _state.value.previews[targetRuntimeId]
        }
        validateConfiguration(config, preview)?.let { return fail(it) }
        val pending = captureContinuation(chatViewModel, targetRuntimeId, draftText = draftText, config = config)
        _state.update { current ->
            current.copy(
                pendingContinuations = current.pendingContinuations + (targetRuntimeId to pending),
            )
        }
        val switched =
            try {
                switchRuntime(targetRuntimeId)
            } catch (cancellation: kotlinx.coroutines.CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                false
            }
        if (!switched) {
            _state.value = snapshot.copy(lastResult = V1ChatConfirmationResult.Failed("无法切换运行环境"))
            return V1ChatConfirmationResult.Failed("无法切换运行环境")
        }
        val result = V1ChatConfirmationResult.Switched(targetRuntimeId, pending)
        _state.update {
            it.copy(
                committedRuntimeId = targetRuntimeId,
                committedConfig = config,
                draft = null,
                lastResult = result,
            )
        }
        return result
    }

    /**
     * Delivers a pending continuation to the target runtime's [ChatViewModel] and applies its
     * staged model configuration. Returns null when there is nothing queued for [runtimeId].
     * A target chat with a reply in flight rejects the delivery and leaves the pending record
     * queued so the caller can retry after the run finishes.
     */
    fun consumeAndApply(
        runtimeId: String,
        targetViewModel: ChatViewModel,
    ): V1ChatConfirmationResult? {
        val pending = _state.value.pendingContinuations[runtimeId] ?: return null
        if (targetViewModel.uiState.value.isRunning) {
            return fail(MODEL_SWITCH_WHILE_RUNNING_MESSAGE)
        }
        val config = pending.config?.normalized()
        if (config != null) {
            val validation = targetViewModel.validateModelConfiguration(config)
            if (validation.isFailure) {
                return fail(validation.exceptionOrNull()?.message?.takeIf { it.isNotBlank() } ?: "切换模型失败")
            }
        }
        targetViewModel.continueFrom(pending.continuation)
        if (config != null) {
            val applied = targetViewModel.applyModelConfiguration(config)
            if (applied.isFailure) {
                return fail(applied.exceptionOrNull()?.message?.takeIf { it.isNotBlank() } ?: "切换模型失败")
            }
        }
        _state.update { it.copy(pendingContinuations = it.pendingContinuations - runtimeId) }
        val effective = config ?: V1ChatModelConfig.fromState(targetViewModel.uiState.value)
        val result = V1ChatConfirmationResult.Applied(runtimeId, effective)
        _state.update {
            it.copy(
                committedRuntimeId = runtimeId,
                committedConfig = effective,
                lastResult = result,
            )
        }
        return result
    }

    private fun fail(message: String): V1ChatConfirmationResult.Failed {
        val failed = V1ChatConfirmationResult.Failed(message)
        _state.update { it.copy(lastResult = failed) }
        return failed
    }
}
