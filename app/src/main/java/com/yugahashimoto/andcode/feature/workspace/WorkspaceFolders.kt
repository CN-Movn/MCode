package com.yugahashimoto.andcode.feature.workspace

import com.yugahashimoto.andcode.core.storage.DeviceStorage
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import java.io.File

/**
 * Path bookkeeping for the workspace list.
 *
 * Kept out of [WorkspaceViewModel] so it can be tested without Android's encrypted preferences,
 * which is where the deletion rules belong: they decide what gets erased from the device.
 */
object WorkspaceFolders {
    /** The sandbox path every runtime mounts the app's workspace directory at. */
    const val WORKSPACE_ROOT = "/workspace"

    const val GUEST_ROOT = "/"

    /** The phone's own shared storage as seen inside the sandbox. */
    const val DEVICE_STORAGE_PATH = "/sdcard"

    /** Default workspace: the phone's own Download folder, seen as `/sdcard/Download` in the sandbox. */
    const val DEFAULT_WORKSPACE_PATH = "/sdcard/Download"

    const val DEVICE_STORAGE_PERMISSION_MESSAGE =
        "手机工作区需要授予“所有文件访问权限”后才能使用，请先返回 MCode 授权；MCode 不会把新对话写入内部 /workspace。"

    private const val SHARED_STORAGE_ROOT = "/storage/emulated/0"
    private const val SHARED_STORAGE_ALIAS = DEVICE_STORAGE_PATH

    fun displayName(path: String): String = path.trimEnd('/').substringAfterLast('/').ifBlank { path }

    /** Canonical sandbox spelling: `/storage/emulated/0/...` becomes `/sdcard/...`. */
    fun canonicalGuestPath(path: String): String {
        val normalized = normalize(path)
        return when {
            normalized == SHARED_STORAGE_ROOT -> SHARED_STORAGE_ALIAS
            normalized.startsWith("$SHARED_STORAGE_ROOT/") ->
                SHARED_STORAGE_ALIAS + normalized.removePrefix(SHARED_STORAGE_ROOT)
            else -> normalized
        }
    }

    fun isValidWorkspacePath(path: String): Boolean = canonicalGuestPath(path) != GUEST_ROOT

    /** True for folders on the phone's own storage (`/sdcard/...` or `/storage/...`), never Linux sandbox paths. */
    fun isPhoneStoragePath(path: String): Boolean = DeviceStorage.isDeviceStoragePath(canonicalGuestPath(path))

    /** Default workspace is always a phone folder; the fallback is Download. */
    fun sanitizedDefaultWorkspacePath(path: String?): String =
        canonicalGuestPath(path.orEmpty()).takeIf(::isPhoneStoragePath) ?: DEFAULT_WORKSPACE_PATH

    fun defaultWorkspaceRef(path: String): WorkspaceRef {
        val normalized = canonicalGuestPath(path)
        val name = if (normalized == DEFAULT_WORKSPACE_PATH) "Download" else displayName(normalized)
        return WorkspaceRef(id = normalized, name = name, path = normalized)
    }

    /** Removes [path] (and its shared-storage alias) from the hidden-project list. */
    fun withoutHiddenPath(
        hidden: List<String>,
        path: String,
    ): List<String> {
        val canonical = canonicalGuestPath(path)
        return hidden.filterNot { hiddenPath ->
            hiddenPath == path || canonicalGuestPath(hiddenPath) == canonical
        }
    }

    /** Leading slash, no trailing slash, no empty segments — `/` stays `/`. */
    fun normalize(path: String): String {
        val segments = path.trim().split('/').filter { it.isNotEmpty() && it != "." }
        return if (segments.isEmpty()) GUEST_ROOT else "/" + segments.joinToString("/")
    }

    fun parentOf(path: String): String {
        val normalized = normalize(path)
        if (normalized == GUEST_ROOT) return GUEST_ROOT
        return normalize(normalized.substringBeforeLast('/'))
    }

    fun childOf(
        path: String,
        name: String,
    ): String = normalize("${normalize(path)}/$name")

    fun isInsideWorkspaceRoot(path: String): Boolean {
        val normalized = normalize(path)
        return normalized != WORKSPACE_ROOT && normalized.startsWith("$WORKSPACE_ROOT/")
    }

