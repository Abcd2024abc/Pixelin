package com.pixelin.editor.core.render

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.withSave
import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.document.PixelDocument

/** Builds the dashed marching-ants outline for the document selection. */
class SelectionOutline {

    var density: Float = 1f
    private val dark = Paint().apply {
        isAntiAlias = false
        style = Paint.Style.STROKE
        color = 0xFF000000.toInt()
    }
    private val light = Paint().apply {
        isAntiAlias = false
        style = Paint.Style.STROKE
        color = 0xFFFFFFFF.toInt()
    }

    private var cacheDoc: PixelDocument? = null
    private var cacheRevision = -1
    private var lastMaskBuildAt = 0L
    private var lastBuildMs = 0L
    private val reusablePath = Path()
    private val edgeTable = EdgeTable()
    private var dashDark: DashPathEffect? = null
    private var dashLight: DashPathEffect? = null
    private var dashWidth = Float.NaN
    private var dashLength = Float.NaN
    private var dashPhase = Float.NaN

    fun hasSelection(doc: PixelDocument?): Boolean = doc?.selection != null

    /** Draws the outline with width and dash length held constant in screen pixels. */
    fun draw(canvas: Canvas, doc: PixelDocument, vp: Viewport, phaseScreenPx: Float) {
        val path = pathFor(doc) ?: return
        val scale = vp.scale.coerceAtLeast(0.01f)
        val width = 1.6f * density / scale
        val dash = 4f * density / scale
        val phase = (phaseScreenPx / scale) % (dash * 2f)
        if (width != dashWidth || dash != dashLength || phase != dashPhase) {
            dashDark = DashPathEffect(floatArrayOf(dash, dash), phase)
            dashLight = DashPathEffect(floatArrayOf(dash, dash), phase + dash)
            dashWidth = width
            dashLength = dash
            dashPhase = phase
        }
        dark.strokeWidth = width
        light.strokeWidth = width
        dark.pathEffect = dashDark
        light.pathEffect = dashLight
        canvas.withSave {
            translate(vp.offsetX, vp.offsetY)
            scale(scale, scale)
            drawPath(path, dark)
            drawPath(path, light)
        }
    }


    /** Returns a cached path, rebuilt when the document or selection revision changes. */
    private fun pathFor(doc: PixelDocument): Path? {
        val sel = doc.selection ?: return null
        val mask = doc.selectionMask
        val revision = doc.selectionRevision
        if (cacheDoc === doc && cacheRevision == revision) return reusablePath
        val isRect = mask == null || doc.selectionIsRect
        val now = android.os.SystemClock.uptimeMillis()
        if (!isRect && cacheDoc === doc && now - lastMaskBuildAt < rebuildIntervalMs()) {
            return reusablePath
        }

        val path = reusablePath
        path.reset()
        if (isRect) {
            path.addRect(
                sel.left.toFloat(), sel.top.toFloat(),
                sel.right.toFloat(), sel.bottom.toFloat(),
                Path.Direction.CW,
            )
        } else {
            val startedAt = android.os.SystemClock.uptimeMillis()
            traceMask(mask, doc.width, doc.height, sel, path, edgeTable)
            lastBuildMs = android.os.SystemClock.uptimeMillis() - startedAt
            lastMaskBuildAt = android.os.SystemClock.uptimeMillis()
        }
        cacheDoc = doc
        cacheRevision = revision
        return path
    }

    /** Slows mask rebuilds after a costly trace to protect the frame budget. */
    private fun rebuildIntervalMs(): Long =
        if (lastBuildMs >= LARGE_OUTLINE_MS) SLOW_REBUILD_MS else FAST_REBUILD_MS

    private companion object {
        const val FAST_REBUILD_MS = 33L
        const val SLOW_REBUILD_MS = 80L
        const val LARGE_OUTLINE_MS = 4L
    }

