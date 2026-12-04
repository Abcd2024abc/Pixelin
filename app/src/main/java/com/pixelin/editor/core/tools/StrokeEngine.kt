package com.pixelin.editor.core.tools

import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.document.PixelDocument
import com.pixelin.editor.core.document.PixelLayer
import com.pixelin.editor.core.edit.EditOps
import com.pixelin.editor.core.render.ColorBlend
import com.pixelin.editor.core.render.PixelPainter
import com.pixelin.editor.core.tools.plugin.IsoCubePlugin
import com.pixelin.editor.core.tools.plugin.IsoPlanePlugin
import com.pixelin.editor.core.tools.plugin.LineToolsPlugin
import com.pixelin.editor.core.tools.plugin.MoveToolPlugin
import com.pixelin.editor.core.tools.plugin.SelectToolPlugin
import com.pixelin.editor.core.tools.plugin.SelectionSink
import com.pixelin.editor.core.tools.plugin.ShapeToolPlugin
import com.pixelin.editor.core.tools.plugin.StrokeContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class ToolGroup { BRUSH, ERASER, FILL, PICK, SELECT, MOVE, TEXT, ISO, LINE, SHAPE }

/** Interaction route that decides which plugin drives the gesture. */
enum class ToolRoute {
    FREEHAND,

    MOVE,

    SELECTION,

    LINE,

    SHAPE,

    ISO_CUBE,

    ISO_PLANE,

    PICK,

    TEXT,
}

/** Every tool, mapped to its toolbar group and gesture route. */
enum class ToolId(val group: ToolGroup, val route: ToolRoute) {
    PEN(ToolGroup.BRUSH, ToolRoute.FREEHAND),
    RAINBOW(ToolGroup.BRUSH, ToolRoute.FREEHAND),
    SPRAY(ToolGroup.BRUSH, ToolRoute.FREEHAND),
    STAMP(ToolGroup.BRUSH, ToolRoute.FREEHAND),
    TOGGLE(ToolGroup.BRUSH, ToolRoute.FREEHAND),
    ERASER(ToolGroup.ERASER, ToolRoute.FREEHAND),
    FILL(ToolGroup.FILL, ToolRoute.FREEHAND),
    GRADIENT(ToolGroup.FILL, ToolRoute.FREEHAND),
    PICK(ToolGroup.PICK, ToolRoute.PICK),
    MARQUEE(ToolGroup.SELECT, ToolRoute.SELECTION),
    MAGIC_WAND(ToolGroup.SELECT, ToolRoute.SELECTION),

    SELECT_COLOR(ToolGroup.SELECT, ToolRoute.SELECTION),
    SELECT_BRUSH(ToolGroup.SELECT, ToolRoute.SELECTION),
    MOVE(ToolGroup.MOVE, ToolRoute.MOVE),
    TEXT(ToolGroup.TEXT, ToolRoute.TEXT),
    ISO_LINE(ToolGroup.ISO, ToolRoute.LINE),
    ISO_VERTICAL(ToolGroup.ISO, ToolRoute.LINE),
    ISO_HORIZONTAL(ToolGroup.ISO, ToolRoute.LINE),
    ISO_PLANE(ToolGroup.ISO, ToolRoute.ISO_PLANE),
    ISO_CUBE(ToolGroup.ISO, ToolRoute.ISO_CUBE),
    LINE(ToolGroup.LINE, ToolRoute.LINE),
    ARC(ToolGroup.LINE, ToolRoute.LINE),
    CURVE(ToolGroup.LINE, ToolRoute.LINE),
    RECT(ToolGroup.SHAPE, ToolRoute.SHAPE),
    ELLIPSE(ToolGroup.SHAPE, ToolRoute.SHAPE),
    CIRCLE(ToolGroup.SHAPE, ToolRoute.SHAPE),
    POLYGON(ToolGroup.SHAPE, ToolRoute.SHAPE),
    ;

    val isSelection: Boolean get() = route == ToolRoute.SELECTION
    val paints: Boolean
        get() = route != ToolRoute.PICK && route != ToolRoute.SELECTION && route != ToolRoute.TEXT
}

