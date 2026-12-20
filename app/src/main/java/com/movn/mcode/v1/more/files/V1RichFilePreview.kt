package com.movn.mcode.v1.more.files

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

internal sealed interface V1RichFilePreview {
    data class Pdf(
        val file: File,
        val pageCount: Int,
        val totalPageCount: Int,
        val truncated: Boolean,
    ) : V1RichFilePreview

    data class Document(
        val blocks: List<V1DocumentBlock>,
        val truncated: Boolean,
    ) : V1RichFilePreview

    data class Spreadsheet(
        val sheets: List<V1Sheet>,
        val truncated: Boolean,
    ) : V1RichFilePreview

    data class Slides(
        val slides: List<V1Slide>,
        val truncated: Boolean,
    ) : V1RichFilePreview
}

internal sealed interface V1DocumentBlock {
    data class Paragraph(
        val text: String,
        val headingLevel: Int = 0,
        val listItem: Boolean = false,
    ) : V1DocumentBlock

    data class Table(val rows: List<List<String>>) : V1DocumentBlock
}

internal data class V1Sheet(
    val name: String,
    val rows: List<List<String>>,
)

internal data class V1Slide(
    val index: Int,
    val title: String?,
    val lines: List<String>,
)

private enum class RichKind { PDF, DOCX, XLSX, PPTX }

private const val MAX_PDF_PAGES = 60
private const val MAX_PDF_RENDER_DIMENSION = 1400
private const val MAX_DOCUMENT_BLOCKS = 600
private const val MAX_TABLE_ROWS = 200
private const val MAX_TABLE_COLS = 24
private const val MAX_SHEETS = 8
private const val MAX_SHEET_ROWS = 300
private const val MAX_SHEET_COLS = 40
private const val MAX_SLIDES = 80
private const val MAX_ZIP_ENTRIES = 2_000
private const val MAX_ZIP_ENTRY_BYTES = 12 * 1024 * 1024
private const val MAX_ZIP_TOTAL_BYTES = 48 * 1024 * 1024

private fun richKind(
    displayName: String,
    mime: String?,
): RichKind? {
    val name = displayName.lowercase(Locale.ROOT).substringAfterLast('/')
    val mimeLower = mime?.lowercase(Locale.ROOT).orEmpty().substringBefore(';').trim()
    return when {
        name.endsWith(".pdf") || mimeLower == "application/pdf" -> RichKind.PDF
        name.endsWith(".docx") ||
            mimeLower == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> RichKind.DOCX
        name.endsWith(".xlsx") ||
            mimeLower == "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> RichKind.XLSX
        name.endsWith(".pptx") ||
            mimeLower == "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> RichKind.PPTX
        else -> null
    }
}

internal fun v1LegacyOfficeMessage(displayName: String): String? {
    val lower = displayName.lowercase(Locale.ROOT)
    return if (
        lower.endsWith(".doc") ||
        lower.endsWith(".xls") ||
        lower.endsWith(".ppt") ||
        lower.endsWith(".wps") ||
        lower.endsWith(".et") ||
        lower.endsWith(".dps")
    ) {
        "该文件为旧版 Office 格式，暂不支持内置预览。可使用下方“用其他应用打开”或“分享文件”。"
    } else {
        null
    }
}

internal fun v1LoadRichFilePreview(
    file: File,
    displayName: String,
    mime: String?,
): V1RichFilePreview? {
    val kind = richKind(displayName, mime) ?: return null
    if (!file.isFile) return null
    return runCatching {
        when (kind) {
            RichKind.PDF -> loadPdfPreview(file)
            RichKind.DOCX -> file.inputStream().use { parseDocx(it) }
            RichKind.XLSX -> file.inputStream().use { parseXlsx(it) }
            RichKind.PPTX -> file.inputStream().use { parsePptx(it) }
        }
    }.getOrNull()
}

private fun loadPdfPreview(file: File): V1RichFilePreview.Pdf? {
    val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    descriptor.use { pfd ->
        PdfRenderer(pfd).use { renderer ->
            val total = renderer.pageCount
            if (total <= 0) return null
            val shown = minOf(total, MAX_PDF_PAGES)
            return V1RichFilePreview.Pdf(
                file = file,
                pageCount = shown,
                totalPageCount = total,
                truncated = total > shown,
            )
        }
    }
}

internal fun v1RenderPdfPage(
    file: File,
    pageIndex: Int,
    maxDimension: Int = MAX_PDF_RENDER_DIMENSION,
): Bitmap? =
    runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                if (pageIndex !in 0 until renderer.pageCount) return@runCatching null
                renderer.openPage(pageIndex).use { page ->
                    val maxSide = maxOf(page.width, page.height).coerceAtLeast(1)
                    val scale = (maxDimension.toFloat() / maxSide).coerceIn(0.5f, 2.5f)
                    val width = (page.width * scale).toInt().coerceAtLeast(1)
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            }
        }
    }.getOrNull()

