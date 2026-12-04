package com.pixelin.editor.core.tools.plugin

import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.document.PixelLayer
import com.pixelin.editor.core.render.ColorBlend
import com.pixelin.editor.core.render.PixelPainter

/** Sink the selection tools push new selection state into. */
interface SelectionSink {
    fun selectRect(rect: IntRect)
    fun selectMask(mask: BooleanArray?, bounds: IntRect, dirty: IntRect? = null)
    fun clearSelection()

    fun onColorSampled(color: Int) {}
}

/** Marquee, wand, brush and color selection behind the ToolPlugin contract. */
class SelectToolPlugin(private val sink: SelectionSink) : ToolPlugin {

    private var mode = MODE_MARQUEE
    private var startX = 0
    private var startY = 0
    private var prevX = 0
    private var prevY = 0
    private var mask: BooleanArray? = null
    private var brush = 1
    private var tolerance = 0
    private var roundBrush = false
    private var subtract = false
    private var canvasW = 0
    private var canvasH = 0
    private var boundsStale = false
    private var pendingColor: Int? = null
    private var gestureLayer: PixelLayer? = null
    private var marqueeDragged = false
    private var minX = Int.MAX_VALUE
    private var minY = Int.MAX_VALUE
    private var maxX = Int.MIN_VALUE
    private var maxY = Int.MIN_VALUE
    private var changedLeft = Int.MAX_VALUE
    private var changedTop = Int.MAX_VALUE
    private var changedRight = Int.MIN_VALUE
    private var changedBottom = Int.MIN_VALUE

    /** Switches selection mode, dropping any in-progress mask. */
    fun setMode(m: Int) = run { if (mode != m) reset(); mode = m }

    override fun begin(ctx: StrokeContext, x: Int, y: Int): StrokeResult {
        startX = x; startY = y
        prevX = x; prevY = y
        brush = ctx.brushSize.coerceAtLeast(1)
        tolerance = ctx.tolerance.coerceIn(0, 255)
        roundBrush = ctx.roundBrush
        marqueeDragged = false
        resetChanged()
        when (mode) {
            MODE_MARQUEE -> Unit

            MODE_WAND -> {
                val (rect, m) = regionSelection(ctx.layer, x, y)
                sink.selectMask(m, rect)
            }

            MODE_COLOR -> {
                gestureLayer = ctx.layer
                pendingColor = null
                sampleAt(ctx.layer, x, y)
            }

            else -> {
                val w = ctx.layer.width
                val h = ctx.layer.height
                canvasW = w
                canvasH = h
                subtract = ctx.selectionSubtract
                boundsStale = false
                val existing = ctx.selectionMask?.takeIf { it.size == w * h }
                mask = if (existing != null) existing.copyOf() else BooleanArray(w * h)
                val sel = ctx.selection
                if (existing != null && sel != null) {
                    minX = sel.left; minY = sel.top
                    maxX = sel.right - 1; maxY = sel.bottom - 1
                } else {
                    minX = Int.MAX_VALUE; minY = Int.MAX_VALUE
                    maxX = Int.MIN_VALUE; maxY = Int.MIN_VALUE
                }
                stamp(ctx.layer, x, y)
                publish()
            }
        }
        return ToolPlugin.NONE
    }

    override fun move(ctx: StrokeContext, x: Int, y: Int): StrokeResult {
        when (mode) {
            MODE_MARQUEE -> {
                if (x != startX || y != startY) {
                    marqueeDragged = true
                    sink.selectRect(
                        IntRect(
                            minOf(startX, x), minOf(startY, y),
                            maxOf(startX, x) + 1, maxOf(startY, y) + 1,
                        ),
                    )
                }
            }

            MODE_WAND -> Unit

            MODE_COLOR -> sampleAt(ctx.layer, x, y)

            else -> {
                PixelPainter.bresenham(prevX, prevY, x, y) { px, py -> stamp(ctx.layer, px, py) }
                prevX = x; prevY = y
                publish()
            }
        }
        return ToolPlugin.NONE
    }

    override fun end(): StrokeResult {
        if (mode == MODE_MARQUEE && !marqueeDragged) sink.clearSelection()
        marqueeDragged = false
        if (mode == MODE_COLOR) commitColorSelection()
        return ToolPlugin.NONE
    }

    override fun reset() {
        mask = null
        minX = Int.MAX_VALUE; minY = Int.MAX_VALUE
        maxX = Int.MIN_VALUE; maxY = Int.MIN_VALUE
        boundsStale = false
        marqueeDragged = false
        pendingColor = null
        gestureLayer = null
        resetChanged()
    }


    private fun stamp(layer: PixelLayer, x: Int, y: Int) {
        val m = mask ?: return
        val half = (brush - 1) / 2
        PixelPainter.forEachBrushPixel(brush, roundBrush) { ox, oy ->
            val xx = x - half + ox
            val yy = y - half + oy
            if (xx in 0 until layer.width && yy in 0 until layer.height) {
                if (subtract) {
                    m[yy * layer.width + xx] = false
                    if (xx == minX || xx == maxX || yy == minY || yy == maxY) boundsStale = true
                } else {
                    m[yy * layer.width + xx] = true
                    if (xx < minX) minX = xx
                    if (xx > maxX) maxX = xx
                    if (yy < minY) minY = yy
                    if (yy > maxY) maxY = yy
                }
                if (xx < changedLeft) changedLeft = xx
                if (yy < changedTop) changedTop = yy
                if (xx + 1 > changedRight) changedRight = xx + 1
                if (yy + 1 > changedBottom) changedBottom = yy + 1
            }
        }
    }

