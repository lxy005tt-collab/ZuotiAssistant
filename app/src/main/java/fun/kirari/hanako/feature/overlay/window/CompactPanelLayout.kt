package `fun`.kirari.hanako.feature.overlay.window

import `fun`.kirari.hanako.core.data.FloatingWindowSettings
import kotlin.math.roundToInt

/** Pixel sizes shared by the native window and its Compose content. */
internal data class CompactPanelLayout(
    val width: Int,
    val columns: Int,
    val outerCellWidth: Int,
    val innerCellWidth: Int,
    val rowHeight: Int,
    val menuHeight: Int,
    val searchInset: Int,
    val maxSearchHeight: Int
) {
    fun searchHeight(contentHeight: Int) = contentHeight.coerceIn(0, maxSearchHeight)
}

internal fun compactPanelLayout(
    settings: FloatingWindowSettings,
    density: Float,
    fontScale: Float,
    headerHeight: Int,
    buttonDiameter: Int,
    headerSide: Int,
    availableWidth: Int,
    availableHeight: Int
): CompactPanelLayout {
    fun dp(value: Float) = (value * density).roundToInt()
    val count = BubbleMenuRegistry.shortcuts(settings).size
    // Leave room for the hint (or only the drag handle) between the native targets.
    val middle = if (BubbleMenuRegistry.showSearchField(settings)) {
        dp(40f + 38f * fontScale.coerceIn(1f, 2f) + 8f * count)
    } else dp(12f + 6f * count)
    val minWidth = headerSide * 2 + middle
    val maxWidth = minOf(dp(264f), availableWidth).coerceAtLeast(1)
    val pitch = maxOf(dp(52f), dp(30f * fontScale), headerHeight)
    val width = maxOf(minWidth, headerHeight + (count - 1).coerceAtLeast(0) * pitch)
        .coerceAtMost(maxWidth)

    // A square as wide as the header is high puts its centre exactly below the
    // native button. Wrap only if the screen or the user's font needs it.
    val between = width - 2 * headerHeight
    // Leave rounding slack between columns so e.g. 2.625x density doesn't add a row.
    val capacity = if (between < 0) 1 else 2 + between / dp(44f)
    val rows = (count + capacity - 1) / capacity
    val columns = if (rows == 0) 1 else (count + rows - 1) / rows
    val innerCell = if (columns <= 2) 0 else minOf(dp(48f), between / (columns - 2))
    val labelScale = minOf(fontScale, headerHeight / (density * 24f))
    val rowHeight = dp(maxOf(44f + (count - 1).coerceIn(0, 4), 26f + 16f * labelScale))
    val room = (availableHeight - headerHeight).coerceAtLeast(0)
    return CompactPanelLayout(
        width = width,
        columns = columns,
        outerCellWidth = minOf(headerHeight, width),
        innerCellWidth = innerCell,
        rowHeight = rowHeight,
        menuHeight = minOf(rowHeight * rows, dp(104f), room),
        searchInset = (headerHeight - buttonDiameter) / 2,
        maxSearchHeight = minOf(dp(160f), room)
    )
}
