package com.yugahashimoto.andcode.feature.workspace

/** Computes the terminal character grid `(columns, rows)` that fits in a viewport. */
internal fun terminalGridSize(
    widthPx: Int,
    heightPx: Int,
    horizontalPaddingPx: Float,
    cellWidthPx: Int,
    cellHeightPx: Int,
): Pair<Int, Int>? {
    if (cellWidthPx <= 0 || cellHeightPx <= 0) return null
    val columns = ((widthPx - horizontalPaddingPx) / cellWidthPx).toInt()
    val rows = heightPx / cellHeightPx
    return if (columns > 0 && rows > 0) columns to rows else null
}
