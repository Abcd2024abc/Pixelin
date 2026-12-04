package com.pixelin.editor.core.tools

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/** Pixel-accurate raster primitives shared by the drawing tools. */
object PixelAlgorithms {

    enum class LineSnap { FREE, INTEGER_TAN, SNAP_15 }

    data class LineResult(
        val endX: Int,
        val endY: Int,
        val angleDeg: Float,
        val tanX: Int,
        val tanY: Int,
    )

    fun gcd(a: Int, b: Int): Int {
        var x = abs(a)
        var y = abs(b)
        while (y != 0) {
            val t = x % y
            x = y
            y = t
        }
        return if (x == 0) 1 else x
    }

    /** Returns a Bresenham line as flat x,y pairs. */
    fun bresenham(x0: Int, y0: Int, x1: Int, y1: Int): IntArray {
        var x = x0
        var y = y0
        val dx = abs(x1 - x)
        val dy = -abs(y1 - y)
        val sx = if (x < x1) 1 else -1
        val sy = if (y < y1) 1 else -1
        var err = dx + dy
        val out = ArrayList<Int>(maxOf(dx, -dy) * 2 + 4)
        while (true) {
            out.add(x)
            out.add(y)
            if (x == x1 && y == y1) break
            val e2 = 2 * err
            if (e2 >= dy) {
                err += dy
                x += sx
            }
            if (e2 <= dx) {
                err += dx
                y += sy
            }
        }
        return out.toIntArray()
    }

    /** Returns a circle outline as flat x,y pairs. */
    fun midpointCircle(xm: Int, ym: Int, r: Int): IntArray {
        val out = ArrayList<Int>()
        var x = -r
        var y = 0
        var err = 2 - r * 2
        do {
            out.add(xm - x); out.add(ym + y)
            out.add(xm - y); out.add(ym - x)
            out.add(xm + x); out.add(ym - y)
            out.add(xm + y); out.add(ym + x)
            val r2 = err
            if (r2 <= y) {
                y++
                err += y * 2 + 1
            }
            if (r2 > x || err > y) {
                x++
                err += x * 2 + 1
            }
        } while (x < 0)
        return out.toIntArray()
    }

    /** Plots an ellipse from its bounding box; filled emits whole scanlines. */
    fun ellipsePlotting(x0In: Int, y0In: Int, x1In: Int, y1In: Int, filled: Boolean): IntArray {
        val out = ArrayList<Int>()
        var x0 = x0In
        var x1 = x1In
        var y0 = y0In
        var y1 = y1In
        val a = abs(x1 - x0)
        val b = abs(y1 - y0)
        val b1 = b and 1
        var dx = (1 - a).toLong() * 4 * b * b
        var dy = (b1 + 1).toLong() * 4 * a * a
        var err = dx + dy + b1.toLong() * a * a

        if (x0 > x1) {
            x0 = x1.also { x1 = x0 + a }
        }
        if (y0 > y1) {
            y0 = y1
        }
        var y2 = y0 + (b + 1) / 2
        var y3 = y2 - b1
        val a2 = a * a * 8
        val b2 = b * 8 * b
        var yChanged = true

        do {
            if (!filled || !yChanged) {
                out.add(x1); out.add(y2)
                out.add(x0); out.add(y2)
                out.add(x0); out.add(y3)
                out.add(x1); out.add(y3)
            } else {
                var i = x0
                while (i <= x1) {
                    out.add(i); out.add(y2)
                    i++
                }
                i = x0
                while (i <= x1) {
                    out.add(i); out.add(y3)
                    i++
                }
            }
            yChanged = false
            val e2 = 2 * err
            if (e2 <= dy) {
                y2++
                y3--
                dy += a2.toLong()
                err += dy
                yChanged = true
            }
            if (e2 >= dx || 2 * err > dy) {
                x0++
                x1--
                dx += b2.toLong()
                err += dx
            }
        } while (x0 <= x1)

        while (true) {
            val yMax = y2
            val yMin = y3
            if (yMax - yMin >= b) break
            out.add(x0 - 1); out.add(yMax)
            out.add(x1 + 1); out.add(yMax)
            out.add(x0 - 1); out.add(yMin)
            out.add(x1 + 1); out.add(yMin)
            y2 = yMax + 1
            y3 = yMin - 1
        }
        return out.toIntArray()
    }

