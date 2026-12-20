package com.yugahashimoto.andcode.core.storage

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.util.Locale

/**
 * Unified file helper for MCode:
 * - Resolves workspace, PRoot guest, and Android Download/shared-storage paths safely.
 * - Saves chat files and images directly into Download/MCode (no manual folder picker needed).
 * - Opens or shares files via FileProvider without triggering FileUriExposedException.
 */
object MCodeFiles {
    const val DOWNLOAD_SUBDIR = "MCode"
    private const val MAX_DIRECT_READ_BYTES = 30L * 1024L * 1024L

    fun allowedStorageRoots(context: Context): List<File> =
        buildList {
            add(File(context.filesDir, "runtime/workspace"))
            add(File(context.filesDir, "runtime/environment/antigravity-rootfs"))
            add(File(context.filesDir, "runtime/environment/rootfs"))
            // Immutable snapshots created by the turn-artifact present flow.
            add(File(context.filesDir, "artifacts"))
            @Suppress("DEPRECATION")
            Environment.getExternalStorageDirectory()?.let(::add)
            add(File("/storage/emulated/0"))
        }.distinctBy { it.path }

    /**
     * Converts a raw URL or path (workspace path, guest `/sdcard/...`, `file://...`,
     * or `sandbox:/...`) into a host [File] if it exists and stays inside allowed roots.
     */
    fun resolveLocalFile(
        context: Context,
        rawUrl: String,
    ): File? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val path = extractLocalPath(trimmed) ?: return null
        if ('\u0000' in path || ".." in path.split('/', '\\')) return null

