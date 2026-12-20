package com.movn.mcode.feature.shell

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Result of fitting the More tab cards into the height left over by the header, the bottom
 * navigation capsule and the system insets.
 *
 * Cards are uniform and content-driven: the icon tile, title and optional one-line status are
 * grouped at the top-left with compact spacing instead of being pushed apart by weighted spacers.
 * [rowHeight] is shared by every row; [textMaxLines] and [statusMaxLines] only grow when the card
 * is tall enough (or the grid falls back to scrolling) so text is never clipped inside a card.
 */
internal data class V1MoreGridMetrics(
    val rows: Int,
    val rowHeight: Dp,
    val gap: Dp,
    val scrollable: Boolean,
    val compact: Boolean,
    val textMaxLines: Int,
    val statusMaxLines: Int = 1,
    val iconTileSize: Dp = V1MoreLayout.ICON_TILE_SIZE,
    val iconSize: Dp = V1MoreLayout.ICON_SIZE,
    val cardPaddingHorizontal: Dp = V1MoreLayout.CARD_PADDING_HORIZONTAL,
    val cardPaddingVertical: Dp = V1MoreLayout.CARD_PADDING_VERTICAL,
    val iconTitleGap: Dp = V1MoreLayout.ICON_TITLE_GAP,
    val statusGap: Dp = V1MoreLayout.STATUS_GAP,
)

/**
 * Pure layout rules for the More tab. The target is all 8 destinations visible at once in a
 * 2-column x 4-row grid on a normal portrait phone, with an accessible scroll fallback when the
 * available height (small screens, large display size or large font scale) cannot fit 4 rows.
 */
internal object V1MoreLayout {
    const val COLUMNS = 2
    val GRID_GAP: Dp = 12.dp
    val HORIZONTAL_PADDING: Dp = 16.dp
    val HEADER_HEIGHT: Dp = 48.dp
    val HEADER_TOP_PADDING: Dp = 8.dp

    /** Bottom navigation capsule sits 74dp above the content bottom (64dp + 10dp margin); keep 10dp gap. */
    val BOTTOM_NAV_CLEARANCE: Dp = 84.dp

    // Card geometry at 1.0 text scale. Paddings and the icon tile are fixed dp; line heights grow
    // with the effective font scale (system font scale multiplied by the in-app UI font size).
    val CARD_PADDING_HORIZONTAL: Dp = 16.dp
    val CARD_PADDING_VERTICAL: Dp = 16.dp
    val CARD_PADDING_VERTICAL_COMPACT: Dp = 12.dp
    val ICON_TILE_SIZE: Dp = 28.dp
    val ICON_TILE_SIZE_COMPACT: Dp = 24.dp
    val ICON_SIZE: Dp = 26.dp
    val ICON_SIZE_COMPACT: Dp = 24.dp
    val SEARCH_CLEARANCE: Dp = 60.dp
    val ICON_TITLE_GAP: Dp = 12.dp
    val ICON_TITLE_GAP_COMPACT: Dp = 6.dp
    val STATUS_GAP: Dp = 2.dp
    val STATUS_GAP_COMPACT: Dp = 0.dp
    val PIN_BADGE_SIZE: Dp = 26.dp
    val PIN_ICON_SIZE: Dp = 14.dp

    // Default line heights for title3 (17sp/24sp) and footnote (13sp/18sp) at 16dp UI font size.
    val TITLE_LINE_HEIGHT: Dp = 24.dp
    val STATUS_LINE_HEIGHT: Dp = 18.dp

    /** Natural card height for icon tile + one-line title + one-line status at default scale: 116dp. */
    val COMFORTABLE_ROW_HEIGHT: Dp =
        CARD_PADDING_VERTICAL * 2 +
            ICON_TILE_SIZE +
            ICON_TITLE_GAP +
            TITLE_LINE_HEIGHT +
            STATUS_GAP +
            STATUS_LINE_HEIGHT

    /** Dense but complete default-scale card (24dp tile, 12dp padding, 6dp gap): 96dp. */
    val COMPACT_ROW_HEIGHT: Dp =
        CARD_PADDING_VERTICAL_COMPACT * 2 +
            ICON_TILE_SIZE_COMPACT +
            ICON_TITLE_GAP_COMPACT +
            TITLE_LINE_HEIGHT +
            STATUS_GAP_COMPACT +
            STATUS_LINE_HEIGHT

    /** Compact cards still fit the tile, title and one status line; below this the grid scrolls. */
    val MIN_ROW_HEIGHT: Dp = COMPACT_ROW_HEIGHT

    /** At or above this height a card uses the comfortable (28dp tile) layout. */
    val COMPACT_BREAKPOINT: Dp = COMFORTABLE_ROW_HEIGHT

    /** Card height that fits a two-line title plus one status line at 1.0 scale: 140dp. */
    val TWO_LINE_MIN_HEIGHT: Dp =
        CARD_PADDING_VERTICAL * 2 +
            ICON_TILE_SIZE +
            ICON_TITLE_GAP +
            TITLE_LINE_HEIGHT * 2 +
            STATUS_GAP +
            STATUS_LINE_HEIGHT

