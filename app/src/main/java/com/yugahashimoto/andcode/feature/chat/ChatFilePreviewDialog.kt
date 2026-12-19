package com.yugahashimoto.andcode.feature.chat

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yugahashimoto.andcode.core.storage.MCodeFiles
import com.yugahashimoto.andcode.ui.theme.CodeFontFamily
import com.yugahashimoto.andcode.ui.theme.Radius
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class ChatFileSource(
    val url: String,
    val mime: String,
    val filename: String? = null,
    val sizeBytes: Long = -1L,
)

private sealed interface FilePreviewContent {
    data object Loading : FilePreviewContent
    data class TextPreview(val text: String, val truncated: Boolean) : FilePreviewContent
    data class ImagePreview(val bitmap: Bitmap) : FilePreviewContent
    data class PdfPreview(val file: File) : FilePreviewContent
    data class InfoOnly(val sizeBytes: Long, val mime: String, val readable: Boolean) : FilePreviewContent
    data object Missing : FilePreviewContent
}

private const val MAX_PREVIEW_TEXT_CHARS = 120_000

private fun extractDocxText(bytes: ByteArray): String? =
    runCatching {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val xml = zis.readBytes().toString(Charsets.UTF_8)
                    val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
                    val parser = factory.newPullParser()
                    parser.setInput(xml.reader())
                    val sb = StringBuilder()
                    var event = parser.eventType
                    var inText = false
                    while (event != XmlPullParser.END_DOCUMENT) {
                        when (event) {
                            XmlPullParser.START_TAG -> {
                                val name = parser.name
                                if (name == "w:t" || name == "t") inText = true
                                if (name == "w:br" || name == "br") sb.append('\n')
                                if (name == "w:tab" || name == "tab") sb.append('\t')
                            }
                            XmlPullParser.TEXT -> if (inText) sb.append(parser.text)
                            XmlPullParser.END_TAG -> {
                                val name = parser.name
                                if (name == "w:t" || name == "t") inText = false
                                if (name == "w:p" || name == "p") sb.append("\n\n")
                            }
                        }
                        event = parser.next()
                    }
                    return@runCatching sb.toString().trim().takeIf { it.isNotEmpty() }
                }
                entry = zis.nextEntry
            }
            null
        }
    }.getOrNull()

private fun friendlyMimeLabel(
    filename: String,
    mime: String,
): String {
    val ext = filename.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "docx" -> "Word 文档 (.docx)"
        "doc" -> "Word 文档 (.doc)"
        "xlsx" -> "Excel 表格 (.xlsx)"
        "pptx" -> "PPT 演示文稿 (.pptx)"
        "pdf" -> "PDF 文档"
        "md", "markdown" -> "Markdown 文档"
        "zip" -> "ZIP 压缩包"
        "apk" -> "Android 安装包 (.apk)"
        else -> mime
    }
}

