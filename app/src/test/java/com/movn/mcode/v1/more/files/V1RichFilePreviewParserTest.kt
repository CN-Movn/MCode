package com.movn.mcode.v1.more.files

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class V1RichFilePreviewParserTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun zipBytes(entries: Map<String, String>): ByteArray =
        ByteArrayOutputStream().use { out ->
            ZipOutputStream(out).use { zip ->
                entries.forEach { (name, content) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(content.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }
            out.toByteArray()
        }

    @Test
    fun docxExtractsHeadingsParagraphsTablesAndListItemsInOrder() {
        val xml =
            """
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Title &amp; Intro</w:t></w:r></w:p>
                <w:p><w:r><w:t>Hello</w:t></w:r><w:r><w:t xml:space="preserve"> world</w:t></w:r></w:p>
                <w:tbl>
                  <w:tr><w:tc><w:p><w:r><w:t>A1</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>B1</w:t></w:r></w:p></w:tc></w:tr>
                  <w:tr><w:tc><w:p><w:r><w:t>A2</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>B2</w:t></w:r></w:p></w:tc></w:tr>
                </w:tbl>
                <w:p><w:pPr><w:numPr><w:ilvl w:val="0"/></w:numPr></w:pPr><w:r><w:t>Item one</w:t></w:r></w:p>
              </w:body>
            </w:document>
            """.trimIndent()
        val document = parseDocx(ByteArrayInputStream(zipBytes(mapOf("word/document.xml" to xml))))
        assertNotNull(document)
        val blocks = document!!.blocks
        assertEquals(4, blocks.size)
        val heading = blocks[0] as V1DocumentBlock.Paragraph
        assertEquals("Title & Intro", heading.text)
        assertEquals(1, heading.headingLevel)
        assertEquals("Hello world", (blocks[1] as V1DocumentBlock.Paragraph).text)
        val table = blocks[2] as V1DocumentBlock.Table
        assertEquals(listOf(listOf("A1", "B1"), listOf("A2", "B2")), table.rows)
        val item = blocks[3] as V1DocumentBlock.Paragraph
        assertEquals("Item one", item.text)
        assertTrue(item.listItem)
    }

    @Test
    fun xlsxExtractsSheetNamesSharedStringsNumbersBooleansAndCellPositions() {
        val entries =
            mapOf(
                "xl/workbook.xml" to
                    """<workbook><sheets><sheet name="Summary" sheetId="1" r:id="rId1"/><sheet name="Data" sheetId="2" r:id="rId2"/></sheets></workbook>""",
                "xl/_rels/workbook.xml.rels" to
                    """<Relationships>
                       <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                       <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="/xl/worksheets/sheet2.xml"/>
                       </Relationships>""".trimIndent(),
                "xl/sharedStrings.xml" to
                    """<sst><si><t>Name</t></si><si><r><rPr/><t>Hel</t></r><r><t>lo</t></r></si><si><t>世界</t></si></sst>""",
                "xl/worksheets/sheet1.xml" to
                    """<worksheet><sheetData>
                       <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="inlineStr"><is><t>Score</t></is></c></row>
                       <row r="2"><c r="A2" t="s"><v>1</v></c><c r="B2"><v>42</v></c><c r="C2" t="b"><v>1</v></c></row>
                       </sheetData></worksheet>""".trimIndent(),
                "xl/worksheets/sheet2.xml" to
                    """<worksheet><sheetData><row r="1"><c r="C1" t="s"><v>2</v></c></row></sheetData></worksheet>""",
            )
        val spreadsheet = parseXlsx(ByteArrayInputStream(zipBytes(entries)))
        assertNotNull(spreadsheet)
        val sheets = spreadsheet!!.sheets
        assertEquals(listOf("Summary", "Data"), sheets.map { it.name })
        assertEquals(
            listOf(
                listOf("Name", "Score"),
                listOf("Hello", "42", "TRUE"),
            ),
            sheets[0].rows,
        )
        assertEquals(listOf(listOf("", "", "世界")), sheets[1].rows)
    }

    @Test
    fun pptxReadsSlidesInNumericOrderAndJoinsRuns() {
        val entries =
            mapOf(
                "ppt/slides/slide10.xml" to
                    """<p:sld><p:cSld><p:spTree><p:sp><p:txBody>
                       <a:p><a:r><a:t>Last slide &amp; more</a:t></a:r></a:p>
                       </p:txBody></p:sp></p:spTree></p:cSld></p:sld>""".trimIndent(),
                "ppt/slides/slide2.xml" to
                    """<p:sld><p:cSld><p:spTree><p:sp><p:txBody>
                       <a:p><a:r><a:t>Second</a:t></a:r><a:r><a:t> slide</a:t></a:r></a:p>
                       <a:p><a:r><a:t>Point one</a:t></a:r></a:p>
                       <a:p></a:p>
                       <a:p><a:r><a:t>Point two</a:t></a:r></a:p>
                       </p:txBody></p:sp></p:spTree></p:cSld></p:sld>""".trimIndent(),
            )
        val slides = parsePptx(ByteArrayInputStream(zipBytes(entries)))
        assertNotNull(slides)
        assertEquals(2, slides!!.slides.size)
        assertEquals("Second slide", slides.slides[0].title)
        assertEquals(listOf("Point one", "Point two"), slides.slides[0].lines)
        assertEquals("Last slide & more", slides.slides[1].title)
        assertTrue(slides.slides[1].lines.isEmpty())
    }

    @Test
    fun corruptOfficeArchivesReturnNull() {
        val junk = "not a zip".toByteArray()
        assertNull(parseDocx(ByteArrayInputStream(junk)))
        assertNull(parseXlsx(ByteArrayInputStream(junk)))
        assertNull(parsePptx(ByteArrayInputStream(junk)))
    }

    @Test
    fun loaderHandlesDocxFileAndLegacyOfficeHint() {
        val xml = """<w:document><w:body><w:p><w:r><w:t>Hello file</w:t></w:r></w:p></w:body></w:document>"""
        val file = File(temp.root, "sample.docx")
        file.writeBytes(zipBytes(mapOf("word/document.xml" to xml)))
        val loaded = v1LoadRichFilePreview(file, "sample.docx", null)
        assertTrue(loaded is V1RichFilePreview.Document)
        assertEquals("Hello file", ((loaded as V1RichFilePreview.Document).blocks.single() as V1DocumentBlock.Paragraph).text)
        assertNotNull(v1LegacyOfficeMessage("legacy.doc"))
        assertNotNull(v1LegacyOfficeMessage("legacy.xls"))
        assertNotNull(v1LegacyOfficeMessage("legacy.ppt"))
        assertNull(v1LegacyOfficeMessage("modern.docx"))
    }
}
