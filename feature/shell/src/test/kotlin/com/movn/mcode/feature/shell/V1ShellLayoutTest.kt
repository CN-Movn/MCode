package com.movn.mcode.feature.shell

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V1ShellLayoutTest {
    @Test
    fun drawerSettlesAtNearestEdgeUnlessFlung() {
        assertFalse(drawerTarget(0.49f, 539f, 540f))
        assertTrue(drawerTarget(0.5f, 0f, 540f))
        assertTrue(drawerTarget(0.1f, 540f, 540f))
        assertFalse(drawerTarget(0.9f, -540f, 540f))
    }

    @Test
    fun bottomInsetMatchesFloatingNavWhenImeIsHidden() {
        assertEquals(V1MoreLayout.BOTTOM_NAV_CLEARANCE, V1ShellLayout.bottomInset(imeVisible = false))
        assertEquals(84.dp, V1ShellLayout.bottomInset(imeVisible = false))
        assertTrue(V1ShellLayout.bottomNavVisible(imeVisible = false))
    }

    @Test
    fun bottomInsetShrinksAndNavHidesWhileImeIsVisible() {
        assertEquals(V1ShellLayout.IME_BOTTOM_INSET, V1ShellLayout.bottomInset(imeVisible = true))
        assertEquals(8.dp, V1ShellLayout.bottomInset(imeVisible = true))
        assertFalse(V1ShellLayout.bottomNavVisible(imeVisible = true))
        // The nav clearance is restored as soon as the keyboard closes.
        assertEquals(84.dp, V1ShellLayout.bottomInset(imeVisible = false))
        assertTrue(V1ShellLayout.bottomNavVisible(imeVisible = false))
    }

    @Test
    fun bottomInsetHonorsCustomNavClearance() {
        assertEquals(64.dp, V1ShellLayout.bottomInset(imeVisible = false, navClearance = 64.dp))
        assertEquals(8.dp, V1ShellLayout.bottomInset(imeVisible = true, navClearance = 64.dp))
    }

    @Test
    fun tabKeysRoundTripInNavigationOrder() {
        assertEquals(listOf(V1ShellTab.HOME, V1ShellTab.BOTS, V1ShellTab.MORE), V1ShellTab.entries)
        assertEquals(listOf("home", "bots", "more"), V1ShellTab.entries.map { it.key })
        V1ShellTab.entries.forEach { tab -> assertEquals(tab, V1ShellTab.fromKey(tab.key)) }
        assertEquals(V1ShellTab.HOME, V1ShellTab.fromKey(null))
        assertEquals(V1ShellTab.HOME, V1ShellTab.fromKey(""))
        assertEquals(V1ShellTab.HOME, V1ShellTab.fromKey("unknown"))
    }

    @Test
    fun slotStateKeysAreDistinctSoTabsNeverRestoreEachOthersState() {
        val keys =
            listOf(
                V1ShellLayout.HOME_OVERVIEW_STATE_KEY,
                V1ShellLayout.HOME_CHAT_STATE_KEY,
                V1ShellLayout.BOTS_LIST_STATE_KEY,
                V1ShellLayout.BOTS_CHAT_STATE_KEY,
                V1ShellLayout.MORE_STATE_KEY,
            )
        assertEquals(keys.size, keys.toSet().size)
        // Overview and chat slots must never share a key: closing a chat clears only the chat slot.
        assertNotEquals(V1ShellLayout.HOME_OVERVIEW_STATE_KEY, V1ShellLayout.HOME_CHAT_STATE_KEY)
        assertNotEquals(V1ShellLayout.BOTS_LIST_STATE_KEY, V1ShellLayout.BOTS_CHAT_STATE_KEY)
    }
}
