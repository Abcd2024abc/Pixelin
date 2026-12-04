package com.pixelin.editor.core.render

import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.tools.PixelAlgorithms
import kotlin.math.abs

/** Rasterizes brush strokes directly into an ARGB pixel buffer. */
object PixelPainter {

    /** Visits brush-local offsets; round brushes keep only the inscribed disc. */
    inline fun forEachBrushPixel(size: Int, round: Boolean, plot: (Int, Int) -> Unit) {
        val n = size.coerceAtLeast(1)
        if (!round) {
            for (y in 0 until n) for (x in 0 until n) plot(x, y)
            return
        }
        if (n <= 1) {
            plot(0, 0)
            return
        }
        val c = n / 2.0
        val r2 = c * c - 0.25
        for (y in 0 until n) {
            val dy = y + 0.5 - c
            for (x in 0 until n) {
                val dx = x + 0.5 - c
                if (dx * dx + dy * dy < r2) plot(x, y)
            }
        }
    }

    fun stamp(
        px: IntArray,
        w: Int,
        h: Int,
        cx: Int,
        cy: Int,
        size: Int,
        color: Int,
        round: Boolean = false,
    ) {
        val half = (size - 1) / 2
        val x0 = cx - half
        val y0 = cy - half
        forEachBrushPixel(size, round) { ox, oy ->
            val x = x0 + ox
            val y = y0 + oy
            if (x in 0 until w && y in 0 until h) {
                blendInto(px, y * w + x, color)
            }
        }
    }

    fun line(
        px: IntArray,
        w: Int,
        h: Int,
        x0: Int, y0: Int,
        x1: Int, y1: Int,
        size: Int,
        color: Int,
        round: Boolean = false,
    ) {
        bresenham(x0, y0, x1, y1) { x, y -> stamp(px, w, h, x, y, size, color, round) }
    }

    /** Stamps each point pair and returns the clipped bounds of what was drawn. */
    fun stampPolyline(
        px: IntArray,
        w: Int,
        h: Int,
        points: IntArray,
        size: Int,
        color: Int,
        round: Boolean = false,
    ): IntRect {
        if (points.size < 2 || w <= 0 || h <= 0) return IntRect.EMPTY
        val margin = size.coerceAtLeast(1) + 2
        var drawn = IntRect.EMPTY
        var i = 0
        while (i + 1 < points.size) {
            val x = points[i]
            val y = points[i + 1]
            i += 2
            if (x < -margin || y < -margin || x >= w + margin || y >= h + margin) continue
            stamp(px, w, h, x, y, size, color, round)
            drawn = drawn.union(IntRect.around(x, y, margin).clampTo(w, h))
        }
        return drawn
    }

    fun rectOutline(
        px: IntArray, w: Int, h: Int,
        x0: Int, y0: Int, x1: Int, y1: Int,
        size: Int, color: Int,
    ) {
        val l = minOf(x0, x1)
        val r = maxOf(x0, x1)
        val t = minOf(y0, y1)
        val b = maxOf(y0, y1)
        line(px, w, h, l, t, r, t, size, color)
        line(px, w, h, r, t, r, b, size, color)
        line(px, w, h, r, b, l, b, size, color)
        line(px, w, h, l, b, l, t, size, color)
    }

    fun rectFilled(
        px: IntArray, w: Int, h: Int,
        x0: Int, y0: Int, x1: Int, y1: Int,
        color: Int,
    ) {
        val l = maxOf(0, minOf(x0, x1))
        val r = minOf(w - 1, maxOf(x0, x1))
        val t = maxOf(0, minOf(y0, y1))
        val b = minOf(h - 1, maxOf(y0, y1))
        if (l > r || t > b) return
        for (y in t..b) {
            val row = y * w
            for (x in l..r) blendInto(px, row + x, color)
        }
    }

    fun ellipseOutline(
        px: IntArray, w: Int, h: Int,
        x0: Int, y0: Int, x1: Int, y1: Int,
        size: Int, color: Int,
    ) {
        if (w <= 0 || h <= 0) return
        val pts = PixelAlgorithms.ellipsePlotting(x0, y0, x1, y1, filled = false)
        stampPolyline(px, w, h, pts, size.coerceAtLeast(1), color)
    }

    fun ellipseFilled(
        px: IntArray, w: Int, h: Int,
        x0: Int, y0: Int, x1: Int, y1: Int,
        color: Int,
    ) {
        if (w <= 0 || h <= 0) return
        val pts = PixelAlgorithms.ellipsePlotting(x0, y0, x1, y1, filled = true)
        var i = 0
        while (i + 1 < pts.size) {
            val x = pts[i]
            val y = pts[i + 1]
            i += 2
            if (x < 0 || x >= w || y < 0 || y >= h) continue
            blendInto(px, y * w + x, color)
        }
    }

    fun floodFill(
        px: IntArray, w: Int, h: Int,
        sx: Int, sy: Int,
        color: Int,
    ): Boolean {
        if (w <= 0 || h <= 0) return false
        if (sx !in 0 until w || sy !in 0 until h) return false
        val target = px[sy * w + sx]
        if (target == color) return false

        var capacity = (w * h).coerceIn(1024, 1 shl 20)
        var stack = IntArray(capacity)
        var top = 0

        fun push(index: Int) {
            if (top == capacity) {
                capacity *= 2
                stack = stack.copyOf(capacity)
            }
            stack[top++] = index
        }

        push(sy * w + sx)

        while (top > 0) {
            val index = stack[--top]
            if (px[index] != target) continue
            blendInto(px, index, color)
            val x = index % w
            val y = index / w
            if (x > 0) push(index - 1)
            if (x < w - 1) push(index + 1)
            if (y > 0) push(index - w)
            if (y < h - 1) push(index + w)
        }
        return true
    }

    inline fun bresenham(x0: Int, y0: Int, x1: Int, y1: Int, plot: (Int, Int) -> Unit) {
        var x = x0
        var y = y0
        val dx = abs(x1 - x0)
        val dy = -abs(y1 - y0)
        val sx = if (x0 < x1) 1 else -1
        val sy = if (y0 < y1) 1 else -1
        var err = dx + dy
        while (true) {
            plot(x, y)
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
    }

    private fun blendInto(px: IntArray, index: Int, color: Int) {
        px[index] = when {
            color == 0 -> 0
            (color ushr 24) == 255 -> color
            else -> ColorBlend.sourceOver(px[index], color)
        }
    }
}