// --- OOXML parsing (pure Kotlin, testable without Android runtime) ---------------------------------

private val xmlEntityRegex = Regex("&(#x[0-9A-Fa-f]+|#[0-9]+|amp|lt|gt|quot|apos);")
private val xmlAttributeRegex = Regex("([A-Za-z_][\\w:.-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')")

internal fun decodeXmlEntities(value: String): String {
    if ('&' !in value) return value
    return xmlEntityRegex.replace(value) { match ->
        when (val entity = match.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            else -> {
                val code =
                    if (entity.startsWith("#x", ignoreCase = true)) {
                        entity.drop(2).toIntOrNull(16)
                    } else {
                        entity.drop(1).toIntOrNull(10)
                    }
                if (code != null && Character.isValidCodePoint(code)) {
                    String(Character.toChars(code))
                } else {
                    match.value
                }
            }
        }
    }
}

private fun xmlAttributes(value: String): Map<String, String> =
    xmlAttributeRegex.findAll(value).associate { match ->
        match.groupValues[1] to decodeXmlEntities(match.groupValues[2].ifEmpty { match.groupValues[3] })
    }

private fun xmlAttr(
    value: String,
    name: String,
): String? = xmlAttributes(value)[name]

private fun readZipTextEntries(
    input: InputStream,
    accept: (String) -> Boolean,
): Map<String, String> {
    val entries = linkedMapOf<String, String>()
    var totalBytes = 0
    var entryCount = 0
    ZipInputStream(input).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            if (entry.isDirectory) continue
            entryCount++
            if (entryCount > MAX_ZIP_ENTRIES) break
            val name = entry.name.replace('\\', '/').removePrefix("./")
            if (!accept(name)) continue
            if (totalBytes >= MAX_ZIP_TOTAL_BYTES) break
            val limit = minOf(MAX_ZIP_ENTRY_BYTES, MAX_ZIP_TOTAL_BYTES - totalBytes)
            val bytes = readBounded(zip, limit) ?: continue
            totalBytes += bytes.size
            entries[name] = String(bytes, Charsets.UTF_8)
        }
    }
    return entries
}

private fun readBounded(
    input: InputStream,
    maxBytes: Int,
): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        total += read
        if (total > maxBytes) return null
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

// --- DOCX -----------------------------------------------------------------------------------------

private val wordBlockRegex = Regex("<w:(p|tbl)\\b[^>]*>.*?</w:\\1>", RegexOption.DOT_MATCHES_ALL)
private val wordRunRegex =
    Regex("<w:t\\b[^>]*>(.*?)</w:t>|<w:(?:br|cr)\\b[^>]*/?>|<w:tab\\b[^>]*/>", RegexOption.DOT_MATCHES_ALL)
private val wordRowRegex = Regex("<w:tr\\b[^>]*>.*?</w:tr>", RegexOption.DOT_MATCHES_ALL)
private val wordCellRegex = Regex("<w:tc\\b[^>]*>.*?</w:tc>", RegexOption.DOT_MATCHES_ALL)
private val wordStyleTagRegex = Regex("<w:pStyle\\b[^>]*>")
private val wordHeadingNumberRegex = Regex("\\d+")

private fun wordText(fragment: String): String {
    val out = StringBuilder()
    for (match in wordRunRegex.findAll(fragment)) {
        val raw = match.value
        when {
            raw.startsWith("<w:tab") -> out.append('\t')
            raw.startsWith("<w:t") -> out.append(decodeXmlEntities(match.groupValues[1]))
            else -> out.append('\n')
        }
    }
    return out.toString()
}

private fun wordHeadingLevel(paragraphXml: String): Int {
    val styleTag = wordStyleTagRegex.find(paragraphXml)?.value ?: return 0
    val style = xmlAttr(styleTag, "w:val")?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: return 0
    return when {
        style.contains("heading") -> wordHeadingNumberRegex.find(style)?.value?.toIntOrNull()?.coerceIn(1, 3) ?: 1
        style == "title" -> 1
        style == "subtitle" -> 2
        style in setOf("1", "2", "3") -> style.toInt()
        else -> 0
    }
}

private fun parseWordTable(fragment: String): List<List<String>> =
    wordRowRegex
        .findAll(fragment)
        .take(MAX_TABLE_ROWS)
        .map { row ->
            wordCellRegex
                .findAll(row.value)
                .take(MAX_TABLE_COLS)
                .map { cell ->
                    wordText(cell.value).lineSequence().map(String::trim).filter(String::isNotEmpty).joinToString(" ")
                }
                .toList()
        }
        .filter { row -> row.any(String::isNotBlank) }
        .toList()

