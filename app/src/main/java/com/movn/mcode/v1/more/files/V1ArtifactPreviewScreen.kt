package com.movn.mcode.v1.more.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.core.api.DeliveredFile
import com.yugahashimoto.andcode.core.api.FileChangeKind
import com.yugahashimoto.andcode.core.api.TurnFileChange
import com.yugahashimoto.andcode.core.storage.MCodeFiles
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFileExport
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private const val MAX_ARTIFACT_PREVIEW_BYTES = 256 * 1024
private const val MAX_ARTIFACT_PREVIEW_CHARS = 300_000
private const val BINARY_SNIFF_BYTES = 1024

private sealed interface ArtifactPreviewContent {
    data object Loading : ArtifactPreviewContent

    data class Text(
        val text: String,
        val truncated: Boolean,
        val isDiff: Boolean,
    ) : ArtifactPreviewContent

    data class Image(val bitmap: Bitmap) : ArtifactPreviewContent

    data class Rich(val preview: V1RichFilePreview) : ArtifactPreviewContent

    data class Binary(val message: String) : ArtifactPreviewContent

    data class Error(val message: String) : ArtifactPreviewContent
}

private data class ArtifactPreviewLoad(
    val preview: ArtifactPreviewContent,
    val shareFile: File? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun V1ArtifactPreviewScreen(
    app: AndCodeApplication,
    entry: DeliverableEntry,
    workspaces: List<WorkspaceRef>,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val targets by app.runtimeRegistry.targets.collectAsState()
    val runtimeName = targets.firstOrNull { it.id == entry.runtimeId }?.let(::runtimeDisplayName)
    val workspaceText = deliverableWorkspaceText(entry, workspaces, runtimeName)

    var reloadKey by remember { mutableIntStateOf(0) }
    var preview by remember(entry.id) { mutableStateOf<ArtifactPreviewContent>(ArtifactPreviewContent.Loading) }
    var shareFile by remember(entry.id) { mutableStateOf<File?>(null) }
    var actionError by remember(entry.id) { mutableStateOf<String?>(null) }

    fun share() {
        val file = shareFile ?: return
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
        val file = shareFile ?: return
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

    LaunchedEffect(entry, reloadKey) {
        preview = ArtifactPreviewContent.Loading
        actionError = null
        shareFile = null
        val runtime = app.runtimeRegistry.target(entry.runtimeId)
        val loaded =
            withContext(Dispatchers.IO) {
                loadArtifactPreview(app, entry, runtime)
            }
        preview = loaded.preview
        shareFile = loaded.shareFile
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
                    text = entry.fileName.ifBlank { entry.displayPath },
                    style = MCode.typography.title2,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = entry.displayPath,
                    style = MCode.typography.mono,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (shareFile != null) {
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
                        onClick = { share() },
                    )
                }
            }
        }

        MCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            contentPadding = PaddingValues(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val isDelivered = entry.payload is DeliverablePayload.Delivered
                    MIconTile(
                        icon = if (isDelivered) Icons.Rounded.Description else Icons.Rounded.Edit,
                        tint = if (isDelivered) colors.categoryFiles else colors.categoryGit,
                        size = 36.dp,
                        iconSize = 20.dp,
                    )
                    Column(Modifier.weight(1f)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isDelivered) {
                                MBadge(text = "交付", tint = colors.success, container = colors.successSoft)
                            } else {
                                MBadge(text = "更改", tint = colors.categoryGit, container = colors.surfaceStrong)
                            }
                            val payload = entry.payload
                            if (payload is DeliverablePayload.Changed) {
                                val kindLabel =
                                    when (payload.change.kind) {
                                        FileChangeKind.CREATED -> "新增"
                                        FileChangeKind.MODIFIED -> "修改"
                                        FileChangeKind.DELETED -> "删除"
                                    }
                                MBadge(text = kindLabel)
                            }
                            MBadge(text = formatDeliverableTime(entry.timestamp))
                        }
                        Spacer(Modifier.height(4.dp))
                        val meta =
                            when (val payload = entry.payload) {
                                is DeliverablePayload.Delivered ->
                                    buildString {
                                        append("文件大小：")
                                        append(formatFileSizeText(payload.file.sizeBytes))
                                        payload.file.mime?.takeIf { it.isNotBlank() }?.let {
                                            append(" · 类型：$it")
                                        }
                                    }
                                is DeliverablePayload.Changed ->
                                    "+${payload.change.additions} 行 / -${payload.change.deletions} 行"
                            }
                        Text(
                            text = meta,
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                    }
                }
                Text(
                    text = "工作区：$workspaceText",
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                entry.sessionTitle?.takeIf { it.isNotBlank() }?.let { title ->
                    Text(
                        text = "会话：$title",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val description =
                    (entry.payload as? DeliverablePayload.Delivered)?.file?.description?.takeIf { it.isNotBlank() }
                if (description != null) {
                    Text(
                        text = description,
                        style = MCode.typography.callout,
                        color = colors.textPrimary,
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
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
            )
        }

        Box(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            when (val current = preview) {
                ArtifactPreviewContent.Loading -> V1FilesLoadingRow(
                    text = "正在读取文件内容…",
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                is ArtifactPreviewContent.Error -> MEmptyState(
                    icon = Icons.Rounded.ErrorOutline,
                    title = "无法预览",
                    body = current.message,
                    modifier = Modifier.fillMaxWidth(),
                    actionLabel = "重试",
                    onAction = { reloadKey += 1 },
                )
                is ArtifactPreviewContent.Binary -> MEmptyState(
                    icon = Icons.Rounded.Description,
                    title = "无法直接预览",
                    body = current.message,
                    modifier = Modifier.fillMaxWidth(),
                )
                is ArtifactPreviewContent.Rich -> V1RichFilePreviewContent(
                    preview = current.preview,
                    modifier = Modifier.fillMaxSize(),
                )
                is ArtifactPreviewContent.Image -> Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                            .clip(RoundedCornerShape(MCode.radii.lg))
                            .background(colors.surfaceMuted)
                            .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = current.bitmap.asImageBitmap(),
                        contentDescription = entry.fileName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                is ArtifactPreviewContent.Text -> Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp),
                ) {
                    if (current.truncated) {
                        MInlineBanner(
                            text = "内容较大，仅显示前部分内容。",
                            tone = MBannerTone.INFO,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        )
                    }
                    if (current.isDiff) {
                        Text(
                            text = "已记录的 diff 补丁",
                            style = MCode.typography.caption,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                        )
                    }
                    MCard(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                        containerColor = colors.codeSurface,
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        SelectionContainer {
                            Text(
                                text = current.text.ifEmpty { "（空文件）" },
                                style = MCode.typography.mono,
                                color = colors.textPrimary,
                            )
                        }
                    }
                }
            }
        }

        if (shareFile != null) {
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
                    onClick = { share() },
                    leadingIcon = Icons.Rounded.Share,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private suspend fun loadArtifactPreview(
    app: AndCodeApplication,
    entry: DeliverableEntry,
    runtime: RuntimeTarget?,
): ArtifactPreviewLoad =
    when (val payload = entry.payload) {
        is DeliverablePayload.Delivered -> loadDeliveredPreview(app, payload.file)
        is DeliverablePayload.Changed -> loadChangedPreview(entry, payload.change, runtime)
    }

private fun loadDeliveredPreview(
    app: AndCodeApplication,
    file: DeliveredFile,
): ArtifactPreviewLoad {
    val snapshot =
        app.artifactSnapshotStore.fileFor(file.snapshotId)
            ?: return ArtifactPreviewLoad(
                ArtifactPreviewContent.Error("找不到该交付文件的快照，可能已被清理。"),
            )
    val meta = app.artifactSnapshotStore.metaFor(file.snapshotId)
    val mime =
        file.mime?.takeIf { it.isNotBlank() }
            ?: meta?.mime?.takeIf { it.isNotBlank() }
            ?: MCodeFiles.guessMimeType(file.name)
    val lowerMime = mime.lowercase(Locale.ROOT)
    val isSvg = lowerMime == "image/svg+xml" || file.name.endsWith(".svg", ignoreCase = true)
    if (lowerMime.startsWith("image/") && !isSvg) {
        val bitmap = decodeImage(snapshot)
        return ArtifactPreviewLoad(
            preview =
                if (bitmap != null) {
                    ArtifactPreviewContent.Image(bitmap)
                } else {
                    ArtifactPreviewContent.Binary("无法解码该图片（可能格式不受支持或文件已损坏），可以使用下方按钮用其他应用打开或分享文件。")
                },
            shareFile = snapshot,
        )
    }
    val rich = v1LoadRichFilePreview(snapshot, file.name, mime)
    if (rich != null) {
        return ArtifactPreviewLoad(
            preview = ArtifactPreviewContent.Rich(rich),
            shareFile = snapshot,
        )
    }
    if (isSvg || MCodeFiles.isTextPreviewable(mime, file.name)) {
        val bytes =
            readPrefix(snapshot, MAX_ARTIFACT_PREVIEW_BYTES)
                ?: return ArtifactPreviewLoad(
                    ArtifactPreviewContent.Error("读取文件快照失败。"),
                    shareFile = snapshot,
                )
        if (bytes.take(BINARY_SNIFF_BYTES).any { it == 0.toByte() }) {
            return ArtifactPreviewLoad(
                ArtifactPreviewContent.Binary(
                    v1LegacyOfficeMessage(file.name)
                        ?: "此文件看起来是二进制内容，无法以文本方式预览。可以使用下方按钮用其他应用打开或分享文件。",
                ),
                shareFile = snapshot,
            )
        }
        val text = String(bytes, Charsets.UTF_8)
        val truncated = snapshot.length() > bytes.size.toLong()
        return ArtifactPreviewLoad(
            ArtifactPreviewContent.Text(
                text = text.ifEmpty { "（空文件）" },
                truncated = truncated,
                isDiff = false,
            ),
            shareFile = snapshot,
        )
    }
    return ArtifactPreviewLoad(
        ArtifactPreviewContent.Binary(
            v1LegacyOfficeMessage(file.name)
                ?: "此文件为二进制内容，无法以文本方式预览。可以使用下方按钮用其他应用打开或分享文件。",
        ),
        shareFile = snapshot,
    )
}

private suspend fun loadChangedPreview(
    entry: DeliverableEntry,
    change: TurnFileChange,
    runtime: RuntimeTarget?,
): ArtifactPreviewLoad {
    val patch = change.patch
    if (!patch.isNullOrBlank()) {
        val truncated = patch.length > MAX_ARTIFACT_PREVIEW_CHARS
        return ArtifactPreviewLoad(
            ArtifactPreviewContent.Text(
                text = if (truncated) patch.take(MAX_ARTIFACT_PREVIEW_CHARS) else patch,
                truncated = truncated,
                isDiff = true,
            ),
        )
    }
    val directory = entry.sessionDirectory
    if (directory.isNullOrBlank() || runtime == null) {
        return ArtifactPreviewLoad(
            ArtifactPreviewContent.Error("这条更改记录没有保存 diff 补丁，且无法确定会话工作区，不能读取当前文件内容。"),
        )
    }
    val relative = relativePathForChange(directory, change)
    if (relative.isNullOrBlank()) {
        return ArtifactPreviewLoad(
            ArtifactPreviewContent.Error("这条更改记录没有保存 diff 补丁，且文件路径不在会话工作区内。"),
        )
    }
    val readResult = runCatching { runtime.readFile(directory, relative) }
    val content = readResult.getOrNull()
    if (content == null) {
        val failure = readResult.exceptionOrNull()
        return ArtifactPreviewLoad(
            ArtifactPreviewContent.Error(
                "无法读取当前文件（可能已被删除或移动）：${failure?.message?.takeIf { it.isNotBlank() } ?: "读取失败"}",
            ),
        )
    }
    val localFile = runCatching { runtime.localFile(directory, relative) }.getOrNull()
    val binary = content.type == "binary" || content.encoding == "base64"
    val displayName = change.displayPath.substringAfterLast('/').ifBlank { entry.fileName }
    if (binary) {
        val mime = MCodeFiles.guessMimeType(displayName, content.mimeType)
        val rich = localFile?.let { file -> v1LoadRichFilePreview(file, displayName, mime) }
        if (rich != null) {
            return ArtifactPreviewLoad(
                preview = ArtifactPreviewContent.Rich(rich),
                shareFile = localFile,
            )
        }
        return ArtifactPreviewLoad(
            ArtifactPreviewContent.Binary(
                v1LegacyOfficeMessage(displayName)
                    ?: "此文件为二进制内容，无法以文本方式预览。可以使用下方按钮用其他应用打开或分享文件。",
            ),
            shareFile = localFile,
        )
    }
    val truncated = content.content.length > MAX_ARTIFACT_PREVIEW_CHARS
    return ArtifactPreviewLoad(
        ArtifactPreviewContent.Text(
            text = if (truncated) content.content.take(MAX_ARTIFACT_PREVIEW_CHARS) else content.content,
            truncated = truncated,
            isDiff = false,
        ),
        shareFile = localFile,
    )
}

private fun relativePathForChange(
    directory: String,
    change: TurnFileChange,
): String? {
    val root = directory.trimEnd('/')
    val candidates =
        buildList {
            if (change.displayPath.isNotBlank()) add(change.displayPath)
            val path = change.path
            if (!path.isNullOrBlank()) {
                when {
                    root.isNotEmpty() && path.startsWith("$root/") -> add(path.removePrefix("$root/"))
                    !path.startsWith("/") -> add(path)
                }
            }
        }
    return candidates
        .asSequence()
        .map { it.replace('\\', '/').removePrefix("./") }
        .firstOrNull { candidate ->
            candidate.isNotBlank() && ".." !in candidate.split('/')
        }
}

private fun readPrefix(
    file: File,
    maxBytes: Int,
): ByteArray? =
    runCatching {
        file.inputStream().use { input ->
            val buffer = ByteArray(maxBytes)
            var total = 0
            while (total < maxBytes) {
                val read = input.read(buffer, total, maxBytes - total)
                if (read < 0) break
                total += read
            }
            if (total == maxBytes) buffer else buffer.copyOf(total)
        }
    }.getOrNull()

private fun decodeImage(file: File): Bitmap? =
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val maxDimension = maxOf(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxDimension / sampleSize > 1600) sampleSize *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        BitmapFactory.decodeFile(file.absolutePath, options)
    }.getOrNull()
