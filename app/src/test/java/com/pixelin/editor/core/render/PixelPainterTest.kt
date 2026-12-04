package com.pixelin.editor.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards brush masks, edge clipping and blend behavior of the raster primitives. */
class PixelPainterTest {

    private val opaqueBlack = 0xFF000000.toInt()

    private fun canvas(w: Int, h: Int) = IntArray(w * h)

    @Test
    fun stampSinglePixelSetsExactCell() {
        val px = canvas(4, 4)
        PixelPainter.stamp(px, 4, 4, 1, 2, 1, opaqueBlack)
        assertEquals(opaqueBlack, px[2 * 4 + 1])
        assertEquals(0, px[2 * 4 + 0])
        assertEquals(1, px.count { it != 0 })
    }

    @Test
    fun roundBrushOfSizeOneStillDraws() {
        val px = canvas(3, 3)
        PixelPainter.stamp(px, 3, 3, 1, 1, 1, opaqueBlack, round = true)
        assertEquals(opaqueBlack, px[4])
    }

    // A round brush is a non-rectangular cross mask, so diagonal cells stay clear.
    @Test
    fun roundThreePixelBrushIsCrossNotSquare() {
        val px = canvas(5, 5)
        PixelPainter.stamp(px, 5, 5, 2, 2, 3, opaqueBlack, round = true)
        assertEquals(5, px.count { it != 0 })
        assertEquals(0, px[1 * 5 + 1])
    }

    @Test
    fun stampClipsAtCanvasEdge() {
        val w = 6
        val h = 6
        val px = canvas(w, h)
        PixelPainter.stamp(px, w, h, 0, 0, 4, opaqueBlack)
        assertEquals(9, px.count { it != 0 })
        assertEquals(opaqueBlack, px[0])
        assertEquals(opaqueBlack, px[2 * w + 2])
        assertEquals(0, px[3 * w + 3])
    }

    @Test
    fun eraseColorZeroClearsPixels() {
        val px = IntArray(4) { opaqueBlack }
        PixelPainter.stamp(px, 2, 2, 0, 0, 1, 0)
        assertEquals(0, px[0])
        assertEquals(opaqueBlack, px[3])
    }

    // Semi-transparent paint blends into the cell instead of replacing it.
    @Test
    fun semiTransparentColorBlends() {
        val px = IntArray(1) { 0xFF000000.toInt() }
        PixelPainter.stamp(px, 1, 1, 0, 0, 1, 0x80FFFFFF.toInt())
        val r = (px[0] shr 16) and 0xFF
        assertTrue("r=$r", r in 120..135)
    }

    @Test
    fun rectFilledOnlyTouchesRequestedArea() {
        val px = canvas(6, 6)
        PixelPainter.rectFilled(px, 6, 6, 1, 1, 3, 3, opaqueBlack)
        assertEquals(9, px.count { it != 0 })
        assertEquals(opaqueBlack, px[1 * 6 + 1])
        assertEquals(0, px[0])
        assertEquals(0, px[4 * 6 + 4])
    }

    @Test
    fun rectFilledReversedCornersStillFills() {
        val px = canvas(6, 6)
        PixelPainter.rectFilled(px, 6, 6, 3, 3, 1, 1, opaqueBlack)
        assertEquals(9, px.count { it != 0 })
    }

    @Test
    fun floodFillFillsConnectedRegionOnly() {
        val w = 5
        val h = 5
        val px = canvas(w, h)
        for (y in 0 until h) px[y * w + 2] = opaqueBlack

        val changed = PixelPainter.floodFill(px, w, h, 0, 0, 0xFFFF0000.toInt())

        assertTrue(changed)
        assertEquals(0xFFFF0000.toInt(), px[0])
        assertEquals(0xFFFF0000.toInt(), px[4 * w + 1])
        assertEquals(opaqueBlack, px[0 * w + 2])
        assertEquals(0, px[0 * w + 3])
    }

    @Test
    fun floodFillOnSameColorChangesNothing() {
        val px = IntArray(9)
        assertFalse(PixelPainter.floodFill(px, 3, 3, 0, 0, 0))
    }

    @Test
    fun floodFillOutOfBoundsIsNoOp() {
        val px = IntArray(9)
        assertFalse(PixelPainter.floodFill(px, 3, 3, -1, 0, opaqueBlack))
        assertFalse(PixelPainter.floodFill(px, 3, 3, 3, 0, opaqueBlack))
    }

    @Test
    fun floodFillLargeAreaDoesNotOverflowStack() {
        val w = 256
        val h = 256
        val px = canvas(w, h)
        assertTrue(PixelPainter.floodFill(px, w, h, 0, 0, opaqueBlack))
        assertEquals(w * h, px.count { it != 0 })
    }

    @Test
    fun bresenhamIncludesBothEndpoints() {
        val points = ArrayList<Pair<Int, Int>>()
        PixelPainter.bresenham(0, 0, 3, 1) { x, y -> points += x to y }
        assertEquals(0 to 0, points.first())
        assertEquals(3 to 1, points.last())
        assertEquals(4, points.size)
    }

    @Test
    fun stampPolylineReturnsPaddedUnionAndStamps() {
        val w = 20
        val h = 20
        val px = canvas(w, h)
        val pts = intArrayOf(5, 5, 6, 6)
        val dirty = PixelPainter.stampPolyline(px, w, h, pts, 1, opaqueBlack)
        assertFalse(dirty.isEmpty)
        assertTrue(dirty.left <= 5 && dirty.top <= 5)
        assertTrue(dirty.right > 6 && dirty.bottom > 6)
        assertEquals(opaqueBlack, px[5 * w + 5])
        assertEquals(opaqueBlack, px[6 * w + 6])
    }

    @Test
    fun stampPolylineSkipsFarOutOfBoundsPoints() {
        val px = canvas(8, 8)
        val dirty = PixelPainter.stampPolyline(px, 8, 8, intArrayOf(-999, -999), 1, opaqueBlack)
        assertTrue(dirty.isEmpty)
        assertEquals(0, px.count { it != 0 })
    }

    @Test
    fun stampPolylineEmptyInputIsEmpty() {
        val px = canvas(4, 4)
        assertTrue(PixelPainter.stampPolyline(px, 4, 4, IntArray(0), 1, opaqueBlack).isEmpty)
    }
}
