package com.movn.mcode.v1.more.files

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.theme.MCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun V1RichFilePreviewContent(
    preview: V1RichFilePreview,
    modifier: Modifier = Modifier,
) {
    when (preview) {
        is V1RichFilePreview.Pdf -> V1PdfPreview(preview, modifier)
        is V1RichFilePreview.Document -> V1DocumentPreview(preview, modifier)
        is V1RichFilePreview.Spreadsheet -> V1SpreadsheetPreview(preview, modifier)
        is V1RichFilePreview.Slides -> V1SlidesPreview(preview, modifier)
    }
}

@Composable
private fun V1PdfPreview(
    pdf: V1RichFilePreview.Pdf,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (pdf.truncated) {
            item(key = "pdf-truncated") {
                MInlineBanner(
                    text = "PDF 共 ${pdf.totalPageCount} 页，仅显示前 ${pdf.pageCount} 页。",
                    tone = MBannerTone.INFO,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        itemsIndexed(List(pdf.pageCount) { it }, key = { _, index -> "pdf-page-$index" }) { _, index ->
            V1PdfPage(file = pdf.file, pageIndex = index)
        }
        item(key = "pdf-bottom-space") { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun V1PdfPage(
    file: java.io.File,
    pageIndex: Int,
) {
    val colors = MCode.colors
    val bitmap by
        produceState<android.graphics.Bitmap?>(initialValue = null, key1 = file.absolutePath, key2 = pageIndex) {
            value = withContext(Dispatchers.IO) { v1RenderPdfPage(file, pageIndex) }
        }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "第 ${pageIndex + 1} 页",
            style = MCode.typography.caption,
            color = colors.textSecondary,
        )
        val pageBitmap = bitmap
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(MCode.radii.md))
                    .background(colors.surfaceMuted)
                    .padding(6.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (pageBitmap != null) {
                Image(
                    bitmap = pageBitmap.asImageBitmap(),
                    contentDescription = "PDF 第 ${pageIndex + 1} 页",
                    contentScale = ContentScale.Fit,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(pageBitmap.width.toFloat() / pageBitmap.height.toFloat()),
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.width(22.dp).height(22.dp),
                        color = colors.accent,
                        strokeWidth = 2.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun V1DocumentPreview(
    document: V1RichFilePreview.Document,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (document.truncated) {
            item(key = "doc-truncated") {
                MInlineBanner(
                    text = "文档内容较大，仅显示前部分内容。",
                    tone = MBannerTone.INFO,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (document.blocks.isEmpty()) {
            item(key = "doc-empty") {
                Text(
                    text = "（空文档）",
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        }
        itemsIndexed(document.blocks, key = { index, _ -> "doc-block-$index" }) { _, block ->
            when (block) {
                is V1DocumentBlock.Paragraph -> {
                    val style =
                        when (block.headingLevel) {
                            1 -> MCode.typography.title2
                            2 -> MCode.typography.title3
                            3 -> MCode.typography.subhead
                            else -> MCode.typography.body
                        }
                    Text(
                        text = if (block.listItem && !block.text.startsWith("• ")) "• ${block.text}" else block.text,
                        style = style,
                        color = colors.textPrimary,
                        fontWeight =
                            if (block.headingLevel in 1..3) {
                                FontWeight.SemiBold
                            } else if (block.listItem) {
                                FontWeight.Normal
                            } else {
                                null
                            },
                        modifier = Modifier.fillMaxWidth().padding(top = if (block.headingLevel in 1..3) 6.dp else 0.dp),
                    )
                }
                is V1DocumentBlock.Table -> V1DocumentTable(block.rows)
            }
        }
        item(key = "doc-bottom-space") { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun V1DocumentTable(rows: List<List<String>>) {
    val colors = MCode.colors
    val columnCount = remember(rows) { rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1 }
    val cellWidth = 132.dp
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .clip(RoundedCornerShape(MCode.radii.sm))
                .border(1.dp, colors.divider, RoundedCornerShape(MCode.radii.sm)),
    ) {
        Column(modifier = Modifier.width(cellWidth * columnCount.toFloat())) {
            rows.forEachIndexed { rowIndex, row ->
                Row {
                    for (column in 0 until columnCount) {
                        Box(
                            modifier =
                                Modifier
                                    .width(cellWidth)
                                    .border(0.5.dp, colors.divider)
                                    .background(if (rowIndex == 0) colors.surfaceStrong else colors.surfaceMuted)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = row.getOrNull(column).orEmpty(),
                                style = MCode.typography.footnote,
                                color = colors.textPrimary,
                                fontWeight = if (rowIndex == 0) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun V1SpreadsheetPreview(
    spreadsheet: V1RichFilePreview.Spreadsheet,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    var selectedIndex by rememberSaveable(spreadsheet) { mutableIntStateOf(0) }
    val selectedSheet = spreadsheet.sheets.getOrNull(selectedIndex) ?: spreadsheet.sheets.first()
    Column(modifier = modifier.fillMaxSize()) {
        if (spreadsheet.truncated) {
            MInlineBanner(
                text = "表格内容较大，仅显示前部分工作表或行列。",
                tone = MBannerTone.INFO,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        if (spreadsheet.sheets.size > 1) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                spreadsheet.sheets.forEachIndexed { index, sheet ->
                    MPillButton(
                        text = sheet.name.ifBlank { "Sheet ${index + 1}" },
                        selected = index == selectedIndex,
                        onClick = { selectedIndex = index },
                    )
                }
            }
        } else {
            Spacer(Modifier.height(4.dp))
        }
        val rows = selectedSheet.rows
        val columnCount =
            remember(selectedSheet) {
                rows.maxOfOrNull { it.size }?.coerceIn(1, MAX_SHEET_COLUMNS) ?: 1
            }
        if (rows.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "（空工作表）",
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
            }
            return@Column
        }
        val cellWidth = 116.dp
        val tableWidth = cellWidth * columnCount.toFloat()
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
        ) {
            LazyColumn(
                modifier = Modifier.width(tableWidth).fillMaxHeight(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
            ) {
                itemsIndexed(rows, key = { index, _ -> "sheet-row-$selectedIndex-$index" }) { rowIndex, row ->
                    Row {
                        for (column in 0 until columnCount) {
                            val header = rowIndex == 0
                            Box(
                                modifier =
                                    Modifier
                                        .width(cellWidth)
                                        .border(0.5.dp, colors.divider)
                                        .background(if (header) colors.surfaceStrong else colors.surfaceMuted)
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = row.getOrNull(column).orEmpty(),
                                    style = if (header) MCode.typography.footnote else MCode.typography.caption,
                                    color = colors.textPrimary,
                                    fontWeight = if (header) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val MAX_SHEET_COLUMNS = 40

@Composable
private fun V1SlidesPreview(
    slides: V1RichFilePreview.Slides,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (slides.truncated) {
            item(key = "slides-truncated") {
                MInlineBanner(
                    text = "演示文稿页数较多，仅显示前 ${slides.slides.size} 页。",
                    tone = MBannerTone.INFO,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        itemsIndexed(slides.slides, key = { index, slide -> "slide-${slide.index}-$index" }) { index, slide ->
            MCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "幻灯片 ${index + 1}",
                        style = MCode.typography.caption,
                        color = colors.textSecondary,
                    )
                    if (slide.title != null) {
                        Text(
                            text = slide.title,
                            style = MCode.typography.title3,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (slide.lines.isEmpty() && slide.title == null) {
                        Text(
                            text = "（此页没有可提取的文本内容）",
                            style = MCode.typography.callout,
                            color = colors.textSecondary,
                        )
                    } else {
                        slide.lines.forEach { line ->
                            Text(
                                text = line,
                                style = MCode.typography.body,
                                color = colors.textPrimary,
                            )
                        }
                    }
                }
            }
        }
        item(key = "slides-bottom-space") { Spacer(Modifier.height(8.dp)) }
    }
}
