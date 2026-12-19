package com.yugahashimoto.andcode.runtime.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SessionTitleStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `titles persist across store instances and can be removed`() {
        val file = File(temp.root, "session-titles.json")
        val first = SessionTitleStore(file)
        first.set("ses_1", "手动标题")
        first.set("ses_2", "Another")
        assertEquals("手动标题", first.get("ses_1"))

        val restarted = SessionTitleStore(file)
        assertEquals(mapOf("ses_1" to "手动标题", "ses_2" to "Another"), restarted.all())

        assertTrue(restarted.remove("ses_1"))
        assertFalse(restarted.remove("ses_1"))
        assertEquals(null, SessionTitleStore(file).get("ses_1"))
        assertEquals("Another", SessionTitleStore(file).get("ses_2"))
    }

    @Test
    fun `a malformed title file reads as empty`() {
        val file = File(temp.root, "session-titles.json")
        file.writeText("{not json")
        assertTrue(SessionTitleStore(file).all().isEmpty())
    }
}
