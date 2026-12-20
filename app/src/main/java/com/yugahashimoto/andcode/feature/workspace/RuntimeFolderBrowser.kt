package com.yugahashimoto.andcode.feature.workspace

import com.yugahashimoto.andcode.core.storage.DeviceStorage
import java.io.File

/**
 * Browses the phone's own folders for workspace selection.
 *
 * Workspaces are phone folders (`/sdcard/...` and mounted volumes under `/storage/...`); the Linux
 * environment's internal directories are deliberately not offered. The listing reads the host
 * filesystem through [DeviceStorage] rather than asking an agent, so it works while the runtime is
 * stopped and before a Linux environment is installed.
 */
class RuntimeFolderBrowser(
    private val rootfsHostDir: File,
    private val workspaceHostDir: File,
    private val deviceStorage: () -> DeviceStorage.Mounts = DeviceStorage::mounts,
) {
    /** False before any runtime is installed; phone storage access can also make browsing available. */
    fun isAvailable(): Boolean = rootfsHostDir.isDirectory || !deviceStorage().isEmpty

    fun children(path: String): List<String> {
        val normalized = WorkspaceFolders.canonicalGuestPath(path)
        if (!WorkspaceFolders.isPhoneStoragePath(normalized)) return emptyList()
        val host =
            WorkspaceFolders.hostDirectory(rootfsHostDir, workspaceHostDir, normalized, deviceStorage())
                ?: return emptyList()
        return host.listFiles().orEmpty()
            .filter { it.isDirectory }
            .map { it.name }
            .distinct()
            .sortedWith(compareBy({ it.startsWith(".") }, { it.lowercase() }))
    }
}
