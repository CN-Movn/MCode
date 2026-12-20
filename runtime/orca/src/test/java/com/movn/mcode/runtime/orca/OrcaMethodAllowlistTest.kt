package com.movn.mcode.runtime.orca

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrcaMethodAllowlistTest {
    @Test
    fun defaultPolicyAllowsRequiredReadAndBasicMethodsAndUnsubscribes() {
        val allowlist = OrcaMethodAllowlist.default()
        val required =
            listOf(
                "status.get",
                "accounts.list",
                "accounts.subscribe",
                "accounts.unsubscribe",
                "worktree.list",
                "worktree.ps",
                "agentSession.subscribeStatus",
                "agentSession.modelCatalog",
                "agentSession.options",
                "agentSession.commands",
                "session.tabs.list",
                "git.status",
                "host.platform",
            )
        for (method in required) {
            assertTrue(method, allowlist.isAllowed(method))
        }
        val denied =
            listOf(
                "agentSession.send",
                "agentSession.create",
                "agentSession.cancel",
                "device.remove",
                "device.list",
                "files.write",
                "files.delete",
                "worktree.rm",
                "terminal.send",
                "automation.create",
                "range",
                "status.get.all",
                "status.getx",
            )
        for (method in denied) {
            assertFalse(method, allowlist.isAllowed(method))
        }
    }

    @Test
    fun allowRevokeMutateAndValidateNames() {
        val allowlist = OrcaMethodAllowlist.default()
        assertFalse(allowlist.isAllowed("agentSession.agents"))
        assertTrue(allowlist.allow("agentSession.agents"))
        assertTrue(allowlist.isAllowed("agentSession.agents"))
        assertFalse("duplicate allow is a no-op", allowlist.allow("agentSession.agents"))

        assertFalse(allowlist.allow("bad method"))
        assertFalse(allowlist.allow(""))
        assertFalse(allowlist.allow("x".repeat(200)))
        assertFalse(allowlist.isAllowed("bad method"))

        allowlist.allowAll(listOf("agentSession.agents", "agentSession.history", "invalid name"))
        assertTrue(allowlist.isAllowed("agentSession.history"))
        assertFalse(allowlist.isAllowed("invalid name"))

        assertTrue(allowlist.revoke("agentSession.agents"))
        assertFalse(allowlist.isAllowed("agentSession.agents"))
        assertFalse(allowlist.revoke("agentSession.agents"))
    }

    @Test
    fun productPolicyAllowsStructuredSessionLifecycleAndKeepsAdminMethodsDenied() {
        val product = OrcaMethodAllowlist.product()
        val required =
            listOf(
                "status.get",
                "accounts.list",
                "accounts.subscribe",
                "accounts.unsubscribe",
                "agentSession.agents",
                "agentSession.create",
                "agentSession.send",
                "agentSession.cancel",
                "agentSession.close",
                "agentSession.history",
                "agentSession.subscribe",
                "agentSession.subscribeStatus",
                "agentSession.unsubscribe",
                "agentSession.respondToApproval",
                "agentSession.respondToQuestion",
                "agentSession.setOption",
            )
        for (method in required) assertTrue(method, product.isAllowed(method))
        val denied =
            listOf(
                "accounts.removeCodex",
                "accounts.removeClaude",
                "accounts.selectCodex",
                "device.remove",
                "terminal.send",
                "files.write",
                "files.delete",
                "worktree.rm",
                "automation.create",
                "bot.create",
                "settings.set",
            )
        for (method in denied) assertFalse(method, product.isAllowed(method))
        // Product policy is isolated from the default read-only policy.
        assertFalse(OrcaMethodAllowlist.default().isAllowed("agentSession.send"))
    }

    @Test
    fun policiesConstructWithAppendReplaceAndIsolation() {
        val appended = OrcaMethodAllowlist.withAdditional(listOf("agentSession.agents"))
        assertTrue(appended.isAllowed("status.get"))
        assertTrue(appended.isAllowed("agentSession.agents"))

        val restricted = OrcaMethodAllowlist.restrictedTo(listOf("status.get"))
        assertTrue(restricted.isAllowed("status.get"))
        assertFalse(restricted.isAllowed("accounts.list"))
        assertFalse(restricted.isAllowed("agentSession.agents"))

        val copy = appended.copy()
        copy.revoke("status.get")
        assertFalse(copy.isAllowed("status.get"))
        assertTrue("copy must be isolated", appended.isAllowed("status.get"))

        val defaults = OrcaMethodAllowlist.DEFAULT_METHODS
        assertTrue(defaults.contains("worktree.ps"))
        val fresh = OrcaMethodAllowlist.default()
        fresh.allow("custom.read")
        assertFalse(OrcaMethodAllowlist.default().isAllowed("custom.read"))
        assertEquals(OrcaMethodAllowlist.DEFAULT_METHODS + "custom.read", fresh.methods())
    }
}