/** Routes begin/move/end gesture calls to the plugin for the current tool. */
class StrokeEngine(private val document: PixelDocument) {


    private val isoCubePlugin = IsoCubePlugin()
    private val isoToolsPlugin = IsoPlanePlugin()
    private val shapePlugin = ShapeToolPlugin()
    private val lineToolsPlugin = LineToolsPlugin()
    private val selectionSink = object : SelectionSink {
        override fun selectRect(rect: IntRect) = document.setSelection(rect)
        override fun selectMask(mask: BooleanArray?, bounds: IntRect, dirty: IntRect?) =
            document.setSelectionMask(mask, bounds, dirty)
        override fun clearSelection() = document.setSelection(null)
        override fun onColorSampled(color: Int) {
            onSelectionColorSampled?.invoke(color)
        }
    }
    private val movePlugin = MoveToolPlugin(selectionSink)
    private val selectPlugin = SelectToolPlugin(selectionSink)
    private val strokeCtx = StrokeContext(
        layer = document.activeCel(),
        color = 0xFF000000.toInt(),
        secondaryColor = 0xFFFFFFFF.toInt(),
        brushSize = 1,
        shapeFilled = false,
        perfectPixel = true,
    )


    var tool: ToolId = ToolId.PEN
    var color: Int = 0xFF000000.toInt()
    var secondaryColor: Int = 0xFFFFFFFF.toInt()
    var brushSize: Int = 1
    var shapeFilled: Boolean = false
    var perfectPixel: Boolean = true
    var tolerance: Int = 0
    var roundBrush: Boolean = false
    var selectionSubtract: Boolean = false
    var onSelectionColorSampled: ((Int) -> Unit)? = null
    var lineSnapMode: PixelAlgorithms.LineSnap = PixelAlgorithms.LineSnap.FREE


    /** Dirty rect of the gesture just ended; callers must repaint it. */
    var dirty: IntRect = IntRect.EMPTY
        private set

    private var strokeDirty: IntRect = IntRect.EMPTY
    private var active = false
    private var layerIndex = 0
    private var frameIndex = 0
    private var base: IntArray? = null
    private var baseCel: PixelLayer? = null
    private var startX = 0
    private var startY = 0
    private var prevX = 0
    private var prevY = 0
    private var prevPrevX = 0
    private var prevPrevY = 0
    private var lastTravelled = 0f
    private var rainbowHue = 0f
    private var sprayTick = 0
    private var strokeStartHue = 0f
    private var travelled = 0f
    private val rng = Random(1337)
    val activeLayerIndex: Int get() = layerIndex

    fun strokeSnapshot(): IntArray? = base

    fun strokeBounds(): IntRect = strokeDirty

    private val paintColor: Int
        get() = if (tool == ToolId.ERASER) 0x00000000 else color


