package com.movn.mcode.v1.more.files

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class V1RichFilePreviewInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun docxPreviewRendersParagraphsAndTables() {
        val document =
            V1RichFilePreview.Document(
                blocks =
                    listOf(
                        V1DocumentBlock.Paragraph("Word 标题", headingLevel = 1),
                        V1DocumentBlock.Paragraph("正文内容"),
                        V1DocumentBlock.Table(listOf(listOf("A1", "B1"), listOf("A2", "B2"))),
                    ),
                truncated = false,
            )
        composeRule.setContent {
            MCodeTheme {
                V1RichFilePreviewContent(document, Modifier.fillMaxSize())
            }
        }
        composeRule.onNodeWithText("Word 标题").assertIsDisplayed()
        composeRule.onNodeWithText("正文内容").assertIsDisplayed()
        composeRule.onNodeWithText("A1").assertIsDisplayed()
    }

    @Test
    fun spreadsheetPreviewRendersSheetsAndSwitchesTabs() {
        val spreadsheet =
            V1RichFilePreview.Spreadsheet(
                sheets =
                    listOf(
                        V1Sheet("汇总", listOf(listOf("名称", "数量"), listOf("苹果", "3"))),
                        V1Sheet("明细", listOf(listOf("说明", "第二张表"))),
                    ),
                truncated = false,
            )
        composeRule.setContent {
            MCodeTheme {
                V1RichFilePreviewContent(spreadsheet, Modifier.fillMaxSize())
            }
        }
        composeRule.onNodeWithText("苹果").assertIsDisplayed()
        composeRule.onNodeWithText("明细").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("第二张表").assertIsDisplayed()
    }

    @Test
    fun slidesPreviewRendersSlideCards() {
        val slides =
            V1RichFilePreview.Slides(
                slides =
                    listOf(
                        V1Slide(index = 0, title = "演示标题", lines = listOf("要点一", "要点二")),
                        V1Slide(index = 1, title = "第二页", lines = emptyList()),
                    ),
                truncated = false,
            )
        composeRule.setContent {
            MCodeTheme {
                V1RichFilePreviewContent(slides, Modifier.fillMaxSize())
            }
        }
        composeRule.onNodeWithText("演示标题").assertIsDisplayed()
        composeRule.onNodeWithText("要点一").assertIsDisplayed()
        composeRule.onNodeWithText("第二页").assertIsDisplayed()
    }

    @Test
    fun pdfPreviewLoadsPageCountAndRendersFirstPage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "mcode-pdf-preview-test.pdf")
        try {
            val pdf = PdfDocument()
            repeat(2) { index ->
                val pageInfo = PdfDocument.PageInfo.Builder(300, 400, index + 1).create()
                val page = pdf.startPage(pageInfo)
                page.canvas.drawColor(Color.WHITE)
                page.canvas.drawText(
                    "Page ${index + 1}",
                    32f,
                    64f,
                    Paint().apply {
                        color = Color.BLACK
                        textSize = 24f
                    },
                )
                pdf.finishPage(page)
            }
            FileOutputStream(file).use { pdf.writeTo(it) }
            pdf.close()

            val preview = runBlocking { v1LoadRichFilePreview(file, "sample.pdf", "application/pdf") }
            assertNotNull(preview)
            val pdfPreview = preview as V1RichFilePreview.Pdf
            assertEquals(2, pdfPreview.pageCount)
            assertEquals(2, pdfPreview.totalPageCount)
            val pageBitmap = v1RenderPdfPage(file, 0)
            assertNotNull(pageBitmap)

            composeRule.setContent {
                MCodeTheme {
                    V1RichFilePreviewContent(pdfPreview, Modifier.fillMaxSize())
                }
            }
            composeRule.onNodeWithText("第 1 页").assertIsDisplayed()
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithContentDescription("PDF 第 1 页").fetchSemanticsNodes().isNotEmpty()
            }
        } finally {
            file.delete()
        }
    }
}
