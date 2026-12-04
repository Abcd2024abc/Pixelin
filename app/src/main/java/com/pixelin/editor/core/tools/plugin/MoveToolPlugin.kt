package com.pixelin.editor.core.tools.plugin

import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.document.PixelLayer

/** Moves the whole layer or just the selection and republishes the mask. */
class MoveToolPlugin(private val sink: SelectionSink? = null) : ToolPlugin {

    private var base: IntArray? = null
    private var active = false
    private var startX = 0
    private var startY = 0
    private var selRect: IntRect? = null
    private var selMask: BooleanArray? = null
    private var contentBounds: IntRect = IntRect.EMPTY
    private val preview = PreviewDirty()
    private var movedMask: BooleanArray? = null
    private var movedMaskBounds: IntRect = IntRect.EMPTY
    private var maskPublished = false

    override fun begin(ctx: StrokeContext, x: Int, y: Int): StrokeResult {
        base = ctx.baseSnapshot ?: ctx.layer.copyPixels()
        startX = x; startY = y
        selRect = ctx.selection
        selMask = ctx.selectionMask?.copyOf()
        contentBounds = contentBoundsOf(ctx.layer)
        preview.reset()
        movedMask = null
        movedMaskBounds = IntRect.EMPTY
        maskPublished = false
        active = true
        return ToolPlugin.NONE
    }

    override fun move(ctx: StrokeContext, x: Int, y: Int): StrokeResult {
        if (!active) return ToolPlugin.NONE
        val src = base ?: return ToolPlugin.NONE
        val cel = ctx.layer
        if (src.size != cel.pixels.size) return ToolPlugin.NONE
        val dx = x - startX
        val dy = y - startY
        val sel = selRect
        preview.restore(cel, src)
        val region = if (sel == null) {
            translateWhole(cel, src, dx, dy)
        } else {
            translateSelection(cel, src, sel, selMask, dx, dy)
        }
        val dirty = preview.commit(region)
        cel.markDirty(dirty)
        if (sel == null) return StrokeResult(dirty, true)

        publishMoved(cel, sel, selMask, dx, dy)
        return StrokeResult(dirty, true)
    }

    override fun end(): StrokeResult {
        active = false
        base = null
        selRect = null
        selMask = null
        preview.reset()
        movedMask = null
        movedMaskBounds = IntRect.EMPTY
        maskPublished = false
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
        selRect = null
        selMask = null
        preview.reset()
        movedMask = null
        movedMaskBounds = IntRect.EMPTY
        maskPublished = false
    }

    private fun contentBoundsOf(layer: PixelLayer): IntRect {
        val w = layer.width
        val h = layer.height
        val px = layer.pixels
        var l = Int.MAX_VALUE
        var t = Int.MAX_VALUE
        var r = Int.MIN_VALUE
        var b = Int.MIN_VALUE
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if ((px[row + x] ushr 24) != 0) {
                    if (x < l) l = x
                    if (x > r) r = x
                    if (y < t) t = y
                    if (y > b) b = y
                }
            }
        }
        if (r < l) return IntRect.EMPTY
        return IntRect(l, t, r + 1, b + 1)
    }

    private fun translateWhole(cel: PixelLayer, src: IntArray, dx: Int, dy: Int): IntRect {
        val w = cel.width
        val h = cel.height
        val content = contentBounds
        if (content.isEmpty) return IntRect.EMPTY
        val moved = IntRect(content.left + dx, content.top + dy, content.right + dx, content.bottom + dy)
        val region = content.union(moved).clampTo(w, h)
        if (region.isEmpty) return IntRect.EMPTY
        for (y in region.top until region.bottom) {
            val row = y * w
            val sy = y - dy
            for (x in region.left until region.right) {
                val sx = x - dx
                cel.pixels[row + x] = if (sx in 0 until w && sy in 0 until h) src[sy * w + sx] else 0
            }
        }
        return region
    }

    /** Clears the selected pixels first, then writes them back offset so content cannot smear. */
    private fun translateSelection(
        cel: PixelLayer,
        src: IntArray,
        sel: IntRect,
        mask: BooleanArray?,
        dx: Int,
        dy: Int,
    ): IntRect {
        val w = cel.width
        val h = cel.height
        val r = sel.clampTo(w, h)
        if (r.isEmpty) return IntRect.EMPTY
        val moved = IntRect(r.left + dx, r.top + dy, r.right + dx, r.bottom + dy)
        val region = r.union(moved).clampTo(w, h)
        if (region.isEmpty) return IntRect.EMPTY
        val pixels = cel.pixels
        for (y in r.top until r.bottom) {
            val row = y * w
            for (x in r.left until r.right) {
                val i = row + x
                if (mask != null && (i >= mask.size || !mask[i])) continue
                pixels[i] = 0
            }
        }
        for (y in r.top until r.bottom) {
            val row = y * w
            for (x in r.left until r.right) {
                val i = row + x
                if (mask != null && (i >= mask.size || !mask[i])) continue
                val tx = x + dx
                val ty = y + dy
                if (tx !in 0 until w || ty !in 0 until h) continue
                pixels[ty * w + tx] = src[i]
            }
        }
        return region
    }

    /** Republishes the mask at the moved position, clearing the previously moved area. */
    private fun publishMoved(
        cel: PixelLayer,
        sel: IntRect,
        mask: BooleanArray?,
        dx: Int,
        dy: Int,
    ) {
        val s = sink ?: return
        val w = cel.width
        val h = cel.height
        val moved = IntRect(sel.left + dx, sel.top + dy, sel.right + dx, sel.bottom + dy)
        if (mask == null) {
            s.selectRect(moved)
            return
        }
        val nm = movedMask ?: BooleanArray(w * h).also { movedMask = it }
        val prev = movedMaskBounds
        if (!prev.isEmpty) {
            for (y in prev.top until prev.bottom) {
                val row = y * w
                val from = row + prev.left
                java.util.Arrays.fill(nm, from, from + prev.width, false)
            }
        }
        val r = sel.clampTo(w, h)
        for (y in r.top until r.bottom) {
            val row = y * w
            for (x in r.left until r.right) {
                val i = row + x
                if (i >= mask.size || !mask[i]) continue
                val tx = x + dx
                val ty = y + dy
                if (tx !in 0 until w || ty !in 0 until h) continue
                nm[ty * w + tx] = true
            }
        }
        movedMaskBounds = moved.clampTo(w, h)
        val maskDirty = if (maskPublished) prev.union(movedMaskBounds) else null
        maskPublished = true
        s.selectMask(nm, moved, maskDirty)
    }
}
