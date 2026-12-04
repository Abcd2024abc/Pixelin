package com.pixelin.editor.core.render

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import androidx.core.graphics.withSave
import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.document.PixelDocument

/** How the area behind the document is painted. */
enum class BackgroundMode { CHECKERED, SOLID, TRANSPARENT }

/** Backdrop appearance: checker cell size in screen pixels and its two colors. */
data class CanvasBackground(
    val mode: BackgroundMode = BackgroundMode.CHECKERED,
    val cell: Int = 8,
    val color1: Int = 0xFF2A2E38.toInt(),
    val color2: Int = 0xFF23262E.toInt(),
    val solidColor: Int = 0xFF1B1F27.toInt(),
)

/** Grid overlay options; the min-zoom fields are compared against viewport scale. */
data class CanvasGrid(
    val pixelGrid: Boolean = true,
    val pixelGridMinZoom: Float = 6f,
    val gridSize: Int = 8,
    val gridVisible: Boolean = false,
    val gridMinZoom: Float = 2f,
    val gridColor: Int = 0x66FFFFFF,
    val pixelGridColor: Int = 0x22FFFFFF,
)

const val SELECTION_MASK_SELECTED = "SELECTED"
const val SELECTION_MASK_UNSELECTED = "UNSELECTED"
const val SELECTION_MASK_OFF = "OFF"

/** Everything one draw pass needs: document, viewport, cursor and overlay toggles. */
class CanvasScene(
    var document: PixelDocument,
    val viewport: Viewport,
    var frameIndex: Int = 0,
    var cursorX: Int = -1,
    var cursorY: Int = -1,
    var brushSize: Int = 1,
    var roundBrush: Boolean = false,
    var selectionMaskMode: String = SELECTION_MASK_SELECTED,
    var background: CanvasBackground = CanvasBackground(),
    var grid: CanvasGrid = CanvasGrid(),
    var onionSkin: Boolean = false,
    var backgroundColor: Int = 0xFF0E1015.toInt(),
)

/** Draws content through an optional RenderNode, then overlays in screen space. */
class CanvasSceneRenderer {

    private val compositor: Compositor? =
        if (USE_RENDER_NODE_COMPOSITOR && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            RenderNodeCompositor()
        } else {
            null
        }

    companion object {
        private const val USE_RENDER_NODE_COMPOSITOR = true
    }

