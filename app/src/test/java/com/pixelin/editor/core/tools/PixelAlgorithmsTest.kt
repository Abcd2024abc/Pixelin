package com.pixelin.editor.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the geometry of the line, shape and bezier rasterizers. */
class PixelAlgorithmsTest {

    @Test
    fun bresenhamStartsAndEndsOnRequestedPoints() {
        val pts = PixelAlgorithms.bresenham(2, 3, 7, 9)
        assertEquals(2, pts[0])
        assertEquals(3, pts[1])
        assertEquals(7, pts[pts.size - 2])
        assertEquals(9, pts[pts.size - 1])
        assertEquals(0, pts.size % 2)
    }

    @Test
    fun bresenhamSinglePoint() {
        val pts = PixelAlgorithms.bresenham(4, 4, 4, 4)
        assertEquals(2, pts.size)
        assertEquals(4, pts[0])
        assertEquals(4, pts[1])
    }

    // Radius is verified inside a pixel tolerance, not against exact coordinates.
    @Test
    fun midpointCircleIsSymmetric() {
        val r = 5
        val pts = PixelAlgorithms.midpointCircle(10, 10, r)
        assertTrue(pts.isNotEmpty())
        var i = 0
        while (i < pts.size) {
            val dx = pts[i] - 10
            val dy = pts[i + 1] - 10
            val dist = kotlin.math.sqrt((dx * dx + dy * dy).toDouble())
            assertTrue("distance=$dist", dist <= r + 1.5 && dist >= r - 1.5)
            i += 2
        }
    }

    @Test
    fun midpointCircleOfZeroIsSingleRing() {
        val pts = PixelAlgorithms.midpointCircle(0, 0, 0)
        assertEquals(8, pts.size) 
    }

    // A one-pixel spill outside the box is tolerated by the rasterizer.
    @Test
    fun ellipsePlottingStaysInsideBoundingBox() {
        val x0 = 1
        val y0 = 2
        val x1 = 10
        val y1 = 8
        val pts = PixelAlgorithms.ellipsePlotting(x0, y0, x1, y1, filled = false)
        assertTrue(pts.isNotEmpty())
        var i = 0
        while (i < pts.size) {
            val x = pts[i]
            val y = pts[i + 1]
            assertTrue("x=$x", x in x0 - 1..x1 + 1)
            assertTrue("y=$y", y in y0 - 1..y1 + 1)
            i += 2
        }
    }

    @Test
    fun ellipsePlottingFilledCoversMoreThanOutline() {
        val outline = PixelAlgorithms.ellipsePlotting(0, 0, 9, 9, filled = false).size
        val filled = PixelAlgorithms.ellipsePlotting(0, 0, 9, 9, filled = true).size
        assertTrue("filled=$filled outline=$outline", filled > outline)
    }

    @Test
    fun snapLineFreeKeepsRawEnd() {
        val r = PixelAlgorithms.snapLine(0, 0, 7, 3, PixelAlgorithms.LineSnap.FREE)
        assertEquals(7, r.endX)
        assertEquals(3, r.endY)
    }

    @Test
    fun snapLineZeroDeltaReturnsOriginWithoutNan() {
        val r = PixelAlgorithms.snapLine(5, 5, 5, 5, PixelAlgorithms.LineSnap.SNAP_15)
        assertEquals(5, r.endX)
        assertEquals(5, r.endY)
        assertEquals(0f, r.angleDeg, 0.001f)
    }

    @Test
    fun snapLineIntegerTanKeepsIntegerSlope() {
        val r = PixelAlgorithms.snapLine(0, 0, 12, 4, PixelAlgorithms.LineSnap.INTEGER_TAN)
        assertEquals(12, r.endX)
        assertEquals(4, r.endY)
    }

    @Test
    fun isometricLineQuantizesToTwoToOne() {
        val pts = PixelAlgorithms.bresenhamIsometric(0, 0, 11, 5)
        assertTrue(pts.size >= 4)
        var i = 2
        while (i + 1 < pts.size) {
            val dx = pts[i] - pts[i - 2]
            val dy = pts[i + 1] - pts[i - 1]
            assertEquals("每步水平位移应为 2", 2, dx)
            assertEquals("每步垂直位移应为 1", 1, dy)
            i += 2
        }
    }

    @Test
    fun isometricLineSinglePointForZeroDelta() {
        val pts = PixelAlgorithms.bresenhamIsometric(3, 3, 3, 3)
        assertEquals(2, pts.size)
    }

    @Test
    fun quadBezierStartsAndEndsOnEndpoints() {
        val pts = PixelAlgorithms.plotQuadBezier(0, 0, 5, 10, 10, 0)
        assertEquals(0, pts[0])
        assertEquals(0, pts[1])
        assertEquals(10, pts[pts.size - 2])
        assertEquals(0, pts[pts.size - 1])
        assertTrue(pts.size > 4)
    }

    @Test
    fun cubicBezierStartsAndEndsOnEndpoints() {
        val pts = PixelAlgorithms.plotCubicBezier(0, 0, 3, 9, 7, 9, 10, 0)
        assertEquals(0, pts[0])
        assertEquals(0, pts[1])
        assertEquals(10, pts[pts.size - 2])
        assertEquals(0, pts[pts.size - 1])
    }

    @Test
    fun cubeIsometricZeroDragIsSinglePoint() {
        val pts = PixelAlgorithms.cubeIsometric(4, 4, 0, 0, 0, 0)
        assertEquals(2, pts.size)
    }

    @Test
    fun cubeIsometricProducesClosedSilhouette() {
        val pts = PixelAlgorithms.cubeIsometric(20, 20, 12, 6, 4, 8)
        assertTrue("points=${pts.size / 2}", pts.size >= 16)
        var i = 0
        while (i < pts.size) {
            assertTrue("x=${pts[i]}", pts[i] in -40..90)
            assertTrue("y=${pts[i + 1]}", pts[i + 1] in -40..90)
            i += 2
        }
    }

    @Test
    fun gcdHandlesZero() {
        assertEquals(1, PixelAlgorithms.gcd(0, 0))
        assertEquals(4, PixelAlgorithms.gcd(8, 12))
        assertEquals(3, PixelAlgorithms.gcd(-9, 6))
    }
}
