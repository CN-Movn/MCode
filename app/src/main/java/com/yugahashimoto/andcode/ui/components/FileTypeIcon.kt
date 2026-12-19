package com.yugahashimoto.andcode.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.yugahashimoto.andcode.R

/** Common file families that get a distinct icon and accent colour. */
internal enum class FileTypeCategory {
    WORD,
    PDF,
    SPREADSHEET,
    PRESENTATION,
    TEXT,
    MARKDOWN,
    CODE,
    DATA,
    CONFIG,
    ARCHIVE,
    IMAGE,
    AUDIO,
    VIDEO,
    APK,
    EBOOK,
    UNKNOWN,
}

internal data class FileTypeVisual(
    val category: FileTypeCategory,
    val icon: ImageVector,
    val color: Color,
)

internal fun classifyFileType(
    fileName: String,
    mimeType: String? = null,
): FileTypeCategory {
    val extension = fileName.substringAfterLast('.', "").lowercase()
    val mime = mimeType?.lowercase().orEmpty()
    when (extension) {
        "doc", "docx", "odt", "rtf", "pages", "wps" -> return FileTypeCategory.WORD
        "pdf", "xps" -> return FileTypeCategory.PDF
        "xls", "xlsx", "xlsm", "ods", "numbers", "csv", "tsv", "et" -> return FileTypeCategory.SPREADSHEET
        "ppt", "pptx", "pptm", "odp", "key", "dps" -> return FileTypeCategory.PRESENTATION
        "md", "markdown", "rst" -> return FileTypeCategory.MARKDOWN
        "txt", "text", "log", "nfo", "srt", "vtt" -> return FileTypeCategory.TEXT
        "kt", "kts", "java", "py", "js", "mjs", "cjs", "ts", "tsx", "jsx", "c", "cc", "cpp", "cxx",
        "h", "hpp", "cs", "rs", "go", "rb", "swift", "php", "lua", "dart", "scala", "sh", "bash",
        "zsh", "fish", "bat", "cmd", "ps1", "sql", "html", "htm", "css", "scss", "sass", "less",
        "vue", "svelte", "gradle", "groovy", "pl", "pm", "r", "asm" -> return FileTypeCategory.CODE
        "json", "json5", "jsonl", "ndjson", "yaml", "yml", "toml", "xml", "proto", "graphql", "gql",
        "parquet", "avro", "db", "sqlite", "sqlite3" -> return FileTypeCategory.DATA
        "ini", "cfg", "conf", "config", "properties", "env", "editorconfig", "lock", "gitignore",
        "dockerignore" -> return FileTypeCategory.CONFIG
        "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz", "tbz2", "zst", "lz4", "iso", "jar", "war" ->
            return FileTypeCategory.ARCHIVE
        "apk", "aab", "xapk", "apks" -> return FileTypeCategory.APK
        "png", "jpg", "jpeg", "gif", "webp", "svg", "bmp", "heic", "heif", "tif", "tiff", "ico", "avif",
        "psd", "ai", "fig", "sketch", "raw", "cr2", "nef" -> return FileTypeCategory.IMAGE
        "mp3", "wav", "flac", "aac", "ogg", "m4a", "opus", "mid", "midi", "wma", "amr", "aiff", "alac" ->
            return FileTypeCategory.AUDIO
        "mp4", "mov", "mkv", "avi", "webm", "flv", "m4v", "mpeg", "mpg", "3gp", "ts", "wmv" ->
            return FileTypeCategory.VIDEO
        "epub", "mobi", "azw", "azw3", "fb2", "djvu", "cbz", "cbr" -> return FileTypeCategory.EBOOK
    }
    return when {
        mime == "application/pdf" || mime == "application/oxps" -> FileTypeCategory.PDF
        mime == "application/msword" ||
            mime.contains("wordprocessingml") ||
            mime == "application/rtf" ||
            mime == "text/rtf" ||
            mime == "application/vnd.oasis.opendocument.text" -> FileTypeCategory.WORD
        mime == "application/vnd.ms-excel" ||
            mime.contains("spreadsheetml") ||
            mime.contains("text/csv") ||
            mime == "application/vnd.oasis.opendocument.spreadsheet" -> FileTypeCategory.SPREADSHEET
        mime == "application/vnd.ms-powerpoint" ||
            mime.contains("presentationml") ||
            mime == "application/vnd.oasis.opendocument.presentation" -> FileTypeCategory.PRESENTATION
        mime.contains("android.package") || mime == "application/vnd.android.package-archive" -> FileTypeCategory.APK
        mime == "application/zip" ||
            mime.contains("compressed") ||
            mime.contains("x-tar") ||
            mime.contains("x-7z") ||
            mime.contains("x-rar") ||
            mime.contains("gzip") -> FileTypeCategory.ARCHIVE
        mime.startsWith("image/") -> FileTypeCategory.IMAGE
        mime.startsWith("audio/") -> FileTypeCategory.AUDIO
        mime.startsWith("video/") -> FileTypeCategory.VIDEO
        mime.contains("json") || mime.contains("xml") || mime.contains("yaml") -> FileTypeCategory.DATA
        mime == "text/markdown" -> FileTypeCategory.MARKDOWN
        mime.startsWith("text/") -> FileTypeCategory.TEXT
        else -> FileTypeCategory.UNKNOWN
    }
}

