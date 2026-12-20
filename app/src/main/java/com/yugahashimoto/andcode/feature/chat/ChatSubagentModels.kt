package com.yugahashimoto.andcode.feature.chat

import com.yugahashimoto.andcode.core.api.OpenCodePart
import com.yugahashimoto.andcode.runtime.local.ANTIGRAVITY_SUBAGENT_TOOL
import com.yugahashimoto.andcode.runtime.local.CODEX_COLLAB_AGENT_TOOL
import com.yugahashimoto.andcode.runtime.local.CODEX_SUBAGENT_ACTIVITY_TOOL
import com.yugahashimoto.andcode.runtime.local.SubagentPartState
import com.yugahashimoto.andcode.runtime.local.codexAgentBasename
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Pure subagent state/parsing models retained by the chat domain after the legacy cards were removed. */

enum class SubagentState {
    STARTED,
    FINISHED,
    FAILED,
}

enum class SubagentCollabAction {
    SPAWN,
    SEND_INPUT,
    SEND_MESSAGE,
    FOLLOWUP_TASK,
    RESUME,
    WAIT,
    CLOSE,
    INTERRUPT,
    LIST,
    UNKNOWN,
}

sealed interface SubagentMeta {
    val state: SubagentState
    val model: String?
    val reasoningEffort: String?
    val targetThreadId: String?
    val displayTitle: String?
    val canOpen: Boolean

    data class CodexActivity(
        val agentName: String?,
        val agentPath: String?,
        val kind: String?,
        override val state: SubagentState,
        override val model: String?,
        override val reasoningEffort: String?,
        override val targetThreadId: String?,
    ) : SubagentMeta {
        override val displayTitle: String?
            get() = agentName ?: targetThreadId

        override val canOpen: Boolean
            get() = !targetThreadId.isNullOrBlank()
    }

    data class CodexCollabCall(
        val action: SubagentCollabAction,
        val rawTool: String?,
        override val state: SubagentState,
        val prompt: String?,
        override val model: String?,
        override val reasoningEffort: String?,
        val receiverThreadIds: List<String>,
    ) : SubagentMeta {
        override val targetThreadId: String?
            get() = receiverThreadIds.firstOrNull()

        override val displayTitle: String?
            get() = receiverThreadIds.firstOrNull()

        override val canOpen: Boolean
            get() = !targetThreadId.isNullOrBlank()
    }

    data class ClaudeRun(
        val callId: String,
        val subagentType: String?,
        val description: String?,
        val prompt: String?,
        val agentId: String? = null,
        override val state: SubagentState,
        override val model: String? = null,
        override val reasoningEffort: String? = null,
        val parts: List<ChatPart> = emptyList(),
        val resultPreview: String? = null,
        val error: String? = null,
    ) : SubagentMeta {
        override val targetThreadId: String?
            get() = null

        override val displayTitle: String?
            get() =
                description?.takeIf(String::isNotBlank)
                    ?: subagentType?.takeIf(String::isNotBlank)
                    ?: prompt?.lineSequence()?.firstOrNull()?.trim()?.take(60)?.takeIf(String::isNotBlank)

        override val canOpen: Boolean
            get() =
                parts.isNotEmpty() ||
                    !prompt.isNullOrBlank() ||
                    !resultPreview.isNullOrBlank() ||
                    !error.isNullOrBlank()

        val tools: List<ChatPart.Tool>
            get() = parts.filterIsInstance<ChatPart.Tool>()

        val runningTool: ChatPart.Tool?
            get() = tools.lastOrNull { it.status == ToolStatus.RUNNING || it.status == ToolStatus.PENDING }

        val lastTool: ChatPart.Tool?
            get() = tools.lastOrNull()
    }
}

private val subagentPartsJson = Json { ignoreUnknownKeys = true }

internal fun parseSubagentMeta(
    partId: String,
    toolName: String,
    state: Map<String, JsonElement>,
    status: ToolStatus = parseToolStatus(state.string("status")),
    output: String? = state.string("output"),
    error: String? = state.string("error"),
): SubagentMeta? =
    when {
        toolName == CODEX_SUBAGENT_ACTIVITY_TOOL -> parseCodexActivityMeta(state)
        toolName == CODEX_COLLAB_AGENT_TOOL -> parseCodexCollabCallMeta(state)
        SubagentPartState.isSubagentToolName(toolName) || toolName == ANTIGRAVITY_SUBAGENT_TOOL ->
            parseClaudeRunMeta(partId, state, status, output, error)
        else -> null
    }

