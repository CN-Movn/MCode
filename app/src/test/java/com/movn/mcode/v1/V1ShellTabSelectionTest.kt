package com.movn.mcode.v1

import com.movn.mcode.feature.shell.V1ShellTab
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V1ShellTabSelectionTest {
    @Test
    fun enteringBotsFromAnotherTabResetsTheActiveBotChat() {
        assertTrue(shouldResetActiveBotChatOnTabSelect(V1ShellTab.HOME, V1ShellTab.BOTS))
        assertTrue(shouldResetActiveBotChatOnTabSelect(V1ShellTab.MORE, V1ShellTab.BOTS))
    }

    @Test
    fun switchingBetweenNonBotsTabsOrReselectingBotsDoesNotUseEnteringReset() {
        assertFalse(shouldResetActiveBotChatOnTabSelect(V1ShellTab.BOTS, V1ShellTab.BOTS))
        assertFalse(shouldResetActiveBotChatOnTabSelect(V1ShellTab.BOTS, V1ShellTab.MORE))
        assertFalse(shouldResetActiveBotChatOnTabSelect(V1ShellTab.BOTS, V1ShellTab.HOME))
        assertFalse(shouldResetActiveBotChatOnTabSelect(V1ShellTab.HOME, V1ShellTab.MORE))
        assertFalse(shouldResetActiveBotChatOnTabSelect(V1ShellTab.MORE, V1ShellTab.HOME))
    }
}
