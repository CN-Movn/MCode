package com.movn.mcode.v1.more.settings

import com.yugahashimoto.andcode.feature.settings.LegalDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class SettingsPageRestoreTest {
    @Test
    fun restoresEverySubpageAndLegalDocumentByStableKey() {
        val pages = listOf(
            SettingsPage.Main,
            SettingsPage.AgentInstructions,
            SettingsPage.SystemPromptPresets,
            SettingsPage.Voice,
            SettingsPage.Adb,
            SettingsPage.Diagnostics,
            SettingsPage.GitHub,
            SettingsPage.ModelVisibility,
            SettingsPage.ProjectActions,
            SettingsPage.Archive,
            SettingsPage.MessageSearch,
            SettingsPage.Inbox,
        ) + LegalDocument.entries.map { SettingsPage.Legal(it) }
        for (page in pages) assertEquals(page, settingsPageSaver.restore(page.key))
        assertSame(SettingsPage.Main, settingsPageSaver.restore("legal/removed"))
        assertSame(SettingsPage.Main, settingsPageSaver.restore("unknown"))
    }
}
