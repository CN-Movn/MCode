package com.yugahashimoto.andcode.data.settings

import android.content.Context
import android.content.ContextWrapper
import com.yugahashimoto.andcode.data.connection.SecureSettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DrawerPreferencesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class TestContext(
        private val filesDirectory: File,
    ) : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this

        override fun getFilesDir(): File = filesDirectory

        override fun deleteSharedPreferences(name: String?): Boolean = true
    }

    @Test
    fun `drawer sort mode and manual order default to recent and empty`() {
        assertEquals(DrawerSortMode.RECENT, AppPreferences().drawerSortMode)
        assertEquals(DrawerSortMode.RECENT, DrawerSortMode.fromKey(null))
        assertEquals(emptyList<String>(), AppPreferences().drawerManualOrder)
    }

    @Test
    fun `drawer sort mode and manual order round-trip through preferences`() {
        val settings = SecureSettingsRepository(TestContext(folder.newFolder("files")))
        val repository = AppPreferencesRepository(settings)

        repository.setDrawerManualOrder(listOf("b", "a", "b", "  ", ""))
        repository.setDrawerSortMode(DrawerSortMode.MANUAL)

        assertEquals(listOf("b", "a"), repository.state.value.drawerManualOrder)
        assertEquals(DrawerSortMode.MANUAL, repository.state.value.drawerSortMode)
        assertEquals(listOf("b", "a"), settings.drawerManualOrder)
        assertEquals("manual", settings.drawerSortMode)

        val reopened = AppPreferencesRepository(settings)
        assertEquals(listOf("b", "a"), reopened.state.value.drawerManualOrder)
        assertEquals(DrawerSortMode.MANUAL, reopened.state.value.drawerSortMode)
    }

    @Test
    fun `unknown stored drawer sort mode falls back to recent`() {
        val settings = SecureSettingsRepository(TestContext(folder.newFolder("files")))
        settings.drawerSortMode = "unknown"

        assertEquals(DrawerSortMode.RECENT, AppPreferencesRepository(settings).state.value.drawerSortMode)
    }
}
