package com.movn.mcode.v1.bots.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BotAvatarPresetsTest {
    @Test
    fun `nine presets use distinct valid icon and color pairs`() {
        assertEquals(9, BotAvatarPresets.size)
        assertEquals(9, BotAvatarPresets.map { it.id }.toSet().size)
        assertEquals(9, BotAvatarPresets.map { it.iconId to it.colorId }.toSet().size)
        BotAvatarPresets.forEach { preset ->
            assertTrue("${preset.id} icon", preset.iconId in BotAvatarIconIds)
            assertTrue("${preset.id} color", preset.colorId in BotAvatarColorIds)
            assertEquals(preset.iconId, canonicalAvatarIconId(preset.iconId))
            assertEquals(preset.colorId, canonicalAvatarColorId(preset.colorId))
            assertTrue("${preset.id} label", preset.label.isNotBlank())
        }
    }

    @Test
    fun `the default avatar preset matches the first grid cell`() {
        assertEquals("code", BotAvatarPresets.first().iconId)
        assertEquals("blue", BotAvatarPresets.first().colorId)
    }

    @Test
    fun `random avatar always returns a valid pair and changes the current one when possible`() {
        val first = randomBotAvatar(currentIconId = "code", currentColorId = "blue", random = Random(7))
        assertTrue(first.first in BotAvatarIconIds)
        assertTrue(first.second in BotAvatarColorIds)
        assertNotEquals("code" to "blue", first)
        assertFalse(first.first == "code" && first.second == "blue")

        val second = randomBotAvatar(currentIconId = first.first, currentColorId = first.second, random = Random(7))
        assertNotEquals(first, second)
    }
}