internal fun parseDocx(input: InputStream): V1RichFilePreview.Document? {
    val entries = readZipTextEntries(input) { it == "word/document.xml" }
    val xml = entries["word/document.xml"] ?: return null
    val body = Regex("<w:body\\b[^>]*>(.*)</w:body>", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1) ?: xml
    val blocks = mutableListOf<V1DocumentBlock>()
    var truncated = false
    for (match in wordBlockRegex.findAll(body)) {
        if (blocks.size >= MAX_DOCUMENT_BLOCKS) {
            truncated = true
            break
        }
        val raw = match.value
        if (raw.startsWith("<w:tbl")) {
            val rows = parseWordTable(raw)
            if (rows.isNotEmpty()) {
                if (rows.size >= MAX_TABLE_ROWS || rows.any { it.size >= MAX_TABLE_COLS }) truncated = true
                blocks += V1DocumentBlock.Table(rows)
            }
        } else {
            val text =
                wordText(raw)
                    .replace("\r", "")
                    .lineSequence()
                    .map(String::trimEnd)
                    .joinToString("\n")
                    .trim()
            if (text.isNotBlank()) {
                val heading = wordHeadingLevel(raw)
                val listItem = "<w:numPr" in raw || text.startsWith("• ") || text.startsWith("- ")
                blocks += V1DocumentBlock.Paragraph(text, heading, listItem)
            }
        }
    }
    return V1RichFilePreview.Document(blocks = blocks, truncated = truncated)
}

// --- XLSX -----------------------------------------------------------------------------------------

