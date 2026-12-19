package com.yugahashimoto.andcode.feature.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunSettingsTest {
    private fun settings(
        isCodex: Boolean = false,
        defaultEffort: String? = null,
        permissionMode: PermissionModeSelection? = null,
        supportsAutoAccept: Boolean = true,
        autoAccept: Boolean = false,
        thinkingOptions: List<String> = listOf("low", "high"),
        selectedThinking: String? = null,
        enabledFastModeAvailable: Boolean? = null,
    ) = RunSettings(
        isCodex = isCodex,
        defaultEffort = defaultEffort,
        agents = emptyList(),
        selectedAgentId = null,
        agentsLoading = false,
        permissionMode = permissionMode,
        supportsAutoAccept = supportsAutoAccept,
        autoAccept = autoAccept,
        thinkingOptions = thinkingOptions,
        selectedThinking = selectedThinking,
        fastModeAvailable = enabledFastModeAvailable == true,
        fastModeEnabled = enabledFastModeAvailable != null,
        fastModeDescription = null,
    )

    private val antigravityMode =
        PermissionModeSelection(selectedId = "default", selectedLabelRes = 0, options = emptyList(), onSelect = {})

    @Test
    fun `Codex shows the advertised default without selecting an override`() {
        val codex = settings(isCodex = true, defaultEffort = "high")
        assertFalse(codex.showAgentPicker)
        assertEquals("high", codex.modelDefault)
        assertNull(codex.selectedThinking)
        assertFalse(codex.hasOverrides)
        assertTrue(settings(isCodex = true, autoAccept = true).hasOverrides)
    }

    @Test
    fun `unknown defaults and other runtimes keep the generic label`() {
        assertNull(settings(isCodex = true).modelDefault)
        assertNull(settings(isCodex = true, defaultEffort = "unsupported").modelDefault)
        val openCode = settings(defaultEffort = "low")
        assertNull(openCode.modelDefault)
        assertTrue(openCode.showAgentPicker)
        assertFalse(settings(permissionMode = antigravityMode).showAgentPicker)
    }

    @Test
    fun `a fresh chat has no overrides`() {
        assertFalse(settings().hasOverrides)
    }

    @Test
    fun `thinking level, fast mode and auto-accept each count as an override`() {
        assertTrue(settings(selectedThinking = "high").hasOverrides)
        assertTrue(settings(enabledFastModeAvailable = true).hasOverrides)
        assertTrue(settings(autoAccept = true).hasOverrides)
    }

    @Test
    fun `settings the runtime does not offer are not overrides`() {
        // A remembered fast-mode choice on a model without a fast tier changes nothing.
        assertFalse(settings(enabledFastModeAvailable = false).hasOverrides)
        // Auto-accept is remembered globally but means nothing where permissions are never asked.
        assertFalse(settings(supportsAutoAccept = false, autoAccept = true).hasOverrides)
        // Antigravity decides permissions by mode, so the OpenCode auto-accept switch is not shown.
        assertFalse(settings(permissionMode = antigravityMode, autoAccept = true).hasOverrides)
        // A thinking level left over from a model that offers none has no section to undo it.
        assertFalse(settings(thinkingOptions = emptyList(), selectedThinking = "high").hasOverrides)
    }
}