    /** Starts a gesture at canvas coordinates; returns false when the press is not consumed. */
    fun begin(x: Int, y: Int): Boolean {
        layerIndex = document.activeLayerIndex
        frameIndex = document.activeFrameIndex
        val cel = document.activeCel()
        strokeDirty = IntRect.EMPTY

        if (tool.paints) {
            base = cel.copyPixels()
            baseCel = cel
        }

        when (tool.route) {
            ToolRoute.PICK, ToolRoute.TEXT -> return false

            ToolRoute.MOVE -> {
                active = true
                movePlugin.begin(fillCtx(cel), x, y)
                dirty = IntRect.EMPTY
                return true
            }

            ToolRoute.SELECTION -> {
                selectPlugin.setMode(selectionModeOf(tool))
                active = true
                selectPlugin.begin(fillCtx(cel), x, y)
                dirty = IntRect.EMPTY
                return true
            }

            ToolRoute.LINE -> {
                lineToolsPlugin.setKind(lineKindOf(tool))
                lineToolsPlugin.snap = lineSnapMode
                active = true
                lineToolsPlugin.begin(fillCtx(cel), x, y)
                dirty = IntRect.EMPTY
                return true
            }

            ToolRoute.SHAPE -> {
                shapePlugin.setShape(shapeOf(tool))
                active = true
                shapePlugin.begin(fillCtx(cel), x, y)
                dirty = IntRect.EMPTY
                return true
            }

            ToolRoute.ISO_CUBE -> {
                active = true
                isoCubePlugin.begin(fillCtx(cel), x, y)
                dirty = IntRect.EMPTY
                return true
            }

            ToolRoute.ISO_PLANE -> {
                active = true
                isoToolsPlugin.begin(fillCtx(cel), x, y)
                dirty = IntRect.EMPTY
                return true
            }

            ToolRoute.FREEHAND -> Unit
        }

        startX = x; startY = y
        prevX = x; prevY = y
        prevPrevX = x; prevPrevY = y
        travelled = 0f
        lastTravelled = 0f
        rainbowHue = 0f
        sprayTick = 0
        strokeStartHue = ColorBlend.rgbToHsv(color)[0]
        active = true
        dirty = IntRect.EMPTY

        when (tool) {
            ToolId.FILL -> {
                val changed = PixelPainter.floodFill(cel.pixels, cel.width, cel.height, x, y, paintColor)
                if (changed) cel.markPixelsChanged()
                dirty = if (changed) document.bounds else IntRect.EMPTY
            }

            ToolId.GRADIENT -> Unit

            ToolId.PEN, ToolId.ERASER, ToolId.RAINBOW, ToolId.STAMP, ToolId.TOGGLE -> {
                stampAt(cel, x, y)
                dirty = IntRect.around(x, y, brushSize + 2)
            }

            ToolId.SPRAY -> {
                sprayTick = SPRAY_INTERVAL - 1
                spray(cel, x, y, force = true)
                dirty = IntRect.around(x, y, brushSize * 3 + 4)
            }

            else -> Unit
        }
        commitDirty(cel)
        return true
    }

    fun move(x: Int, y: Int) {
        if (!active) return
        val cel = document.activeCel()

        when (tool.route) {
            ToolRoute.MOVE -> {
                dirty = movePlugin.move(fillCtx(cel), x, y).dirty
                if (!dirty.isEmpty) {
                    cel.markDirty(dirty)
                    strokeDirty = strokeDirty.union(dirty)
                    document.invalidate(dirty)
                }
            }

            ToolRoute.SELECTION -> selectPlugin.move(fillCtx(cel), x, y)

            ToolRoute.LINE -> {
                dirty = lineToolsPlugin.move(fillCtx(cel), x, y).dirty
                commitDirty(cel)
            }

            ToolRoute.ISO_PLANE -> {
                dirty = isoToolsPlugin.move(fillCtx(cel), x, y).dirty
                commitDirty(cel)
            }

            ToolRoute.SHAPE -> {
                dirty = shapePlugin.move(fillCtx(cel), x, y).dirty
                commitDirty(cel)
            }

            ToolRoute.ISO_CUBE -> {
                dirty = isoCubePlugin.move(fillCtx(cel), x, y).dirty
                commitDirty(cel)
            }

            ToolRoute.FREEHAND -> try {
                moveFreehand(cel, x, y)
            } catch (t: Throwable) {
                android.util.Log.e("PixelStroke", "move failed tool=$tool at ($x,$y)", t)
                val snapshot = base
                if (snapshot != null && snapshot.size == cel.pixels.size) {
                    snapshot.copyInto(cel.pixels)
                    cel.markPixelsChanged()
                }
                active = false
                base = null
                baseCel = null
                document.invalidate()
            }

            ToolRoute.PICK, ToolRoute.TEXT -> Unit
        }
    }