private val xlsxRowRegex = Regex("<row\\b[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL)
private val xlsxCellRegex = Regex("<c\\b([^>]*?)(?:/>|>(.*?)</c>)", RegexOption.DOT_MATCHES_ALL)
private val xlsxValueRegex = Regex("<v\\b[^>]*>(.*?)</v>", RegexOption.DOT_MATCHES_ALL)
private val xlsxTextRegex = Regex("<t\\b[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL)
private val xlsxPhoneticRegex = Regex("<rPh\\b[^>]*>.*?</rPh>", RegexOption.DOT_MATCHES_ALL)
private val xlsxSheetTagRegex = Regex("<sheet\\b[^>]*>")
private val xlsxRelationshipRegex = Regex("<Relationship\\b[^>]*>")
private val xlsxSharedStringRegex = Regex("<si\\b[^>]*>(.*?)</si>", RegexOption.DOT_MATCHES_ALL)
private val xlsxWorksheetPathRegex = Regex("^xl/worksheets/sheet(\\d+)\\.xml$")

private fun xlsxColumnIndex(cellRef: String?): Int? {
    val letters = cellRef?.takeWhile { it.isLetter() }.orEmpty()
    if (letters.isEmpty()) return null
    var value = 0
    for (ch in letters.uppercase(Locale.ROOT)) {
        if (ch !in 'A'..'Z') return null
        value = value * 26 + (ch - 'A' + 1)
    }
    return (value - 1).takeIf { it >= 0 }
}

private fun xlsxTargetPath(raw: String): String? {
    val cleaned = raw.replace('\\', '/').trim().removePrefix("./")
    if (cleaned.isBlank() || ".." in cleaned.split('/')) return null
    return when {
        cleaned.startsWith("/") -> cleaned.removePrefix("/")
        cleaned.startsWith("xl/") -> cleaned
        else -> "xl/$cleaned"
    }
}

internal fun parseXlsx(input: InputStream): V1RichFilePreview.Spreadsheet? {
    val entries =
        readZipTextEntries(input) { name ->
            name == "xl/workbook.xml" ||
                name == "xl/_rels/workbook.xml.rels" ||
                name == "xl/sharedStrings.xml" ||
                xlsxWorksheetPathRegex.matches(name)
        }
    val workbook = entries["xl/workbook.xml"] ?: return null
    val relationships =
        entries["xl/_rels/workbook.xml.rels"]
            ?.let { xml ->
                xlsxRelationshipRegex
                    .findAll(xml)
                    .mapNotNull { match ->
                        val attrs = xmlAttributes(match.value)
                        val id = attrs["Id"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val target = attrs["Target"]?.let(::xlsxTargetPath) ?: return@mapNotNull null
                        id to target
                    }
                    .toMap()
            }
            .orEmpty()
    val sheetRefs =
        xlsxSheetTagRegex
            .findAll(workbook)
            .mapNotNull { match ->
                val attrs = xmlAttributes(match.value)
                val name = attrs["name"]?.takeIf { it.isNotBlank() } ?: "Sheet"
                val relationshipId = attrs["r:id"] ?: attrs["id"] ?: return@mapNotNull null
                val target = relationships[relationshipId] ?: return@mapNotNull null
                name to target
            }
            .toList()
            .ifEmpty {
                entries.keys
                    .mapNotNull { name ->
                        val number = xlsxWorksheetPathRegex.find(name)?.groupValues?.get(1) ?: return@mapNotNull null
                        "Sheet $number" to name
                    }
                    .sortedBy { (_, name) -> xlsxWorksheetPathRegex.find(name)?.groupValues?.get(1)?.toIntOrNull() ?: Int.MAX_VALUE }
            }
    if (sheetRefs.isEmpty()) return null
    val sharedStrings =
        entries["xl/sharedStrings.xml"]
            ?.let { xml ->
                xlsxSharedStringRegex
                    .findAll(xml)
                    .map { match ->
                        val withoutPhonetic = xlsxPhoneticRegex.replace(match.groupValues[1], "")
                        xlsxTextRegex
                            .findAll(withoutPhonetic)
                            .joinToString("") { textMatch -> decodeXmlEntities(textMatch.groupValues[1]) }
                    }
                    .toList()
            }
            .orEmpty()
    var truncated = sheetRefs.size > MAX_SHEETS
    val sheets = mutableListOf<V1Sheet>()
    for ((sheetName, target) in sheetRefs.take(MAX_SHEETS)) {
        val xml = entries[target] ?: continue
        val rows = mutableListOf<List<String>>()
        for (rowMatch in xlsxRowRegex.findAll(xml)) {
            if (rows.size >= MAX_SHEET_ROWS) {
                truncated = true
                break
            }
            val cells = mutableListOf<String>()
            var nextColumn = 0
            for (cellMatch in xlsxCellRegex.findAll(rowMatch.groupValues[1])) {
                val attrs = xmlAttributes(cellMatch.groupValues[1])
                val inner = cellMatch.groupValues.getOrNull(2).orEmpty()
                val column = xlsxColumnIndex(attrs["r"]) ?: nextColumn
                if (column >= MAX_SHEET_COLS) {
                    truncated = true
                    continue
                }
                if (cells.size <= column) {
                    while (cells.size <= column) cells += ""
                }
                val rawValue = xlsxValueRegex.find(inner)?.groupValues?.get(1)
                val cellValue =
                    when (attrs["t"]) {
                        "s" -> rawValue?.trim()?.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                        "inlineStr" ->
                            xlsxTextRegex
                                .findAll(inner)
                                .joinToString("") { textMatch -> decodeXmlEntities(textMatch.groupValues[1]) }
                        "b" -> if (rawValue?.trim() == "1") "TRUE" else "FALSE"
                        "str", "e" -> decodeXmlEntities(rawValue.orEmpty())
                        else -> decodeXmlEntities(rawValue.orEmpty())
                    }
                cells[column] = cellValue.replace("\r", "").replace('\n', ' ').trim()
                nextColumn = column + 1
            }
            val trimmed = cells.dropLastWhile { it.isEmpty() }
            if (trimmed.isNotEmpty()) rows += trimmed
        }
        sheets += V1Sheet(name = sheetName, rows = rows)
    }
    if (sheets.isEmpty()) return null
    return V1RichFilePreview.Spreadsheet(sheets = sheets, truncated = truncated)
}

// --- PPTX -----------------------------------------------------------------------------------------

private val pptxParagraphRegex = Regex("<a:p\\b[^>]*>(.*?)</a:p>", RegexOption.DOT_MATCHES_ALL)
private val pptxTextRegex = Regex("<a:t\\b[^>]*>(.*?)</a:t>", RegexOption.DOT_MATCHES_ALL)
private val pptxSlidePathRegex = Regex("^ppt/slides/slide(\\d+)\\.xml$")

internal fun parsePptx(input: InputStream): V1RichFilePreview.Slides? {
    val entries = readZipTextEntries(input) { pptxSlidePathRegex.matches(it) }
    val slideEntries =
        entries.entries
            .filter { pptxSlidePathRegex.matches(it.key) }
            .sortedBy { entry ->
                pptxSlidePathRegex.find(entry.key)?.groupValues?.get(1)?.toIntOrNull() ?: Int.MAX_VALUE
            }
    if (slideEntries.isEmpty()) return null
    val truncated = slideEntries.size > MAX_SLIDES
    val slides =
        slideEntries.take(MAX_SLIDES).mapIndexed { index, (_, xml) ->
            val paragraphs =
                pptxParagraphRegex
                    .findAll(xml)
                    .map { paragraph ->
                        pptxTextRegex
                            .findAll(paragraph.groupValues[1])
                            .joinToString("") { textMatch -> decodeXmlEntities(textMatch.groupValues[1]) }
                            .trim()
                    }
                    .filter(String::isNotBlank)
                    .toList()
            V1Slide(
                index = index,
                title = paragraphs.firstOrNull(),
                lines = paragraphs.drop(1),
            )
        }
    return V1RichFilePreview.Slides(slides = slides, truncated = truncated)
}
