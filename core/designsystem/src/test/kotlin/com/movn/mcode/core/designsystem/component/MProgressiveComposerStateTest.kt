package com.movn.mcode.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MProgressiveComposerStateTest {
    @Test
    fun `composer expands on focus or content and stays compact otherwise`() {
        assertTrue(mComposerIsExpanded(focused = true, hasContent = false, enabled = true, hasRecoveryControls = false))
        assertTrue(mComposerIsExpanded(focused = false, hasContent = true, enabled = true, hasRecoveryControls = false))
        assertFalse(mComposerIsExpanded(focused = false, hasContent = false, enabled = true, hasRecoveryControls = true))
    }

    @Test
    fun `disabled composer expands only when recovery controls exist`() {
        assertTrue(mComposerIsExpanded(focused = false, hasContent = false, enabled = false, hasRecoveryControls = true))
        assertFalse(mComposerIsExpanded(focused = false, hasContent = false, enabled = false, hasRecoveryControls = false))
    }

    @Test
    fun `trailing slot prefers stop then send then mic`() {
        val stopped =
            mComposerActionState(
                isRunning = true,
                hasStopHandler = true,
                hasContent = true,
                canSend = true,
                hasMicHandler = true,
            )
        assertTrue(stopped.showStop)
        assertFalse(stopped.showSend)
        assertFalse(stopped.showMic)

        val sending =
            mComposerActionState(
                isRunning = true,
                hasStopHandler = false,
                hasContent = true,
                canSend = true,
                hasMicHandler = true,
            )
        assertFalse(sending.showStop)
        assertTrue(sending.showSend)
        assertFalse(sending.showMic)

        val microphone =
            mComposerActionState(
                isRunning = false,
                hasStopHandler = false,
                hasContent = false,
                canSend = false,
                hasMicHandler = true,
            )
        assertFalse(microphone.showStop)
        assertFalse(microphone.showSend)
        assertTrue(microphone.showMic)
    }

    @Test
    fun `send appears only for meaningful content or attachments and never fakes voice`() {
        val empty =
            mComposerActionState(
                isRunning = false,
                hasStopHandler = false,
                hasContent = false,
                canSend = false,
                hasMicHandler = false,
            )
        assertEquals(MComposerActionState(showStop = false, showSend = false, showMic = false), empty)

        val attachmentOnly =
            mComposerActionState(
                isRunning = false,
                hasStopHandler = false,
                hasContent = false,
                canSend = true,
                hasMicHandler = true,
            )
        assertTrue(attachmentOnly.showSend)
        assertFalse(attachmentOnly.showMic)

        val sendWithMicAvailable =
            mComposerActionState(
                isRunning = false,
                hasStopHandler = false,
                hasContent = true,
                canSend = true,
                hasMicHandler = true,
            )
        assertTrue(sendWithMicAvailable.showSend)
        assertFalse(sendWithMicAvailable.showMic)
    }
}