        val workspace = File(context.filesDir, "runtime/workspace")
        val guestRoots =
            listOf(
                File(context.filesDir, "runtime/environment/antigravity-rootfs"),
                File(context.filesDir, "runtime/environment/rootfs"),
            )
        val candidates = buildList<File> {
            when {
                path.startsWith("/sdcard/") -> {
                    val rel = path.removePrefix("/sdcard/")
                    add(File("/storage/emulated/0", rel))
                    @Suppress("DEPRECATION")
                    Environment.getExternalStorageDirectory()?.let { add(File(it, rel)) }
                }
                path.startsWith("/storage/") -> add(File(path))
                path.startsWith("/workspace/") -> {
                    val rel = path.removePrefix("/workspace/")
                    add(File(workspace, rel))
                    guestRoots.forEach { add(File(it, path.removePrefix("/"))) }
                }
                path.startsWith("/mnt/data/") -> {
                    guestRoots.forEach { add(File(it, path.removePrefix("/"))) }
                    add(File(workspace, path.removePrefix("/mnt/data/")))
                }
                path.startsWith("/") -> {
                    add(File(path))
                    guestRoots.forEach { add(File(it, path.removePrefix("/"))) }
                }
                else -> {
                    add(File(workspace, path))
                    @Suppress("DEPRECATION")
                    add(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), path))
                }
            }
        }
        val roots = allowedStorageRoots(context)
        return candidates.firstOrNull { candidate ->
            runCatching {
                candidate.exists() && candidate.isFile && roots.any { root -> isInside(candidate, root) }
            }.getOrDefault(false)
        }
    }

    fun isLocalFileLink(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("file://") ||
            trimmed.startsWith("sandbox:/") ||
            trimmed.startsWith("/sdcard/") ||
            trimmed.startsWith("/storage/") ||
            trimmed.startsWith("/workspace/") ||
            trimmed.startsWith("/mnt/data/")
    }

    private fun extractLocalPath(raw: String): String? =
        when {
            raw.startsWith("file://") -> runCatching { URI(raw).path }.getOrNull()
            raw.startsWith("sandbox:/") && !raw.startsWith("sandbox://") -> runCatching { URI(raw).path }.getOrNull()
            raw.startsWith("http://") || raw.startsWith("https://") || raw.startsWith("data:") || raw.startsWith("content:") -> null
            raw.contains("://") -> null
            else -> raw.substringBefore('?').substringBefore('#')
        }

    private fun isInside(
        file: File,
        root: File,
    ): Boolean {
        val canonicalRoot = root.canonicalFile.toPath()
        return file.canonicalFile.toPath().startsWith(canonicalRoot)
    }

    fun sanitizeFilename(
        raw: String?,
        fallbackPrefix: String = "mcode-file",
        mime: String? = null,
    ): String {
        val cleaned =
            raw.orEmpty()
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1f]"), "_")
                .trim(' ', '.')
        if (cleaned.isNotEmpty()) return cleaned
        val ext = mime?.substringAfter('/', "")?.substringBefore('+')?.takeIf { it.isNotBlank() && it != "*" } ?: "bin"
        return "$fallbackPrefix-${System.currentTimeMillis()}.$ext"
    }

    fun guessMimeType(
        filenameOrUrl: String,
        fallback: String? = null,
    ): String {
        if (!fallback.isNullOrBlank() && fallback != "*/*" && fallback != "application/octet-stream") {
            return fallback
        }
        val ext =
            filenameOrUrl
                .substringBefore('?')
                .substringBefore('#')
                .substringAfterLast('.', "")
                .lowercase(Locale.ROOT)
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "svg" -> "image/svg+xml"
            "bmp" -> "image/bmp"
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "md", "markdown" -> "text/markdown"
            "txt", "log" -> "text/plain"
            "json" -> "application/json"
            "csv" -> "text/csv"
            "tsv" -> "text/tab-separated-values"
            "html", "htm" -> "text/html"
            "xml" -> "text/xml"
            "yaml", "yml" -> "text/yaml"
            "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "go", "rs", "c", "cpp", "h", "sh", "sql", "css", "toml", "ini", "gradle" -> "text/plain"
            "zip" -> "application/zip"
            "apk" -> "application/vnd.android.package-archive"
            "mp3" -> "audio/mpeg"
            "mp4" -> "video/mp4"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
    }

    fun isImageMimeOrName(
        mime: String?,
        name: String,
    ): Boolean {
        val m = mime?.lowercase(Locale.ROOT).orEmpty()
        if (m.startsWith("image/")) return true
        val ext = name.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "svg")
    }

    fun isTextPreviewable(
        mime: String?,
        name: String,
    ): Boolean {
        val m = mime?.lowercase(Locale.ROOT).orEmpty()
        if (m.startsWith("text/") || m == "application/json" || m == "application/xml") return true
        val ext = name.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in setOf(
            "txt", "md", "markdown", "log", "json", "yaml", "yml", "toml", "ini", "properties",
            "xml", "html", "htm", "css", "scss", "csv", "tsv", "sql", "sh", "bat", "ps1",
            "kt", "kts", "java", "py", "js", "mjs", "cjs", "ts", "tsx", "jsx", "go", "rs",
            "c", "h", "cpp", "hpp", "swift", "dart", "rb", "php", "lua", "gradle", "env",
        )
    }

    fun formatFileSize(bytes: Long): String =
        when {
            bytes < 0L -> ""
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }

    suspend fun loadBytes(
        context: Context,
        url: String,
    ): ByteArray? =
        withContext(Dispatchers.IO) {
            runCatching {
                when {
                    url.startsWith("data:") -> {
                        val comma = url.indexOf(',')
                        if (comma < 0) return@runCatching null
                        val meta = url.substring(5, comma)
                        val body = url.substring(comma + 1)
                        if (meta.endsWith(";base64", ignoreCase = true)) {
                            Base64.decode(body, Base64.DEFAULT)
                        } else {
                            Uri.decode(body).toByteArray(Charsets.UTF_8)
                        }
                    }
                    url.startsWith("content:") -> {
                        context.contentResolver.openInputStream(Uri.parse(url))?.use { it.readBytes() }
                    }
                    else -> {
                        val file = resolveLocalFile(context, url) ?: return@runCatching null
                        if (file.length() > MAX_DIRECT_READ_BYTES) return@runCatching null
                        file.readBytes()
                    }
                }
            }.getOrNull()
        }

    /**
     * Saves [bytes] directly into `Download/MCode/<filename>`, returning the saved display path
     * on success (e.g. `Download/MCode/report.pdf`) or null on failure.
     */
    suspend fun saveBytesToDownloads(
        context: Context,
        filename: String,
        mime: String,
        bytes: ByteArray,
    ): String? =
        withContext(Dispatchers.IO) {
            val safeName = sanitizeFilename(filename, mime = mime)
            val safeMime = guessMimeType(safeName, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values =
                    ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                        put(MediaStore.Downloads.MIME_TYPE, safeMime)
                        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOAD_SUBDIR")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
                try {
                    resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Cannot open output stream")
                    resolver.update(
                        uri,
                        ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                        null,
                        null,
                    )
                    "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOAD_SUBDIR/$safeName"
                } catch (_: Exception) {
                    resolver.delete(uri, null, null)
                    null
                }
            } else {
                runCatching {
                    @Suppress("DEPRECATION")
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), DOWNLOAD_SUBDIR)
                    dir.mkdirs()
                    val dest = uniqueFile(dir, safeName)
                    dest.writeBytes(bytes)
                    "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOAD_SUBDIR/${dest.name}"
                }.getOrNull()
            }
        }

    suspend fun saveSourceToDownloads(
        context: Context,
        url: String,
        filename: String?,
        mime: String?,
    ): String? {
        val bytes = loadBytes(context, url) ?: return null
        val name = sanitizeFilename(filename ?: url.substringAfterLast('/'), mime = mime)
        val effectiveMime = guessMimeType(name, mime)
        return saveBytesToDownloads(context, name, effectiveMime, bytes)
    }

    /** Copies bytes or a file into `cacheDir/shared-files/` so FileProvider can safely expose it. */
    private suspend fun materializeForSharing(
        context: Context,
        url: String,
        filename: String?,
        mime: String?,
    ): File? =
        withContext(Dispatchers.IO) {
            val bytes = loadBytes(context, url) ?: return@withContext null
            runCatching {
                val shareDir = File(context.cacheDir, "shared-files").apply { mkdirs() }
                val safeName = sanitizeFilename(filename ?: url.substringAfterLast('/'), mime = mime)
                val dest = File(shareDir, safeName)
                dest.writeBytes(bytes)
                dest
            }.getOrNull()
        }

    suspend fun openExternally(
        context: Context,
        url: String,
        filename: String?,
        mime: String?,
    ): Boolean {
        val file = materializeForSharing(context, url, filename, mime) ?: return false
        val effectiveMime = guessMimeType(file.name, mime)
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, effectiveMime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            context.startActivity(Intent.createChooser(intent, file.name).apply {
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        }.getOrDefault(false)
    }

    suspend fun shareExternally(
        context: Context,
        url: String,
        filename: String?,
        mime: String?,
    ): Boolean {
        val file = materializeForSharing(context, url, filename, mime) ?: return false
        val effectiveMime = guessMimeType(file.name, mime)
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val intent =
                Intent(Intent.ACTION_SEND).apply {
                    type = effectiveMime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            context.startActivity(Intent.createChooser(intent, file.name).apply {
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        }.getOrDefault(false)
    }

    private fun uniqueFile(
        dir: File,
        name: String,
    ): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val stem = name.substringBeforeLast('.', name)
        val ext = if ('.' in name) ".${name.substringAfterLast('.')}" else ""
        var i = 1
        while (candidate.exists()) {
            candidate = File(dir, "$stem ($i)$ext")
            i++
        }
        return candidate
    }
}
