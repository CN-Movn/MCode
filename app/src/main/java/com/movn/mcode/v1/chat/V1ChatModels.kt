package com.movn.mcode.v1.chat

import com.yugahashimoto.andcode.core.api.OpenCodeAgent
import com.yugahashimoto.andcode.core.api.OpenCodeModel
import com.yugahashimoto.andcode.core.api.OpenCodeProvider
import com.yugahashimoto.andcode.core.api.PermissionRequest
import com.yugahashimoto.andcode.feature.chat.ToolStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The provider/model/agent a chat actually sends with, after falling back to runtime defaults. */
internal data class V1Selection(
    val providerId: String?,
    val modelId: String?,
    val provider: OpenCodeProvider?,
    val model: OpenCodeModel?,
    val agentId: String?,
)

/**
 * Effective chat selection: explicit chat state first, then the saved user preference, then the
 * runtime catalogue's first usable provider/model/agent. Mirrors the fallback the app applies before
 * a prompt is sent so the picker never names a model the runtime does not offer.
 */
internal fun resolveV1Selection(
    providers: List<OpenCodeProvider>,
    agents: List<OpenCodeAgent>,
    selectedProviderId: String?,
    selectedModelId: String?,
    selectedAgentId: String?,
    preferredProviderId: String?,
    preferredModelId: String?,
    preferredAgentId: String?,
): V1Selection {
    val preferredProvider = providers.firstOrNull { it.id == preferredProviderId }
    val fallbackProviderId =
        preferredProviderId?.takeIf { preferredProvider != null }
            ?: providers.firstOrNull { it.models.isNotEmpty() }?.id
            ?: providers.firstOrNull()?.id
    val fallbackModelId =
        preferredModelId?.takeIf { preferredProvider?.models?.containsKey(it) == true }
            ?: providers.firstOrNull { it.id == fallbackProviderId }?.models?.keys?.firstOrNull()

    val providerId =
        selectedProviderId?.takeIf { id -> providers.any { it.id == id } } ?: fallbackProviderId
    val provider = providers.firstOrNull { it.id == providerId }
    val modelId =
        selectedModelId?.takeIf { provider?.models?.containsKey(it) == true }
            ?: if (selectedProviderId == null) {
                fallbackModelId
            } else {
                provider?.models?.keys?.firstOrNull()
            }
    val model = provider?.models?.get(modelId)
    val agentId =
        (selectedAgentId ?: preferredAgentId)
            ?.takeIf { id -> agents.any { it.name == id } }
            ?: agents.firstOrNull()?.name
    return V1Selection(
        providerId = providerId,
        modelId = modelId,
        provider = provider,
        model = model,
        agentId = agentId,
    )
}

internal fun v1ModelDisplayName(model: OpenCodeModel): String =
    model.name.takeIf { it.isNotBlank() } ?: model.id

internal fun v1ModelSubtitle(model: OpenCodeModel): String =
    buildList {
        if (model.id.isNotBlank() && model.id != model.name) add(model.id)
        val context = model.limit?.context ?: 0L
        if (context > 0L) add("上下文 ${v1FormatTokenCount(context)}")
        if (!model.codexFastServiceTier.isNullOrBlank()) add("支持快速模式")
    }.joinToString(" · ")

internal fun v1ModelsForPicker(
    provider: OpenCodeProvider,
    hiddenKeys: Set<String>,
    selectedModelId: String?,
    preserveServerOrder: Boolean,
): List<OpenCodeModel> {
    val visible =
        provider.models.values.filter { model ->
            val key = "${provider.id}/${model.id}"
            key !in hiddenKeys || model.id == selectedModelId
        }
    return if (preserveServerOrder) visible else visible.sortedBy { v1ModelDisplayName(it).lowercase() }
}

internal fun v1ThinkingLevelLabel(level: String): String =
    when (level.lowercase()) {
        "none" -> "不思考"
        "minimal" -> "极简"
        "low" -> "低"
        "medium" -> "中"
        "high" -> "高"
        "xhigh" -> "极高"
        "max" -> "最大"
        "ultra" -> "极限"
        else -> level.replaceFirstChar { it.uppercase() }
    }

internal enum class V1ToolCategory { COMMAND, READ, EDIT, SUBAGENT, OTHER }

internal fun v1ToolCategory(name: String): V1ToolCategory =
    when (name.lowercase()) {
        "bash", "shell" -> V1ToolCategory.COMMAND
        "read", "glob", "grep", "list", "webfetch" -> V1ToolCategory.READ
        "edit", "write", "patch", "apply_patch", "multiedit" -> V1ToolCategory.EDIT
        "task", "agent", "subagentactivity", "collabagenttoolcall", "invoke_subagent" -> V1ToolCategory.SUBAGENT
        else -> V1ToolCategory.OTHER
    }

internal fun v1ToolCategoryLabel(category: V1ToolCategory): String =
    when (category) {
        V1ToolCategory.COMMAND -> "命令"
        V1ToolCategory.READ -> "读取"
        V1ToolCategory.EDIT -> "编辑"
        V1ToolCategory.SUBAGENT -> "子智能体"
        V1ToolCategory.OTHER -> "工具"
    }

internal fun v1ToolStatusLabel(status: ToolStatus): String =
    when (status) {
        ToolStatus.PENDING -> "等待中"
        ToolStatus.RUNNING -> "执行中"
        ToolStatus.COMPLETED -> "已完成"
        ToolStatus.ERROR -> "失败"
        ToolStatus.UNKNOWN -> ""
    }

/** Short tag + detail lines for a permission request, following the runtime's payload shapes. */
internal fun v1PermissionSummary(permission: PermissionRequest): Pair<String, List<String>> {
    val only = permission.patterns.singleOrNull()
    return when {
        only != null && permission.permission.startsWith("$only: ") ->
            only to listOf(permission.permission)
        only != null && permission.permission == only ->
            only to emptyList()
        permission.patterns.isEmpty() && permission.permission.length > 24 ->
            "权限请求" to listOf(permission.permission)
        else -> permission.permission to permission.patterns
    }
}

private val v1ClockFormatter = DateTimeFormatter.ofPattern("HH:mm")

internal fun v1FormatClockTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return runCatching {
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalTime().format(v1ClockFormatter)
    }.getOrDefault("")
}

internal fun v1FormatElapsedSeconds(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val minutes = safe / 60
    val remaining = safe % 60
    return "%02d:%02d".format(minutes, remaining)
}

internal fun v1FormatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L).coerceAtLeast(1L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes > 0) "${minutes} 分 ${seconds} 秒" else "${seconds} 秒"
}

internal fun v1FormatTokenCount(count: Long): String =
    when {
        count >= 1_000_000L -> "%.1fM".format(count / 1_000_000.0)
        count >= 1_000L -> "%.0fK".format(count / 1_000.0)
        else -> count.toString()
    }

internal fun v1FormatBytes(bytes: Long): String {
    if (bytes < 0L) return ""
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "%.1f KB".format(bytes / 1024.0)
        else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    }
}
