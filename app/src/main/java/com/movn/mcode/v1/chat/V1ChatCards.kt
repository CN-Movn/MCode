package com.movn.mcode.v1.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.core.api.McpElicitation
import com.yugahashimoto.andcode.core.api.PermissionRequest
import com.yugahashimoto.andcode.feature.chat.PatchDiffState
import com.yugahashimoto.andcode.feature.chat.PendingQuestionUi
import com.yugahashimoto.andcode.runtime.PermissionResponse

@Composable
internal fun V1PermissionCard(
    permission: PermissionRequest,
    onRespond: (String, PermissionResponse, Boolean) -> Unit,
) {
    val colors = MCode.colors
    val (tag, details) = remember(permission.permission, permission.patterns) { v1PermissionSummary(permission) }
    var expanded by rememberSaveable(permission.id) { mutableStateOf(false) }
    var overflow by remember(permission.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(MCode.radii.lg)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = colors.warningSoft,
        contentColor = colors.textPrimary,
        border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MIconTile(
                    icon = Icons.Rounded.WarningAmber,
                    tint = colors.warning,
                    size = 36.dp,
                    iconSize = 20.dp,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "需要权限确认",
                        style = MCode.typography.title3,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "智能体请求执行以下操作",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(MCode.radii.full),
                    color = colors.warning.copy(alpha = 0.16f),
                    contentColor = colors.warning,
                ) {
                    Text(
                        text = tag,
                        style = MCode.typography.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            if (details.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(MCode.radii.sm),
                    color = colors.canvas.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, colors.cardBorder),
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                        SelectionContainer {
                            Text(
                                text = details.joinToString("\n"),
                                style = MCode.typography.mono,
                                color = colors.textPrimary,
                                maxLines = if (expanded) Int.MAX_VALUE else 4,
                                overflow = TextOverflow.Ellipsis,
                                onTextLayout = { layout -> if (layout.hasVisualOverflow) overflow = true },
                            )
                        }
                        if (overflow || expanded) {
                            Text(
                                text = if (expanded) "收起" else "显示全部",
                                style = MCode.typography.caption,
                                color = colors.accent,
                                modifier =
                                    Modifier
                                        .padding(top = 6.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(role = Role.Button) { expanded = !expanded }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "智能体需要你的允许才能继续。",
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                V1PillAction(
                    text = "拒绝",
                    onClick = { onRespond(permission.id, PermissionResponse.REJECT, false) },
                    modifier = Modifier.weight(1f),
                    container = colors.surfaceRaised,
                    content = colors.error,
                    border = BorderStroke(1.dp, colors.cardBorder),
                )
                if (permission.canAlwaysAllow) {
                    V1PillAction(
                        text = "始终允许",
                        onClick = { onRespond(permission.id, PermissionResponse.ALWAYS, true) },
                        modifier = Modifier.weight(1f),
                        container = colors.surfaceRaised,
                        content = colors.textPrimary,
                        border = BorderStroke(1.dp, colors.cardBorder),
                    )
                }
                V1PillAction(
                    text = "允许一次",
                    onClick = { onRespond(permission.id, PermissionResponse.ONCE, false) },
                    modifier = Modifier.weight(1f),
                    container = colors.accent,
                    content = colors.onAccent,
                )
            }
        }
    }
}

@Composable
internal fun V1QuestionCard(
    question: PendingQuestionUi,
    onAnswerSelected: (String, Int, String) -> Unit,
    onSubmit: (String) -> Unit,
    onDismiss: (String) -> Unit,
    onCancel: (String) -> Unit,
) {
    val colors = MCode.colors
    val form = question.request.elicitation
    val requestId = question.request.id
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(MCode.radii.lg),
        color = colors.surfaceRaised,
        contentColor = colors.textPrimary,
        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MIconTile(
                    icon = Icons.Rounded.Info,
                    tint = colors.accent,
                    size = 36.dp,
                    iconSize = 20.dp,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (form != null) "MCP 请求确认" else "需要补充信息",
                        style = MCode.typography.title3,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = form?.server?.takeIf { it.isNotBlank() } ?: "智能体在继续之前需要你的回答",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier =
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = !question.isSubmitting,
                                role = Role.Button,
                                onClick = { onDismiss(requestId) },
                            )
                            .semantics {
                                contentDescription = if (form != null) "取消请求" else "稍后回答"
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (form != null) {
                Text(
                    text = form.message,
                    style = MCode.typography.callout,
                    color = colors.textPrimary,
                )
                form.details?.takeIf { it.isNotBlank() }?.let { details ->
                    Text(
                        text = details,
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                form.url?.takeIf { it.isNotBlank() }?.let { url ->
                    SelectionContainer {
                        Text(
                            text = url,
                            style = MCode.typography.footnote,
                            color = colors.accent,
                        )
                    }
                }
            }
            question.request.questions.forEachIndexed { index, prompt ->
                V1QuestionField(
                    question = question,
                    index = index,
                    onAnswerSelected = onAnswerSelected,
                )
            }
            if (!question.error.isNullOrBlank()) {
                Text(
                    text = question.error.orEmpty(),
                    style = MCode.typography.footnote,
                    color = colors.error,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                V1PillAction(
                    text = if (form != null) "拒绝" else "拒绝回答",
                    onClick = { onCancel(requestId) },
                    enabled = !question.isSubmitting,
                    modifier = Modifier.weight(1f),
                    container = colors.surfaceRaised,
                    content = colors.error,
                    border = BorderStroke(1.dp, colors.cardBorder),
                )
                val submitEnabled = question.canSubmit && !question.isSubmitting
                val submitLabel =
                    when {
                        form != null && form.url == null -> "允许"
                        form != null -> "确认"
                        else -> "提交"
                    }
                Surface(
                    modifier =
                        Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 44.dp)
                            .clip(RoundedCornerShape(MCode.radii.full))
                            .clickable(
                                enabled = submitEnabled,
                                role = Role.Button,
                                onClick = { onSubmit(requestId) },
                            ),
                    shape = RoundedCornerShape(MCode.radii.full),
                    color = if (submitEnabled) colors.accent else colors.surfaceStrong,
                    contentColor = if (submitEnabled) colors.onAccent else colors.textTertiary,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (question.isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = colors.textTertiary,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = submitLabel,
                            style = MCode.typography.subhead,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun V1QuestionField(
    question: PendingQuestionUi,
    index: Int,
    onAnswerSelected: (String, Int, String) -> Unit,
) {
    val colors = MCode.colors
    val form = question.request.elicitation
    val prompt = question.request.questions[index]
    val selectedAnswers = question.selectedAnswers.getOrElse(index) { emptyList() }
    val optionLabels = prompt.options.map { it.label }.toSet()
    val customText = selectedAnswers.lastOrNull { it !in optionLabels }.orEmpty()
    val requestId = question.request.id

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        prompt.header?.takeIf { it.isNotBlank() }?.let { header ->
            Text(
                text = if (form?.required(index) == true) "$header *" else header,
                style = MCode.typography.subhead,
                color = colors.accent,
            )
        }
        Text(
            text = prompt.question,
            style = MCode.typography.body,
            color = colors.textPrimary,
        )
        prompt.options.forEach { option ->
            val selected = option.label in selectedAnswers
            val shape = RoundedCornerShape(MCode.radii.sm)
            Surface(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .clickable(
                            enabled = !question.isSubmitting,
                            role = Role.Button,
                            onClick = { onAnswerSelected(requestId, index, option.label) },
                        ),
                shape = shape,
                color = if (selected) colors.accentSoft else colors.surfaceMuted,
                border = BorderStroke(
                    1.dp,
                    if (selected) colors.accent else colors.cardBorder.copy(alpha = 0.7f),
                ),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val indicatorShape =
                        if (prompt.multiple) RoundedCornerShape(6.dp) else CircleShape
                    Box(
                        modifier =
                            Modifier
                                .size(20.dp)
                                .clip(indicatorShape)
                                .background(if (selected) colors.accent else Color.Transparent)
                                .border(
                                    width = 1.5.dp,
                                    color = if (selected) colors.accent else colors.textTertiary,
                                    shape = indicatorShape,
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.onAccent,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = v1OptionLabel(form, index, option.label),
                            style = MCode.typography.callout,
                            color = colors.textPrimary,
                        )
                        option.description?.takeIf { it.isNotBlank() }?.let { description ->
                            Text(
                                text = description,
                                style = MCode.typography.footnote,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
        if (prompt.options.isEmpty() || prompt.custom) {
            if (prompt.options.isNotEmpty()) {
                Text(
                    text = "或输入其他回答",
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
            }
            val fieldShape = RoundedCornerShape(MCode.radii.md)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = fieldShape,
                color = colors.surfaceMuted,
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (customText.isEmpty()) {
                        Text(
                            text =
                                prompt.placeholder?.takeIf { it.isNotBlank() }
                                    ?: if (prompt.options.isEmpty()) "输入你的回答…" else "输入其他回答…",
                            style = MCode.typography.callout,
                            color = colors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = customText,
                        onValueChange = { value -> onAnswerSelected(requestId, index, value) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !question.isSubmitting,
                        textStyle = MCode.typography.callout.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accent),
                        singleLine = !prompt.multiple,
                        maxLines = if (prompt.multiple) 4 else 1,
                        keyboardOptions =
                            KeyboardOptions(
                                imeAction = if (prompt.multiple) ImeAction.Default else ImeAction.Done,
                            ),
                    )
                }
            }
        }
    }
}

private fun v1OptionLabel(
    form: McpElicitation?,
    index: Int,
    label: String,
): String {
    if (form?.isBoolean(index) != true) return label
    return when (label.lowercase()) {
        "true" -> "是"
        "false" -> "否"
        else -> label
    }
}

@Composable
internal fun V1PatchDiffDialog(
    diff: PatchDiffState,
    onDismiss: () -> Unit,
) {
    val colors = MCode.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 640.dp),
            shape = RoundedCornerShape(MCode.radii.lg),
            color = colors.surfaceRaised,
            contentColor = colors.textPrimary,
            border = BorderStroke(1.dp, colors.cardBorder),
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "文件差异",
                            style = MCode.typography.title2,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "${diff.files.size} 个文件",
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                    }
                    Box(
                        modifier =
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onDismiss)
                                .semantics { contentDescription = "关闭差异" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                when (diff) {
                    is PatchDiffState.Loading -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = colors.accent,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "正在读取差异…",
                                style = MCode.typography.callout,
                                color = colors.textSecondary,
                            )
                        }
                    }
                    is PatchDiffState.Unavailable -> V1DiffUnavailable(diff, onDismiss)
                    is PatchDiffState.Loaded -> V1DiffLoaded(diff)
                }
            }
        }
    }
}

@Composable
private fun V1DiffUnavailable(
    diff: PatchDiffState.Unavailable,
    onDismiss: () -> Unit,
) {
    val colors = MCode.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MInlineBanner(
            title = "无法读取差异内容",
            text = "当前运行环境没有返回该变更的补丁内容，以下为已知文件列表。",
            tone = MBannerTone.WARNING,
            modifier = Modifier.fillMaxWidth(),
        )
        if (diff.files.isNotEmpty()) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                diff.files.forEach { file ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = file,
                            style = MCode.typography.footnote,
                            color = colors.textPrimary,
                        )
                    }
                }
            }
        } else {
            Text(
                text = "没有可显示的文件。",
                style = MCode.typography.callout,
                color = colors.textSecondary,
            )
        }
        MPrimaryButton(
            text = "关闭",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun V1DiffLoaded(diff: PatchDiffState.Loaded) {
    val colors = MCode.colors
    val changes = diff.changes
    var selectedPath by rememberSaveable(diff.partId, diff.focusFile) {
        mutableStateOf(diff.focusFile ?: changes.firstOrNull()?.displayPath.orEmpty())
    }
    val selected =
        changes.firstOrNull { it.displayPath == selectedPath } ?: changes.firstOrNull()
    if (changes.size > 1) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            changes.forEach { change ->
                MPillButton(
                    text = change.displayPath.substringAfterLast('/').ifBlank { change.displayPath },
                    selected = change.displayPath == selected?.displayPath,
                    onClick = { selectedPath = change.displayPath },
                    contentDescription = "查看 ${change.displayPath} 的差异",
                )
            }
        }
    }
    selected?.let { change ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = change.displayPath,
                style = MCode.typography.footnote,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val added = if (change.added > 0) change.added else change.additions.toInt()
            val removed = if (change.removed > 0) change.removed else change.deletions.toInt()
            if (added > 0) {
                V1CountBadge("+$added", colors.success, colors.successSoft)
            }
            if (removed > 0) {
                V1CountBadge("-$removed", colors.error, colors.errorSoft)
            }
        }
        val patch = change.patch?.takeIf { it.isNotBlank() }
        if (patch == null) {
            Text(
                text = "该文件没有可显示的补丁内容。",
                style = MCode.typography.callout,
                color = colors.textSecondary,
            )
        } else {
            val lines = remember(patch) { patch.lines() }
            val annotated =
                remember(patch, colors.success, colors.error, colors.accent, colors.textPrimary) {
                    buildAnnotatedString {
                        lines.forEachIndexed { index, line ->
                            val lineStyle =
                                when {
                                    line.startsWith("+") && !line.startsWith("+++") ->
                                        SpanStyle(color = colors.success)
                                    line.startsWith("-") && !line.startsWith("---") ->
                                        SpanStyle(color = colors.error)
                                    line.startsWith("@@") ->
                                        SpanStyle(color = colors.accent)
                                    else ->
                                        SpanStyle(color = colors.textPrimary)
                                }
                            withStyle(lineStyle) { append(line) }
                            if (index != lines.lastIndex) append("\n")
                        }
                    }
                }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(MCode.radii.md),
                color = colors.codeSurface,
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                SelectionContainer {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp)
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp),
                    ) {
                        Text(
                            text = annotated,
                            style = MCode.typography.mono,
                            color = colors.textPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun V1CountBadge(
    text: String,
    tint: Color,
    container: Color,
) {
    Surface(
        shape = RoundedCornerShape(MCode.radii.full),
        color = container,
        contentColor = tint,
    ) {
        Text(
            text = text,
            style = MCode.typography.caption,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
