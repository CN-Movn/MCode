package com.movn.mcode.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MProgressiveComposerStateTest {
    @Test
    fun `idle composer is a collapsed pill without a model chip`() {
        val state =
            mComposerUiState(
                editing = false,
                hasDraft = false,
                hasAttachments = false,
                enabled = true,
                hasModelChip = true,
                hasAttachHandler = true,
            )
        assertFalse(state.expanded)
        assertFalse(state.showModelChip)
        assertTrue(state.showAttach)
        assertTrue(state.attachEnabled)
    }

    @Test
    fun `editing expands the multiline card and reveals the model chip`() {
        val withChip =
            mComposerUiState(
                editing = true,
                hasDraft = false,
                enabled = true,
                hasModelChip = true,
                hasAttachHandler = true,
            )
        assertTrue(withChip.expanded)
        assertTrue(withChip.showModelChip)

        val withoutChip =
            mComposerUiState(
                editing = true,
                hasDraft = false,
                enabled = true,
                hasModelChip = false,
                hasAttachHandler = true,
            )
        assertTrue(withoutChip.expanded)
        assertFalse(withoutChip.showModelChip)
    }

    @Test
    fun `leaving editing collapses an empty composer`() {
        val state =
            mComposerUiState(
                editing = false,
                hasDraft = false,
                hasAttachments = false,
                enabled = true,
                hasModelChip = true,
                hasAttachHandler = true,
            )
        assertFalse(state.expanded)
        assertFalse(state.showModelChip)
    }

    @Test
    fun `nonblank draft keeps the card expanded after focus loss and is never clipped`() {
        val restored =
            mComposerUiState(
                editing = false,
                hasDraft = true,
                enabled = true,
                hasModelChip = true,
                hasAttachHandler = true,
            )
        assertTrue(restored.expanded)
        assertTrue(restored.showModelChip)

        val clearingDraft =
            mComposerUiState(
                editing = false,
                hasDraft = false,
                enabled = true,
                hasModelChip = true,
                hasAttachHandler = true,
            )
        assertFalse(clearingDraft.expanded)
        assertFalse(clearingDraft.showModelChip)
    }

    @Test
    fun `attachments keep pending content visible while idle`() {
        val state =
            mComposerUiState(
                editing = false,
                hasDraft = false,
                hasAttachments = true,
                enabled = true,
                hasModelChip = true,
                hasAttachHandler = true,
            )
        assertTrue(state.expanded)
        assertTrue(state.showModelChip)
    }

    @Test
    fun `send clears focus first then content and collapses`() {
        val editing =
            mComposerUiState(
                editing = true,
                hasDraft = true,
                enabled = true,
                hasModelChip = true,
            )
        assertTrue(editing.expanded)

        // clearFocus() runs before the send callback clears the text: the draft stays visible.
        val focusCleared =
            mComposerUiState(
                editing = false,
                hasDraft = true,
                enabled = true,
                hasModelChip = true,
            )
        assertTrue(focusCleared.expanded)

        // Once the sent text is cleared the composer is a compact pill without a model chip.
        val sent =
            mComposerUiState(
                editing = false,
                hasDraft = false,
                enabled = true,
                hasModelChip = true,
            )
        assertFalse(sent.expanded)
        assertFalse(sent.showModelChip)
    }

    @Test
    fun `model picker return collapses a clean composer and preserves an existing draft`() {
        val cleanReturn =
            mComposerUiState(
                editing = false,
                hasDraft = false,
                enabled = true,
                hasModelChip = true,
            )
        assertFalse(cleanReturn.expanded)
        assertFalse(cleanReturn.showModelChip)

        val draftReturn =
            mComposerUiState(
                editing = false,
                hasDraft = true,
                enabled = true,
                hasModelChip = true,
            )
        assertTrue(draftReturn.expanded)
    }

    @Test
    fun `disabled runtime does not force expansion just to show recovery controls`() {
        val idleDisabled =
            mComposerUiState(
                editing = false,
                hasDraft = false,
                hasAttachments = false,
                enabled = false,
                hasModelChip = true,
                hasAttachHandler = true,
            )
        assertFalse(idleDisabled.expanded)
        assertFalse(idleDisabled.showModelChip)
        assertTrue(idleDisabled.showAttach)
        assertFalse(idleDisabled.attachEnabled)

        // A stale focus flag from before the runtime dropped must not keep the card expanded.
        val staleFocus =
            mComposerUiState(
                editing = true,
                hasDraft = false,
                hasAttachments = false,
                enabled = false,
                hasModelChip = true,
                hasAttachHandler = true,
            )
        assertFalse(staleFocus.expanded)
        assertFalse(staleFocus.showModelChip)
    }

    @Test
    fun `disabled composer preserves existing draft and attachments`() {
        val draftOnly =
            mComposerUiState(
                editing = false,
                hasDraft = true,
                hasAttachments = false,
                enabled = false,
                hasModelChip = true,
                hasAttachHandler = true,
            )
        assertTrue(draftOnly.expanded)
        assertTrue(draftOnly.showModelChip)
        assertFalse(draftOnly.attachEnabled)

        val attachmentsOnly =
            mComposerUiState(
                editing = false,
                hasDraft = false,
                hasAttachments = true,
                enabled = false,
                hasModelChip = true,
                hasAttachHandler = true,
            )
        assertTrue(attachmentsOnly.expanded)

        val both =
            mComposerUiState(
                editing = false,
                hasDraft = true,
                hasAttachments = true,
                enabled = false,
                hasModelChip = true,
                hasAttachHandler = true,
            )
        assertTrue(both.expanded)
    }

    @Test
    fun `running generation never forces expansion or a model chip and stop works in both forms`() {
        // Pure UI state has no isRunning input: an idle composer stays collapsed while generating.
        val idleWhileRunning =
            mComposerUiState(
                editing = false,
                hasDraft = false,
                enabled = true,
                hasModelChip = true,
                hasAttachHandler = true,
            )
        assertFalse(idleWhileRunning.expanded)
        assertFalse(idleWhileRunning.showModelChip)

        val pillStop =
            mComposerActionState(
                isRunning = true,
                hasStopHandler = true,
                hasContent = false,
                canSend = false,
                hasMicHandler = true,
            )
        assertTrue(pillStop.showStop)
        assertFalse(pillStop.showSend)
        assertFalse(pillStop.showMic)

        // The expanded card uses the exact same action state, so stop remains available there too.
        val expanded =
            mComposerUiState(
                editing = true,
                hasDraft = false,
                enabled = true,
                hasModelChip = true,
                hasAttachHandler = true,
            )
        assertTrue(expanded.expanded)
        val expandedStop =
            mComposerActionState(
                isRunning = true,
                hasStopHandler = true,
                hasContent = true,
                canSend = true,
                hasMicHandler = true,
            )
        assertEquals(pillStop, expandedStop)
    }

    @Test
    fun `attachment entry only exists with a real handler and mirrors enabled state`() {
        assertEquals(
            MComposerAttachEntry(visible = false, enabled = false),
            mComposerAttachEntry(hasAttachHandler = false, enabled = true),
        )
        assertEquals(
            MComposerAttachEntry(visible = false, enabled = false),
            mComposerAttachEntry(hasAttachHandler = false, enabled = false),
        )
        assertEquals(
            MComposerAttachEntry(visible = true, enabled = true),
            mComposerAttachEntry(hasAttachHandler = true, enabled = true),
        )
        assertEquals(
            MComposerAttachEntry(visible = true, enabled = false),
            mComposerAttachEntry(hasAttachHandler = true, enabled = false),
        )

        val hidden =
            mComposerUiState(
                editing = true,
                hasDraft = false,
                enabled = true,
                hasAttachHandler = false,
            )
        assertFalse(hidden.showAttach)
        assertFalse(hidden.attachEnabled)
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