    private val layerPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }

    private val onionPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
    }

    private val solidPaint = Paint().apply { isAntiAlias = false }
    private val linePaint = Paint().apply {
        isAntiAlias = false
        style = Paint.Style.STROKE
    }

    private val cursorPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
    }


    private var maskBitmap: Bitmap? = null
    private var maskRevision = -1
    private var maskInvert = false
    private val maskPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        colorFilter = PorterDuffColorFilter(0x4066E0C8, PorterDuff.Mode.SRC_IN)
    }


    private val gridCache = HashMap<Int, FloatArray>()
    private var gridCacheW = -1
    private var gridCacheH = -1
    private var checkerCell = -1
    private var checkerColor1 = 0
    private var checkerColor2 = 0
    private var checkerPaint: Paint? = null

    fun invalidate() {
        compositor?.invalidate()
    }

    fun draw(canvas: Canvas, scene: CanvasScene) {
        val doc = scene.document
        val vp = scene.viewport
        canvas.drawColor(scene.backgroundColor)
        canvas.withSave {
            translate(vp.offsetX, vp.offsetY)
            scale(vp.scale, vp.scale)
            withClip(0f, 0f, doc.width.toFloat(), doc.height.toFloat()) {
                val gpu = compositor
                if (gpu != null && canvas.isHardwareAccelerated && doc.width > 0 && doc.height > 0) {
                    gpu.drawContent(this, doc.width, doc.height) { target ->
                        drawContent(target, scene)
                    }
                } else {
                    drawContent(this, scene)
                }
            }
            drawOverlay(this, scene)
        }
    }


    private fun drawContent(canvas: Canvas, scene: CanvasScene) {
        val doc = scene.document
        val w = doc.width.toFloat()
        val h = doc.height.toFloat()

        when (scene.background.mode) {
            BackgroundMode.CHECKERED -> canvas.drawRect(0f, 0f, w, h, checkerPaintFor(scene.background))
            BackgroundMode.SOLID -> {
                solidPaint.color = scene.background.solidColor
                canvas.drawRect(0f, 0f, w, h, solidPaint)
            }
            BackgroundMode.TRANSPARENT -> Unit
        }

        if (scene.onionSkin && scene.frameIndex > 0) {
            drawFrame(canvas, doc, scene.frameIndex - 1, 0.28f)
        }

        drawFrame(canvas, doc, scene.frameIndex, 1f)
    }

    private fun drawFrame(canvas: Canvas, doc: PixelDocument, frameIndex: Int, alphaScale: Float) {
        if (frameIndex !in 0 until doc.frameCount) return
        doc.frames[frameIndex].cels.forEachIndexed { index, cel ->
            if (doc.layers.getOrNull(index) == null) return@forEachIndexed
            if (!doc.effectiveVisible(index)) return@forEachIndexed
            cel.syncBitmap()
            val alpha = (doc.effectiveOpacity(index) * alphaScale * 255f).toInt().coerceIn(0, 255)
            val paint = if (alphaScale >= 1f) layerPaint else onionPaint
            paint.alpha = alpha
            canvas.drawBitmap(cel.bitmap, 0f, 0f, paint)
        }
    }

    private fun checkerPaintFor(background: CanvasBackground): Paint {
        val cell = background.cell.coerceIn(1, 64)
        if (checkerPaint == null || checkerCell != cell ||
            checkerColor1 != background.color1 || checkerColor2 != background.color2
        ) {
            val tile = createBitmap(cell * 2, cell * 2, Bitmap.Config.ARGB_8888)
            val c = Canvas(tile)
            c.drawColor(background.color1)
            val p = Paint().apply { color = background.color2 }
            c.drawRect(0f, 0f, cell.toFloat(), cell.toFloat(), p)
            c.drawRect(cell.toFloat(), cell.toFloat(), (cell * 2).toFloat(), (cell * 2).toFloat(), p)
            checkerPaint = Paint().apply {
                shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                isAntiAlias = false
                isFilterBitmap = false
            }
            checkerCell = cell
            checkerColor1 = background.color1
            checkerColor2 = background.color2
        }
        return checkerPaint!!
    }


    private fun drawOverlay(canvas: Canvas, scene: CanvasScene) {
        val doc = scene.document
        val vp = scene.viewport
        val scale = vp.scale.coerceAtLeast(0.01f)

        drawSelectionMask(canvas, scene)

        val grid = scene.grid
        if (grid.pixelGrid && scale >= grid.pixelGridMinZoom) {
            drawGrid(canvas, doc, scale, step = 1, color = grid.pixelGridColor)
        }
        if (grid.gridVisible && grid.gridSize > 0 && scale >= grid.gridMinZoom) {
            drawGrid(canvas, doc, scale, step = grid.gridSize, color = grid.gridColor)
        }

        linePaint.color = 0xFF3A4152.toInt()
        linePaint.strokeWidth = 2f / scale
        canvas.drawRect(0f, 0f, doc.width.toFloat(), doc.height.toFloat(), linePaint)

        if (scene.cursorX >= 0 && scene.cursorY >= 0) {
            val half = (scene.brushSize - 1) / 2
            val l = (scene.cursorX - half).toFloat()
            val t = (scene.cursorY - half).toFloat()
            val r = (scene.cursorX - half + scene.brushSize).toFloat()
            val b = (scene.cursorY - half + scene.brushSize).toFloat()
            val c = RectF(l, t, r, b)
            val edge = 1f / scale
            val outer = RectF(l - edge, t - edge, r + edge, b + edge)
            cursorPaint.color = 0xFFFFFFFF.toInt()
            cursorPaint.strokeWidth = 1.5f / scale
            if (scene.roundBrush) canvas.drawOval(c, cursorPaint) else canvas.drawRect(c, cursorPaint)
            cursorPaint.color = 0xCC000000.toInt()
            if (scene.roundBrush) canvas.drawOval(outer, cursorPaint) else canvas.drawRect(outer, cursorPaint)
        }
    }

    private fun drawSelectionMask(canvas: Canvas, scene: CanvasScene) {
        if (scene.selectionMaskMode == SELECTION_MASK_OFF) return
        val doc = scene.document
        val sel = doc.selection ?: return
        val invert = scene.selectionMaskMode == SELECTION_MASK_UNSELECTED
        val mask = doc.selectionMask
        if (mask != null && !doc.selectionIsRect) {
            val bmp = maskBitmapFor(doc, mask, invert) ?: return
            canvas.drawBitmap(bmp, Rect(0, 0, doc.width, doc.height), maskDst(doc), maskPaint)
            return
        }

        if (!invert) {
            canvas.drawRect(docRect(sel), maskPaint)
            return
        }
        val w = doc.width
        val h = doc.height
        canvas.drawRect(docRect(IntRect(0, 0, w, sel.top)), maskPaint)
        canvas.drawRect(docRect(IntRect(0, sel.bottom, w, h)), maskPaint)
        canvas.drawRect(docRect(IntRect(0, sel.top, sel.left, sel.bottom)), maskPaint)
        canvas.drawRect(docRect(IntRect(sel.right, sel.top, w, sel.bottom)), maskPaint)
    }

    private fun docRect(r: IntRect): RectF =
        RectF(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())

    private fun maskDst(doc: PixelDocument): RectF =
        RectF(0f, 0f, doc.width.toFloat(), doc.height.toFloat())

    /** Caches the mask bitmap by selectionRevision and patches only the dirty rectangle. */
    private fun maskBitmapFor(doc: PixelDocument, mask: BooleanArray, invert: Boolean): Bitmap? {
        val w = doc.width
        val h = doc.height
        if (mask.size != w * h) return null
        val revision = doc.selectionRevision
        val existing = maskBitmap
        val reusable = existing != null && existing.width == w && existing.height == h && maskInvert == invert
        if (reusable && maskRevision == revision) return existing

        val patch = doc.selectionDirty.takeIf { doc.selectionDirtyRevision == revision }
        if (reusable && patch != null && !patch.isEmpty) {
            val r = patch.clampTo(w, h)
            val rw = r.width
            val rh = r.height
            if (rw > 0 && rh > 0) {
                val buf = IntArray(rw * rh)
                for (row in 0 until rh) {
                    val src = (r.top + row) * w + r.left
                    val dst = row * rw
                    for (col in 0 until rw) {
                        val on = if (invert) !mask[src + col] else mask[src + col]
                        buf[dst + col] = if (on) 0xFFFFFFFF.toInt() else 0
                    }
                }
                existing.setPixels(buf, 0, rw, r.left, r.top, rw, rh)
                maskRevision = revision
                return existing
            }
        }

        val pixels = IntArray(w * h)
        for (i in pixels.indices) {
            val on = if (invert) !mask[i] else mask[i]
            pixels[i] = if (on) 0xFFFFFFFF.toInt() else 0
        }
        if (reusable) {
            existing.setPixels(pixels, 0, w, 0, 0, w, h)
            maskRevision = revision
            return existing
        }
        val bmp = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
        maskBitmap = bmp
        maskRevision = revision
        maskInvert = invert
        return bmp
    }

    private fun drawGrid(canvas: Canvas, doc: PixelDocument, scale: Float, step: Int, color: Int) {
        if (step <= 0) return
        val lines = gridLines(doc.width, doc.height, step)
        if (lines.isEmpty()) return
        linePaint.color = color
        linePaint.strokeWidth = 1f / scale
        canvas.drawLines(lines, linePaint)
    }

    private fun gridLines(w: Int, h: Int, step: Int): FloatArray {
        val cached = gridCache[step]
        if (cached != null && gridCacheW == w && gridCacheH == h) return cached
        if (gridCacheW != w || gridCacheH != h) {
            gridCache.clear()
            gridCacheW = w
            gridCacheH = h
        }
        val nx = w / step + 1
        val ny = h / step + 1
        val lines = FloatArray((nx + ny) * 4)
        var i = 0
        var x = 0
        while (x <= w) {
            lines[i++] = x.toFloat()
            lines[i++] = 0f
            lines[i++] = x.toFloat()
            lines[i++] = h.toFloat()
            x += step
        }
        var y = 0
        while (y <= h) {
            lines[i++] = 0f
            lines[i++] = y.toFloat()
            lines[i++] = w.toFloat()
            lines[i++] = y.toFloat()
            y += step
        }
        gridCache[step] = lines
        return lines
    }


    private interface Compositor {
        fun invalidate()
        fun drawContent(canvas: Canvas, docWidth: Int, docHeight: Int, content: (Canvas) -> Unit)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private class RenderNodeCompositor : Compositor {
        private val node = android.graphics.RenderNode("pixel-canvas")
        private var recorded = false
        private var nodeWidth = -1
        private var nodeHeight = -1

        override fun invalidate() {
            recorded = false
        }

        override fun drawContent(
            canvas: Canvas,
            docWidth: Int,
            docHeight: Int,
            content: (Canvas) -> Unit,
        ) {
            if (!recorded || nodeWidth != docWidth || nodeHeight != docHeight) {
                node.setPosition(0, 0, docWidth, docHeight)
                val recording = node.beginRecording(docWidth, docHeight)
                content(recording)
                node.endRecording()
                recorded = true
                nodeWidth = docWidth
                nodeHeight = docHeight
            }
            canvas.drawRenderNode(node)
        }
    }
}
