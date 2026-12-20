package com.movn.mcode.v1.more.files

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.core.api.OpenCodeFileContent
import com.yugahashimoto.andcode.core.storage.MCodeFiles
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFileExport
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal data class WorkspaceFilePreviewRequest(
    val runtime: RuntimeTarget,
    val directory: String,
    val path: String,
    val title: String,
    val subtitle: String? = null,
)

private const val MAX_WORKSPACE_PREVIEW_CHARS = 500_000

@Composable
internal fun V1WorkspaceFilePreviewScreen(
    request: WorkspaceFilePreviewRequest,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var reloadKey by remember { mutableIntStateOf(0) }
    var content by remember(request) { mutableStateOf<OpenCodeFileContent?>(null) }
    var localFile by remember(request) { mutableStateOf<File?>(null) }
    var richPreview by remember(request) { mutableStateOf<V1RichFilePreview?>(null) }
    var isLoading by remember(request) { mutableStateOf(true) }
    var error by remember(request) { mutableStateOf<String?>(null) }
    var actionError by remember(request) { mutableStateOf<String?>(null) }

    fun shareFile() {
        val file = localFile ?: return
        actionError = null
        coroutineScope.launch {
            runCatching {
                val intent = WorkspaceFileExport.shareIntent(context, file)
                context.startActivity(intent)
            }.onFailure { failure ->
                actionError = "分享失败：${failure.message?.takeIf { it.isNotBlank() } ?: "未知错误"}"
            }
        }
    }

    fun openWithOtherApp() {
        val file = localFile ?: return
        actionError = null
        coroutineScope.launch {
            runCatching {
                val intent = WorkspaceFileExport.openIntent(context, file)
                context.startActivity(intent)
            }.onFailure { failure ->
                actionError = "无法用其他应用打开：${failure.message?.takeIf { it.isNotBlank() } ?: "未找到可处理该文件的应用"}"
            }
        }
    }

    BackHandler(onBack = onBack)

    LaunchedEffect(request, reloadKey) {
        isLoading = true
        error = null
        actionError = null
        content = null
        localFile = null
        richPreview = null
        val result =
            withContext(Dispatchers.IO) {
                val read = runCatching { request.runtime.readFile(request.directory, request.path) }
                val local = runCatching { request.runtime.localFile(request.directory, request.path) }.getOrNull()
                read to local
            }
        localFile = result.second
        result.first.fold(
            onSuccess = { content = it },
            onFailure = { failure ->
                error = failure.message?.takeIf { it.isNotBlank() } ?: "读取文件失败，请稍后重试。"
            },
        )
        val loaded = result.first.getOrNull()
        val local = result.second
        if (loaded != null && local != null && (loaded.type == "binary" || loaded.encoding == "base64")) {
            val displayName = request.title.ifBlank { request.path.substringAfterLast('/') }
            val mime = MCodeFiles.guessMimeType(displayName, loaded.mimeType)
            richPreview =
                withContext(Dispatchers.IO) {
                    runCatching { v1LoadRichFilePreview(local, displayName, mime) }.getOrNull()
                }
        }
        isLoading = false
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MFloatingIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                onClick = onBack,
            )
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    text = request.title,
                    style = MCode.typography.title2,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(request.subtitle?.takeIf { it.isNotBlank() }, request.path)
                        .joinToString(" · "),
                    style = MCode.typography.mono,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (localFile != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    MFloatingIconButton(
                        icon = Icons.Rounded.OpenInNew,
                        contentDescription = "用其他应用打开",
                        onClick = { openWithOtherApp() },
                    )
                    MFloatingIconButton(
                        icon = Icons.Rounded.Share,
                        contentDescription = "分享文件",
                        onClick = { shareFile() },
                    )
                }
            }
        }
        if (!actionError.isNullOrBlank()) {
            MInlineBanner(
                text = actionError.orEmpty(),
                tone = MBannerTone.ERROR,
                actionLabel = "关闭",
                onAction = { actionError = null },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            val loaded = content
            val rich = richPreview
            when {
                isLoading -> V1FilesLoadingRow(
                    text = "正在读取文件…",
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                error != null -> MEmptyState(
                    icon = Icons.Rounded.ErrorOutline,
                    title = "无法读取文件",
                    body = error,
                    modifier = Modifier.fillMaxWidth(),
                    actionLabel = "重试",
                    onAction = { reloadKey += 1 },
                )
                rich != null -> V1RichFilePreviewContent(
                    preview = rich,
                    modifier = Modifier.fillMaxSize(),
                )
                loaded != null -> {
                    val binary = loaded.type == "binary" || loaded.encoding == "base64"
                    if (binary) {
                        val detail =
                            if (localFile != null) {
                                "此文件为二进制内容，无法以文本方式预览。可使用下方按钮用其他应用打开或分享文件。"
                            } else {
                                "当前远程运行时未提供本地文件副本，无法直接预览该二进制文件。"
                            }
                        MEmptyState(
                            icon = Icons.Rounded.Description,
                            title = "无法直接预览",
                            body = detail,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        val truncated = loaded.content.length > MAX_WORKSPACE_PREVIEW_CHARS
                        val shown =
                            if (truncated) {
                                loaded.content.take(MAX_WORKSPACE_PREVIEW_CHARS)
                            } else {
                                loaded.content
                            }
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 20.dp),
                        ) {
                            if (truncated) {
                                MInlineBanner(
                                    text = "文件较大，仅显示前 ${MAX_WORKSPACE_PREVIEW_CHARS / 1000} 千字符。",
                                    tone = MBannerTone.INFO,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                )
                            }
                            MCard(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                containerColor = colors.codeSurface,
                                contentPadding = PaddingValues(16.dp),
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = shown.ifEmpty { "（空文件）" },
                                        style = MCode.typography.mono,
                                        color = colors.textPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (localFile != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MPrimaryButton(
                    text = "用其他应用打开",
                    onClick = { openWithOtherApp() },
                    leadingIcon = Icons.Rounded.OpenInNew,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f),
                )
                MPrimaryButton(
                    text = "分享文件",
                    onClick = { shareFile() },
                    leadingIcon = Icons.Rounded.Share,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