    /** Ends the gesture and leaves the final dirty rect in dirty. */
    fun end() {
        if (!active) return
        when (tool.route) {
            ToolRoute.MOVE -> {
                movePlugin.end()
                active = false
                base = null
                baseCel = null
                dirty = strokeDirty
                document.invalidate()
            }

            ToolRoute.SELECTION -> {
                selectPlugin.end()
                active = false
                base = null
                baseCel = null
                dirty = IntRect.EMPTY
            }

            ToolRoute.LINE -> {
                lineToolsPlugin.end()
                active = false
                base = null
                baseCel = null
                dirty = strokeDirty
                if (!strokeDirty.isEmpty) document.invalidate()
            }

            ToolRoute.ISO_PLANE -> {
                isoToolsPlugin.end()
                active = false
                base = null
                baseCel = null
                dirty = strokeDirty
                if (!strokeDirty.isEmpty) document.invalidate()
            }

            ToolRoute.SHAPE -> {
                shapePlugin.end()
                active = false
                if (tool != ToolId.POLYGON) {
                    base = null
                    baseCel = null
                }
                dirty = strokeDirty
                if (!strokeDirty.isEmpty) document.invalidate()
            }

            ToolRoute.ISO_CUBE -> {
                isoCubePlugin.end()
                active = false
                base = null
                baseCel = null
                dirty = strokeDirty
                if (!strokeDirty.isEmpty) document.invalidate()
            }

            ToolRoute.FREEHAND -> {
                active = false
                base = null
                baseCel = null
                dirty = strokeDirty
                if (!strokeDirty.isEmpty) document.invalidate()
            }

            ToolRoute.PICK, ToolRoute.TEXT -> {
                active = false
            }
        }
    }

    /** Restores the snapshot and clears every plugin's staging state. */
    fun resetStaging() {
        val snapshot = base
        val cel = baseCel
        var restored = false
        if (snapshot != null && cel != null && cel.pixels.size == snapshot.size) {
            snapshot.copyInto(cel.pixels)
            cel.markPixelsChanged()
            restored = true
        }
        active = false
        base = null
        baseCel = null
        strokeDirty = IntRect.EMPTY
        isoCubePlugin.reset()
        selectPlugin.reset()
        movePlugin.reset()
        shapePlugin.reset()
        isoToolsPlugin.reset()
        lineToolsPlugin.reset()
        if (restored) {
            dirty = document.bounds
            document.invalidate()
        }
    }

    /** Aborts the gesture and restores the pre-stroke snapshot. */
    fun cancel() {
        if (!active) return
        val cel = baseCel ?: document.activeCel()
        val snapshot = base
        var restored = false
        if (snapshot != null) {
            cel.restorePixels(snapshot)
            restored = true
        }
        if (movePlugin.cancel(cel)) restored = true
        if (shapePlugin.cancel(cel)) restored = true
        if (lineToolsPlugin.cancel(cel)) restored = true
        if (isoCubePlugin.cancel(cel)) restored = true
        if (isoToolsPlugin.cancel(cel)) restored = true
        active = false
        base = null
        baseCel = null
        strokeDirty = IntRect.EMPTY
        if (restored) document.invalidate()
    }


    private fun selectionModeOf(tool: ToolId): Int = when (tool) {
        ToolId.MARQUEE -> SelectToolPlugin.MODE_MARQUEE
        ToolId.MAGIC_WAND -> SelectToolPlugin.MODE_WAND
        ToolId.SELECT_COLOR -> SelectToolPlugin.MODE_COLOR
        else -> SelectToolPlugin.MODE_BRUSH
    }

    private fun lineKindOf(tool: ToolId): LineToolsPlugin.Kind = when (tool) {
        ToolId.LINE -> LineToolsPlugin.Kind.LINE
        ToolId.ARC -> LineToolsPlugin.Kind.ARC
        ToolId.CURVE -> LineToolsPlugin.Kind.CURVE
        ToolId.ISO_LINE -> LineToolsPlugin.Kind.ISO_LINE
        ToolId.ISO_VERTICAL -> LineToolsPlugin.Kind.ISO_VERTICAL
        else -> LineToolsPlugin.Kind.ISO_HORIZONTAL
    }

    private fun shapeOf(tool: ToolId): ShapeToolPlugin.Shape = when (tool) {
        ToolId.RECT -> ShapeToolPlugin.Shape.RECT
        ToolId.ELLIPSE -> ShapeToolPlugin.Shape.ELLIPSE
        ToolId.CIRCLE -> ShapeToolPlugin.Shape.CIRCLE
        else -> ShapeToolPlugin.Shape.POLYGON
    }

