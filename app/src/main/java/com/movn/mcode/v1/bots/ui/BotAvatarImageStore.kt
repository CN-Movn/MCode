package com.movn.mcode.v1.bots.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

/** Crops a user-picked image into the app-private 512 px square PNG a custom Bot avatar stores. */
internal object BotAvatarImageStore {
    const val MIN_SOURCE_SIDE = 128
    const val MAX_SOURCE_BYTES = 10 * 1024 * 1024
    const val OUTPUT_SIZE = 512
    private const val MAX_DECODE_SIDE = 1024
    private const val AVATAR_DIRECTORY = "bots/avatars"
    private const val UNREADABLE_MESSAGE = "无法读取该图片，请尝试 PNG 或 JPEG"

    sealed interface ImportResult {
        data class Success(val relativePath: String) : ImportResult

        data class Failure(val message: String) : ImportResult
    }

    fun importSquareAvatar(
        context: Context,
        uri: Uri,
    ): ImportResult {
        val bytes =
            try {
                val stream =
                    context.contentResolver.openInputStream(uri)
                        ?: return ImportResult.Failure(UNREADABLE_MESSAGE)
                stream.use { input ->
                    val output = ByteArrayOutputStream()
                    val chunk = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val read = input.read(chunk)
                        if (read < 0) break
                        total += read
                        if (total > MAX_SOURCE_BYTES) {
                            return ImportResult.Failure("图片不能超过 10 MB")
                        }
                        output.write(chunk, 0, read)
                    }
                    output.toByteArray()
                }
            } catch (_: Exception) {
                return ImportResult.Failure(UNREADABLE_MESSAGE)
            }
        if (bytes.isEmpty()) return ImportResult.Failure(UNREADABLE_MESSAGE)

        val bounds =
            BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return ImportResult.Failure(UNREADABLE_MESSAGE)
        }
        if (min(bounds.outWidth, bounds.outHeight) < MIN_SOURCE_SIDE) {
            return ImportResult.Failure("图片至少需要 ${MIN_SOURCE_SIDE}×${MIN_SOURCE_SIDE} 像素")
        }

        val decodeOptions =
            BitmapFactory.Options().apply {
                inSampleSize = sampleSizeFor(max(bounds.outWidth, bounds.outHeight), MAX_DECODE_SIDE)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        val decoded =
            try {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
            } catch (_: Exception) {
                null
            } ?: return ImportResult.Failure(UNREADABLE_MESSAGE)

        val orientation =
            runCatching {
                ExifInterface(ByteArrayInputStream(bytes))
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val oriented = applyExifOrientation(decoded, orientation)
        if (oriented !== decoded) decoded.recycle()

        val side = min(oriented.width, oriented.height)
        val srcX = (oriented.width - side) / 2
        val srcY = (oriented.height - side) / 2
        val square = Bitmap.createBitmap(OUTPUT_SIZE, OUTPUT_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(square)
        canvas.drawBitmap(
            oriented,
            Rect(srcX, srcY, srcX + side, srcY + side),
            Rect(0, 0, OUTPUT_SIZE, OUTPUT_SIZE),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
        )
        oriented.recycle()

        val directory = File(context.filesDir, AVATAR_DIRECTORY).apply { mkdirs() }
        val fileName = "avatar-${UUID.randomUUID()}.png"
        val target = File(directory, fileName)
        val staging = File(directory, "$fileName.tmp")
        val saved =
            runCatching {
                FileOutputStream(staging).use { output ->
                    check(square.compress(Bitmap.CompressFormat.PNG, 100, output))
                }
                if (!staging.renameTo(target)) {
                    staging.copyTo(target, overwrite = true)
                    staging.delete()
                }
            }.isSuccess
        square.recycle()
        if (!saved) {
            staging.delete()
            target.delete()
            return ImportResult.Failure("保存头像失败")
        }
        return ImportResult.Success("$AVATAR_DIRECTORY/$fileName")
    }

    private fun sampleSizeFor(
        maxSide: Int,
        target: Int,
    ): Int {
        var sample = 1
        while (maxSide / sample > target) sample *= 2
        return sample
    }

    private fun applyExifOrientation(
        bitmap: Bitmap,
        orientation: Int,
    ): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }
}
