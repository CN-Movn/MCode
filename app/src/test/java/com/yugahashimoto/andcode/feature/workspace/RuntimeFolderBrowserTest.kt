package com.yugahashimoto.andcode.feature.workspace

import com.yugahashimoto.andcode.core.storage.DeviceStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RuntimeFolderBrowserTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var rootfs: File
    private lateinit var workspace: File
    private lateinit var sharedStorage: File

    private fun browser(deviceStorage: DeviceStorage.Mounts = DeviceStorage.Mounts.None): RuntimeFolderBrowser {
        rootfs = temporaryFolder.newFolder("rootfs")
        workspace = temporaryFolder.newFolder("workspace")
        return RuntimeFolderBrowser(rootfs, workspace) { deviceStorage }
    }

    private fun grantedStorage(): DeviceStorage.Mounts {
        sharedStorage = temporaryFolder.newFolder("emulated")
        return DeviceStorage.Mounts(sharedStorage = sharedStorage, volumes = temporaryFolder.newFolder("volumes"))
    }

    @Test
    fun `the root and Linux sandbox directories are never browsable`() {
        val browser = browser()
        File(rootfs, "root").mkdirs()
        File(rootfs, "etc").mkdirs()
        File(rootfs, "projects").mkdirs()
        File(workspace, "and-code").mkdirs()

        assertEquals(emptyList<String>(), browser.children("/"))
        assertEquals(emptyList<String>(), browser.children("/root"))
        assertEquals(emptyList<String>(), browser.children("/workspace"))
        assertEquals(emptyList<String>(), browser.children("/workspace/and-code"))
    }

    @Test
    fun `the phone's own folders are listed like any other`() {
        val mounts = grantedStorage()
        val browser = browser(mounts)
        File(sharedStorage, "Download").mkdirs()
        File(sharedStorage, "Documents").mkdirs()
        File(sharedStorage, "notes.txt").writeText("not a directory")

        assertEquals(listOf("Documents", "Download"), browser.children("/sdcard"))
    }

    @Test
    fun `emulated storage aliases browse the same phone folders`() {
        val mounts = grantedStorage()
        val browser = browser(mounts)
        File(sharedStorage, "Download/Project").mkdirs()

        assertEquals(listOf("Project"), browser.children("/storage/emulated/0/Download"))
    }

    @Test
    fun `hidden folders sort last so real workspace folders are seen first`() {
        val mounts = grantedStorage()
        val browser = browser(mounts)
        File(sharedStorage, ".cache").mkdirs()
        File(sharedStorage, "Projects").mkdirs()

        assertEquals(listOf("Projects", ".cache"), browser.children("/sdcard"))
    }

    @Test
    fun `a path that climbs out of the sandbox lists nothing`() {
        val mounts = grantedStorage()
        val browser = browser(mounts)

        assertEquals(emptyList<String>(), browser.children("/sdcard/../../etc"))
    }

    @Test
    fun `without storage access the phone folders are not listed`() {
        val browser = browser()
        File(rootfs, "root").mkdirs()

        assertEquals(emptyList<String>(), browser.children("/"))
        assertEquals(emptyList<String>(), browser.children("/sdcard"))
    }

    @Test
    fun `browsing is unavailable until the runtime or phone storage is available`() {
        val installed = browser()
        val missing = File(temporaryFolder.root, "not-installed")

        assertFalse(RuntimeFolderBrowser(missing, workspace) { DeviceStorage.Mounts.None }.isAvailable())
        assertTrue(installed.isAvailable())
        val mounts = grantedStorage()
        assertTrue(RuntimeFolderBrowser(missing, workspace) { mounts }.isAvailable())
    }
}
