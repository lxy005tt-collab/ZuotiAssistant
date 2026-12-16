package `fun`.kirari.hanako.feature.overlay.window

import `fun`.kirari.hanako.core.data.FloatingWindowSettings
import `fun`.kirari.hanako.feature.overlay.state.BubbleMenuItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedWindowLayoutTest {
    private val screen = CardBounds(8, 32, 352, 768)

    @Test
    fun compactMenu_shrinksForEachHiddenShortcutAndLinesUpWithNativeControls() {
        // 1080 px screen at 3x, with an odd 87 px painted diameter.
        val settings = FloatingWindowSettings(sizePercent = 73)
        val shortcuts = BubbleMenuRegistry.shortcuts(settings)
        val layouts = (0..shortcuts.size).map { hidden ->
            val tools = shortcuts.take(hidden).map { it.item.key }.toSet()
            compactPanelLayout(settings.copy(hiddenTools = tools), 3f, 1f,
                headerHeight = 131, buttonDiameter = 87, headerSide = 130,
                availableWidth = 1032, availableHeight = 980)
        }
        for ((more, fewer) in layouts.zipWithNext()) {
            assertTrue(fewer.width < more.width)
            assertTrue(fewer.menuHeight <= more.menuHeight)
            assertEquals(131, more.outerCellWidth)
            assertEquals(22, more.searchInset)
            assertTrue(more.width <= 264 * 3)
            assertTrue(more.menuHeight <= 48 * 3)
        }
        val last = layouts.last()
        assertEquals(0, last.menuHeight)
        assertTrue(last.width - 2 * 130 >= 72 * 3)
        assertEquals(0, last.searchHeight(0))
        assertEquals(144, last.searchHeight(144))
        assertEquals(160 * 3, last.searchHeight(5000))
    }

    @Test
    fun compactMenu_keepsOuterAxesEvenWithLargeTextAndFractionalPixelRounding() {
        val full = compactPanelLayout(FloatingWindowSettings(sizePercent = 100), 2.625f, 1f,
            headerHeight = 158, buttonDiameter = 104, headerSide = 153,
            availableWidth = 900, availableHeight = 1200)
        // Two 158 px outer cells and three 126 px targets would exceed the cap by one pixel.
        assertEquals(5, full.columns)
        assertEquals(158, full.outerCellWidth)
        assertTrue(full.outerCellWidth * 2 + full.innerCellWidth * 3 <= full.width)
        val largeText = compactPanelLayout(FloatingWindowSettings(sizePercent = 60), 3f, 2f,
            headerHeight = 108, buttonDiameter = 72, headerSide = 109,
            availableWidth = 1032, availableHeight = 680)
        assertEquals(108, largeText.outerCellWidth)
        assertTrue(largeText.menuHeight <= 104 * 3)
    }

    @Test
    fun compactMenu_wrapsWithinTightBoundsAndReleasesHiddenSearchSpace() {
        val settings = FloatingWindowSettings(sizePercent = 100)
        val hidden = BubbleMenuRegistry.shortcuts(settings).drop(1).map { it.item.key }.toSet()
        fun layout(hiddenTools: Set<String>, width: Int, height: Int) =
            compactPanelLayout(settings.copy(hiddenTools = hiddenTools), 1f, 1.4f,
                headerHeight = 60, buttonDiameter = 40, headerSide = 58,
                availableWidth = width, availableHeight = height)
        val one = layout(hidden, 360, 400)
        val noSearch = layout(hidden + BubbleMenuItem.SearchBank.key, 360, 400)
        assertTrue(noSearch.width < one.width)
        val allHidden = BubbleMenuRegistry.entries.map { it.item.key }.toSet()
        assertTrue(!BubbleMenuRegistry.hasVisibleTools(settings.copy(hiddenTools = allHidden)))
        assertTrue(BubbleMenuRegistry.hasVisibleTools(settings.copy(hiddenTools = allHidden - BubbleMenuItem.SearchBank.key)))
        val narrow = layout(emptySet(), 180, 126)
        assertTrue(narrow.columns < 5)
        assertTrue(narrow.outerCellWidth * 2 + (narrow.columns - 2) * narrow.innerCellWidth <= narrow.width)
        assertTrue(narrow.width <= 180)
        assertTrue(narrow.menuHeight <= 66)
        assertEquals(66, narrow.searchHeight(500))
    }

    @Test
    fun repeatedBottomEdgeGrowthAndKeyboardDismissal_neverRestoreAnObsoleteAnchor() {
        var anchor = CardBounds(260, 700, 347, 745)
        for (height in listOf(80, 315, 100, 400, 45, 315, 45)) {
            val next = placeUnifiedWindow(screen, anchor, if (height == 45) 87 else 210, height)
            assertTrue(next.top <= anchor.top)
            assertTrue(next.left <= anchor.left)
            anchor = next // same anchor adoption as the window controller
        }
        val aboveKeyboard = placeUnifiedWindow(CardBounds(8, 32, 352, 420), anchor, 210, 250)
        val keyboardGone = placeUnifiedWindow(screen, aboveKeyboard, 210, 250)
        assertEquals(aboveKeyboard, keyboardGone)
    }

    @Test
    fun opening_movesTheRightEdgeWhileKeepingTheLeftControlAnchored() {
        val anchor = CardBounds(24, 200, 111, 245)
        val expanded = placeUnifiedWindow(screen, anchor, 210, 160)
        assertEquals(anchor.left, expanded.left)
        assertEquals(anchor.top, expanded.top)
        assertTrue(expanded.right > anchor.right)
    }

    @Test
    fun collapsingNearBottomRight_staysAtTheVisibleControlsInsteadOfTheOldAnchor() {
        val anchor = CardBounds(260, 700, 347, 745)
        val expanded = placeUnifiedWindow(screen, anchor, 210, 315)
        val collapsed = placeUnifiedWindow(screen, expanded, anchor.width, anchor.height)
        val middle = interpolateWindowBounds(expanded, collapsed, .5f)
        assertEquals(expanded.left, middle.left)
        assertEquals(expanded.top, middle.top)
        assertTrue(middle.width < expanded.width && middle.width > anchor.width)
        assertTrue(middle.height < expanded.height && middle.height > anchor.height)
        assertEquals(collapsed, interpolateWindowBounds(expanded, collapsed, 1f))
        val host = motionWindowBounds(expanded, collapsed)
        for (step in 0..20) {
            val frame = interpolateWindowBounds(expanded, collapsed, step / 20f)
            assertTrue(frame.left >= host.left && frame.right <= host.right)
            assertTrue(frame.top >= host.top && frame.bottom <= host.bottom)
        }
    }

    @Test
    fun growingCard_preservesItsTopUntilItNeedsBottomClearance() {
        val anchor = CardBounds(120, 200, 236, 260)
        val small = placeUnifiedWindow(screen, anchor, 280, 100)
        val large = placeUnifiedWindow(screen, anchor, 280, 420)
        assertEquals(small.left, large.left)
        assertEquals(small.top, large.top)
        val lowAnchor = CardBounds(120, 650, 236, 710)
        val moved = placeUnifiedWindow(screen, lowAnchor, 280, 420)
        assertEquals(screen.bottom, moved.bottom)
        assertEquals(420, moved.height)
    }

    @Test
    fun collapsingAfterEdgeGrowth_keepsTheVisibleControlPosition() {
        val anchor = CardBounds(236, 680, 352, 740)
        val expanded = placeUnifiedWindow(screen, anchor, 280, 420)
        assertTrue(expanded.top < anchor.top)
        assertTrue(expanded.left < anchor.left)
        val collapsed = placeUnifiedWindow(screen, expanded, anchor.width, anchor.height)
        assertEquals(expanded.left, collapsed.left)
        assertEquals(expanded.top, collapsed.top)
        assertEquals(anchor.width, collapsed.width)
        assertEquals(anchor.height, collapsed.height)
    }

    @Test
    fun keyboardAndRotation_keepTheWholeWindowInsideTheSafeArea() {
        for (area in listOf(screen, CardBounds(8, 32, 352, 420), CardBounds(8, 24, 792, 340), CardBounds(8, 24, 228, 180))) {
            for (x in listOf(area.left, area.right - 116)) {
                for (y in listOf(area.top, area.bottom - 60)) {
                    val anchor = CardBounds(x, y, x + 116, y + 60)
                    val placed = placeUnifiedWindow(area, anchor, 280, 420)
                    assertTrue(placed.left >= area.left && placed.right <= area.right)
                    assertTrue(placed.top >= area.top && placed.bottom <= area.bottom)
                    assertTrue(placed.height > 0 && placed.width > 0)
                }
            }
        }
    }
}
