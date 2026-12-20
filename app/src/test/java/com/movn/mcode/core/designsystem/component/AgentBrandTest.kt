package com.movn.mcode.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentBrandTest {
    @Test
    fun `agent brand enum covers the three supported local runtimes`() {
        assertEquals(
            listOf("OpenCode", "Codex", "Antigravity"),
            AgentBrand.entries.map { it.displayName },
        )
    }

    @Test
    fun `each agent brand resolves a distinct official drawable resource`() {
        val ids = AgentBrand.entries.map { it.iconRes }
        assertTrue("all brands must resolve a non-zero drawable", ids.all { it != 0 })
        assertEquals("brands must not share drawable ids", ids.size, ids.toSet().size)
    }

    @Test
    fun `monochrome vector treatment applies only to opencode and codex`() {
        assertTrue(AgentBrand.OPEN_CODE.isMonochromeVector)
        assertTrue(AgentBrand.CODEX.isMonochromeVector)
        assertFalse(AgentBrand.ANTIGRAVITY.isMonochromeVector)
    }
}
