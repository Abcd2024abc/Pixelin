package com.pixelin.editor.ui.compose.common

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins popup placement: below the anchor, flipped when short on room, clamped in-window. */
class AnchorPopupPositionTest {

    private val window = IntSize(1000, 800)
    private val popup = IntSize(200, 100)

    private fun position(
        anchorBounds: IntRect,
        gapPx: Int = 0,
        centerHorizontally: Boolean = false,
        anchor: IntRect? = null,
    ): IntOffset = AnchorPopupPosition(anchor, gapPx, centerHorizontally).calculatePosition(
        anchorBounds = anchorBounds,
        windowSize = window,
        layoutDirection = LayoutDirection.Ltr,
        popupContentSize = popup,
    )

    @Test
    fun belowAnchorByDefault() {
        val offset = position(IntRect(10, 10, 110, 50))
        assertEquals(10, offset.x)
        assertEquals(50, offset.y)
    }

    @Test
    fun gapIsApplied() {
        val offset = position(IntRect(10, 10, 110, 50), gapPx = 6)
        assertEquals(56, offset.y)
    }

    @Test
    fun flipsAboveWhenNoRoomBelow() {
        val offset = position(IntRect(10, 760, 110, 790))
        assertTrue("应翻到上方，实际 y=${offset.y}", offset.y < 760)
        assertEquals(760 - 0 - 100, offset.y)
    }

    @Test
    fun clampsInsideWindowHorizontally() {
        val offset = position(IntRect(950, 10, 990, 40))
        assertEquals(1000 - 200, offset.x)
    }

    // No placement path may return a negative offset.
    @Test
    fun clampsInsideWindowVertically() {
        val offset = position(IntRect(10, 20, 110, 40))
        assertTrue(offset.y >= 0)
        val flipped = position(IntRect(10, 20, 110, 40), gapPx = 200)
        assertTrue("y 不能为负：${flipped.y}", flipped.y >= 0)
    }

    @Test
    fun centersHorizontallyOnAnchor() {
        val offset = position(IntRect(400, 10, 500, 40), centerHorizontally = true)
        assertEquals(350, offset.x)
    }

    @Test
    fun explicitAnchorOverridesParentBounds() {
        val offset = position(
            anchorBounds = IntRect(0, 0, 1000, 800),
            anchor = IntRect(600, 100, 700, 140),
        )
        assertEquals(600, offset.x)
        assertEquals(140, offset.y)
    }
}
