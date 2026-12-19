package com.yugahashimoto.andcode.runtime.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The system-prompt presets: built-ins, custom presets, selection and persistence. */
class SystemPromptStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private fun store(file: File = File(folder.root, "prompts.json")): SystemPromptStore = SystemPromptStore(file)

    @Test
    fun `the built-in presets are offered without any setup`() {
        val presets = store().presets.value

        assertEquals(SystemPromptPresets.BUILT_IN.map(SystemPromptPreset::id), presets.map(SystemPromptPreset::id))
        assertTrue(presets.all(SystemPromptPreset::builtIn))
    }

    @Test
    fun `no preset is selected by default`() {
        assertNull(store().selectedId.value)
    }

    @Test
    fun `saving a custom preset adds it alongside the built-ins`() {
        val store = store()

        val saved = store.save("Release notes", "Write in a formal, changelog style.")

        assertEquals(SystemPromptPresets.BUILT_IN.size + 1, store.presets.value.size)
        assertEquals(saved, store.presets.value.last())
        assertTrue(!saved.builtIn)
    }

    @Test
    fun `saving with an existing custom preset's id updates it in place`() {
        val store = store()
        val original = store.save("Release notes", "Write in a formal style.")

        val updated = store.save("Release notes v2", "Write casually.", id = original.id)

        assertEquals(original.id, updated.id)
        assertEquals(listOf(updated), store.presets.value.filterNot(SystemPromptPreset::builtIn))
    }

    @Test
    fun `a prompt pasted with control characters is stripped`() {
        val saved = store().save("Pasted", "Focus\u0000 on\u0007 debugging.\nSecond line.\tIndented.")

        assertEquals("Focus on debugging.\nSecond line.\tIndented.", saved.prompt)
    }

    @Test
    fun `an over-long prompt is clamped rather than persisted whole`() {
        val store = store()
        val saved = store.save("Pasted", "x".repeat(MAX_SYSTEM_PROMPT_LENGTH * 2))

        assertEquals(MAX_SYSTEM_PROMPT_LENGTH, saved.prompt.length)
        assertEquals(MAX_SYSTEM_PROMPT_LENGTH, store.presets.value.last().prompt.length)
    }

    @Test
    fun `deleting a custom preset removes it and clears a matching selection`() {
        val store = store()
        val preset = store.save("Scratch", "Anything goes.")
        store.select(preset.id)

        assertTrue(store.delete(preset.id))
        assertTrue(store.presets.value.none { it.id == preset.id })
        assertNull(store.selectedId.value)
    }

    @Test
    fun `a built-in preset cannot be deleted`() {
        val store = store()
        val builtInId = SystemPromptPresets.BUILT_IN.first().id

        assertTrue(!store.delete(builtInId))
        assertTrue(store.presets.value.any { it.id == builtInId })
    }

    @Test
    fun `selection and custom presets survive a reload`() {
        val file = File(folder.root, "prompts.json")
        val first = store(file)
        val saved = first.save("Mine", "Be brief.")
        first.select(saved.id)

        val reloaded = store(file)
        assertEquals(saved.id, reloaded.selectedId.value)
        assertEquals(listOf(saved), reloaded.presets.value.filterNot(SystemPromptPreset::builtIn))
    }
}
