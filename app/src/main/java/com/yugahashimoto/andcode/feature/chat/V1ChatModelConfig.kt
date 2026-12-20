package com.yugahashimoto.andcode.feature.chat

/** Message returned when a model/configuration change is attempted while a reply is running. */
const val MODEL_SWITCH_WHILE_RUNNING_MESSAGE = "当前回复生成中，请完成后切换模型"

/**
 * One complete model/agent/reasoning/fast/auto-accept configuration for a chat, applied as a
 * single transaction by [ChatViewModel.applyModelConfiguration].
 *
 * Null provider/model pair means "let the runtime choose"; a null [variant] means the model
 * default; a null [fastMode] follows the model's own fast default; a null
 * [autoAcceptPermissions] leaves the global permission preference untouched.
 */
data class V1ChatModelConfig(
    val providerId: String? = null,
    val modelId: String? = null,
    val agentId: String? = null,
    val contextLimit: Long = 0L,
    val fastServiceTier: String? = null,
    val fastByDefault: Boolean = false,
    val fastDescription: String? = null,
    val variant: String? = null,
    val fastMode: Boolean? = null,
    val autoAcceptPermissions: Boolean? = null,
) {
    fun normalized(): V1ChatModelConfig =
        copy(
            providerId = providerId?.trim()?.takeIf { it.isNotEmpty() },
            modelId = modelId?.trim()?.takeIf { it.isNotEmpty() },
            agentId = agentId?.trim()?.takeIf { it.isNotEmpty() },
            contextLimit = contextLimit.coerceAtLeast(0L),
            fastServiceTier = fastServiceTier?.trim()?.takeIf { it.isNotEmpty() },
            fastDescription = fastDescription?.trim()?.takeIf { it.isNotEmpty() },
            variant = variant?.trim()?.takeIf { it.isNotEmpty() },
        )

    companion object {
        fun fromState(
            state: ChatUiState,
            autoAcceptPermissions: Boolean? = null,
        ): V1ChatModelConfig {
            val variant =
                state.effort
                    ?.takeIf { it.matches(state.selectedProviderId, state.selectedModelId) }
                    ?.variant
            return V1ChatModelConfig(
                providerId = state.selectedProviderId,
                modelId = state.selectedModelId,
                agentId = state.selectedAgentId,
                variant = variant,
                fastMode = if (state.fastModeAvailable) state.fastModeEnabled else null,
                fastDescription = state.fastModeDescription,
                autoAcceptPermissions = autoAcceptPermissions,
            )
        }
    }
}