private fun parseCodexActivityMeta(state: Map<String, JsonElement>): SubagentMeta.CodexActivity {
    val legacy = state["input"] as? JsonObject
    val kind = state.string("kind") ?: legacy?.string("kind")
    val agentPath = state.string("agentPath") ?: legacy?.string("agentPath")
    val agentName = state.string("agentName") ?: codexAgentBasename(agentPath)
    val agentThreadId = state.string("agentThreadId") ?: legacy?.string("agentThreadId")
    val model = state.string("model") ?: legacy?.string("model")
    val effort = state.string("reasoningEffort") ?: legacy?.string("reasoningEffort")
    return SubagentMeta.CodexActivity(
        agentName = agentName,
        agentPath = agentPath,
        kind = kind,
        state = subagentActivityState(kind, state.string("status")),
        model = model,
        reasoningEffort = effort,
        targetThreadId = agentThreadId,
    )
}

private fun parseCodexCollabCallMeta(state: Map<String, JsonElement>): SubagentMeta.CodexCollabCall {
    val legacy = state["input"] as? JsonObject
    val rawTool = state.string("collabTool") ?: legacy?.string("tool")
    val settledStatus = state.string("status")
    val effectiveStatus =
        if (settledStatus == "error") {
            settledStatus
        } else {
            state.string("rawStatus") ?: legacy?.string("status") ?: settledStatus
        }
    val receivers =
        (state["receiverThreadIds"] as? JsonArray ?: legacy?.get("receiverThreadIds") as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
            .orEmpty()
            .ifEmpty { listOfNotNull(state.string("agentThreadId")) }
    val prompt = state.string("prompt") ?: legacy?.string("prompt")
    val model = state.string("model") ?: legacy?.string("model")
    val effort = state.string("reasoningEffort") ?: legacy?.string("reasoningEffort")
    return SubagentMeta.CodexCollabCall(
        action = parseCollabAction(rawTool),
        rawTool = rawTool,
        state = collabCallState(effectiveStatus),
        prompt = prompt,
        model = model,
        reasoningEffort = effort,
        receiverThreadIds = receivers,
    )
}

private fun parseClaudeRunMeta(
    partId: String,
    state: Map<String, JsonElement>,
    status: ToolStatus,
    output: String?,
    error: String?,
): SubagentMeta.ClaudeRun {
    val input = state["input"] as? JsonObject
    val subagentType =
        input?.string("subagent_type")
            ?: input?.string("agent_type")
            ?: state.string(SubagentPartState.SUBAGENT_TYPE_STATE_KEY)
    val description = input?.string("description")
    val prompt = input?.string("prompt")
    val model = state.string(SubagentPartState.SUBAGENT_MODEL_STATE_KEY) ?: input?.string("model")
    val agentId = state.string(SubagentPartState.SUBAGENT_AGENT_ID_STATE_KEY)
    val rawChildren = state[SubagentPartState.SUBAGENT_PARTS_STATE_KEY] as? JsonArray
    val childParts =
        rawChildren
            ?.mapNotNull { element ->
                runCatching {
                    val decoded = subagentPartsJson.decodeFromJsonElement(OpenCodePart.serializer(), element)
                    decoded.toChatPart(decoded.messageId ?: partId)
                }.getOrNull()
            }
            .orEmpty()
    val subagentState =
        when (status) {
            ToolStatus.PENDING, ToolStatus.RUNNING, ToolStatus.UNKNOWN -> SubagentState.STARTED
            ToolStatus.COMPLETED -> SubagentState.FINISHED
            ToolStatus.ERROR -> SubagentState.FAILED
        }
    return SubagentMeta.ClaudeRun(
        callId = partId,
        subagentType = subagentType,
        description = description,
        prompt = prompt,
        agentId = agentId ?: output?.let(::subagentReportAgentId),
        state = subagentState,
        model = model,
        parts = childParts,
        resultPreview = output?.let(::cleanSubagentReport)?.takeIf(String::isNotBlank),
        error = error?.takeIf(String::isNotBlank),
    )
}

internal fun SubagentMeta.ClaudeRun.toChatMessages(): List<ChatMessage> =
    buildList {
        val taskPrompt = prompt?.takeIf(String::isNotBlank) ?: description?.takeIf(String::isNotBlank)
        if (taskPrompt != null) {
            add(
                ChatMessage(
                    id = "$callId-prompt",
                    isUser = true,
                    parts = listOf(ChatPart.Text(id = "$callId-prompt-text", text = taskPrompt)),
                ),
            )
        }
        val assistantParts =
            buildList {
                addAll(parts)
                val hasMatchingText =
                    resultPreview != null &&
                        parts.any { it is ChatPart.Text && it.text.trim() == resultPreview.trim() }
                if (!hasMatchingText && !resultPreview.isNullOrBlank()) {
                    if (state == SubagentState.FAILED && error == null) {
                        add(ChatPart.Error(id = "$callId-result-error", message = resultPreview))
                    } else {
                        add(ChatPart.Text(id = "$callId-result-text", text = resultPreview))
                    }
                }
                if (!error.isNullOrBlank()) {
                    add(ChatPart.Error(id = "$callId-error", message = error))
                }
            }
        if (assistantParts.isNotEmpty()) {
            add(
                ChatMessage(
                    id = "$callId-assistant",
                    isUser = false,
                    parts = assistantParts,
                ),
            )
        }
    }

internal fun subagentActivityState(
    kind: String?,
    fallbackStatus: String? = null,
): SubagentState =
    when (kind) {
        "completed" -> SubagentState.FINISHED
        "interrupted", "failed", "error" -> SubagentState.FAILED
        "started", "interacted" -> SubagentState.STARTED
        else ->
            when (fallbackStatus) {
                "error", "failed" -> SubagentState.FAILED
                "completed" -> SubagentState.FINISHED
                else -> SubagentState.STARTED
            }
    }

internal fun collabCallState(status: String?): SubagentState =
    when (status) {
        "completed" -> SubagentState.FINISHED
        "failed", "interrupted", "error", "declined" -> SubagentState.FAILED
        else -> SubagentState.STARTED
    }

internal fun parseCollabAction(rawTool: String?): SubagentCollabAction =
    when (rawTool) {
        "spawnAgent" -> SubagentCollabAction.SPAWN
        "sendInput" -> SubagentCollabAction.SEND_INPUT
        "sendMessage" -> SubagentCollabAction.SEND_MESSAGE
        "followupTask" -> SubagentCollabAction.FOLLOWUP_TASK
        "resumeAgent" -> SubagentCollabAction.RESUME
        "wait" -> SubagentCollabAction.WAIT
        "closeAgent" -> SubagentCollabAction.CLOSE
        "interruptAgent" -> SubagentCollabAction.INTERRUPT
        "listAgents" -> SubagentCollabAction.LIST
        else -> SubagentCollabAction.UNKNOWN
    }

internal fun formatSubagentModelLine(
    model: String?,
    reasoningEffort: String?,
): String? {
    val parts = listOfNotNull(model?.takeIf(String::isNotBlank), reasoningEffort?.takeIf(String::isNotBlank))
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

private fun Map<String, JsonElement>.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)

private val LEADING_TOOLS_USED = Regex("""^\s*<tools-used-before-summary>.*?</tools-used-before-summary>""", RegexOption.DOT_MATCHES_ALL)
private val TRAILING_USAGE = Regex("""<usage>[^<]*</usage>\s*$""")
private val HAND_BACK_AGENT_ID = Regex("""(?m)^agentId:\s*([A-Za-z0-9_-]+)\s*\(use SendMessage[^\n]*$""")
private const val HAND_BACK_MARKER = "[Subagent hand-back]"
private const val REPORT_FOLLOWS = "The report follows:"

internal fun cleanSubagentReport(raw: String): String {
    var text = raw.replace(LEADING_TOOLS_USED, "").replace(TRAILING_USAGE, "")
    HAND_BACK_AGENT_ID.findAll(text).lastOrNull()?.let { text = text.removeRange(it.range) }
    val marker = text.indexOf(HAND_BACK_MARKER)
    if (marker >= 0) {
        val follows = text.indexOf(REPORT_FOLLOWS, marker)
        if (follows >= 0) text = text.substring(follows + REPORT_FOLLOWS.length)
        text = text.trimEnd().trimStart('\n', '\r').trimIndent()
    }
    return text.trim()
}

internal fun subagentReportAgentId(raw: String): String? = HAND_BACK_AGENT_ID.findAll(raw).lastOrNull()?.groupValues?.get(1)
