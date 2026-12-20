package com.movn.mcode.feature.shell

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V1MoreLayoutTest {
    private fun card(destination: V1MoreDestination, pinned: Boolean = false) =
        V1MoreCardState(destination = destination, pinned = pinned)

    @Test
    fun typicalPortraitPhoneFitsAllTenCardsWithoutScrolling() {
        // e.g. 411x914dp device: content box after nav bar padding, status bar, compact header,
        // 8dp gap and the 84dp bottom navigation clearance leaves ~722dp for the grid.
        val available = 722.dp
        val metrics = V1MoreLayout.metrics(availableHeight = available, cardCount = 10, fontScale = 1f)

        assertEquals(5, metrics.rows)
        assertFalse(metrics.scrollable)
        assertFalse(metrics.compact)
        assertEquals(1, metrics.textMaxLines)
        // 5 rows + 4 gaps exactly fill the available height (equal row height for every card).
        val used = metrics.rowHeight * 5 + metrics.gap * 4
        assertTrue("Grid should fit available height: used=$used available=$available", used <= available)
        assertTrue("Row height should stay comfortably above the 48dp touch target", metrics.rowHeight >= 48.dp)
        assertTrue(metrics.rowHeight >= V1MoreLayout.MIN_ROW_HEIGHT)
    }

    @Test
    fun mediumPhoneUsesComfortableNonCompactCards() {
        val metrics = V1MoreLayout.metrics(availableHeight = 616.dp, cardCount = 10, fontScale = 1f)
        assertEquals(5, metrics.rows)
        assertFalse(metrics.scrollable)
        assertFalse(metrics.compact)
        assertTrue(metrics.rowHeight > V1MoreLayout.COMPACT_BREAKPOINT)
        assertTrue(metrics.rowHeight >= V1MoreLayout.COMFORTABLE_ROW_HEIGHT)
        assertEquals(616.dp, metrics.rowHeight * 5 + metrics.gap * 4)
    }

    @Test
    fun shortButStillNormalScreenUsesCompactCardsThatFit() {
        // 640dp tall device with a 48dp three-button navigation bar leaves ~432dp for the grid.
        val metrics = V1MoreLayout.metrics(availableHeight = 432.dp, cardCount = 10, fontScale = 1f)
        assertFalse(metrics.scrollable)
        assertTrue(metrics.compact)
        assertEquals(1, metrics.textMaxLines)
        assertEquals(80.dp, metrics.rowHeight)
        assertTrue(metrics.rowHeight >= V1MoreLayout.MIN_ROW_HEIGHT)
        assertTrue(metrics.rowHeight >= 48.dp)
    }

    @Test
    fun verySmallHeightFallsBackToAccessibleScrollingWithTallerCards() {
        val available = 360.dp
        val metrics = V1MoreLayout.metrics(availableHeight = available, cardCount = 10, fontScale = 1f)
        assertEquals(5, metrics.rows)
        assertTrue(metrics.scrollable)
        assertFalse(metrics.compact)
        assertEquals(2, metrics.textMaxLines)
        assertTrue(metrics.rowHeight > V1MoreLayout.COMPACT_BREAKPOINT)
        val used = metrics.rowHeight * metrics.rows + metrics.gap * (metrics.rows - 1)
        assertTrue("Fallback grid should overflow and scroll: used=$used available=$available", used > available)
    }

    @Test
    fun largeFontScalePrefersScrollingOverClippingText() {
        // 150% font scale: 138dp rows cannot hold scaled title/status text, so fall back to scroll.
        val metrics = V1MoreLayout.metrics(availableHeight = 722.dp, cardCount = 10, fontScale = 1.5f)
        assertTrue(metrics.scrollable)
        assertFalse(metrics.compact)
        assertEquals(2, metrics.textMaxLines)
        assertTrue(metrics.rowHeight >= V1MoreLayout.COMFORTABLE_ROW_HEIGHT * 1.5f)
        assertEquals(5, metrics.rows)
    }

    @Test
    fun largeFontOnTallScreenFitsWithoutClippingAndAllowsTwoLines() {
        val metrics = V1MoreLayout.metrics(availableHeight = 900.dp, cardCount = 10, fontScale = 1.15f)
        assertFalse(metrics.scrollable)
        assertFalse(metrics.compact)
        assertEquals(2, metrics.textMaxLines)
        assertTrue(metrics.rowHeight * 5 + metrics.gap * 4 <= 900.dp)
    }

    @Test
    fun tallScreensCapRowHeightInsteadOfStretchingCards() {
        val metrics = V1MoreLayout.metrics(availableHeight = 2000.dp, cardCount = 10, fontScale = 1f)
        assertFalse(metrics.scrollable)
        assertEquals(V1MoreLayout.MAX_ROW_HEIGHT, metrics.rowHeight)
        assertEquals(2, metrics.textMaxLines)
    }

    @Test
    fun oddCardCountRoundsRowsUpAndNeverDividesByZero() {
        assertEquals(0, V1MoreLayout.rowCount(0))
        assertEquals(1, V1MoreLayout.rowCount(1))
        assertEquals(5, V1MoreLayout.rowCount(9))
        assertEquals(5, V1MoreLayout.rowCount(10))
        val metrics = V1MoreLayout.metrics(availableHeight = 500.dp, cardCount = 3, fontScale = 1f)
        assertEquals(2, metrics.rows)
    }

    @Test
    fun rowHeightIsUniformAcrossAllRows() {
        val metrics = V1MoreLayout.metrics(availableHeight = 777.dp, cardCount = 10, fontScale = 1f)
        val rows = List(10) { card(V1MoreDestination.entries[it]) }.chunked(V1MoreLayout.COLUMNS)
        assertEquals(5, rows.size)
        assertTrue(rows.all { it.size == 2 })
        // All rows use metrics.rowHeight; total exactly fills the available grid area.
        assertEquals(777.dp, metrics.rowHeight * 5 + metrics.gap * 4)
    }

    @Test
    fun pinnedCardsMoveFirstAndStayStable() {
        val destinations = V1MoreDestination.entries.take(4)
        val cards =
            listOf(
                card(destinations[0]),
                card(destinations[1], pinned = true),
                card(destinations[2]),
                card(destinations[3], pinned = true),
            )
        val ordered = V1MoreLayout.orderCards(cards)
        assertEquals(listOf(destinations[1], destinations[3], destinations[0], destinations[2]), ordered.map { it.destination })
    }
}
