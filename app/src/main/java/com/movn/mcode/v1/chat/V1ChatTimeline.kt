package com.movn.mcode.v1.chat

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.v1.components.fileTypeVisual
import com.yugahashimoto.andcode.core.UrlLauncher
import com.yugahashimoto.andcode.core.api.DeliveredFile
import com.yugahashimoto.andcode.core.api.FileChangeKind
import com.yugahashimoto.andcode.core.api.TurnFileChange
import com.yugahashimoto.andcode.core.storage.MCodeFiles
import com.yugahashimoto.andcode.data.artifacts.TurnArtifactsRecord
import com.yugahashimoto.andcode.feature.chat.ActivitySummary
import com.yugahashimoto.andcode.feature.chat.ChatMessage
import com.yugahashimoto.andcode.feature.chat.ChatPart
import com.yugahashimoto.andcode.feature.chat.ChatUiState
import com.yugahashimoto.andcode.feature.chat.SubagentMeta
import com.yugahashimoto.andcode.feature.chat.SubagentState
import com.yugahashimoto.andcode.feature.chat.TimelineEntry
import com.yugahashimoto.andcode.feature.chat.TodoItem
import com.yugahashimoto.andcode.feature.chat.ToolCategory
import com.yugahashimoto.andcode.feature.chat.ToolStatus
import com.yugahashimoto.andcode.feature.chat.boundTextForDisplay
import com.yugahashimoto.andcode.feature.chat.groupConversationTimeline
import com.yugahashimoto.andcode.feature.chat.summarizeActivity
import com.yugahashimoto.andcode.runtime.PermissionResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun V1ChatTimeline(
    state: ChatUiState,
    listState: LazyListState,
    autoExpandReasoning: Boolean,
    onOpenPatchDiff: (ChatPart.Patch) -> Unit,
    onOpenTurnArtifactsDiff: (TurnArtifactsRecord, String?) -> Unit,
    onOpenDeliveredFile: (TurnArtifactsRecord, DeliveredFile) -> Unit,
    onOpenSubagent: (SubagentMeta) -> Unit,
    onDismissTodo: (String) -> Unit,
    onRespondToPermission: (String, PermissionResponse, Boolean) -> Unit,
    onSelectQuestionAnswer: (String, Int, String) -> Unit,
    onSubmitQuestion: (String) -> Unit,
    onDismissQuestion: (String) -> Unit,
    onCancelQuestion: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val timeline =
        remember(state.messages, state.turnArtifacts) {
            groupConversationTimeline(state.messages, state.turnArtifacts)
        }
    val visibleTimeline =
        remember(timeline, state.dismissedTodoBarId) {
            timeline.filterNot { entry ->
                entry is TimelineEntry.Todo && entry.id == state.dismissedTodoBarId
            }
        }
    val showProcessing = state.isRunning || state.retry != null

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(visibleTimeline, key = { it.id }) { entry ->
            when (entry) {
                is TimelineEntry.UserMessage -> V1UserMessage(entry.message)
                is TimelineEntry.Body ->
                    V1MarkdownText(
                        text = entry.part.text,
                        style = MCode.typography.body,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    )
                is TimelineEntry.Image -> V1ImagePart(entry.part)
                is TimelineEntry.File -> V1FilePart(entry.part)
                is TimelineEntry.Error -> V1ErrorPart(entry.part)
                is TimelineEntry.Activity ->
                    V1ActivityGroup(
                        groupId = entry.id,
                        parts = entry.parts,
                        autoExpandReasoning = autoExpandReasoning,
                        onOpenPatchDiff = onOpenPatchDiff,
                        onOpenSubagent = onOpenSubagent,
                    )
                is TimelineEntry.Subagent -> V1SubagentCard(entry.part, entry.meta, onOpenSubagent)
                is TimelineEntry.Todo -> V1TodoCard(entry, onDismissTodo)
                is TimelineEntry.Footer -> V1TurnFooter(entry)
                is TimelineEntry.TurnArtifacts ->
                    V1TurnArtifactsCard(
                        record = entry.record,
                        onOpenFile = { change -> onOpenTurnArtifactsDiff(entry.record, change.displayPath) },
                        onViewAll = { onOpenTurnArtifactsDiff(entry.record, null) },
                        onOpenDeliveredFile = { file -> onOpenDeliveredFile(entry.record, file) },
                    )
            }
        }
        if (showProcessing) {
            item(key = "v1-processing-row") {
                Box(Modifier.animateItem(
                    fadeInSpec = androidx.compose.animation.core.tween(MCode.motion.fastMillis),
                    placementSpec = null,
                    fadeOutSpec = null,
                )) { V1ProcessingRow(state) }
            }
        }
        items(state.pendingQuestions, key = { "v1-question-${it.request.id}" }) { question ->
            V1QuestionCard(
                question = question,
                onAnswerSelected = onSelectQuestionAnswer,
                onSubmit = onSubmitQuestion,
                onDismiss = onDismissQuestion,
                onCancel = onCancelQuestion,
            )
        }
        items(state.permissions, key = { "v1-permission-${it.id}" }) { permission ->
            V1PermissionCard(
                permission = permission,
                onRespond = onRespondToPermission,
            )
        }
        item(key = "v1-bottom-space") { Spacer(Modifier.height(6.dp)) }
    }
}

