package com.pixelin.editor.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Half-open rectangle math: edges are exclusive, so touching rects never overlap. */
class IntRectTest {

    @Test
    fun widthAndHeightAreHalfOpen() {
        val r = IntRect(2, 3, 7, 9)
        assertEquals(5, r.width)
        assertEquals(6, r.height)
        assertFalse(r.isEmpty)
    }

    @Test
    fun zeroOrReversedIsEmpty() {
        assertTrue(IntRect(0, 0, 0, 10).isEmpty)
        assertTrue(IntRect(0, 0, 10, 0).isEmpty)
        assertTrue(IntRect(5, 0, 3, 10).isEmpty)
        assertTrue(IntRect.EMPTY.isEmpty)
    }

    @Test
    fun clampToCanvas() {
        val r = IntRect(-5, -5, 200, 300).clampTo(100, 100)
        assertEquals(IntRect(0, 0, 100, 100), r)
        assertTrue(IntRect(-9, -9, -1, -1).clampTo(10, 10).isEmpty)
    }

    @Test
    fun unionSkipsEmptySide() {
        val a = IntRect(0, 0, 4, 4)
        val b = IntRect(2, 2, 8, 8)
        assertEquals(IntRect(0, 0, 8, 8), a.union(b))
        assertEquals(a, a.union(IntRect.EMPTY))
        assertEquals(b, IntRect.EMPTY.union(b))
    }

    // Adjacent edges share no pixel, so touching rectangles do not intersect.
    @Test
    fun intersectsNeedsSharedPixel() {
        val a = IntRect(0, 0, 4, 4)
        assertTrue(a.intersects(IntRect(3, 3, 6, 6)))
        assertFalse(a.intersects(IntRect(4, 0, 8, 4)))
        assertFalse(a.intersects(IntRect.EMPTY))
    }

    @Test
    fun aroundIsCentered() {
        assertEquals(IntRect(9, 9, 12, 12), IntRect.around(10, 10, 1))
        assertEquals(IntRect(10, 10, 11, 11), IntRect.around(10, 10, 0))
    }
}
