package com.pixelin.editor.core.tools.plugin

import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.document.PixelLayer
import com.pixelin.editor.core.render.PixelPainter
import com.pixelin.editor.core.tools.PixelAlgorithms
import kotlin.math.abs

/** Two-stage isometric plane: base vector, then depth along the iso axis. */
class IsoPlanePlugin : ToolPlugin {

    private var stage = 0
    private var originX = 0
    private var originY = 0
    private var dx = 0
    private var dy = 0
    private var z = 0
    private var gestureStartX = 0
    private var gestureStartY = 0
    private var base: IntArray? = null
    private var active = false
    private val preview = PreviewDirty()

    /** Begins a gesture; stage 0 resets origin and depth before snapshotting. */
    override fun begin(ctx: StrokeContext, x: Int, y: Int): StrokeResult {
        base = base ?: (ctx.baseSnapshot ?: ctx.layer.copyPixels())
        if (stage == 0) {
            originX = x; originY = y
            dx = 0; dy = 0; z = 0
            preview.reset()
        }
        gestureStartX = x
        gestureStartY = y
        active = true
        return ToolPlugin.NONE
    }

    /** Projects the drag onto the iso depth axis with the sqrt5 basis. */
    override fun move(ctx: StrokeContext, x: Int, y: Int): StrokeResult {
        if (!active) return ToolPlugin.NONE
        when (stage) {
            0 -> {
                dx = x - gestureStartX
                dy = y - gestureStartY
            }
            else -> {
                val px = (x - gestureStartX).toFloat()
                val py = (y - gestureStartY).toFloat()
                var zx = if (dy < 0) -1f else 1f
                var zy = -(if (dx > 0) 1f else -1f)
                if (abs(zx - zy) >= 0.005f) {
                    zx = -zx
                    zy = -zy
                }
                val sqrt5 = (Math.sqrt(5.0) / 5.0).toFloat()
                z = (px * zx * 2f * sqrt5 + py * zy * sqrt5).toInt()
            }
        }
        return redraw(ctx)
    }

    override fun end(): StrokeResult {
        if (!active) return ToolPlugin.NONE
        val dragged = if (stage == 0) dx != 0 || dy != 0 else z != 0
        if (dragged) {
            stage = (stage + 1) % 2
            if (stage == 0) {
                base = null
                preview.reset()
            }
        }
        active = false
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
        stage = 0
        dx = 0; dy = 0; z = 0
        preview.reset()
    }

    private fun redraw(ctx: StrokeContext): StrokeResult {
        val cel = ctx.layer
        preview.restore(cel, base)
        val pts = PixelAlgorithms.cubeIsometric(originX, originY, dx, dy, z, 0)
        val drawn = PixelPainter.stampPolyline(
            cel.pixels, cel.width, cel.height, pts, ctx.brushSize, ctx.color,
        )
        val dirty = preview.commit(drawn)
        if (dirty.isEmpty) return ToolPlugin.NONE
        cel.markDirty(dirty)
        return StrokeResult(dirty, true)
    }
}
