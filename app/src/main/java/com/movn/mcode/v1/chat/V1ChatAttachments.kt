package com.movn.mcode.v1.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.yugahashimoto.andcode.core.api.PromptAttachment
import com.yugahashimoto.andcode.core.storage.MCodeFiles
import com.yugahashimoto.andcode.data.artifacts.ArtifactSnapshotStore
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.local.AttachmentImporter
import com.yugahashimoto.andcode.runtime.local.AttachmentSupport
import com.yugahashimoto.andcode.runtime.local.RemoteAttachmentDecision
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class V1PreparedAttachment(
    val attachment: PromptAttachment,
    val preview: Bitmap?,
)

internal data class V1AttachmentImportOutcome(
    val ready: List<V1PreparedAttachment>,
    val droppedFilenames: List<String>,
    val failedCount: Int,
)

private const val V1_COMPOSER_PREVIEW_MAX_DIMENSION = 1024
private const val V1_MESSAGE_IMAGE_MAX_DIMENSION = 1600

/**
 * Imports picked documents into ready-to-send attachments, copying local attachments into the
 * on-device runtime workspace and coercing or dropping remote files the same way the legacy chat
 * flow did.
 */
internal suspend fun importV1Attachments(
    context: Context,
    uris: List<Uri>,
    isLocalRuntime: Boolean,
    agent: LocalAgent?,
    sessionDirectory: String?,
    selectedWorkspacePath: String?,
): V1AttachmentImportOutcome =
    withContext(Dispatchers.IO) {
        val importer = AttachmentImporter(context)
        val runtimeWorkspaceRoot = File(context.filesDir, "runtime/workspace")
        val localWorkspaceDir =
            if (isLocalRuntime) {
                AttachmentSupport.localAttachmentDirectory(
                    sessionDirectory ?: selectedWorkspacePath,
                    runtimeWorkspaceRoot,
                )
            } else {
                null
            }

        val ready = mutableListOf<V1PreparedAttachment>()
        val dropped = mutableListOf<String>()
        var failed = 0
        val imported =
            uris.flatMap { uri ->
                runCatching { importer.importAll(uri) }
                    .onFailure { failed++ }
                    .getOrDefault(emptyList())
            }
        imported.forEach { attachment ->
            if (isLocalRuntime) {
                val sendInline = AttachmentSupport.isModelSendable(attachment.mime, agent)
                val workspacePath =
                    localWorkspaceDir
                        ?.let { directory -> runCatching { importer.writeToWorkspace(attachment, directory) }.getOrNull() }
                        ?.let { hostFile -> AttachmentSupport.guestWorkspacePath(hostFile, runtimeWorkspaceRoot) }
                when {
                    workspacePath == null ->
                        ready +=
                            V1PreparedAttachment(
                                attachment = attachment,
                                preview = v1PreviewForAttachment(attachment),
                            )
                    sendInline ->
                        ready +=
                            V1PreparedAttachment(
                                attachment = attachment.copy(workspacePath = workspacePath),
                                preview = v1PreviewForAttachment(attachment),
                            )
                    else ->
                        ready +=
                            V1PreparedAttachment(
                                attachment = attachment.copy(url = "", workspacePath = workspacePath),
                                preview = null,
                            )
                }
            } else {
                when (val decision = AttachmentSupport.remoteAttachment(attachment)) {
                    is RemoteAttachmentDecision.SendAsIs ->
                        ready +=
                            V1PreparedAttachment(
                                attachment = decision.attachment,
                                preview = v1PreviewForAttachment(decision.attachment),
                            )
                    is RemoteAttachmentDecision.SendAsText ->
                        ready += V1PreparedAttachment(attachment = decision.attachment, preview = null)
                    is RemoteAttachmentDecision.Drop -> dropped += decision.filename
                }
            }
        }
        V1AttachmentImportOutcome(ready = ready, droppedFilenames = dropped, failedCount = failed)
    }

/** Decodes a data: image URL to a bounded bitmap for an inline message image part. */
internal fun v1DecodeImageDataUrl(
    url: String,
    maxDimension: Int = V1_MESSAGE_IMAGE_MAX_DIMENSION,
): Bitmap? {
    if (!url.startsWith("data:", ignoreCase = true)) return null
    val marker = ";base64,"
    val markerIndex = url.indexOf(marker, ignoreCase = true)
    if (markerIndex < 0) return null
    val payload = url.substring(markerIndex + marker.length)
    if (payload.isEmpty()) return null
    val bytes = runCatching { Base64.decode(payload, Base64.DEFAULT) }.getOrNull() ?: return null
    return decodeV1SampledBitmap(bytes, maxDimension)
}

/**
 * Loads an inline image part for display in chat. Handles data: URLs as well as local files
 * exposed by the runtime (for example Codex image-generation output under
 * `/root/.codex/generated_images/...` or a workspace `/sdcard/...` path).
 */
internal suspend fun v1LoadMessageImage(
    context: Context,
    url: String,
    maxDimension: Int = V1_MESSAGE_IMAGE_MAX_DIMENSION,
): Bitmap? {
    if (url.isBlank()) return null
    return withContext(Dispatchers.IO) {
        if (url.startsWith("data:", ignoreCase = true)) {
            runCatching { v1DecodeImageDataUrl(url, maxDimension) }.getOrNull()
        } else {
            val bytes = runCatching { MCodeFiles.loadBytes(context, url) }.getOrNull() ?: return@withContext null
            runCatching { decodeV1SampledBitmap(bytes, maxDimension) }.getOrNull()
        }
    }
}

/** Loads an immutable `present` snapshot into an inline bitmap. */
internal suspend fun v1LoadSnapshotImage(
    context: Context,
    snapshotId: String,
    maxDimension: Int = V1_MESSAGE_IMAGE_MAX_DIMENSION,
): Bitmap? =
    withContext(Dispatchers.IO) {
        val file = runCatching { ArtifactSnapshotStore(context).fileFor(snapshotId) }.getOrNull() ?: return@withContext null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@withContext null
        runCatching { decodeV1SampledBitmap(bytes, maxDimension) }.getOrNull()
    }

private fun decodeV1SampledBitmap(
    bytes: ByteArray,
    maxDimension: Int,
): Bitmap? {
    if (bytes.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxDimension || bounds.outHeight / (sample * 2) >= maxDimension) {
        sample *= 2
    }
    val decoded =
        BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null
    return scaleDownForPreview(decoded, maxDimension)
}

private fun v1PreviewForAttachment(attachment: PromptAttachment): Bitmap? {
    if (!attachment.mime.startsWith("image/")) return null
    return runCatching {
        val decoded = v1DecodeImageDataUrl(attachment.url, V1_COMPOSER_PREVIEW_MAX_DIMENSION)
        decoded?.let { scaleDownForPreview(it, V1_COMPOSER_PREVIEW_MAX_DIMENSION) }
    }.getOrNull()
}

private fun scaleDownForPreview(
    bitmap: Bitmap,
    maxDimension: Int,
): Bitmap {
    val longest = maxOf(bitmap.width, bitmap.height)
    if (longest <= maxDimension) return bitmap
    val scale = maxDimension.toFloat() / longest
    val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
    val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, width, height, true)
}
