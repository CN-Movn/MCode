package com.yugahashimoto.andcode.feature.workspace

import com.yugahashimoto.andcode.core.storage.DeviceStorage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WorkspaceDefaultsTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `default workspace is the phone Download folder`() {
        assertEquals("/sdcard/Download", WorkspaceFolders.DEFAULT_WORKSPACE_PATH)
        val ref = WorkspaceFolders.defaultWorkspaceRef(WorkspaceFolders.DEFAULT_WORKSPACE_PATH)
        assertEquals("Download", ref.name)
        assertEquals("/sdcard/Download", ref.path)
    }

    @Test
    fun `emulated storage paths canonicalize to sdcard alias`() {
        assertEquals("/sdcard/Download", WorkspaceFolders.canonicalGuestPath("/storage/emulated/0/Download/"))
        assertEquals("/sdcard/Documents/proj", WorkspaceFolders.canonicalGuestPath("/storage/emulated/0/Documents/proj"))
        assertEquals("/sdcard/MyFolder", WorkspaceFolders.canonicalGuestPath("/sdcard/MyFolder"))
        assertEquals("/workspace/app", WorkspaceFolders.canonicalGuestPath("/workspace/app"))
    }

    @Test
    fun `host directory resolves sdcard paths through shared storage`() {
        val shared = folder.newFolder("shared")
        val target = File(shared, "Download").apply { mkdirs() }
        val resolved =
            WorkspaceFolders.hostDirectory(
                rootfsHostDir = null,
                workspaceHostDir = folder.newFolder("workspace"),
                path = "/sdcard/Download",
                deviceStorage = DeviceStorage.Mounts(sharedStorage = shared, volumes = null),
            )
        assertEquals(target.canonicalFile, resolved?.canonicalFile)
    }

    @Test
    fun `custom workspace paths are accepted and root is rejected`() {
        assertEquals("/sdcard/Documents/project", WorkspaceFolders.canonicalGuestPath(" /sdcard/Documents/project "))
        org.junit.Assert.assertTrue(WorkspaceFolders.isValidWorkspacePath("/sdcard/Documents/project"))
        org.junit.Assert.assertFalse(WorkspaceFolders.isValidWorkspacePath("/"))
    }

    @Test
    fun `only phone folders are accepted as local workspaces and the default falls back to Download`() {
        org.junit.Assert.assertTrue(WorkspaceFolders.isPhoneStoragePath("/sdcard/Documents/project"))
        org.junit.Assert.assertTrue(WorkspaceFolders.isPhoneStoragePath("/storage/emulated/0/Download"))
        org.junit.Assert.assertFalse(WorkspaceFolders.isPhoneStoragePath("/workspace"))
        org.junit.Assert.assertFalse(WorkspaceFolders.isPhoneStoragePath("/workspace/app"))
        org.junit.Assert.assertFalse(WorkspaceFolders.isPhoneStoragePath("/root/project"))

        assertEquals("/sdcard/Download", WorkspaceFolders.sanitizedDefaultWorkspacePath(null))
        assertEquals("/sdcard/Download", WorkspaceFolders.sanitizedDefaultWorkspacePath("/workspace"))
        assertEquals("/sdcard/Documents", WorkspaceFolders.sanitizedDefaultWorkspacePath("/storage/emulated/0/Documents"))
    }
}
