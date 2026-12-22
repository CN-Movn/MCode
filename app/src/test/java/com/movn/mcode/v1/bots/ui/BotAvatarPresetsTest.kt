package com.movn.mcode.v1.bots.ui

import com.movn.mcode.core.model.BotAvatar
import com.movn.mcode.core.model.BotAvatarColors
import com.movn.mcode.core.model.BotAvatarOutfits
import com.movn.mcode.core.model.BotMascotIds
import com.movn.mcode.core.model.DEFAULT_BOT_AVATAR_COLOR
import com.movn.mcode.core.model.DEFAULT_BOT_MASCOT_ID
import com.movn.mcode.core.model.PickableBotMascotIds
import com.movn.mcode.core.model.canonicalBotAvatarColor
import com.movn.mcode.core.model.canonicalBotMascotId
import com.movn.mcode.core.model.isDarkBotAvatarColor
import com.movn.mcode.core.model.normalizeBotOutfitId
import com.movn.mcode.core.model.randomBotAvatar
import com.movn.mcode.core.model.resolvedColorHex
import com.movn.mcode.core.model.resolvedMascotId
import com.movn.mcode.core.model.resolvedOutfitId
import com.movn.mcode.core.model.wornBotOutfitId
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BotAvatarPresetsTest {
    @Test
    fun `mascot catalog matches Orca and retires S2 from the picker`() {
        assertEquals(20, BotMascotIds.size)
        assertEquals(20, BotMascotIds.toSet().size)
        assertEquals("S2", BotMascotIds[18])
        assertFalse("S2" in PickableBotMascotIds)
        assertEquals(19, PickableBotMascotIds.size)
        assertEquals(BotMascotIds.filterNot { it == "S2" }, PickableBotMascotIds)
        BotMascotIds.forEach { id ->
            assertEquals("mascot $id", id, canonicalBotMascotId(id))
            assertEquals("mascot $id lowercase", id, canonicalBotMascotId(id.lowercase()))
        }
    }

    @Test
    fun `default avatar and palette match Orca defaults`() {
        assertEquals("A1", DEFAULT_BOT_MASCOT_ID)
        assertEquals("#b3dbf4", DEFAULT_BOT_AVATAR_COLOR)
        assertEquals(11, BotAvatarColors.size)
        assertEquals(11, BotAvatarColors.toSet().size)
        assertEquals(DEFAULT_BOT_AVATAR_COLOR, BotAvatarColors.first())
        val avatar = BotAvatar()
        assertEquals(DEFAULT_BOT_MASCOT_ID, avatar.resolvedMascotId())
        assertEquals(DEFAULT_BOT_AVATAR_COLOR, avatar.resolvedColorHex())
        assertNull(avatar.resolvedOutfitId())
        assertEquals(9, BotAvatarOutfits.size)
        assertEquals(9, BotAvatarOutfits.map { it.id }.toSet().size)
        BotAvatarOutfits.forEach { outfit ->
            assertEquals(outfit.id, wornBotOutfitId(outfit.id))
            assertTrue("${outfit.id} label", outfit.label.isNotBlank())
        }
    }

    @Test
    fun `legacy icon and color ids normalize to mascot ids and hex colors`() {
        assertEquals("A1", canonicalBotMascotId("code"))
        assertEquals("R3", canonicalBotMascotId("shield"))
        assertEquals("R3", canonicalBotMascotId("review"))
        assertEquals("E1", canonicalBotMascotId("book"))
        assertEquals("E1", canonicalBotMascotId("research"))
        assertEquals("M1", canonicalBotMascotId("layers"))
        assertEquals("M1", canonicalBotMascotId("ops"))
        assertEquals("P3", canonicalBotMascotId("terminal"))
        assertEquals("Q1", canonicalBotMascotId("search"))
        assertEquals("J1", canonicalBotMascotId("edit"))
        assertEquals("A1", canonicalBotMascotId("unknown"))

        assertEquals("#b3dbf4", canonicalBotAvatarColor("blue"))
        assertEquals("#c5dfb5", canonicalBotAvatarColor("green"))
        assertEquals("#f6e3a1", canonicalBotAvatarColor("amber"))
        assertEquals("#c9b8e8", canonicalBotAvatarColor("purple"))
        assertEquals("#b5e3d8", canonicalBotAvatarColor("teal"))
        assertEquals("#f8cfa8", canonicalBotAvatarColor("orange"))
        assertEquals("#b3dbf4", canonicalBotAvatarColor("unknown"))

        assertEquals("#ff00aa", canonicalBotAvatarColor("#FF00AA"))
        assertEquals("#ff00aa", canonicalBotAvatarColor(" #ff00aa "))
        assertEquals("#b3dbf4", canonicalBotAvatarColor("ff00aa"))
        assertEquals("#b3dbf4", canonicalBotAvatarColor("#fff"))
    }

    @Test
    fun `outfit ids keep valid stored values while only known outfits draw`() {
        assertEquals("tie", normalizeBotOutfitId("tie"))
        assertEquals("hard-hat", normalizeBotOutfitId(" hard-hat "))
        assertEquals("snorkel", normalizeBotOutfitId("snorkel"))
        assertNull(normalizeBotOutfitId(null))
        assertNull(normalizeBotOutfitId("   "))
        assertNull(normalizeBotOutfitId("Tie"))
        assertNull(normalizeBotOutfitId("tie!"))
        assertEquals("tie", wornBotOutfitId("tie"))
        assertNull(wornBotOutfitId("snorkel"))
        assertNull(wornBotOutfitId(null))
        val avatar = BotAvatar(iconId = "K2", colorId = "#c9b8e8", outfitId = "scientist")
        assertEquals("K2", avatar.resolvedMascotId())
        assertEquals("#c9b8e8", avatar.resolvedColorHex())
        assertEquals("scientist", avatar.resolvedOutfitId())
    }

    @Test
    fun `dark avatar colors match Orca luminance threshold`() {
        assertTrue(isDarkBotAvatarColor("#1f2126"))
        assertTrue(isDarkBotAvatarColor("#3a3f4b"))
        assertFalse(isDarkBotAvatarColor("#b3dbf4"))
        assertFalse(isDarkBotAvatarColor("#ffffff"))
        assertFalse(isDarkBotAvatarColor("#8fa3b8"))
        assertFalse(isDarkBotAvatarColor("not-a-color"))
    }

    @Test
    fun `random avatar always returns a valid pair and changes the current one when possible`() {
        val first = randomBotAvatar(currentMascotId = "A1", currentColorId = "#b3dbf4", random = Random(7))
        assertTrue(first.first in PickableBotMascotIds)
        assertTrue(first.second in BotAvatarColors)
        assertNotEquals("A1" to "#b3dbf4", first)

        val second = randomBotAvatar(currentMascotId = first.first, currentColorId = first.second, random = Random(7))
        assertTrue(second.first in PickableBotMascotIds)
        assertTrue(second.second in BotAvatarColors)
        assertNotEquals(first, second)

        // Legacy/retired inputs still resolve to a pickable mascot and palette color.
        val legacy = randomBotAvatar(currentMascotId = "S2", currentColorId = "blue", random = Random(3))
        assertTrue(legacy.first in PickableBotMascotIds)
        assertTrue(legacy.second in BotAvatarColors)
    }

    @Test
    fun `bundled mascot, rim and outfit artwork exists with expected dimensions`() {
        val root = findAvatarAssetsDir()
        BotMascotIds.forEach { id ->
            assertEquals("mascot $id", 256 to 256, webpSize(File(root, "mascots/$id.webp")))
            assertEquals("rim $id", 256 to 256, webpSize(File(root, "mascots/$id-rim.webp")))
        }
        BotAvatarOutfits.forEach { outfit ->
            val sheet = File(root, "outfits/${outfit.id}.webp")
            assertTrue("outfit ${outfit.id} exists", sheet.isFile)
            // Orca's mobile sheets hold 5 x 4 full-tile cells of 264 px.
            assertEquals("outfit ${outfit.id} sheet", 1320 to 1056, webpSize(sheet))
        }
    }

    private fun findAvatarAssetsDir(): File {
        var directory = File(".").canonicalFile
        repeat(6) {
            val direct = File(directory, "src/main/assets/bot-avatars")
            if (direct.isDirectory) return direct
            val rooted = File(directory, "app/src/main/assets/bot-avatars")
            if (rooted.isDirectory) return rooted
            directory = directory.parentFile ?: return@repeat
        }
        error("Could not locate bot-avatars assets from ${File(".").absolutePath}")
    }

    private fun webpSize(file: File): Pair<Int, Int> {
        assertTrue("${file.absolutePath} should exist", file.isFile)
        val bytes = file.readBytes()
        assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
        assertEquals("WEBP", String(bytes, 8, 4, Charsets.US_ASCII))
        assertEquals("VP8X", String(bytes, 12, 4, Charsets.US_ASCII))
        fun le24(offset: Int): Int =
            (bytes[offset].toInt() and 0xFF) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 16)
        return (1 + le24(24)) to (1 + le24(27))
    }
}