    /** Walks fixed 2:1 or 1:1 iso steps so the stroke stays on the iso axes. */
    fun bresenhamIsometric(x1: Int, y1: Int, x2: Int, y2: Int): IntArray {
        val dx = x2 - x1
        val dy = y2 - y1
        if (dx == 0 && dy == 0) return intArrayOf(x1, y1)
        val signX = sign(dx.toFloat()).toInt()
        val signY = sign(dy.toFloat()).toInt()
        val absDx = abs(dx)
        val absDy = abs(dy)
        val ratio = if (absDy == 0) Float.MAX_VALUE else absDx.toFloat() / absDy
        var stepX: Int
        var stepY: Int
        var steps: Int
        when {
            ratio in 1.75f..2.25f -> {          
                steps = maxOf(absDx / 2, absDy)
                stepX = signX * 2
                stepY = signY
            }
            ratio in 0.85f..1.15f -> {          
                steps = maxOf(absDx, absDy)
                stepX = signX
                stepY = signY
            }
            absDx > absDy -> {                  
                steps = absDx
                stepX = signX
                stepY = 0
            }
            else -> {                           
                steps = absDy
                stepX = 0
                stepY = signY
            }
        }
        val out = ArrayList<Int>((steps + 1) * 2)
        for (i in 0..steps) {
            out.add(x1 + stepX * i)
            out.add(y1 + stepY * i)
        }
        return out.toIntArray()
    }

    /** Snaps a drag to the mode's angles; returns endpoint, angle and reduced slope. */
    fun snapLine(
        startX: Int,
        startY: Int,
        x: Int,
        y: Int,
        mode: LineSnap,
    ): LineResult {
        var xc = (x - startX).toFloat()
        var yc = (y - startY).toFloat()
        if (xc == 0f && yc == 0f) return LineResult(startX, startY, 0f, 0, 0)
        var angle = atan2(yc, xc)
        var len = hypot(xc, yc)

        when (mode) {
            LineSnap.INTEGER_TAN -> {
                val tan = if (yc == 0f || (abs(xc) < abs(yc) && xc != 0f)) yc / xc else xc / yc
                val tanRounded = tan.roundToInt()
                if (yc == 0f || (abs(xc) < abs(yc) && xc != 0f)) {
                    yc = tanRounded * xc
                } else {
                    xc = tanRounded * yc
                }
                angle = atan2(yc, xc)
                val nx = cos(angle.toDouble()) * len
                val ny = sin(angle.toDouble()) * len
                xc = if (nx.isFinite()) nx.roundToInt().toFloat() else 0f
                yc = if (ny.isFinite()) ny.roundToInt().toFloat() else 0f
            }
            LineSnap.SNAP_15 -> {
                val step = Math.toRadians(15.0).toFloat()
                angle = angle / step
                angle = angle.roundToInt() * step
                xc = (cos(angle.toDouble()) * len).roundToInt().toFloat()
                yc = (sin(angle.toDouble()) * len).roundToInt().toFloat()
            }
            LineSnap.FREE -> Unit
        }

        len = hypot(xc, yc)
        val tanX0 = abs(xc).roundToInt()
        val tanY0 = abs(yc).roundToInt()
        val g = gcd(tanX0, tanY0)
        return LineResult(
            endX = startX + xc.roundToInt(),
            endY = startY + yc.roundToInt(),
            angleDeg = Math.toDegrees(atan2(yc, xc).toDouble()).toFloat(),
            tanX = if (g != 0) tanX0 / g else tanX0,
            tanY = if (g != 0) tanY0 / g else tanY0,
        )
    }

