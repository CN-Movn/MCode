package com.movn.mcode.v1.bots.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.core.api.OpenCodeProvider
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.yugahashimoto.andcode.runtime.WorkspaceRef

/**
 * Model picker backed by the connected providers of the selected runtime. Every entry comes from
 * the real runtime catalogue; an empty catalogue shows an honest explanation instead of options.
 */
@Composable
internal fun BotModelPickerDialog(
    providers: List<OpenCodeProvider>,
    selectedProviderId: String?,
    selectedModelId: String?,
    preserveProviderOrder: Boolean,
    onSelectDefault: () -> Unit,
    onSelectModel: (providerId: String, modelId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MCode.colors
    val rows =
        providers.mapNotNull { provider ->
            val models =
                provider.models.values
                    .filter { it.status != "deprecated" }
                    .let { list ->
                        if (preserveProviderOrder) list else list.sortedBy { it.name.lowercase() }
                    }
            if (models.isEmpty()) null else provider to models
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceRaised,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(MCode.radii.lg),
        tonalElevation = 0.dp,
        title = { Text("选择模型", style = MCode.typography.title3, color = colors.textPrimary) },
        text = {
            if (rows.isEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "当前运行时没有已连接的可用模型。可先选择「跟随默认」，或到设置中连接模型提供商后再选择。",
                        style = MCode.typography.callout,
                        color = colors.textSecondary,
                    )
                    BotSelectableRow(
                        title = "跟随默认",
                        subtitle = "不指定模型，使用当前运行时或会话的默认模型",
                        selected = selectedProviderId == null || selectedModelId == null,
                        onClick = {
                            onSelectDefault()
                            onDismiss()
                        },
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    item(key = "follow-default") {
                        BotSelectableRow(
                            title = "跟随默认",
                            subtitle = "不指定模型，使用当前运行时或会话的默认模型",
                            selected = selectedProviderId == null || selectedModelId == null,
                            onClick = {
                                onSelectDefault()
                                onDismiss()
                            },
                        )
                    }
                    rows.forEach { (provider, models) ->
                        item(key = "provider-${provider.id}") {
                            Text(
                                text = provider.name,
                                style = MCode.typography.caption,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 4.dp),
                            )
                        }
                        items(models, key = { model -> "model-${provider.id}-${model.id}" }) { model ->
                            BotSelectableRow(
                                title = model.name,
                                subtitle = if (model.id != model.name) model.id else null,
                                selected = selectedProviderId == provider.id && selectedModelId == model.id,
                                onClick = {
                                    onSelectModel(provider.id, model.id)
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            BotActionText(
                text = "关闭",
                onClick = onDismiss,
                color = colors.textSecondary,
            )
        },
    )
}

@Composable
internal fun BotWorkspacePickerDialog(
    options: List<WorkspaceRef>,
    currentPath: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MCode.colors
    val normalizedCurrent = WorkspaceFolders.canonicalGuestPath(currentPath.trim())
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceRaised,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(MCode.radii.lg),
        tonalElevation = 0.dp,
        title = { Text("选择工作目录", style = MCode.typography.title3, color = colors.textPrimary) },
        text = {
            if (options.isEmpty()) {
                Text(
                    text = "暂无可选工作区，请直接在上方输入工作目录路径。",
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(options, key = { it.path }) { option ->
                        val canonical = WorkspaceFolders.canonicalGuestPath(option.path)
                        BotSelectableRow(
                            title = option.name.ifBlank { WorkspaceFolders.displayName(option.path) },
                            subtitle = option.path,
                            selected = canonical == normalizedCurrent,
                            onClick = {
                                onSelect(option.path)
                                onDismiss()
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            BotActionText(
                text = "关闭",
                onClick = onDismiss,
                color = colors.textSecondary,
            )
        },
    )
}