    private fun fillCtx(layer: PixelLayer): StrokeContext {
        strokeCtx.layer = layer
        strokeCtx.color = paintColor
        strokeCtx.secondaryColor = secondaryColor
        strokeCtx.brushSize = brushSize
        strokeCtx.shapeFilled = shapeFilled
        strokeCtx.perfectPixel = perfectPixel
        strokeCtx.selection = document.selection
        strokeCtx.selectionMask = document.selectionMask
        strokeCtx.tolerance = tolerance
        strokeCtx.roundBrush = roundBrush
        strokeCtx.selectionSubtract = selectionSubtract
        strokeCtx.baseSnapshot = base
        return strokeCtx
    }


    /** Publishes the pending dirty rect, keeping pixels outside the selection untouched. */
    private fun commitDirty(cel: PixelLayer) {
        if (dirty.isEmpty) return
        val snapshot = base
        if (snapshot != null && snapshot.size == cel.pixels.size && tool.route != ToolRoute.MOVE) {
            EditOps.restoreOutsideSelection(
                cel, dirty, document.selection, document.selectionMask, snapshot,
            )
        }
        cel.markDirty(dirty)
        strokeDirty = strokeDirty.union(dirty)
        document.invalidate(dirty)
    }

    private fun moveFreehand(cel: PixelLayer, x: Int, y: Int) {
        when (tool) {
            ToolId.PEN, ToolId.ERASER -> freehand(cel, x, y, perfect = perfectPixel && brushSize == 1)
            ToolId.RAINBOW -> freehand(cel, x, y, perfect = false, rainbow = true)
            ToolId.SPRAY -> {
                spray(cel, x, y)
                dirty = IntRect.around(x, y, brushSize * 3 + 4)
                startX = x; startY = y
            }
            ToolId.STAMP -> {
                stampAt(cel, x, y)
                dirty = IntRect.around(x, y, brushSize + 2)
                startX = x; startY = y
            }
            ToolId.TOGGLE -> {
                toggleBrush(cel, x, y)
                dirty = IntRect.around(x, y, brushSize + 2)
                startX = x; startY = y
            }
            ToolId.GRADIENT -> {
                val snapshot = base ?: return
                if (snapshot.size != cel.pixels.size) return
                snapshot.copyInto(cel.pixels)
                drawGradient(cel, startX, startY, x, y)
                dirty = document.bounds
            }
            else -> return
        }
        commitDirty(cel)
    }

    private fun stampAt(cel: PixelLayer, x: Int, y: Int) {
        PixelPainter.stamp(cel.pixels, cel.width, cel.height, x, y, brushSize, paintColor, roundBrush)
        prevX = x; prevY = y
    }

    private fun freehand(cel: PixelLayer, x: Int, y: Int, perfect: Boolean, rainbow: Boolean = false) {
        dirty = boundsOf(prevX, prevY, x, y, cel)
        if (perfect) {
            val snapshot = base
            PixelPainter.bresenham(prevX, prevY, x, y) { px, py ->
                if (px == prevX && py == prevY) return@bresenham
                stepPerfectPixel(cel, snapshot, px, py)
            }
        } else {
            travelled += hypot((x - prevX).toFloat(), (y - prevY).toFloat())
            val drawColor = if (rainbow) {
                rainbowHue += 0.515f * max(1f, travelled - lastTravelled)
                lastTravelled = travelled
                hueColor(strokeStartHue + rainbowHue)
            } else {
                paintColor
            }
            PixelPainter.line(
                cel.pixels, cel.width, cel.height,
                prevX, prevY, x, y, brushSize, drawColor, roundBrush,
            )
            prevX = x; prevY = y
        }
    }