    fun plotQuadBezier(x0: Int, y0: Int, cx: Int, cy: Int, x1: Int, y1: Int): IntArray {
        val steps = (hypot((x1 - x0).toFloat(), (y1 - y0).toFloat()) * 2).toInt().coerceIn(16, 4096)
        val out = ArrayList<Int>()
        var lastX = x0
        var lastY = y0
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val mt = 1f - t
            val px = (mt * mt * x0 + 2 * mt * t * cx + t * t * x1).roundToInt()
            val py = (mt * mt * y0 + 2 * mt * t * cy + t * t * y1).roundToInt()
            val seg = bresenham(lastX, lastY, px, py)
            var k = if (out.isEmpty()) 0 else 2
            while (k < seg.size) {
                out.add(seg[k])
                out.add(seg[k + 1])
                k += 2
            }
            lastX = px
            lastY = py
        }
        if (out.isEmpty()) {
            out.add(x0); out.add(y0)
        }
        return out.toIntArray()
    }

    fun plotCubicBezier(
        x0: Int, y0: Int,
        c1x: Int, c1y: Int,
        c2x: Int, c2y: Int,
        x1: Int, y1: Int,
    ): IntArray {
        val steps = (hypot((x1 - x0).toFloat(), (y1 - y0).toFloat()) * 3).toInt().coerceIn(24, 4096)
        val out = ArrayList<Int>()
        var lastX = x0
        var lastY = y0
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val mt = 1f - t
            val px = (mt * mt * mt * x0 + 3 * mt * mt * t * c1x + 3 * mt * t * t * c2x + t * t * t * x1).roundToInt()
            val py = (mt * mt * mt * y0 + 3 * mt * mt * t * c1y + 3 * mt * t * t * c2y + t * t * t * y1).roundToInt()
            val seg = bresenham(lastX, lastY, px, py)
            var k = if (out.isEmpty()) 0 else 2
            while (k < seg.size) {
                out.add(seg[k])
                out.add(seg[k + 1])
                k += 2
            }
            lastX = px
            lastY = py
        }
        if (out.isEmpty()) {
            out.add(x0); out.add(y0)
        }
        return out.toIntArray()
    }


    private fun plotSemiIso(
        out: ArrayList<Int>,
        length: Int,
        x0: Int,
        y0: Int,
        dirX: Int,
        dirY: Int,
        driveX: Int,
        driveY: Int,
        startError: Int,
    ) {
        if (length <= 0) return
        if (length == 1) {
            out.add(x0); out.add(y0)
            return
        }
        var x = x0
        var y = y0
        val passiveX = 1 - driveX
        val passiveY = 1 - driveY
        val passiveX2 = passiveX * dirX
        val passiveY2 = passiveY * dirY
        val driveX2 = driveX * dirX
        val driveY2 = driveY * dirY
        var error = startError
        var i = 0
        while (i < length) {
            out.add(x); out.add(y)
            x += driveX2
            y += driveY2
            if (error >= 2) {
                error = 0
                x += passiveX2
                y += passiveY2
            }
            i++
            error++
        }
    }

    /** Builds the isometric box outline from a base vector, depth and height. */
    fun cubeIsometric(x1In: Int, y1In: Int, dx: Int, dy: Int, z: Int, heightIn: Int): IntArray {
        val out = ArrayList<Int>()
        var x1 = x1In
        var y1 = y1In
        var height = heightIn

        if (dx == 0 && dy == 0) return intArrayOf(x1, y1)

        val signZ = if (z < 0) -1 else 1
        val z2 = abs(z)
        if (z2 != 0 && height < 0) {
            height = -height
            y1 -= height
        }
        var signX = if (dx > 0) 1 else -1
        var signY = if (dy < 0) -1 else 1
        val length = Math.sqrt((dx * dx + dy * dy).toDouble()).toInt()

        if (signZ < 0) {
            x1 += maxOf(0, length - (1 - length % 2)) * signX
            y1 += (maxOf(0, length - 1) * signY) / 2
            signX *= -1
            signY *= -1
        }

        plotSemiIso(out, length, x1, y1, signX, signY, 1, 0, 1)

        if (z2 != 0) {
            val lastX = out[out.size - 2]
            val lastY = out[out.size - 1]
            plotSemiIso(out, z2, lastX - (2 - length % 2) * signX, lastY + signY, -signX, signY, 1, 0, 1)

            val lastX2 = out[out.size - 2]
            val lastY2 = out[out.size - 1]
            val middleEndX: Int
            val middleEndY: Int
            if (signY < 0) {
                middleEndX = x1
                middleEndY = y1
            } else {
                middleEndX = lastX2
                middleEndY = lastY2
            }

            val lastX3 = lastX2 - signX
            out.add(lastX3); out.add(lastY2)
            plotSemiIso(out, length - 2, lastX3 - signX, lastY2 - signY, -signX, -signY, 1, 0, 1)

            val lastX4 = out[out.size - 2]
            val lastY3 = out[out.size - 1]
            plotSemiIso(out, z2 - 1, lastX4 + (2 - length % 2) * signX, lastY3 - signY, signX, -signY, 1, 0, 1)

            if (height > 0) {
                var y = middleEndY + 1
                while (y <= middleEndY + height) {
                    out.add(middleEndX); out.add(y)
                    y++
                }
                y = lastY + 1
                while (y <= lastY + height) {
                    out.add(lastX); out.add(y)
                    y++
                }
                y = lastY3 + 1
                while (y <= lastY3 + height) {
                    out.add(lastX4); out.add(y)
                    y++
                }

                if (signY >= 0) {
                    val firstEndX = lastX - (length % 2) * signX
                    val firstEndY = lastY + (length % 2) * signY
                    plotSemiIso(out, length - 1, middleEndX, middleEndY + height, -signX, -signY, 1, 0, 1)
                    plotSemiIso(out, z2 + (1 - length % 2), firstEndX, firstEndY + height, -signX, signY, 1, 0, 1)
                } else {
                    val secondEndX = lastX4 + (length % 2) * signX
                    val secondEndY = lastY3 - (length % 2) * signY
                    plotSemiIso(out, length, x1, y1 + height, signX, signY, 1, 0, 1)
                    plotSemiIso(out, z2 + (1 - length % 2), secondEndX, secondEndY + height, signX, -signY, 1, 0, 1)
                }
            }
        }
        return out.toIntArray()
    }
}
