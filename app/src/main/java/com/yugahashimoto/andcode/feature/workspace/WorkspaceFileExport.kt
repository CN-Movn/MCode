package com.yugahashimoto.andcode.feature.workspace

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Gets a workspace file out of the app: to another app through the share sheet, or to the phone's
 * storage through the system's save dialog. Neither needs a storage permission; Android has no
 * general "files and media" permission for this any more.
 */
internal object WorkspaceFileExport {
    /** Fallback type for a save; a typed name keeps its extension whatever the type. */
    const val SAVE_MIME_TYPE = "application/octet-stream"

    private const val SHARE_DIR = "shared-files"
    private const val STALE_SHARE_MILLIS = 60 * 60 * 1000L

    /**
     * A chooser that shares a copy of [file].
     *
     * The copy sits in a folder of the app's cache that [FileProvider] exposes, one folder per share.
     * Sharing the file in place would mean exposing the whole rootfs or device storage through the
     * provider, and a file outside its configured paths cannot be shared at all. Copies from earlier
     * shares are removed after an hour, long enough for the receiving app to have read them.
     */
    private suspend fun copyForSharing(
        context: Context,
        file: File,
    ): File =
        withContext(Dispatchers.IO) {
            val shareRoot = File(context.cacheDir, SHARE_DIR)
            val now = System.currentTimeMillis()
            shareRoot.listFiles()?.filter { now - it.lastModified() > STALE_SHARE_MILLIS }?.forEach { it.deleteRecursively() }
            val folder = File(shareRoot, now.toString()).apply { mkdirs() }
            file.copyTo(File(folder, file.name), overwrite = true)
        }

    suspend fun shareIntent(
        context: Context,
        file: File,
    ): Intent {
        val copy = copyForSharing(context, file)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", copy)
        val send =
            Intent(Intent.ACTION_SEND)
                .setType(mimeType(file.name))
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // The chooser passes the read grant on only for URIs in the clip data.
        send.clipData = ClipData.newRawUri(file.name, uri)
        return Intent.createChooser(send, null)
    }

    /**
     * A chooser that opens a copy of [file] with another installed app (`ACTION_VIEW`).
     * The original file may live inside the runtime rootfs, so it is copied into the same
     * FileProvider-visible cache location used for sharing.
     */
    suspend fun openIntent(
        context: Context,
        file: File,
    ): Intent {
        val copy = copyForSharing(context, file)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", copy)
        val view =
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mimeType(file.name))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        view.clipData = ClipData.newRawUri(file.name, uri)
        return Intent.createChooser(view, null)
    }

    /** Writes [file]'s bytes to [uri], picked in the system's save dialog. False when that failed. */
    suspend fun saveTo(
        context: Context,
        file: File,
        uri: Uri,
    ): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val output = context.contentResolver.openOutputStream(uri) ?: return@runCatching false
                output.use { out -> file.inputStream().use { it.copyTo(out) } }
                true
            }.getOrDefault(false)
        }

    fun mimeType(fileName: String): String {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: SAVE_MIME_TYPE
    }
}