    /** Undoes the corner pixel left by an orthogonal-then-diagonal step. */
    private fun stepPerfectPixel(cel: PixelLayer, snapshot: IntArray?, x: Int, y: Int) {
        val cornerX = prevX
        val cornerY = prevY
        val stepAdjacent = abs(x - prevX) + abs(y - prevY) == 1
        val prevAdjacent = abs(prevX - prevPrevX) + abs(prevY - prevPrevY) == 1
        val diagonalToPrevPrev = abs(x - prevPrevX) == 1 && abs(y - prevPrevY) == 1
        var removed = false
        if (stepAdjacent && prevAdjacent && diagonalToPrevPrev && snapshot != null &&
            cornerX in 0 until cel.width && cornerY in 0 until cel.height
        ) {
            val idx = cornerY * cel.width + cornerX
            if (cel.pixels[idx] != snapshot[idx]) {
                cel.pixels[idx] = snapshot[idx]
                removed = true
            }
        }

        PixelPainter.stamp(cel.pixels, cel.width, cel.height, x, y, 1, paintColor)
        if (!removed) {
            prevPrevX = cornerX
            prevPrevY = cornerY
        }
        prevX = x
        prevY = y
    }

    private fun spray(cel: PixelLayer, x: Int, y: Int, force: Boolean = false) {
        val radius = brushSize.coerceAtLeast(1)
        if (!force) {
            sprayTick++
            if (sprayTick % SPRAY_INTERVAL != 0) return
        }
        val count = (radius * 2).coerceAtLeast(MIN_SPRAY_COUNT)
        val hsv = ColorBlend.rgbToHsv(paintColor)
        repeat(count) {
            val ang = rng.nextFloat() * Math.PI.toFloat() * 2f
            val rad = rng.nextFloat() * radius
            val px = (x + cos(ang) * rad).toInt()
            val py = (y + sin(ang) * rad).toInt()
            if (px in 0 until cel.width && py in 0 until cel.height) {
                val h = (hsv[0] + (rng.nextFloat() - 0.5f) * 8f + 360f) % 360f
                val s2 = (hsv[1] * (0.9f + rng.nextFloat() * 0.1f)).coerceIn(0f, 1f)
                val v2 = (hsv[2] * (0.9f + rng.nextFloat() * 0.1f)).coerceIn(0f, 1f)
                PixelPainter.stamp(
                    cel.pixels, cel.width, cel.height, px, py, 1,
                    ColorBlend.withAlpha(ColorBlend.hsvToRgb(h, s2, v2), ColorBlend.alpha(paintColor)),
                )
            }
        }
    }

    private fun toggleBrush(cel: PixelLayer, x: Int, y: Int) {
        val half = (brushSize - 1) / 2
        PixelPainter.forEachBrushPixel(brushSize, roundBrush) { ox, oy ->
            val x2 = x - half + ox
            val y2 = y - half + oy
            if (x2 in 0 until cel.width && y2 in 0 until cel.height) {
                val i = y2 * cel.width + x2
                cel.pixels[i] = if (cel.pixels[i] == paintColor) 0 else paintColor
            }
        }
    }

    private fun drawGradient(cel: PixelLayer, x0: Int, y0: Int, x1: Int, y1: Int) {
        val dx = (x1 - x0).toFloat()
        val dy = (y1 - y0).toFloat()
        val lenSq = dx * dx + dy * dy
        if (lenSq < 0.001f) return
        val rect = (document.selection ?: IntRect(0, 0, cel.width, cel.height))
            .clampTo(cel.width, cel.height)
        for (y in rect.top until rect.bottom) {
            for (x in rect.left until rect.right) {
                val t = (((x - x0) * dx + (y - y0) * dy) / lenSq).coerceIn(0f, 1f)
                cel.pixels[y * cel.width + x] = ColorBlend.lerp(color, secondaryColor, t)
            }
        }
        cel.markDirty(rect)
    }

    private fun boundsOf(x0: Int, y0: Int, x1: Int, y1: Int, cel: PixelLayer): IntRect = IntRect(
        min(x0, x1) - brushSize - 2,
        min(y0, y1) - brushSize - 2,
        max(x0, x1) + brushSize + 3,
        max(y0, y1) + brushSize + 3,
    ).clampTo(cel.width, cel.height)

    private fun hueColor(hue: Float): Int =
        ColorBlend.hsvToRgb(((hue % 360f) + 360f) % 360f, 0.85f, 1f)

    private companion object {
        const val SPRAY_INTERVAL = 3
        const val MIN_SPRAY_COUNT = 4
    }
}
