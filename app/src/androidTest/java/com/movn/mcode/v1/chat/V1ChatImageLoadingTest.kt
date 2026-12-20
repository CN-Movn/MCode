package com.movn.mcode.v1.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import com.yugahashimoto.andcode.data.artifacts.ArtifactSnapshotStore
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class V1ChatImageLoadingTest {
    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun samplePng(): ByteArray {
        val bitmap = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(30, 120, 220))
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            bitmap.recycle()
            out.toByteArray()
        }
    }

    @Test
    fun imageGenerationOutputInsideLocalRootfsRendersInline() =
        runBlocking {
            val image = File(
                context.filesDir,
                "runtime/environment/rootfs/root/.codex/generated_images/t1/exec-inline-test.png",
            )
            image.parentFile?.mkdirs()
            try {
                image.writeBytes(samplePng())
                val bitmap = v1LoadMessageImage(context, "/root/.codex/generated_images/t1/exec-inline-test.png")
                assertNotNull("A local rootfs image path must decode to a bitmap", bitmap)
                assertEquals(32, bitmap!!.width)
                assertEquals(24, bitmap.height)
            } finally {
                image.delete()
            }
        }

    @Test
    fun dataUrlImageStillRendersInline() =
        runBlocking {
            val url = "data:image/png;base64," + Base64.encodeToString(samplePng(), Base64.NO_WRAP)
            val bitmap = v1LoadMessageImage(context, url)
            assertNotNull(bitmap)
            assertEquals(32, bitmap!!.width)
            assertEquals(24, bitmap.height)
        }

    @Test
    fun deliveredSnapshotImageLoadsForInlineCard() =
        runBlocking {
            val store = ArtifactSnapshotStore(context)
            val delivered =
                store.save(
                    originalPath = "/sdcard/Documents/delivered-test.png",
                    displayPath = "delivered-test.png",
                    name = "delivered-test.png",
                    description = null,
                    bytes = samplePng(),
                    mime = "image/png",
                )
            try {
                val bitmap = v1LoadSnapshotImage(context, delivered.snapshotId)
                assertNotNull(bitmap)
                assertEquals(32, bitmap!!.width)
                assertEquals(24, bitmap.height)
            } finally {
                store.deleteSnapshots(listOf(delivered.snapshotId))
            }
        }
}