    /** Pushes the mask with recomputed bounds and only the freshly touched area as dirty. */
    private fun publish() {
        val m = mask ?: return
        if (boundsStale) {
            recomputeBounds(m)
            boundsStale = false
        }
        if (minX > maxX || minY > maxY) {
            mask = null
            resetChanged()
            sink.clearSelection()
            return
        }
        val dirty = if (changedRight > changedLeft && changedBottom > changedTop) {
            IntRect(changedLeft, changedTop, changedRight, changedBottom)
        } else {
            null
        }
        resetChanged()
        sink.selectMask(m, IntRect(minX, minY, maxX + 1, maxY + 1), dirty)
    }

    private fun resetChanged() {
        changedLeft = Int.MAX_VALUE
        changedTop = Int.MAX_VALUE
        changedRight = Int.MIN_VALUE
        changedBottom = Int.MIN_VALUE
    }

    private fun recomputeBounds(m: BooleanArray) {
        val w = canvasW
        val h = canvasH
        if (w <= 0 || h <= 0 || m.size != w * h) return
        val x0 = minX.coerceIn(0, w - 1)
        val x1 = maxX.coerceIn(0, w - 1)
        val y0 = minY.coerceIn(0, h - 1)
        val y1 = maxY.coerceIn(0, h - 1)
        var nx0 = Int.MAX_VALUE
        var ny0 = Int.MAX_VALUE
        var nx1 = Int.MIN_VALUE
        var ny1 = Int.MIN_VALUE
        for (y in y0..y1) {
            val row = y * w
            for (x in x0..x1) {
                if (!m[row + x]) continue
                if (x < nx0) nx0 = x
                if (x > nx1) nx1 = x
                if (y < ny0) ny0 = y
                if (y > ny1) ny1 = y
            }
        }
        minX = nx0; minY = ny0; maxX = nx1; maxY = ny1
    }

    private fun colorMatches(c: Int, target: Int): Boolean = ColorBlend.matches(c, target, tolerance)

    private fun colorAt(layer: PixelLayer, x: Int, y: Int): Int? {
        if (x !in 0 until layer.width || y !in 0 until layer.height) return null
        return layer.pixels[y * layer.width + x]
    }

    private fun sampleAt(layer: PixelLayer, x: Int, y: Int) {
        val sampled = colorAt(layer, x, y) ?: return
        if (pendingColor == sampled) return
        pendingColor = sampled
        sink.onColorSampled(sampled)
    }

    private fun commitColorSelection() {
        val layer = gestureLayer
        val target = pendingColor
        gestureLayer = null
        pendingColor = null
        if (layer == null || target == null) {
            sink.clearSelection()
            return
        }
        publishColorSelection(layer, target)
    }

    private fun publishColorSelection(layer: PixelLayer, target: Int) {
        val w = layer.width
        val h = layer.height
        val total = w * h
        val mask = BooleanArray(total)
        var x0 = Int.MAX_VALUE
        var y0 = Int.MAX_VALUE
        var x1 = Int.MIN_VALUE
        var y1 = Int.MIN_VALUE
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if (!colorMatches(layer.pixels[row + x], target)) continue
                mask[row + x] = true
                if (x < x0) x0 = x
                if (x > x1) x1 = x
                if (y < y0) y0 = y
                if (y > y1) y1 = y
            }
        }
        if (x0 > x1 || y0 > y1) {
            sink.clearSelection()
            return
        }
        sink.selectMask(mask, IntRect(x0, y0, x1 + 1, y1 + 1))
    }

    /** Flood fill over matching colors; returns the painted bounds and the full-size mask. */
    private fun regionSelection(layer: PixelLayer, sx: Int, sy: Int): Pair<IntRect, BooleanArray?> {
        if (sx !in 0 until layer.width || sy !in 0 until layer.height) return IntRect.EMPTY to null
        val target = layer.pixels[sy * layer.width + sx]
        val visited = BooleanArray(layer.width * layer.height)
        var x0 = sx; var x1 = sx; var y0 = sy; var y1 = sy
        val stack = IntArray(layer.width * layer.height)
        var top = 0
        stack[top++] = sy * layer.width + sx
        visited[sy * layer.width + sx] = true
        while (top > 0) {
            val idx = stack[--top]
            val x = idx % layer.width
            val y = idx / layer.width
            if (x < x0) x0 = x
            if (x > x1) x1 = x
            if (y < y0) y0 = y
            if (y > y1) y1 = y
            fun push(nx: Int, ny: Int) {
                if (nx !in 0 until layer.width || ny !in 0 until layer.height) return
                val ni = ny * layer.width + nx
                if (visited[ni] || !colorMatches(layer.pixels[ni], target)) return
                visited[ni] = true
                if (top < stack.size) stack[top++] = ni
            }
            push(x - 1, y); push(x + 1, y); push(x, y - 1); push(x, y + 1)
        }
        return IntRect(x0, y0, x1 + 1, y1 + 1) to visited
    }

    companion object {
        const val MODE_MARQUEE = 0
        const val MODE_WAND = 1
        const val MODE_BRUSH = 2
        const val MODE_COLOR = 3
    }
}