    /** Tall screens stop stretching cards past the two-line content height instead of adding blank space. */
    val MAX_ROW_HEIGHT: Dp = TWO_LINE_MIN_HEIGHT

    fun rowCount(cardCount: Int, columns: Int = COLUMNS): Int {
        if (cardCount <= 0) return 0
        return (cardCount + columns - 1) / columns
    }

    /** Height of a comfortable card (28dp tile) for the given effective text scale. */
    fun comfortableRowHeight(fontScale: Float = 1f): Dp {
        val scale = fontScale.coerceAtLeast(1f)
        return CARD_PADDING_VERTICAL * 2 +
            ICON_TILE_SIZE +
            ICON_TITLE_GAP +
            STATUS_GAP +
            (TITLE_LINE_HEIGHT + STATUS_LINE_HEIGHT) * scale
    }

    /** Height of a compact card (24dp tile) for the given effective text scale. */
    fun compactRowHeight(fontScale: Float = 1f): Dp {
        val scale = fontScale.coerceAtLeast(1f)
        return CARD_PADDING_VERTICAL_COMPACT * 2 +
            ICON_TILE_SIZE_COMPACT +
            ICON_TITLE_GAP_COMPACT +
            STATUS_GAP_COMPACT +
            (TITLE_LINE_HEIGHT + STATUS_LINE_HEIGHT) * scale
    }

    /** Height that fits a two-line title and one status line at the given text scale. */
    fun twoLineRowHeight(fontScale: Float = 1f): Dp {
        val scale = fontScale.coerceAtLeast(1f)
        return CARD_PADDING_VERTICAL * 2 +
            ICON_TILE_SIZE +
            ICON_TITLE_GAP +
            STATUS_GAP +
            (TITLE_LINE_HEIGHT * 2 + STATUS_LINE_HEIGHT) * scale
    }

    /** Accessible scroll-fallback height: two title lines and two status lines at the current scale. */
    fun accessibleRowHeight(fontScale: Float = 1f): Dp {
        val scale = fontScale.coerceAtLeast(1f)
        return CARD_PADDING_VERTICAL * 2 +
            ICON_TILE_SIZE +
            ICON_TITLE_GAP +
            STATUS_GAP +
            (TITLE_LINE_HEIGHT * 2 + STATUS_LINE_HEIGHT * 2) * scale
    }

    fun metrics(
        availableHeight: Dp,
        cardCount: Int = V1MoreDestination.entries.size,
        fontScale: Float = 1f,
        gap: Dp = GRID_GAP,
    ): V1MoreGridMetrics {
        val rows = rowCount(cardCount).coerceAtLeast(1)
        val scale = fontScale.coerceAtLeast(1f)
        val totalGap = gap * (rows - 1).toFloat()
        val rawRowHeight = (availableHeight - totalGap) / rows.toFloat()
        val comfortable = comfortableRowHeight(scale)
        val compact = compactRowHeight(scale)
        val twoLine = twoLineRowHeight(scale)
        return when {
            scale <= 1.25f && rawRowHeight >= comfortable -> {
                // Content-driven cap: a taller screen leaves breathing room around the centered grid
                // instead of stretching cards past the height their content can use.
                val height = rawRowHeight.coerceAtMost(twoLine)
                V1MoreGridMetrics(
                    rows = rows,
                    rowHeight = height,
                    gap = gap,
                    scrollable = false,
                    compact = false,
                    textMaxLines = if (height >= twoLine) 2 else 1,
                    statusMaxLines = 1,
                )
            }
            scale <= 1.001f && rawRowHeight >= compact -> {
                V1MoreGridMetrics(
                    rows = rows,
                    rowHeight = rawRowHeight,
                    gap = gap,
                    scrollable = false,
                    compact = true,
                    textMaxLines = 1,
                    statusMaxLines = 1,
                    iconTileSize = ICON_TILE_SIZE_COMPACT,
                    iconSize = ICON_SIZE_COMPACT,
                    cardPaddingHorizontal = CARD_PADDING_HORIZONTAL,
                    cardPaddingVertical = CARD_PADDING_VERTICAL_COMPACT,
                    iconTitleGap = ICON_TITLE_GAP_COMPACT,
                    statusGap = STATUS_GAP_COMPACT,
                )
            }
            else -> {
                // Accessibility fallback: same uniform two-column grid, tall enough for two-line
                // titles and status at the current font scale, scrolling vertically instead of
                // clipping text or shrinking typography/touch targets.
                V1MoreGridMetrics(
                    rows = rows,
                    rowHeight = accessibleRowHeight(scale),
                    gap = gap,
                    scrollable = true,
                    compact = false,
                    textMaxLines = 2,
                    statusMaxLines = 2,
                )
            }
        }
    }

    /** Pinned cards first (stable within each group), matching the existing More behaviour. */
    fun orderCards(cards: List<V1MoreCardState>): List<V1MoreCardState> =
        cards.withIndex()
            .sortedWith(compareByDescending<IndexedValue<V1MoreCardState>> { it.value.pinned }.thenBy { it.index })
            .map { it.value }
}
