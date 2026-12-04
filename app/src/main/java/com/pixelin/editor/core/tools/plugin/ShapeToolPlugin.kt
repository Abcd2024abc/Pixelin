package com.pixelin.editor.core.tools.plugin

import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.document.PixelLayer
import com.pixelin.editor.core.render.PixelPainter
import com.pixelin.editor.core.tools.PixelAlgorithms
import kotlin.math.abs
import kotlin.math.max

/** Rubber-band rect, ellipse, circle and polygon drawing with preview restore. */
class ShapeToolPlugin : ToolPlugin {

    enum class Shape { RECT, ELLIPSE, CIRCLE, POLYGON }

    private var shape = Shape.RECT
    private var base: IntArray? = null
    private var active = false
    private var startX = 0
    private var startY = 0
    private val vertices = ArrayList<IntArray>()
    private var selected = -1
    private val preview = PreviewDirty()

    fun setShape(s: Shape) = run { if (shape != s) reset(); shape = s }

    /** Begins a drag; for polygons a press near an existing vertex grabs it instead of adding one. */
    override fun begin(ctx: StrokeContext, x: Int, y: Int): StrokeResult {
        if (shape == Shape.POLYGON) {
            base = base ?: ctx.layer.copyPixels()
            var hit = -1
            var best = 4f
            vertices.forEachIndexed { i, v ->
                val d = ((v[0] - x) * (v[0] - x) + (v[1] - y) * (v[1] - y)).toFloat()
                if (d <= best) { best = d; hit = i }
            }
            selected = hit
            if (hit < 0) vertices += intArrayOf(x, y)
        } else {
            base = ctx.baseSnapshot ?: ctx.layer.copyPixels()
            preview.reset()
        }
        startX = x; startY = y
        active = true
        return ToolPlugin.NONE
    }

    override fun move(ctx: StrokeContext, x: Int, y: Int): StrokeResult {
        if (!active) return ToolPlugin.NONE
        val cel = ctx.layer
        preview.restore(cel, base)
        var drawn: IntRect
        when (shape) {
            Shape.RECT ->
                if (ctx.shapeFilled) {
                    PixelPainter.rectFilled(cel.pixels, cel.width, cel.height, startX, startY, x, y, ctx.color)
                } else {
                    PixelPainter.rectOutline(cel.pixels, cel.width, cel.height, startX, startY, x, y, ctx.brushSize, ctx.color)
                }

            Shape.ELLIPSE ->
                if (ctx.shapeFilled) {
                    PixelPainter.ellipseFilled(cel.pixels, cel.width, cel.height, startX, startY, x, y, ctx.color)
                } else {
                    PixelPainter.ellipseOutline(cel.pixels, cel.width, cel.height, startX, startY, x, y, ctx.brushSize, ctx.color)
                }

            Shape.CIRCLE -> {
                val r = max(abs(x - startX), abs(y - startY))
                if (ctx.shapeFilled) {
                    PixelPainter.ellipseFilled(
                        cel.pixels, cel.width, cel.height,
                        startX - r, startY - r, startX + r, startY + r, ctx.color,
                    )
                } else {
                    PixelPainter.stampPolyline(
                        cel.pixels, cel.width, cel.height,
                        PixelAlgorithms.midpointCircle(startX, startY, r), ctx.brushSize, ctx.color,
                    )
                }
            }

            Shape.POLYGON -> {
                if (selected in vertices.indices) {
                    vertices[selected][0] = x
                    vertices[selected][1] = y
                }
                val pts = ArrayList<IntArray>(vertices)
                if (selected < 0) pts += intArrayOf(x, y)
                drawPolygon(cel, pts, close = pts.size >= 3, ctx)
                drawn = preview.commit(polygonBounds(cel, pts, ctx.brushSize))
                cel.markDirty(drawn)
                return StrokeResult(drawn, true)
            }
        }
        drawn = preview.commit(shapeBounds(cel, x, y, ctx.brushSize))
        cel.markDirty(drawn)
        return StrokeResult(drawn, true)
    }

    override fun end(): StrokeResult {
        active = false
        if (shape != Shape.POLYGON) {
            base = null
            preview.reset()
        }
        return ToolPlugin.NONE
    }

    override fun cancel(layer: PixelLayer): Boolean {
        val s = base ?: return false
        active = false
        base = null
        preview.reset()
        if (s.size != layer.pixels.size) return false
        layer.restorePixels(s)
        return true
    }

    override fun reset() {
        active = false
        base = null
        selected = -1
        vertices.clear()
        preview.reset()
    }

    private fun shapeBounds(cel: PixelLayer, x: Int, y: Int, brush: Int): IntRect {
        val pad = brush + 2
        var l = minOf(startX, x)
        var t = minOf(startY, y)
        var r = maxOf(startX, x)
        var b = maxOf(startY, y)
        if (shape == Shape.CIRCLE) {
            val radius = max(abs(x - startX), abs(y - startY))
            l = startX - radius
            t = startY - radius
            r = startX + radius
            b = startY + radius
        }
        return IntRect(l - pad, t - pad, r + pad + 1, b + pad + 1).clampTo(cel.width, cel.height)
    }

    private fun polygonBounds(cel: PixelLayer, pts: List<IntArray>, brush: Int): IntRect {
        val pad = brush + 2
        var l = Int.MAX_VALUE
        var t = Int.MAX_VALUE
        var r = Int.MIN_VALUE
        var b = Int.MIN_VALUE
        pts.forEach { p ->
            if (p[0] < l) l = p[0]
            if (p[1] < t) t = p[1]
            if (p[0] > r) r = p[0]
            if (p[1] > b) b = p[1]
        }
        if (r < l) return IntRect.EMPTY
        return IntRect(l - pad, t - pad, r + pad + 1, b + pad + 1).clampTo(cel.width, cel.height)
    }

    /** Strokes the polygon edges, then fills it with even-odd scanline spans when requested. */
    private fun drawPolygon(cel: PixelLayer, pts: List<IntArray>, close: Boolean, ctx: StrokeContext) {
        if (pts.size < 2) return
        val points = if (close) pts + pts.first() else pts
        for (i in 0 until points.size - 1) {
            PixelPainter.line(
                cel.pixels, cel.width, cel.height,
                points[i][0], points[i][1], points[i + 1][0], points[i + 1][1], ctx.brushSize, ctx.color,
            )
        }
        if (!close || !ctx.shapeFilled) return
        var minY = Int.MAX_VALUE
        var maxY = Int.MIN_VALUE
        pts.forEach { minY = minOf(minY, it[1]); maxY = maxOf(maxY, it[1]) }
        val yStart = maxOf(minY, 0)
        val yEnd = minOf(maxY, cel.height - 1)
        if (yStart > yEnd) return
        for (y in yStart..yEnd) {
            val xs = ArrayList<Int>()
            for (i in pts.indices) {
                val a = pts[i]
                val b = pts[(i + 1) % pts.size]
                if ((a[1] <= y && b[1] > y) || (b[1] <= y && a[1] > y)) {
                    val t = (y - a[1]).toFloat() / (b[1] - a[1])
                    xs += (a[0] + (b[0] - a[0]) * t).toInt()
                }
            }
            xs.sort()
            var i = 0
            while (i + 1 < xs.size) {
                val from = maxOf(xs[i], 0)
                val to = minOf(xs[i + 1], cel.width - 1)
                var x = from
                while (x <= to) {
                    PixelPainter.stamp(cel.pixels, cel.width, cel.height, x, y, 1, ctx.color)
                    x++
                }
                i += 2
            }
        }
    }
}
