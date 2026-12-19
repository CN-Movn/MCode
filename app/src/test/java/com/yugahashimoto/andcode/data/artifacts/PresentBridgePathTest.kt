package com.yugahashimoto.andcode.data.artifacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PresentBridgePathTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `relative delivery path resolves inside a session subdirectory of the workspace`() {
        val nested = File(temp.root, "Download/Quarterly Report/docs").apply { mkdirs() }
        val report = File(nested, "report.docx").apply { writeText("word bytes") }

        val found = findWorkspaceFileBySuffix(temp.root, "docs/report.docx")

        assertEquals(report.canonicalFile, found?.canonicalFile)
    }

    @Test
    fun `newest matching file wins when several workspace projects share a filename`() {
        val old = File(temp.root, "OldProject/report.docx").apply {
            parentFile?.mkdirs()
            writeText("old")
        }
        val recent = File(temp.root, "CurrentProject/nested/report.docx").apply {
            parentFile?.mkdirs()
            writeText("new")
        }
        val base = System.currentTimeMillis() - 60_000L
        old.setLastModified(base)
        recent.setLastModified(base + 30_000L)

        val found = findWorkspaceFileBySuffix(temp.root, "report.docx")

        assertEquals(recent.canonicalFile, found?.canonicalFile)
    }

    @Test
    fun `parent traversal and missing suffixes are rejected`() {
        File(temp.root, "report.docx").writeText("ok")

        assertNull(findWorkspaceFileBySuffix(temp.root, "../report.docx"))
        assertNull(findWorkspaceFileBySuffix(temp.root, "missing.docx"))
    }

    @Test
    fun `generated and hidden cache directories are skipped`() {
        val ignored = File(temp.root, "node_modules/pkg/docs/report.docx").apply {
            parentFile?.mkdirs()
            writeText("dependency fixture")
        }
        File(temp.root, "project/docs").mkdirs()
        val real = File(temp.root, "project/docs/report.docx").apply { writeText("report") }
        ignored.setLastModified(System.currentTimeMillis())

        val found = findWorkspaceFileBySuffix(temp.root, "docs/report.docx")

        assertEquals(real.canonicalFile, found?.canonicalFile)
    }
}