internal fun fileTypeVisual(
    fileName: String,
    mimeType: String? = null,
): FileTypeVisual {
    val category = classifyFileType(fileName, mimeType)
    val (icon, color) =
        when (category) {
            FileTypeCategory.WORD -> Icons.AutoMirrored.Filled.Article to Color(0xFF3D6FD6)
            FileTypeCategory.PDF -> Icons.Default.PictureAsPdf to Color(0xFFD84A4A)
            FileTypeCategory.SPREADSHEET -> Icons.Default.TableChart to Color(0xFF2C9160)
            FileTypeCategory.PRESENTATION -> Icons.Default.Slideshow to Color(0xFFD9792B)
            FileTypeCategory.TEXT -> Icons.Default.Description to Color(0xFF778294)
            FileTypeCategory.MARKDOWN -> Icons.AutoMirrored.Filled.TextSnippet to Color(0xFF5578B8)
            FileTypeCategory.CODE -> Icons.Default.Code to Color(0xFF6D63D8)
            FileTypeCategory.DATA -> Icons.Default.DataObject to Color(0xFF2F929E)
            FileTypeCategory.CONFIG -> Icons.Default.Settings to Color(0xFF7A8290)
            FileTypeCategory.ARCHIVE -> Icons.Default.FolderZip to Color(0xFFB98A32)
            FileTypeCategory.IMAGE -> Icons.Default.Image to Color(0xFF8B5FC4)
            FileTypeCategory.AUDIO -> Icons.Default.MusicNote to Color(0xFFC8568A)
            FileTypeCategory.VIDEO -> Icons.Default.VideoFile to Color(0xFF2F95AA)
            FileTypeCategory.APK -> Icons.Default.Android to Color(0xFF3D9A61)
            FileTypeCategory.EBOOK -> Icons.AutoMirrored.Filled.MenuBook to Color(0xFF9A6D3E)
            FileTypeCategory.UNKNOWN -> Icons.AutoMirrored.Filled.InsertDriveFile to Color(0xFF7D8796)
        }
    return FileTypeVisual(category, icon, color)
}

@Composable
fun FileTypeIcon(
    fileName: String,
    isDirectory: Boolean = false,
    isOpen: Boolean = false,
    modifier: Modifier = Modifier,
    mimeType: String? = null,
    colorful: Boolean = false,
) {
    val visual = remember(fileName, mimeType) { fileTypeVisual(fileName, mimeType) }
    val icon: ImageVector =
        if (isDirectory) {
            if (isOpen) Icons.Default.FolderOpen else Icons.Default.Folder
        } else {
            visual.icon
        }
    Icon(
        imageVector = icon,
        contentDescription = stringResource(R.string.cd_file_type),
        tint =
            when {
                isDirectory -> MaterialTheme.colorScheme.primary
                colorful -> visual.color
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        modifier = modifier,
    )
}
