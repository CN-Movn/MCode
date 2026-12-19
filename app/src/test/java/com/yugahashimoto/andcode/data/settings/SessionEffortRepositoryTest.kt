package com.yugahashimoto.andcode.data.settings

import com.yugahashimoto.andcode.data.security.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionEffortRepositoryTest {
    @Test
    fun `sessions survive reopening and clear independently even with separators in their ids`() {
        val preferences = InMemorySharedPreferences()
        val store = SessionEffortRepository(preferences)
        val high = SessionEffort("p", "m", "high")
        val automatic = high.copy(variant = null)
        store.save("a:b", "c", high)
        store.save("a", "b:c", automatic)
        store.save("a", "c", automatic)

        val reopened = SessionEffortRepository(preferences)
        assertEquals(high, reopened.load("a:b", "c"))
        assertEquals(automatic, reopened.load("a", "b:c"))
        reopened.clear("a", "c")
        assertNull(store.load("a", "c"))
        assertEquals(high, store.load("a:b", "c"))
    }

    @Test
    fun `a malformed saved selection is ignored`() {
        val preferences = InMemorySharedPreferences()
        val store = SessionEffortRepository(preferences)
        store.save("local", "s", SessionEffort("p", "m", "high"))
        preferences.edit().putString(preferences.all.keys.single(), "{").apply()
        assertNull(store.load("local", "s"))
    }

    @Test
    fun `runtime memory keeps model effort and fast mode independent per runtime`() {
        val preferences = InMemorySharedPreferences()
        val store = SessionEffortRepository(preferences)
        val codex = RuntimeSelectionMemory("openai", "gpt-6", "high", fastMode = true)
        val openCode = RuntimeSelectionMemory("anthropic", "claude", "low", fastMode = null)
        store.saveRuntime("codex-local", codex)
        store.saveRuntime("local-android", openCode)

        val reopened = SessionEffortRepository(preferences)
        assertEquals(codex, reopened.loadRuntime("codex-local"))
        assertEquals(openCode, reopened.loadRuntime("local-android"))
        assertNull(reopened.loadRuntime("unknown"))
        assertNull(reopened.load("codex-local", "s1"))

        reopened.clearRuntime("codex-local")
        assertNull(reopened.loadRuntime("codex-local"))
        assertEquals(openCode, reopened.loadRuntime("local-android"))
    }

    @Test
    fun `a runtime memory record can remember an explicit default fast mode`() {
        val preferences = InMemorySharedPreferences()
        val store = SessionEffortRepository(preferences)
        val explicitDefault = RuntimeSelectionMemory("openai", "gpt-6", null, fastMode = null)
        store.saveRuntime("codex-local", explicitDefault)

        assertEquals(explicitDefault, SessionEffortRepository(preferences).loadRuntime("codex-local"))
    }
}
