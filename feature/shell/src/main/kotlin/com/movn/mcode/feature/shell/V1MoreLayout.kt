package com.movn.mcode.feature.shell

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Result of fitting the More tab cards into the height left over by the header, the bottom
 * navigation capsule and the system insets.
 *
 * [rowHeight] is identical for every row so all cards stay uniform; [textMaxLines] controls how many
 * lines titles and status labels may wrap without ever clipping inside a fixed-height card.
 */
internal data class V1MoreGridMetrics(
    val rows: Int,
    val rowHeight: Dp,
    val gap: Dp,
    val scrollable: Boolean,
    val compact: Boolean,
    val textMaxLines: Int,
)

/**
 * Pure layout rules for the More tab. The target is all 10 destinations visible at once in a
 * 2-column x 5-row grid on a normal portrait phone, with an accessible scroll fallback when the
 * available height (small screens, large display size or large font scale) cannot fit 5 rows.
 */
internal object V1MoreLayout {
    const val COLUMNS = 2
    val GRID_GAP: Dp = 8.dp
    val HORIZONTAL_PADDING: Dp = 16.dp
    val HEADER_HEIGHT: Dp = 48.dp
    val HEADER_TOP_PADDING: Dp = 4.dp

    /** Bottom navigation capsule sits 74dp above the content bottom (64dp + 10dp margin); keep 10dp gap. */
    val BOTTOM_NAV_CLEARANCE: Dp = 84.dp

    /** Compact cards still fit icon + title + one status line without shrinking typography. */
    val MIN_ROW_HEIGHT: Dp = 80.dp
    val COMPACT_BREAKPOINT: Dp = 104.dp
    val COMFORTABLE_ROW_HEIGHT: Dp = 112.dp

    /** At or above this height a card can hold two title lines and two status lines without clipping. */
    val TWO_LINE_MIN_HEIGHT: Dp = 140.dp
    val MAX_ROW_HEIGHT: Dp = 168.dp

    fun rowCount(cardCount: Int, columns: Int = COLUMNS): Int {
        if (cardCount <= 0) return 0
        return (cardCount + columns - 1) / columns
    }

    fun metrics(
        availableHeight: Dp,
        cardCount: Int = 10,
        fontScale: Float = 1f,
        gap: Dp = GRID_GAP,
        minRowHeight: Dp = MIN_ROW_HEIGHT,
        compactBreakpoint: Dp = COMPACT_BREAKPOINT,
        comfortableRowHeight: Dp = COMFORTABLE_ROW_HEIGHT,
        twoLineMinHeight: Dp = TWO_LINE_MIN_HEIGHT,
        maxRowHeight: Dp = MAX_ROW_HEIGHT,
    ): V1MoreGridMetrics {
        val rows = rowCount(cardCount).coerceAtLeast(1)
        val scale = fontScale.coerceAtLeast(1f)
        val totalGap = gap * (rows - 1).toFloat()
        val raw = (availableHeight - totalGap) / rows.toFloat()
        // At default font scale compact cards start at minRowHeight; when the user enlarges text the
        // layout needs the comfortable card height scaled by the font scale so nothing gets clipped.
        val fitsMin = if (scale <= 1f) minRowHeight else comfortableRowHeight * scale
        return if (raw >= fitsMin) {
            val height = raw.coerceAtMost(maxRowHeight * scale)
            val compact = scale <= 1f && height < compactBreakpoint
            val textMaxLines = if (compact) 1 else if (height >= twoLineMinHeight * scale) 2 else 1
            V1MoreGridMetrics(
                rows = rows,
                rowHeight = height,
                gap = gap,
                scrollable = false,
                compact = compact,
                textMaxLines = textMaxLines,
            )
        } else {
            // Accessibility fallback: same uniform two-column grid, tall enough for two-line title
            // and status at the current font scale, scrolling vertically instead of clipping text.
            val height = comfortableRowHeight * scale * 1.25f
            V1MoreGridMetrics(
                rows = rows,
                rowHeight = height,
                gap = gap,
                scrollable = true,
                compact = false,
                textMaxLines = 2,
            )
        }
    }

    /** Pinned cards first (stable within each group), matching the existing More behaviour. */
    fun orderCards(cards: List<V1MoreCardState>): List<V1MoreCardState> =
        cards.withIndex()
            .sortedWith(compareByDescending<IndexedValue<V1MoreCardState>> { it.value.pinned }.thenBy { it.index })
            .map { it.value }
}
