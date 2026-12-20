package com.movn.mcode.v1

import com.movn.mcode.feature.shell.V1ShellTab

/**
 * Returning to the Bots destination from another root tab always lands on the Bots home list.
 * A Bot or group chat stays open only while the user remains inside the Bots tab; explicit Bot
 * actions and deep links open a conversation again through their own entry points.
 */
internal fun shouldResetActiveBotChatOnTabSelect(
    currentTab: V1ShellTab,
    targetTab: V1ShellTab,
): Boolean = targetTab == V1ShellTab.BOTS && currentTab != V1ShellTab.BOTS