    /**
     * The folders to show: what the runtime reports, plus the ones this device registered, minus
     * the ones the user removed.
     *
     * Removals have to be remembered rather than just unregistered. Most rows are not registrations
     * at all — the runtimes report a folder because a past chat ran there or because it sits on
     * disk — so dropping the registration left the row exactly where it was, which is what made
     * "remove from list" and "delete files" both look like they had done nothing.
     */
    fun visibleWorkspaces(
        runtimeWorkspaces: List<WorkspaceRef>,
        registered: List<WorkspaceRef>,
        hidden: Set<String>,
        phoneStorageOnly: Boolean = false,
    ): List<WorkspaceRef> {
        val normalizedHidden = hidden.mapTo(HashSet()) { canonicalGuestPath(it) }
        val byPath = linkedMapOf<String, WorkspaceRef>()
        registered
            .filter { !phoneStorageOnly || isPhoneStoragePath(it.path) }
            .forEach { ref ->
                val canonicalPath = canonicalGuestPath(ref.path)
                byPath[canonicalPath] =
                    if (ref.path == canonicalPath) ref else ref.copy(id = canonicalPath, path = canonicalPath)
            }
        // Local workspaces are phone folders only: the Linux sandbox paths (`/workspace`, `/root`,
        // ...) are internal runtime details and the default Download folder covers fresh chats.
        // A remote runtime's list is taken as is, since those paths can be real projects there.
        runtimeWorkspaces.filterNot { it.path == WORKSPACE_ROOT }.forEach { ref ->
            if (phoneStorageOnly && !isPhoneStoragePath(ref.path)) return@forEach
            val canonicalPath = canonicalGuestPath(ref.path)
            val normalizedRef =
                if (ref.path == canonicalPath) ref else ref.copy(id = canonicalPath, path = canonicalPath)
            val existing = byPath[canonicalPath]
            byPath[canonicalPath] =
                if (existing == null) {
                    normalizedRef
                } else {
                    // The registered row wins for the name, but the runtime's project
                    // identity still belongs to the same folder.
                    existing.copy(projectId = existing.projectId ?: normalizedRef.projectId)
                }
        }
        normalizedHidden.forEach { byPath.remove(it) }
        return byPath.values.toList()
    }

    /**
     * The on-device folder holding a workspace's files, or null when there is nothing to delete.
     *
     * Only folders under [WORKSPACE_ROOT] answer: that mount is the app's own directory, so it is
     * the one place a "delete files" is unambiguously about files this app put there. The whole
     * relative path is used — resolving by basename alone, as this once did, pointed at a
     * same-named folder directly under the mount whenever the workspace was nested.
     */
    fun deletableHostDirectory(
        workspaceHostDir: File,
        path: String,
    ): File? {
        if (!isInsideWorkspaceRoot(path)) return null
        val relative = normalize(path).removePrefix(WORKSPACE_ROOT).trim('/')
        if (relative.isEmpty()) return null
        return containedIn(workspaceHostDir, relative)
    }

    /**
     * The host directory behind a sandbox path, for browsing.
     *
     * `/workspace` is a bind mount of the app's workspace directory, `/sdcard` and `/storage` are
     * bind mounts of the device's own storage, and everything else lives in the Linux rootfs the
     * runtimes are unpacked into, which is a plain directory tree this app owns.
     */
    fun hostDirectory(
        rootfsHostDir: File?,
        workspaceHostDir: File,
        path: String,
        deviceStorage: DeviceStorage.Mounts = DeviceStorage.Mounts.None,
    ): File? {
        val normalized = canonicalGuestPath(path)
        if (normalized == WORKSPACE_ROOT) return workspaceHostDir
        if (isInsideWorkspaceRoot(normalized)) {
            return containedIn(workspaceHostDir, normalized.removePrefix(WORKSPACE_ROOT).trim('/'))
        }
        // Ahead of the rootfs, so a `/sdcard` directory that happens to exist inside the rootfs
        // cannot shadow the device's own files once the mount is there.
        if (DeviceStorage.isDeviceStoragePath(normalized)) {
            return DeviceStorage.hostDirectory(deviceStorage, normalized)
        }
        val rootfs = rootfsHostDir ?: return null
        val relative = normalized.trim('/')
        return if (relative.isEmpty()) rootfs.absoluteFile.normalize() else containedIn(rootfs, relative)
    }

    /**
     * The bind-mount roots to show as synthetic entries when browsing [GUEST_ROOT].
     *
     * `/workspace` and the device storage mounts are bind mounts, so the rootfs usually has no entry
     * for any of them: the folder holding every imported and cloned project, and the phone's own
     * files, would both be missing from a plain listing of "/".
     */
    fun syntheticRootNames(mounts: DeviceStorage.Mounts): List<String> =
        listOf(displayName(WORKSPACE_ROOT)) + DeviceStorage.guestRoots(mounts).map(::displayName)

    /** [relative] resolved under [root], or null when it climbs back out of it. */
    private fun containedIn(
        root: File,
        relative: String,
    ): File? {
        val base = root.absoluteFile.normalize()
        val resolved = File(base, relative).absoluteFile.normalize()
        return resolved.takeIf { it.path.startsWith(base.path + File.separator) }
    }
}
