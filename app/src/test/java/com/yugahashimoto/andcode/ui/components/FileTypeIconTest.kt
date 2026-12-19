package com.yugahashimoto.andcode.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileTypeIconTest {
    @Test
    fun `common office and document extensions get distinct categories`() {
        val cases =
            mapOf(
                "report.docx" to FileTypeCategory.WORD,
                "report.doc" to FileTypeCategory.WORD,
                "manual.pdf" to FileTypeCategory.PDF,
                "budget.xlsx" to FileTypeCategory.SPREADSHEET,
                "data.csv" to FileTypeCategory.SPREADSHEET,
                "slides.pptx" to FileTypeCategory.PRESENTATION,
                "README.md" to FileTypeCategory.MARKDOWN,
                "notes.txt" to FileTypeCategory.TEXT,
                "Main.kt" to FileTypeCategory.CODE,
                "config.json" to FileTypeCategory.DATA,
                "settings.ini" to FileTypeCategory.CONFIG,
                "archive.zip" to FileTypeCategory.ARCHIVE,
                "photo.png" to FileTypeCategory.IMAGE,
                "song.mp3" to FileTypeCategory.AUDIO,
                "clip.mp4" to FileTypeCategory.VIDEO,
                "app.apk" to FileTypeCategory.APK,
                "book.epub" to FileTypeCategory.EBOOK,
            )
        cases.forEach { (name, expected) ->
            assertEquals(name, expected, classifyFileType(name))
        }
        assertEquals(FileTypeCategory.UNKNOWN, classifyFileType("unknown.bin"))
    }

    @Test
    fun `mime type is used when the extension is missing or generic`() {
        val cases =
            mapOf(
                "application/pdf" to FileTypeCategory.PDF,
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to FileTypeCategory.WORD,
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to FileTypeCategory.SPREADSHEET,
                "application/vnd.openxmlformats-officedocument.presentationml.presentation" to FileTypeCategory.PRESENTATION,
                "image/png" to FileTypeCategory.IMAGE,
                "audio/mpeg" to FileTypeCategory.AUDIO,
                "video/mp4" to FileTypeCategory.VIDEO,
                "application/zip" to FileTypeCategory.ARCHIVE,
                "application/vnd.android.package-archive" to FileTypeCategory.APK,
                "text/markdown" to FileTypeCategory.MARKDOWN,
                "text/plain" to FileTypeCategory.TEXT,
            )
        cases.forEach { (mime, expected) ->
            assertEquals(mime, expected, classifyFileType("download", mime))
        }
    }

    @Test
    fun `delivered file visuals differ in icon and accent for common formats`() {
        val names = listOf("report.docx", "manual.pdf", "budget.xlsx", "slides.pptx", "archive.zip", "photo.png", "app.apk")
        val visuals = names.map { fileTypeVisual(it) }
        assertEquals(names.size, visuals.map { it.icon }.distinct().size)
        assertEquals(names.size, visuals.map { it.color }.distinct().size)
        assertNotEquals(visuals[0], visuals[1])
        assertTrue(classifyFileType("README.MD") == FileTypeCategory.MARKDOWN)
    }
}