    private fun traceMask(
        mask: BooleanArray,
        w: Int,
        h: Int,
        bounds: IntRect,
        out: Path,
        table: EdgeTable,
    ) {
        val x0 = bounds.left.coerceIn(0, w)
        val x1 = bounds.right.coerceIn(0, w)
        val y0 = bounds.top.coerceIn(0, h)
        val y1 = bounds.bottom.coerceIn(0, h)
        if (x1 <= x0 || y1 <= y0) return

        fun on(x: Int, y: Int): Boolean =
            x in 0 until w && y in 0 until h && mask[y * w + x]

        val vw = w + 1
        table.clear()
        for (y in y0 until y1) {
            val row = y * w
            for (x in x0 until x1) {
                if (!mask[row + x]) continue
                if (!on(x, y - 1)) table.add(x, y, x + 1, y, vw)              
                if (!on(x, y + 1)) table.add(x + 1, y + 1, x, y + 1, vw)      
                if (!on(x - 1, y)) table.add(x, y + 1, x, y, vw)              
                if (!on(x + 1, y)) table.add(x + 1, y, x + 1, y + 1, vw)      
            }
        }
        if (table.isEmpty) return

        val guardLimit = 1 shl 22
        table.forEachHead { from ->
            while (table.hasEdge(from)) {
                var curX = from % vw
                var curY = from / vw
                out.moveTo(curX.toFloat(), curY.toFloat())
                val startX = curX
                val startY = curY
                var prevDx = Int.MIN_VALUE
                var prevDy = Int.MIN_VALUE
                var guard = 0
                while (guard++ < guardLimit) {
                    val next = table.pop(curY * vw + curX)
                    if (next < 0) break
                    val nx = next % vw
                    val ny = next / vw
                    val dx = nx - curX
                    val dy = ny - curY
                    if (dx != prevDx || dy != prevDy) {
                        out.lineTo(curX.toFloat(), curY.toFloat())
                        prevDx = dx
                        prevDy = dy
                    }
                    curX = nx
                    curY = ny
                    if (curX == startX && curY == startY) break
                }
                out.lineTo(curX.toFloat(), curY.toFloat())
                out.close()
            }
        }
    }

    private class EdgeTable {
        private var cap = 1 shl 12
        private var keys = IntArray(cap)
        private var heads = IntArray(cap)
        private var edgeTo = IntArray(1 shl 12)
        private var edgeNext = IntArray(1 shl 12)
        private var edgeCount = 0
        private var vertexCount = 0

        init {
            java.util.Arrays.fill(heads, -1)
        }

        fun clear() {
            java.util.Arrays.fill(keys, 0)
            java.util.Arrays.fill(heads, -1)
            edgeCount = 0
            vertexCount = 0
        }

        val isEmpty: Boolean get() = edgeCount == 0

        fun add(ax: Int, ay: Int, bx: Int, by: Int, vw: Int) {
            val from = ay * vw + ax
            val to = by * vw + bx
            if ((vertexCount + 1) * 10 >= cap * 6) rehash(cap shl 1)
            var i = (from * 0x9E3779B1.toInt()) and (cap - 1)
            while (true) {
                val k = keys[i]
                if (k == 0) {
                    keys[i] = from + 1
                    heads[i] = newEdge(to, -1)
                    vertexCount++
                    return
                }
                if (k == from + 1) {
                    heads[i] = newEdge(to, heads[i])
                    return
                }
                i = (i + 1) and (cap - 1)
            }
        }

        fun hasEdge(from: Int): Boolean {
            val slot = slotOf(from)
            return slot >= 0 && heads[slot] >= 0
        }

        fun pop(from: Int): Int {
            val slot = slotOf(from)
            if (slot < 0) return -1
            val head = heads[slot]
            if (head < 0) return -1
            heads[slot] = edgeNext[head]
            return edgeTo[head]
        }

        fun forEachHead(block: (Int) -> Unit) {
            for (i in 0 until cap) {
                if (keys[i] != 0 && heads[i] >= 0) block(keys[i] - 1)
            }
        }

        private fun slotOf(from: Int): Int {
            var i = (from * 0x9E3779B1.toInt()) and (cap - 1)
            while (true) {
                val k = keys[i]
                if (k == 0) return -1
                if (k == from + 1) return i
                i = (i + 1) and (cap - 1)
            }
        }

        private fun newEdge(to: Int, next: Int): Int {
            if (edgeCount == edgeTo.size) {
                val capacity = edgeTo.size shl 1
                edgeTo = edgeTo.copyOf(capacity)
                edgeNext = edgeNext.copyOf(capacity)
            }
            edgeTo[edgeCount] = to
            edgeNext[edgeCount] = next
            return edgeCount++
        }

        private fun rehash(newCap: Int) {
            val oldKeys = keys
            val oldHeads = heads
            keys = IntArray(newCap)
            heads = IntArray(newCap)
            java.util.Arrays.fill(heads, -1)
            cap = newCap
            for (i in oldKeys.indices) {
                val k = oldKeys[i]
                if (k == 0) continue
                var j = ((k - 1) * 0x9E3779B1.toInt()) and (cap - 1)
                while (keys[j] != 0) j = (j + 1) and (cap - 1)
                keys[j] = k
                heads[j] = oldHeads[i]
            }
        }
    }
}