@Composable
private fun V1UserMessage(message: ChatMessage) {
    val colors = MCode.colors
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Column(
            modifier = Modifier.fillMaxWidth(0.84f),
            horizontalAlignment = Alignment.End,
        ) {
            Surface(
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
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (message.imagePreviews.isNotEmpty()) {
                        ImagePreviewStrip(message.imagePreviews)
                    }
                    if (message.text.isNotBlank()) {
                        SelectionContainer {
                            Text(
                                text = message.text,
                                style = MCode.typography.body.copy(textDirection = TextDirection.Content),
                                color = colors.userBubbleText,
                            )
                        }
                    }
                    val attachmentChips =
                        message.attachments.filter { attachment ->
                            !(attachment.mime.startsWith("image/") && message.imagePreviews.isNotEmpty())
                        }
                    if (attachmentChips.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            attachmentChips.forEach { attachment ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Description,
                                        contentDescription = null,
                                        tint = colors.userBubbleText.copy(alpha = 0.78f),
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = attachment.filename,
                                        style = MCode.typography.caption,
                                        color = colors.userBubbleText.copy(alpha = 0.82f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (message.steered) {
                    Text(
                        text = "已转向",
                        style = MCode.typography.caption,
                        color = colors.accent,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                if (message.queuedOffline) {
                    Text(
                        text = "离线待发送",
                        style = MCode.typography.caption,
                        color = colors.warning,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = v1FormatClockTime(message.timestamp),
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
            }
        }
    }
}

@Composable
private fun ImagePreviewStrip(previews: List<Bitmap>) {
    val visible = previews.take(3)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        visible.forEach { bitmap ->
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "图片附件",
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .size(if (previews.size == 1) 176.dp else 84.dp)
                        .clip(RoundedCornerShape(14.dp)),
            )
        }
        if (previews.size > visible.size) {
            Box(
                modifier =
                    Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MCode.colors.surfaceStrong),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+${previews.size - visible.size}",
                    style = MCode.typography.subhead,
                    color = MCode.colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun V1ImagePart(part: ChatPart.Image) {
    val colors = MCode.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDataUrl = part.url.startsWith("data:", ignoreCase = true)
    val openableUrl = UrlLauncher.isOpenableUrl(part.url)
    val bitmap by
        produceState<Bitmap?>(initialValue = null, key1 = part.url) {
            value =
                if (part.url.isBlank()) {
                    null
                } else {
                    runCatching { v1LoadMessageImage(context, part.url) }.getOrNull()
                }
        }
    var fullscreen by remember(part.url) { mutableStateOf(false) }
    val decoded = bitmap
    if (decoded != null) {
        Image(
            bitmap = decoded.asImageBitmap(),
            contentDescription = part.filename ?: "图片",
            contentScale = ContentScale.Fit,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .clip(RoundedCornerShape(MCode.radii.lg))
                    .clickable(role = Role.Button) { fullscreen = true },
        )
        if (fullscreen) {
            V1ImagePreviewDialog(
                bitmap = decoded,
                title = part.filename ?: "图片",
                onDismiss = { fullscreen = false },
            )
        }
        return
    }
    val canOpenLocally = !isDataUrl && part.url.isNotBlank()
    val onOpen: (() -> Unit)? =
        when {
            openableUrl -> ({ UrlLauncher.openUrl(context, part.url) })
            canOpenLocally ->
                ({
                    scope.launch {
                        runCatching {
                            MCodeFiles.openExternally(context, part.url, part.filename, part.mime)
                        }
                    }
                })
            else -> null
        }
    val shape = RoundedCornerShape(MCode.radii.md)
    val visual = remember(part.filename, part.mime) { fileTypeVisual(part.filename ?: "image.png", part.mime) }
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .then(
                    if (onOpen != null) {
                        Modifier.clickable(role = Role.Button, onClick = onOpen)
                    } else {
                        Modifier
                    },
                ),
        shape = shape,
        color = colors.surfaceMuted,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MIconTile(
                icon = visual.icon,
                tint = visual.color,
                size = 36.dp,
                iconSize = 20.dp,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = part.filename ?: "图片",
                    style = MCode.typography.subhead,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text =
                        when {
                            isDataUrl -> "无法解析图片数据"
                            openableUrl -> "点击打开图片链接"
                            canOpenLocally -> "点击用外部应用打开"
                            else -> part.mime
                        },
                    style = MCode.typography.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onOpen != null) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun V1ImagePreviewDialog(
    bitmap: Bitmap,
    title: String,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 52.dp),
            )
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 32.dp, end = 16.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .clickable(role = Role.Button, onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭图片预览",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun V1FilePart(part: ChatPart.File) {
    val colors = MCode.colors
    val context = LocalContext.current
    val openable = UrlLauncher.isOpenableUrl(part.url)
    val fileName = part.filename ?: part.url.substringAfterLast('/').ifBlank { "文件" }
    val visual = remember(fileName, part.mime) { fileTypeVisual(fileName, part.mime) }
    val shape = RoundedCornerShape(MCode.radii.md)
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .then(
                    if (openable) {
                        Modifier.clickable(role = Role.Button) { UrlLauncher.openUrl(context, part.url) }
                    } else {
                        Modifier
                    },
                ),
        shape = shape,
        color = colors.surfaceMuted,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MIconTile(
                icon = visual.icon,
                tint = visual.color,
                size = 36.dp,
                iconSize = 20.dp,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = fileName,
                    style = MCode.typography.subhead,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta =
                    buildList {
                        if (part.mime.isNotBlank()) add(part.mime)
                        v1FormatBytes(part.sizeBytes).takeIf { it.isNotBlank() }?.let(::add)
                    }.joinToString(" · ")
                Text(
                    text = meta.ifBlank { "文件" },
                    style = MCode.typography.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (openable) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "打开",
                    style = MCode.typography.caption,
                    color = colors.accent,
                )
            }
        }
    }
}

@Composable
private fun V1ErrorPart(part: ChatPart.Error) {
    val colors = MCode.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(MCode.radii.md),
        color = colors.errorSoft,
        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = "错误",
                tint = colors.error,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = part.message,
                style = MCode.typography.footnote,
                color = colors.error,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun V1ActivityGroup(
    groupId: String,
    parts: List<ChatPart>,
    autoExpandReasoning: Boolean,
    onOpenPatchDiff: (ChatPart.Patch) -> Unit,
    onOpenSubagent: (SubagentMeta) -> Unit,
) {
    val colors = MCode.colors
    val summary = remember(parts) { summarizeActivity(parts) }
    val hasReasoning = parts.any { it is ChatPart.Reasoning && it.text.isNotBlank() }
    var expanded by
        rememberSaveable(groupId) {
            mutableStateOf(autoExpandReasoning && hasReasoning && summary.counts.isEmpty())
        }
    val title = activitySummaryTitle(summary)
    val detail = activitySummaryDetail(summary)
    val icon =
        when {
            summary.running != null -> Icons.Rounded.Build
            summary.hasError -> Icons.Rounded.ErrorOutline
            summary.counts.isEmpty() && summary.reasoningCount > 0 -> Icons.Rounded.Psychology
            else -> Icons.Rounded.Build
        }
    val iconTint =
        when {
            summary.running != null -> colors.accent
            summary.hasError -> colors.error
            else -> colors.textSecondary
        }
    Column(Modifier.fillMaxWidth()) {
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(MCode.radii.md))
                    .clickable(role = Role.Button) { expanded = !expanded },
            shape = RoundedCornerShape(MCode.radii.md),
            color = colors.surfaceMuted,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MIconTile(
                    icon = icon,
                    tint = iconTint,
                    size = 28.dp,
                    iconSize = 16.dp,
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MCode.typography.subhead,
                        color = if (summary.hasError) colors.error else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = detail,
                        style = MCode.typography.caption,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(6.dp))
                if (summary.running != null) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = colors.accent,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "收起执行过程" else "展开执行过程",
                    tint = colors.textTertiary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (expanded) {
            Spacer(Modifier.height(4.dp))
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 3.dp, end = 2.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                parts.forEachIndexed { index, part ->
                    val stateKey = "$groupId:$index:${part.id}"
                    key(stateKey) {
                        when (part) {
                            is ChatPart.Reasoning -> V1ReasoningRow(part)
                            is ChatPart.Tool -> V1ToolRow(part, stateKey, onOpenSubagent)
                            is ChatPart.Patch -> V1PatchRow(part) { onOpenPatchDiff(part) }
                            is ChatPart.Text ->
                                if (part.text.isNotBlank()) {
                                    V1MarkdownText(text = part.text, style = MCode.typography.body)
                                }
                            is ChatPart.Error -> V1ErrorPart(part)
                            is ChatPart.Image -> V1ImagePart(part)
                            is ChatPart.File -> V1FilePart(part)
                        }
                    }
                }
            }
        }
    }
}

private fun activitySummaryTitle(summary: ActivitySummary): String =
    when {
        summary.running != null -> {
            val running = summary.running
            val label =
                running.title?.lineSequence()?.firstOrNull()?.takeIf { it.isNotBlank() }
                    ?: running.name
            "正在执行：$label"
        }
        summary.hasError -> "执行过程出现错误"
        summary.counts.isEmpty() && summary.reasoningCount > 0 -> "思考过程"
        else -> "执行过程"
    }

private fun activitySummaryDetail(summary: ActivitySummary): String {
    val toolCount = summary.counts.values.sum()
    val breakdown =
        summary.counts.entries
            .sortedBy { it.key.ordinal }
            .joinToString("、") { (category, count) ->
                "${activityCategoryLabel(category)} $count"
            }
    val pieces =
        buildList {
            if (toolCount > 0) add("$toolCount 个工具调用")
            if (breakdown.isNotBlank()) add(breakdown)
            if (summary.reasoningCount > 0) add("${summary.reasoningCount} 段思考")
            if (summary.running != null) add("进行中")
        }
    return pieces.joinToString(" · ").ifBlank { "点击展开查看" }
}

private fun activityCategoryLabel(category: ToolCategory): String =
    v1ToolCategoryLabel(
        V1ToolCategory.entries.firstOrNull { it.name == category.name } ?: V1ToolCategory.OTHER,
    )

@Composable
private fun V1ReasoningRow(part: ChatPart.Reasoning) {
    val colors = MCode.colors
    val bounded = remember(part.text) { boundTextForDisplay(part.text, keepTail = true) }
    val text = if (bounded.shortened) "…${bounded.text}" else bounded.text
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(MCode.radii.sm),
        color = colors.surfaceMuted.copy(alpha = 0.6f),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Psychology,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "思考",
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
            }
            SelectionContainer {
                Text(
                    text = text,
                    style = MCode.typography.footnote.copy(textDirection = TextDirection.Content),
                    color = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun V1ToolRow(
    part: ChatPart.Tool,
    stateKey: String,
    onOpenSubagent: (SubagentMeta) -> Unit,
) {
    val colors = MCode.colors
    val hasDetails =
        !part.input.isNullOrBlank() ||
            !part.output.isNullOrBlank() ||
            !part.error.isNullOrBlank() ||
            part.todos.isNotEmpty() ||
            part.subagent != null
    var expanded by rememberSaveable(stateKey) { mutableStateOf(false) }
    val category = v1ToolCategory(part.name)
    val toolIcon =
        when (category) {
            V1ToolCategory.COMMAND -> Icons.Rounded.Terminal
            V1ToolCategory.READ -> Icons.Rounded.Description
            V1ToolCategory.EDIT -> Icons.Rounded.Edit
            V1ToolCategory.SUBAGENT -> Icons.Rounded.SmartToy
            V1ToolCategory.OTHER -> Icons.Rounded.Build
        }
    val statusTint =
        when (part.status) {
            ToolStatus.ERROR -> colors.error
            ToolStatus.RUNNING, ToolStatus.PENDING -> colors.accent
            else -> colors.textSecondary
        }
    val shape = RoundedCornerShape(MCode.radii.sm)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = colors.surfaceMuted,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (hasDetails) {
                                Modifier.clickable(role = Role.Button) { expanded = !expanded }
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = toolIcon,
                    contentDescription = null,
                    tint = statusTint,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    val title =
                        part.title?.lineSequence()?.firstOrNull()?.takeIf { it.isNotBlank() }
                            ?: part.name
                    Text(
                        text = title,
                        style = MCode.typography.subhead,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle =
                        listOfNotNull(
                            part.name.takeIf { it.isNotBlank() && it != title },
                            v1ToolStatusLabel(part.status).takeIf { it.isNotBlank() },
                            part.subagent?.let { "子智能体" },
                        ).joinToString(" · ")
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MCode.typography.caption,
                            color = if (part.status == ToolStatus.ERROR) colors.error else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                when (part.status) {
                    ToolStatus.RUNNING, ToolStatus.PENDING ->
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = colors.accent,
                            strokeWidth = 2.dp,
                        )
                    ToolStatus.COMPLETED ->
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "已完成",
                            tint = colors.success,
                            modifier = Modifier.size(18.dp),
                        )
                    ToolStatus.ERROR ->
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = "失败",
                            tint = colors.error,
                            modifier = Modifier.size(18.dp),
                        )
                    ToolStatus.UNKNOWN -> Unit
                }
                if (hasDetails) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "收起工具详情" else "展开工具详情",
                        tint = colors.textTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (expanded && hasDetails) {
                Column(
                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    part.subagent?.let { meta ->
                        if (meta.canOpen) {
                            V1SmallAction("打开子智能体会话") { onOpenSubagent(meta) }
                        }
                    }
                    if (part.todos.isNotEmpty()) {
                        V1TodoList(part.todos)
                    }
                    part.input?.takeIf { it.isNotBlank() }?.let { input ->
                        V1DetailLabel("输入")
                        V1PlainCode(input)
                    }
                    part.output?.takeIf { it.isNotBlank() }?.let { output ->
                        V1DetailLabel(if (part.outputTruncated) "输出（已截取末尾）" else "输出")
                        V1PlainCode(output)
                    }
                    part.error?.takeIf { it.isNotBlank() }?.let { error ->
                        V1DetailLabel("错误")
                        Text(
                            text = error,
                            style = MCode.typography.footnote,
                            color = colors.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun V1DetailLabel(text: String) {
    Text(
        text = text,
        style = MCode.typography.caption,
        color = MCode.colors.textTertiary,
    )
}

@Composable
private fun V1PlainCode(text: String) {
    val colors = MCode.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(MCode.radii.sm),
        color = colors.codeSurface,
    ) {
        SelectionContainer {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = text,
                    style = MCode.typography.mono,
                    color = colors.textPrimary,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun V1PatchRow(
    part: ChatPart.Patch,
    onOpen: () -> Unit,
) {
    val colors = MCode.colors
    val shape = RoundedCornerShape(MCode.radii.sm)
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .clickable(role = Role.Button, onClick = onOpen),
        shape = shape,
        color = colors.surfaceMuted,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (part.files.isEmpty()) "文件已修改" else "修改了 ${part.files.size} 个文件",
                    style = MCode.typography.subhead,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "查看差异",
                    style = MCode.typography.caption,
                    color = colors.accent,
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(16.dp),
                )
            }
            part.files.take(4).forEach { file ->
                Text(
                    text = file,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (part.files.size > 4) {
                Text(
                    text = "还有 ${part.files.size - 4} 个文件",
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
            }
        }
    }
}

@Composable
private fun V1SubagentCard(
    part: ChatPart.Tool,
    meta: SubagentMeta,
    onOpenSubagent: (SubagentMeta) -> Unit,
) {
    val colors = MCode.colors
    val (stateLabel, stateContainer, stateTint) =
        when (meta.state) {
            SubagentState.STARTED -> Triple("运行中", colors.accentSoft, colors.accent)
            SubagentState.FINISHED -> Triple("已完成", colors.successSoft, colors.success)
            SubagentState.FAILED -> Triple("失败", colors.errorSoft, colors.error)
        }
    val title =
        meta.displayTitle?.takeIf { it.isNotBlank() }
            ?: part.title?.lineSequence()?.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: "子智能体"
    val run = meta as? SubagentMeta.ClaudeRun
    val shape = RoundedCornerShape(MCode.radii.md)
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .then(
                    if (meta.canOpen) {
                        Modifier.clickable(role = Role.Button) { onOpenSubagent(meta) }
                    } else {
                        Modifier
                    },
                ),
        shape = shape,
        color = colors.surfaceMuted,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MIconTile(
                    icon = Icons.Rounded.SmartToy,
                    tint = colors.accent,
                    size = 32.dp,
                    iconSize = 18.dp,
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MCode.typography.subhead,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle =
                        listOfNotNull(
                            meta.model?.takeIf { it.isNotBlank() },
                            meta.reasoningEffort?.takeIf { it.isNotBlank() }?.let(::v1ThinkingLevelLabel),
                        ).joinToString(" · ")
                    Text(
                        text = subtitle.ifBlank { "子智能体会话" },
                        style = MCode.typography.caption,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                V1CountBadge(stateLabel, stateTint, stateContainer)
                if (meta.canOpen) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "打开子智能体会话",
                        tint = colors.textTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            run?.error?.takeIf { it.isNotBlank() }?.let { error ->
                Text(
                    text = error,
                    style = MCode.typography.footnote,
                    color = colors.error,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            run?.resultPreview?.takeIf { it.isNotBlank() }?.let { preview ->
                Text(
                    text = preview,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun V1TodoCard(
    entry: TimelineEntry.Todo,
    onDismiss: (String) -> Unit,
) {
    val colors = MCode.colors
    val todos = entry.todos
    val done = todos.count { it.status.equals("completed", ignoreCase = true) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(MCode.radii.md),
        color = colors.surfaceMuted,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MIconTile(
                    icon = Icons.Rounded.CheckCircle,
                    tint = colors.accent,
                    size = 28.dp,
                    iconSize = 16.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "任务清单",
                    style = MCode.typography.subhead,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "$done/${todos.size}",
                    style = MCode.typography.caption,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier =
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) { onDismiss(entry.id) }
                            .semantics { contentDescription = "关闭任务清单" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = colors.textTertiary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            V1TodoList(todos)
        }
    }
}

@Composable
private fun V1TodoList(todos: List<TodoItem>) {
    val colors = MCode.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        todos.forEach { todo ->
            val completed = todo.status.equals("completed", ignoreCase = true)
            val inProgress =
                todo.status.equals("in_progress", ignoreCase = true) ||
                    todo.status.equals("running", ignoreCase = true)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    completed ->
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "已完成",
                            tint = colors.success,
                            modifier = Modifier.size(16.dp),
                        )
                    inProgress ->
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = colors.accent,
                            strokeWidth = 2.dp,
                        )
                    else ->
                        Icon(
                            imageVector = Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = "待办",
                            tint = colors.textTertiary,
                            modifier = Modifier.size(16.dp),
                        )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = todo.content,
                    style = MCode.typography.footnote,
                    color = if (completed) colors.textTertiary else colors.textPrimary,
                    textDecoration = if (completed) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f),
                )
                if (!completed && todo.priority.equals("high", ignoreCase = true)) {
                    Spacer(Modifier.width(6.dp))
                    V1CountBadge("高", colors.warning, colors.warningSoft)
                }
            }
        }
    }
}

@Composable
private fun V1TurnFooter(entry: TimelineEntry.Footer) {
    val colors = MCode.colors
    val clock = v1FormatClockTime(entry.completedAt)
    val duration = v1FormatDuration(entry.durationMs)
    Text(
        text = listOf(clock, "用时 $duration").filter { it.isNotBlank() }.joinToString(" · "),
        style = MCode.typography.caption,
        color = colors.textTertiary,
        modifier = Modifier.padding(start = 2.dp, top = 2.dp),
    )
}

@Composable
private fun V1TurnArtifactsCard(
    record: TurnArtifactsRecord,
    onOpenFile: (TurnFileChange) -> Unit,
    onViewAll: () -> Unit,
    onOpenDeliveredFile: (DeliveredFile) -> Unit,
) {
    val colors = MCode.colors
    val deliveredImages =
        remember(record.deliveredFiles) {
            record.deliveredFiles.filter { file -> MCodeFiles.isImageMimeOrName(file.mime, file.name) }
        }
    val deliveredDocuments =
        remember(record.deliveredFiles) {
            record.deliveredFiles.filterNot { file -> MCodeFiles.isImageMimeOrName(file.mime, file.name) }
        }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (record.changedFiles.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(MCode.radii.lg),
                color = colors.surfaceMuted,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "本轮更改 · ${record.changedFiles.size} 个文件",
                            style = MCode.typography.subhead,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "查看全部",
                            style = MCode.typography.caption,
                            color = colors.accent,
                            modifier =
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(role = Role.Button, onClick = onViewAll)
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                    record.changedFiles.take(4).forEach { change ->
                        val (kindLabel, kindContainer, kindTint) =
                            when (change.kind) {
                                FileChangeKind.CREATED ->
                                    Triple("新建", colors.successSoft, colors.success)
                                FileChangeKind.MODIFIED ->
                                    Triple("修改", colors.accentSoft, colors.accent)
                                FileChangeKind.DELETED ->
                                    Triple("删除", colors.errorSoft, colors.error)
                            }
                        val visual =
                            remember(change.path, change.displayPath) {
                                fileTypeVisual(change.displayPath.ifBlank { change.path })
                            }
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) { onOpenFile(change) }
                                    .padding(horizontal = 2.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MIconTile(
                                icon = visual.icon,
                                tint = visual.color,
                                size = 26.dp,
                                iconSize = 14.dp,
                            )
                            Spacer(Modifier.width(6.dp))
                            V1CountBadge(kindLabel, kindTint, kindContainer)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = change.displayPath,
                                style = MCode.typography.footnote,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (change.additions > 0) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "+${change.additions}",
                                    style = MCode.typography.caption,
                                    color = colors.success,
                                )
                            }
                            if (change.deletions > 0) {
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "-${change.deletions}",
                                    style = MCode.typography.caption,
                                    color = colors.error,
                                )
                            }
                        }
                    }
                    if (record.changedFiles.size > 4) {
                        Text(
                            text = "还有 ${record.changedFiles.size - 4} 个文件 · 查看全部",
                            style = MCode.typography.caption,
                            color = colors.accent,
                            modifier =
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(role = Role.Button, onClick = onViewAll)
                                    .padding(horizontal = 2.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
        deliveredImages.forEach { file ->
            key("delivered-image:${file.snapshotId}:${file.path}") {
                V1DeliveredImage(file = file, onOpen = { onOpenDeliveredFile(file) })
            }
        }
        if (deliveredDocuments.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(MCode.radii.lg),
                color = colors.surfaceMuted,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "已交付 · ${deliveredDocuments.size} 个文件",
                            style = MCode.typography.subhead,
                            color = colors.textPrimary,
                        )
                    }
                    deliveredDocuments.take(4).forEach { file ->
                        val visual =
                            remember(file.name, file.displayPath, file.mime) {
                                fileTypeVisual(file.name.ifBlank { file.displayPath }, file.mime)
                            }
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) { onOpenDeliveredFile(file) }
                                    .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MIconTile(
                                icon = visual.icon,
                                tint = visual.color,
                                size = 30.dp,
                                iconSize = 16.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = file.name.ifBlank { file.displayPath },
                                    style = MCode.typography.footnote,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val meta =
                                    listOfNotNull(
                                        file.displayPath.takeIf { it.isNotBlank() && it != file.name },
                                        v1FormatBytes(file.sizeBytes).takeIf { it.isNotBlank() },
                                    ).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = MCode.typography.caption,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = colors.textTertiary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (deliveredDocuments.size > 4) {
                        Text(
                            text = "还有 ${deliveredDocuments.size - 4} 个文件",
                            style = MCode.typography.caption,
                            color = colors.textTertiary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun V1DeliveredImage(
    file: DeliveredFile,
    onOpen: () -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val bitmap by
        produceState<Bitmap?>(initialValue = null, key1 = file.snapshotId) {
            value = runCatching { v1LoadSnapshotImage(context, file.snapshotId) }.getOrNull()
        }
    var fullscreen by remember(file.snapshotId) { mutableStateOf(false) }
    val title = file.name.ifBlank { file.displayPath }
    val decoded = bitmap
    if (decoded != null) {
        Image(
            bitmap = decoded.asImageBitmap(),
            contentDescription = title,
            contentScale = ContentScale.Fit,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .clip(RoundedCornerShape(MCode.radii.lg))
                    .clickable(role = Role.Button) { fullscreen = true },
        )
        if (fullscreen) {
            V1ImagePreviewDialog(bitmap = decoded, title = title, onDismiss = { fullscreen = false })
        }
        return
    }
    val visual = remember(file.name, file.mime) { fileTypeVisual(title, file.mime) }
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MCode.radii.md))
                .clickable(role = Role.Button, onClick = onOpen),
        shape = RoundedCornerShape(MCode.radii.md),
        color = colors.surfaceMuted,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MIconTile(icon = visual.icon, tint = visual.color, size = 32.dp, iconSize = 18.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MCode.typography.subhead,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "点击查看图片",
                    style = MCode.typography.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun V1ProcessingRow(state: ChatUiState) {
    val colors = MCode.colors
    val start =
        state.processingStartedAt
            ?: state.messages.lastOrNull { it.isUser }?.timestamp
            ?: 0L
    var elapsed by remember(state.sessionId, start) {
        mutableStateOf(
            if (start > 0L) ((System.currentTimeMillis() - start) / 1000L).coerceAtLeast(0L) else 0L,
        )
    }
    LaunchedEffect(state.sessionId, start, state.isRunning, state.retry) {
        if (!state.isRunning && state.retry == null) return@LaunchedEffect
        while (true) {
            elapsed =
                if (start > 0L) {
                    ((System.currentTimeMillis() - start) / 1000L).coerceAtLeast(0L)
                } else {
                    0L
                }
            delay(1000L)
        }
    }
    val retry = state.retry
    val label =
        when {
            retry != null -> "模型请求失败，正在重试（第 ${retry.attempt} 次）"
            state.permissions.isNotEmpty() || state.pendingQuestions.isNotEmpty() -> "等待你的确认"
            state.isThinking -> "正在思考"
            else -> "正在处理"
        }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            color = colors.accent,
            strokeWidth = 2.dp,
        )
        Spacer(Modifier.width(8.dp))
        androidx.compose.animation.Crossfade(
            targetState = label,
            animationSpec = androidx.compose.animation.core.tween(MCode.motion.fastMillis),
            modifier = Modifier.weight(1f, fill = false),
            label = "processingStatus",
        ) { status ->
            Text(
                text = status,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (retry?.message?.isNotBlank() == true) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = "· ${retry.message}",
                style = MCode.typography.footnote,
                color = colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        if (elapsed > 0L) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = v1FormatElapsedSeconds(elapsed),
                style = MCode.typography.caption,
                color = colors.textTertiary,
            )
        }
    }
}

@Composable
private fun V1SmallAction(
    text: String,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    Text(
        text = text,
        style = MCode.typography.subhead,
        color = colors.accent,
        modifier =
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 4.dp),
    )
}
