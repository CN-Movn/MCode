package com.movn.mcode.v1

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V1HomeChatPolicyTest {
    @Test
    fun plainNewChatStaysOnFreshHomeOverview() {
        assertFalse(v1FreshHomeChatEntersChat(enterChat = false, prompt = null))
        assertFalse(v1FreshHomeChatEntersChat(enterChat = false, prompt = "   "))
    }

    @Test
    fun sendingPromptOrExplicitChatEntryOpensConversation() {
        assertTrue(v1FreshHomeChatEntersChat(enterChat = false, prompt = "fix the build"))
        assertTrue(v1FreshHomeChatEntersChat(enterChat = true, prompt = null))
    }
}
