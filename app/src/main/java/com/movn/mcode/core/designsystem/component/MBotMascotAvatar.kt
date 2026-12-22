package com.movn.mcode.core.designsystem.component

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.model.BotAvatar
import com.movn.mcode.core.model.BotMascotIds
import com.movn.mcode.core.model.isDarkBotAvatarColor
import com.movn.mcode.core.model.resolvedColorHex
import com.movn.mcode.core.model.resolvedMascotId
import com.movn.mcode.core.model.resolvedOutfitId
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Orca's mobile outfit sheets are a 5 × 4 grid of full-tile cells in mascot-id order. */
private const val OUTFIT_SHEET_COLUMNS = 5
private const val OUTFIT_SHEET_ROWS = 4

/**
 * Draws a Bot as Orca does: a rounded-square colored tile with a bundled mascot, a light rim on dark
 * tiles, an optional outfit sprite over it, or a user-picked custom image (which never wears outfits).
 */
@Composable
fun MBotMascotAvatar(
    avatar: BotAvatar,
    modifier: Modifier = Modifier,
    size: Dp = MCode.sizes.botAvatar,
    contentDescription: String? = null,
    shape: Shape = RoundedCornerShape(percent = 25),
) {
    val context = LocalContext.current
    val mascotId = avatar.resolvedMascotId()
    val colorHex = avatar.resolvedColorHex()
    val outfitId = avatar.resolvedOutfitId()
    val customFile =
        remember(avatar.customImageRelativePath) {
            avatar.customImageRelativePath
                ?.takeIf { it.isNotBlank() }
                ?.let { relative -> File(context.filesDir, relative) }
        }
    val customBitmap =
        remember(customFile?.absolutePath, customFile?.lastModified(), customFile?.length()) {
            if (customFile != null && customFile.isFile) {
                runCatching {
                    BitmapFactory.decodeFile(customFile.absolutePath)?.asImageBitmap()
                }.getOrNull()
            } else {
                null
            }
        }
    val hasCustomImage = customBitmap != null
    val baseBitmap =
        rememberAssetBitmap(
            context = context,
            assetPath = if (hasCustomImage) null else "bot-avatars/mascots/$mascotId.webp",
        )
    val rimBitmap =
        rememberAssetBitmap(
            context = context,
            assetPath =
                if (!hasCustomImage && isDarkBotAvatarColor(colorHex)) {
                    "bot-avatars/mascots/$mascotId-rim.webp"
                } else {
                    null
                },
        )
    val outfitBitmap =
        rememberOutfitCellBitmap(
            context = context,
            outfitId = if (hasCustomImage) null else outfitId,
            mascotId = mascotId,
        )
    val tileColor = remember(colorHex) { parseBotAvatarColor(colorHex) }

    Box(
        modifier =
            modifier
                .size(size)
                .clip(shape)
                .background(tileColor)
                .semantics {
                    contentDescription?.let { this.contentDescription = it }
                },
        contentAlignment = Alignment.Center,
    ) {
        if (customBitmap != null) {
            Image(
                bitmap = customBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            if (rimBitmap != null) {
                Image(
                    bitmap = rimBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // "Reviewer" replaces the mascot with its own redrawn mascot looking down at a page.
            if (outfitId != "reviewer" && baseBitmap != null) {
                Image(
                    bitmap = baseBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (outfitBitmap != null) {
                // Orca's mobile sheet bakes G1's hard hat slightly off its anchor cell.
                val shiftFraction =
                    if (mascotId == "G1" && outfitId == "hard-hat") 16f / 128f else 0f
                Image(
                    bitmap = outfitBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .offset(x = size * shiftFraction),
                )
            }
        }
    }
}

/**
 * A group's members as overlapping circular faces filling a Bot avatar slot, ported from Orca's
 * `MobileBotFaceStack`: up to three faces, or two faces plus a "+N" circle.
 */
@Composable
fun MBotAvatarGroupStack(
    avatars: List<BotAvatar>,
    modifier: Modifier = Modifier,
    slot: Dp = MCode.sizes.botAvatar,
    ringColor: Color? = null,
    contentDescription: String? = null,
) {
    if (avatars.isEmpty()) return
    val colors = MCode.colors
    val surface = ringColor ?: colors.canvas
    val scale = slot.value / 28f
    val faces = groupFaceEntries(avatars)
    Box(
        modifier =
            modifier
                .size(slot)
                .semantics {
                    contentDescription?.let { this.contentDescription = it }
                },
    ) {
        faces.forEachIndexed { index, face ->
            val faceSize = (face.size * scale).dp
            val ring = if (index > 0) (1.5f * scale).dp else 0.dp
            val outerSize = faceSize + ring * 2
            Box(
                modifier =
                    Modifier
                        .offset(
                            x = (face.x * scale).dp - ring,
                            y = (face.y * scale).dp - ring,
                        )
                        .size(outerSize)
                        .clip(CircleShape)
                        .background(surface)
                        .padding(ring),
                contentAlignment = Alignment.Center,
            ) {
                if (face.avatar != null) {
                    MBotMascotAvatar(
                        avatar = face.avatar,
                        size = faceSize,
                        shape = CircleShape,
                    )
                } else {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(colors.surfaceRaised)
                                .border(1.dp, colors.cardBorder, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        val fontSize = (face.font * scale).sp
                        Text(
                            text = "+${face.moreCount}",
                            style =
                                MCode.typography.caption.copy(
                                    fontSize = fontSize,
                                    lineHeight = fontSize,
                                    fontWeight = FontWeight.Medium,
                                ),
                            color = colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private data class GroupFaceEntry(
    val avatar: BotAvatar?,
    val moreCount: Int,
    val x: Float,
    val y: Float,
    val size: Float,
    val font: Float,
)

private fun groupFaceEntries(avatars: List<BotAvatar>): List<GroupFaceEntry> {
    val first = avatars[0]
    val second = avatars.getOrNull(1) ?: return listOf(GroupFaceEntry(first, 0, 2f, 2f, 24f, 13f))
    val third = avatars.getOrNull(2)
        ?: return listOf(
            GroupFaceEntry(second, 0, 10f, 0f, 18f, 10f),
            GroupFaceEntry(first, 0, 0f, 10f, 18f, 10f),
        )
    return listOf(
        GroupFaceEntry(second, 0, 12f, 0f, 16f, 9f),
        GroupFaceEntry(first, 0, 0f, 0f, 16f, 9f),
        if (avatars.size == 3) {
            GroupFaceEntry(third, 0, 6f, 12f, 16f, 9f)
        } else {
            GroupFaceEntry(null, avatars.size - 2, 6f, 12f, 16f, 8f)
        },
    )
}

@Composable
private fun rememberAssetBitmap(
    context: Context,
    assetPath: String?,
): ImageBitmap? =
    remember(context, assetPath) {
        if (assetPath.isNullOrBlank()) {
            null
        } else {
            BotAvatarBitmapCache.loadAsset(context, assetPath)?.asImageBitmap()
        }
    }

@Composable
private fun rememberOutfitCellBitmap(
    context: Context,
    outfitId: String?,
    mascotId: String,
): ImageBitmap? {
    val key = outfitId?.let { "$it|$mascotId" }
    var bitmap by remember(key) {
        mutableStateOf(
            if (outfitId == null) {
                null
            } else {
                BotAvatarBitmapCache.peekOutfitCell(outfitId, mascotId)?.asImageBitmap()
            },
        )
    }
    LaunchedEffect(key) {
        if (outfitId != null && key != null && bitmap == null) {
            bitmap =
                withContext(Dispatchers.IO) {
                    BotAvatarBitmapCache.loadOutfitCell(
                        context = context.applicationContext,
                        outfit = outfitId,
                        mascotId = mascotId,
                    )?.asImageBitmap()
                }
        }
    }
    return bitmap
}

private fun parseBotAvatarColor(hex: String): Color {
    val value = hex.removePrefix("#").toLongOrNull(16) ?: 0xB3DBF4L
    return Color((0xFF000000L or value).toInt())
}

private object BotAvatarBitmapCache {
    private const val MAX_ASSETS = 64
    private const val MAX_SHEETS = 2
    private const val MAX_OUTFIT_CELLS = 96

    private val lock = Any()
    private val assets = LinkedHashMap<String, Bitmap>(MAX_ASSETS, 0.75f, true)
    private val sheets = LinkedHashMap<String, Bitmap>(MAX_SHEETS, 0.75f, true)
    private val outfitCells = LinkedHashMap<String, Bitmap>(MAX_OUTFIT_CELLS, 0.75f, true)

    fun loadAsset(context: Context, assetPath: String): Bitmap? =
        synchronized(lock) {
            assets[assetPath]?.let { return it }
            val decoded =
                runCatching {
                    context.assets.open(assetPath).use { input ->
                        BitmapFactory.decodeStream(input)
                    }
                }.getOrNull() ?: return null
            putLru(assets, MAX_ASSETS, assetPath, decoded)
            decoded
        }

    fun peekOutfitCell(outfit: String, mascotId: String): Bitmap? =
        synchronized(lock) { outfitCells["$outfit|$mascotId"] }

    fun loadOutfitCell(
        context: Context,
        outfit: String,
        mascotId: String,
    ): Bitmap? {
        val index = BotMascotIds.indexOf(mascotId)
        if (index < 0) return null
        val cellKey = "$outfit|$mascotId"
        synchronized(lock) {
            outfitCells[cellKey]?.let {
                // Touch so the access-order map keeps recently used cells.
                outfitCells[cellKey] = it
                return it
            }
            val sheet =
                sheets[outfit] ?: runCatching {
                    context.assets.open("bot-avatars/outfits/$outfit.webp").use { input ->
                        BitmapFactory.decodeStream(input)
                    }
                }.getOrNull()?.also { putLru(sheets, MAX_SHEETS, outfit, it) } ?: return null
            val cellWidth = sheet.width / OUTFIT_SHEET_COLUMNS
            val cellHeight = sheet.height / OUTFIT_SHEET_ROWS
            if (cellWidth <= 0 || cellHeight <= 0) return null
            val column = index % OUTFIT_SHEET_COLUMNS
            val row = index / OUTFIT_SHEET_COLUMNS
            val cell = Bitmap.createBitmap(cellWidth, cellHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(cell)
            canvas.drawBitmap(
                sheet,
                Rect(column * cellWidth, row * cellHeight, (column + 1) * cellWidth, (row + 1) * cellHeight),
                Rect(0, 0, cellWidth, cellHeight),
                Paint(Paint.FILTER_BITMAP_FLAG),
            )
            putLru(outfitCells, MAX_OUTFIT_CELLS, cellKey, cell)
            return cell
        }
    }

    private fun putLru(
        map: LinkedHashMap<String, Bitmap>,
        maxSize: Int,
        key: String,
        value: Bitmap,
    ) {
        map[key] = value
        val iterator = map.entries.iterator()
        while (map.size > maxSize && iterator.hasNext()) {
            iterator.next()
            iterator.remove()
        }
    }
}
