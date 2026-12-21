package com.movn.mcode.feature.shell

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class V1MoreLayoutTest {
    private fun card(destination: V1MoreDestination, pinned: Boolean = false) =
        V1MoreCardState(destination = destination, pinned = pinned)

    private fun assertDpEquals(expected: Dp, actual: Dp, tolerance: Float = 0.05f) {
        assertTrue(
            "Expected $expected but was $actual",
            abs(expected.value - actual.value) <= tolerance,
        )
    }

    @Test
    fun typicalPortraitPhoneFitsAllEightCardsWithoutScrolling() {
        // 411x914dp phone: usable height minus 24dp gesture nav bar, 24dp status bar,
        // 8dp header top padding, 48dp header, 12dp grid gap and 60dp search and 84dp bottom nav clearance.
        val gridAvailable =
            914.dp -
                24.dp -
                24.dp -
                V1MoreLayout.HEADER_TOP_PADDING -
                V1MoreLayout.HEADER_HEIGHT -
                V1MoreLayout.GRID_GAP -
                V1MoreLayout.BOTTOM_NAV_CLEARANCE - V1MoreLayout.SEARCH_CLEARANCE
        assertEquals(654.dp, gridAvailable)
        val metrics = V1MoreLayout.metrics(availableHeight = gridAvailable, cardCount = 8, fontScale = 1f)

        assertEquals(4, metrics.rows)
        assertFalse(metrics.scrollable)
        assertFalse(metrics.compact)
        assertEquals(1, metrics.textMaxLines)
        assertEquals(1, metrics.statusMaxLines)
        // Four compact rows stay well inside the available height instead of stretching to fill it.
        val used = metrics.rowHeight * 4 + metrics.gap * 3
        assertEquals(V1MoreLayout.COMFORTABLE_ROW_HEIGHT, metrics.rowHeight)
        assertEquals(420.dp, used)
        assertTrue("Grid should leave breathing room: used=$used available=$gridAvailable", used < gridAvailable)
        assertTrue("Row height should stay comfortably above the 48dp touch target", metrics.rowHeight >= 48.dp)
        assertTrue(metrics.rowHeight >= V1MoreLayout.COMFORTABLE_ROW_HEIGHT)
        assertTrue(metrics.rowHeight <= V1MoreLayout.MAX_ROW_HEIGHT)
        assertEquals(V1MoreLayout.ICON_TILE_SIZE, metrics.iconTileSize)
        assertEquals(28.dp, metrics.iconTileSize)
        assertEquals(V1MoreLayout.ICON_SIZE, metrics.iconSize)
        assertEquals(V1MoreLayout.CARD_PADDING_HORIZONTAL, metrics.cardPaddingHorizontal)
        // The card comfortably holds padding, icon tile, gap and one title/status line.
        val contentWithStatus =
            metrics.cardPaddingVertical * 2 +
                metrics.iconTitleGap +
                V1MoreLayout.TITLE_LINE_HEIGHT +
                maxOf(metrics.iconTileSize, V1MoreLayout.STATUS_LINE_HEIGHT)
        assertEquals(96.dp, contentWithStatus)
        assertTrue("Expected $contentWithStatus <= ${metrics.rowHeight}", metrics.rowHeight >= contentWithStatus)
        assertEquals(8, V1MoreDestination.entries.size)
        assertEquals(4, V1MoreLayout.rowCount(V1MoreDestination.entries.size))
    }

    @Test
    fun portraitPhoneWithThreeButtonNavigationStillFitsAllEightCards() {
        // 411x914dp phone with a 48dp three-button navigation bar leaves ~630dp for the grid.
        val available = 630.dp
        val metrics = V1MoreLayout.metrics(availableHeight = available, cardCount = 8, fontScale = 1f)
        assertEquals(4, metrics.rows)
        assertFalse(metrics.scrollable)
        assertFalse(metrics.compact)
        assertEquals(1, metrics.textMaxLines)
        assertTrue(metrics.rowHeight >= V1MoreLayout.COMFORTABLE_ROW_HEIGHT)
        assertTrue(metrics.rowHeight * 4 + metrics.gap * 3 <= available + 0.05.dp)
    }

    @Test
    fun mediumPhoneUsesCompactCardsThatStillFitTitleAndStatus() {
        // A shorter portrait phone leaves ~400dp for the grid: dense cards (24dp tile, 10dp
        // vertical padding, 12dp icon/title gap) keep all 8 destinations visible without scrolling.
        val available = 400.dp
        val metrics = V1MoreLayout.metrics(availableHeight = available, cardCount = 8, fontScale = 1f)
        assertEquals(4, metrics.rows)
        assertFalse(metrics.scrollable)
        assertTrue(metrics.compact)
        assertEquals(1, metrics.textMaxLines)
        assertEquals(1, metrics.statusMaxLines)
        assertTrue(metrics.rowHeight >= V1MoreLayout.COMPACT_ROW_HEIGHT)
        assertTrue(metrics.rowHeight < V1MoreLayout.COMPACT_BREAKPOINT)
        assertEquals(24.dp, metrics.iconTileSize)
        assertEquals(10.dp, metrics.cardPaddingVertical)
        assertEquals(12.dp, metrics.iconTitleGap)
        val contentWithStatus =
            metrics.cardPaddingVertical * 2 +
                metrics.iconTitleGap +
                V1MoreLayout.TITLE_LINE_HEIGHT +
                maxOf(metrics.iconTileSize, V1MoreLayout.STATUS_LINE_HEIGHT)
        assertEquals(80.dp, contentWithStatus)
        assertTrue(metrics.rowHeight >= contentWithStatus)
        assertTrue(metrics.rowHeight >= 48.dp)
        assertDpEquals(available, metrics.rowHeight * 4 + metrics.gap * 3)
    }

    @Test
    fun shortScreenFallsBackToAccessibleScrollingWithTallerCards() {
        // A very short device cannot fit four readable rows even at compact height.
        val available = 340.dp
        val metrics = V1MoreLayout.metrics(availableHeight = available, cardCount = 8, fontScale = 1f)
        assertEquals(4, metrics.rows)
        assertTrue(metrics.scrollable)
        assertFalse(metrics.compact)
        assertEquals(2, metrics.textMaxLines)
        assertEquals(2, metrics.statusMaxLines)
        assertEquals(V1MoreLayout.accessibleRowHeight(1f), metrics.rowHeight)
        assertTrue(metrics.rowHeight >= V1MoreLayout.TWO_LINE_MIN_HEIGHT)
        assertTrue(metrics.rowHeight >= V1MoreLayout.COMFORTABLE_ROW_HEIGHT)
        assertTrue(metrics.rowHeight >= 48.dp)
        // Fallback cards fit a two-line title and two-line status without clipping.
        val content =
            metrics.cardPaddingVertical * 2 +
                metrics.iconTitleGap +
                V1MoreLayout.TITLE_LINE_HEIGHT * 2 +
                maxOf(metrics.iconTileSize, V1MoreLayout.STATUS_LINE_HEIGHT * 2)
        assertEquals(130.dp, content)
        assertTrue(metrics.rowHeight >= content)
        val used = metrics.rowHeight * metrics.rows + metrics.gap * (metrics.rows - 1)
        assertTrue("Fallback grid should overflow and scroll: used=$used available=$available", used > available)
    }

    @Test
    fun largeFontScalePrefersScrollingOverClippingText() {
        // 150% effective text scale: four rows would not fit scaled title/status lines in a typical
        // phone grid, so fall back to taller scrollable cards instead of clipping or shrinking text.
        val available = 662.dp
        val scale = 1.5f
        val metrics = V1MoreLayout.metrics(availableHeight = available, cardCount = 8, fontScale = scale)
        assertEquals(4, metrics.rows)
        assertTrue(metrics.scrollable)
        assertFalse(metrics.compact)
        assertEquals(2, metrics.textMaxLines)
        assertEquals(2, metrics.statusMaxLines)
        assertEquals(V1MoreLayout.accessibleRowHeight(scale), metrics.rowHeight)
        assertTrue(metrics.rowHeight >= V1MoreLayout.COMFORTABLE_ROW_HEIGHT * scale)
        val content =
            metrics.cardPaddingVertical * 2 +
                metrics.iconTitleGap +
                V1MoreLayout.TITLE_LINE_HEIGHT * 2 * scale +
                maxOf(metrics.iconTileSize, V1MoreLayout.STATUS_LINE_HEIGHT * 2 * scale)
        assertTrue(metrics.rowHeight >= content)
        assertTrue(metrics.rowHeight * metrics.rows + metrics.gap * (metrics.rows - 1) > available)
    }

    @Test
    fun largeFontOnTallScreenFitsWithoutClipping() {
        val available = 900.dp
        val scale = 1.15f
        val metrics = V1MoreLayout.metrics(availableHeight = available, cardCount = 8, fontScale = scale)
        assertEquals(4, metrics.rows)
        assertFalse(metrics.scrollable)
        assertFalse(metrics.compact)
        assertEquals(1, metrics.textMaxLines)
        assertEquals(1, metrics.statusMaxLines)
        assertDpEquals(V1MoreLayout.comfortableRowHeight(scale), metrics.rowHeight)
        assertTrue(metrics.rowHeight * 4 + metrics.gap * 3 <= available)
        val content =
            metrics.cardPaddingVertical * 2 +
                metrics.iconTitleGap +
                V1MoreLayout.TITLE_LINE_HEIGHT * scale +
                maxOf(metrics.iconTileSize, V1MoreLayout.STATUS_LINE_HEIGHT * scale)
        assertTrue("Expected $content <= ${metrics.rowHeight}", metrics.rowHeight >= content)
    }

    @Test
    fun tallScreensCapRowHeightInsteadOfStretchingCards() {
        val metrics = V1MoreLayout.metrics(availableHeight = 2000.dp, cardCount = 8, fontScale = 1f)
        assertFalse(metrics.scrollable)
        assertFalse(metrics.compact)
        assertEquals(V1MoreLayout.MAX_ROW_HEIGHT, metrics.rowHeight)
        assertEquals(96.dp, metrics.rowHeight)
        assertEquals(1, metrics.textMaxLines)
        assertEquals(1, metrics.statusMaxLines)
    }

    @Test
    fun cardGeometryConstantsMatchContentDrivenDesign() {
        assertEquals(96.dp, V1MoreLayout.COMFORTABLE_ROW_HEIGHT)
        assertEquals(80.dp, V1MoreLayout.COMPACT_ROW_HEIGHT)
        assertEquals(V1MoreLayout.COMPACT_ROW_HEIGHT, V1MoreLayout.MIN_ROW_HEIGHT)
        assertEquals(V1MoreLayout.COMFORTABLE_ROW_HEIGHT, V1MoreLayout.COMPACT_BREAKPOINT)
        assertEquals(120.dp, V1MoreLayout.TWO_LINE_MIN_HEIGHT)
        assertEquals(96.dp, V1MoreLayout.MAX_ROW_HEIGHT)
        assertEquals(130.dp, V1MoreLayout.accessibleRowHeight(1f))
        assertTrue("Icon tile should stay in the 24-28dp range", V1MoreLayout.ICON_TILE_SIZE_COMPACT >= 24.dp)
        assertTrue(V1MoreLayout.ICON_TILE_SIZE in 24.dp..28.dp)
        assertTrue("Card padding should stay in the 14-16dp range", V1MoreLayout.CARD_PADDING_VERTICAL in 14.dp..16.dp)
        assertTrue(V1MoreLayout.CARD_PADDING_HORIZONTAL in 14.dp..16.dp)
        assertEquals(84.dp, V1MoreLayout.BOTTOM_NAV_CLEARANCE)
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
        val metrics = V1MoreLayout.metrics(availableHeight = 550.dp, cardCount = 8, fontScale = 1f)
        val rows = List(8) { card(V1MoreDestination.entries[it]) }.chunked(V1MoreLayout.COLUMNS)
        assertEquals(4, rows.size)
        assertTrue(rows.all { it.size == 2 })
        assertEquals(4, metrics.rows)
        assertFalse(metrics.scrollable)
        // All rows use the same content-driven compact height; the grid no longer stretches to fill.
        assertEquals(V1MoreLayout.COMFORTABLE_ROW_HEIGHT, metrics.rowHeight)
        assertTrue(metrics.rowHeight * 4 + metrics.gap * 3 < 550.dp)
        assertEquals(metrics.rowHeight, V1MoreLayout.MAX_ROW_HEIGHT)
    }

    @Test
    fun legacyPinsRetainOnlyAvailableDestinations() {
        val stored = setOf("SETTINGS", "GIT", "ENVIRONMENT", "unknown", "FILES")
        val pins = V1MoreDestination.restorePins(stored)
        assertEquals(setOf(V1MoreDestination.FILES, V1MoreDestination.GIT), pins)
        assertEquals(pins, V1MoreDestination.restorePins(pins.map { it.name }.toSet()))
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