@Composable
fun ChatFilePreviewDialog(
    source: ChatFileSource,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val displayName = remember(source) { MCodeFiles.sanitizeFilename(source.filename ?: source.url, mime = source.mime) }
    val effectiveMime = remember(source) { MCodeFiles.guessMimeType(displayName, source.mime) }
    val mimeLabel = remember(displayName, effectiveMime) { friendlyMimeLabel(displayName, effectiveMime) }

    val content by produceState<FilePreviewContent>(initialValue = FilePreviewContent.Loading, source.url) {
        value = withContext(Dispatchers.IO) {
            val bytes = MCodeFiles.loadBytes(context, source.url) ?: return@withContext FilePreviewContent.Missing
            when {
                MCodeFiles.isImageMimeOrName(effectiveMime, displayName) -> {
                    val bmp = decodeSampledBitmap(bytes, 2048)
                    if (bmp != null) FilePreviewContent.ImagePreview(bmp)
                    else FilePreviewContent.InfoOnly(bytes.size.toLong(), mimeLabel, true)
                }
                effectiveMime == "application/pdf" || displayName.endsWith(".pdf", ignoreCase = true) -> {
                    val tmpDir = File(context.cacheDir, "shared-files").apply { mkdirs() }
                    val pdfFile = File(tmpDir, "preview_${displayName.hashCode()}.pdf")
                    pdfFile.writeBytes(bytes)
                    FilePreviewContent.PdfPreview(pdfFile)
                }
                displayName.endsWith(".docx", ignoreCase = true) -> {
                    val docText = extractDocxText(bytes)
                    if (docText != null) {
                        val truncated = docText.length > MAX_PREVIEW_TEXT_CHARS
                        FilePreviewContent.TextPreview(
                            text = if (truncated) docText.take(MAX_PREVIEW_TEXT_CHARS) else docText,
                            truncated = truncated,
                        )
                    } else {
                        FilePreviewContent.InfoOnly(bytes.size.toLong(), mimeLabel, true)
                    }
                }
                MCodeFiles.isTextPreviewable(effectiveMime, displayName) -> {
                    val full = bytes.toString(Charsets.UTF_8)
                    val truncated = full.length > MAX_PREVIEW_TEXT_CHARS
                    FilePreviewContent.TextPreview(
                        text = if (truncated) full.take(MAX_PREVIEW_TEXT_CHARS) else full,
                        truncated = truncated,
                    )
                }
                else -> FilePreviewContent.InfoOnly(bytes.size.toLong(), mimeLabel, true)
            }
        }
    }

    // Rendered as an in-tree full-screen overlay rather than a Dialog: the Dialog window is
    // positioned below the status bar while Compose still lays its content out at full display
    // height, which clipped the bottom action bar off-screen. An overlay inside the chat's root Box
    // keeps the same edge-to-edge insets the rest of the app uses, so the action bar is always
    // visible above the navigation bar.
    BackHandler(onBack = onDismiss)
    val overlayInteraction = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = overlayInteraction,
                indication = null,
                onClick = {},
            ),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = buildString {
                            append(mimeLabel)
                            if (source.sizeBytes > 0L) append(" · ${MCodeFiles.formatFileSize(source.sizeBytes)}")
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Body
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    when (val state = content) {
                        FilePreviewContent.Loading -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }
                        FilePreviewContent.Missing -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("无法直接读取该文件内容", style = MaterialTheme.typography.titleSmall)
                                Text(source.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        is FilePreviewContent.ImagePreview -> {
                            Image(
                                bitmap = state.bitmap.asImageBitmap(),
                                contentDescription = displayName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().background(Color.Black),
                            )
                        }
                        is FilePreviewContent.TextPreview -> {
                            val isProse =
                                displayName.endsWith(".docx", ignoreCase = true) ||
                                    displayName.endsWith(".md", ignoreCase = true) ||
                                    displayName.endsWith(".markdown", ignoreCase = true) ||
                                    displayName.endsWith(".txt", ignoreCase = true)
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .then(if (isProse) Modifier else Modifier.horizontalScroll(rememberScrollState()))
                                    .padding(16.dp),
                            ) {
                                Text(
                                    text = state.text,
                                    fontFamily = if (isProse) null else CodeFontFamily,
                                    style = if (isProse) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (state.truncated) {
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = "（内容较长，仅预览前 120,000 字符，可点击下方保存或用其他应用打开完整文件）",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        is FilePreviewContent.PdfPreview -> {
                            PdfPreviewBody(state.file)
                        }
                        is FilePreviewContent.InfoOnly -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${state.mime} · ${MCodeFiles.formatFileSize(state.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "暂不支持应用内预览此格式，可一键保存到 Download/MCode 或用设备上的其他应用打开。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val ok = MCodeFiles.openExternally(context, source.url, displayName, effectiveMime)
                                            if (!ok) Toast.makeText(context, "没有可用的应用打开此文件", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(0.75f),
                                ) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("用其他应用打开")
                                }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val saved = MCodeFiles.saveSourceToDownloads(context, source.url, displayName, effectiveMime)
                                            Toast.makeText(
                                                context,
                                                if (saved != null) "已保存到 $saved" else "保存失败",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(0.75f),
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("保存到 Download/MCode")
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                // Action bar — pinned below the body and padded above the navigation bar so it
                // stays visible for every preview kind (text, Word, PDF, image, unsupported).
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PreviewActionButton(
                        icon = Icons.Default.Download,
                        label = "存到下载",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            scope.launch {
                                val saved = MCodeFiles.saveSourceToDownloads(context, source.url, displayName, effectiveMime)
                                Toast.makeText(
                                    context,
                                    if (saved != null) "已保存到 $saved" else "保存失败",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    )
                    PreviewActionButton(
                        icon = Icons.Default.OpenInNew,
                        label = "用其他应用打开",
                        modifier = Modifier.weight(1.5f),
                        onClick = {
                            scope.launch {
                                val ok = MCodeFiles.openExternally(context, source.url, displayName, effectiveMime)
                                if (!ok) Toast.makeText(context, "没有可用的应用打开此文件", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                    PreviewActionButton(
                        icon = Icons.Default.Share,
                        label = "分享",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            scope.launch {
                                val ok = MCodeFiles.shareExternally(context, source.url, displayName, effectiveMime)
                                if (!ok) Toast.makeText(context, "分享失败", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }
    }
}

@Composable
private fun PreviewActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 4.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PdfPreviewBody(file: File) {
    var pageIndex by remember(file) { mutableIntStateOf(0) }
    var pageCount by remember(file) { mutableIntStateOf(0) }
    var bitmap by remember(file) { mutableStateOf<Bitmap?>(null) }

    val rendererHolder = remember(file) {
        runCatching {
            val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            fd to PdfRenderer(fd)
        }.getOrNull()
    }

    DisposableEffect(rendererHolder) {
        pageCount = rendererHolder?.second?.pageCount ?: 0
        onDispose {
            runCatching { rendererHolder?.second?.close() }
            runCatching { rendererHolder?.first?.close() }
        }
    }

    produceState<Unit>(Unit, rendererHolder, pageIndex) {
        val renderer = rendererHolder?.second ?: return@produceState
        if (pageIndex !in 0 until renderer.pageCount) return@produceState
        bitmap = withContext(Dispatchers.IO) {
            renderer.openPage(pageIndex).use { page ->
                val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(android.graphics.Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bmp
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            val img = bitmap
            if (img != null) {
                Surface(shape = RoundedCornerShape(Radius.sm), shadowElevation = 2.dp) {
                    Image(
                        bitmap = img.asImageBitmap(),
                        contentDescription = "PDF 第 ${pageIndex + 1} 页",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                CircularProgressIndicator()
            }
        }
        if (pageCount > 1) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { if (pageIndex > 0) pageIndex-- }, enabled = pageIndex > 0) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "上一页")
                }
                Text("${pageIndex + 1} / $pageCount", style = MaterialTheme.typography.labelLarge)
                IconButton(onClick = { if (pageIndex < pageCount - 1) pageIndex++ }, enabled = pageIndex < pageCount - 1) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "下一页")
                }
            }
        }
    }
}
