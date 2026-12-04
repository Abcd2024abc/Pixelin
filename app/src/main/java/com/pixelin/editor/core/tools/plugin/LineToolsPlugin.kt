package com.pixelin.editor.core.tools.plugin

import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.document.PixelLayer
import com.pixelin.editor.core.render.PixelPainter
import com.pixelin.editor.core.tools.PixelAlgorithms

/** Line, arc, curve and iso segment tools with staged multi-click gestures. */
class LineToolsPlugin : ToolPlugin {

    enum class Kind { LINE, ARC, CURVE, ISO_LINE, ISO_VERTICAL, ISO_HORIZONTAL }

    private var kind = Kind.LINE
    private var base: IntArray? = null
    private var active = false
    private var startX = 0
    private var startY = 0
    private var stage = 0
    private var firstEndX = 0
    private var firstEndY = 0
    private var sdx = 0
    private var sdy = 0
    private var originX = 0
    private var originY = 0
    private var ctrl1X = 0
    private var ctrl1Y = 0
    private var ctrl2X = 0
    private var ctrl2Y = 0
    var snap: PixelAlgorithms.LineSnap = PixelAlgorithms.LineSnap.FREE
    private val preview = PreviewDirty()
    private var drawn: IntRect = IntRect.EMPTY
    private var lastMoveX = 0
    private var lastMoveY = 0

    /** Switches kind, dropping any partially staged control points. */
    fun setKind(k: Kind) = run { if (kind != k) reset(); kind = k }

    override fun begin(ctx: StrokeContext, x: Int, y: Int): StrokeResult {
        base = base ?: (ctx.baseSnapshot ?: ctx.layer.copyPixels())
        if (needsStages()) {
            if (stage == 0) {
                originX = x; originY = y
                firstEndX = x; firstEndY = y
                ctrl1X = x; ctrl1Y = y
                ctrl2X = x; ctrl2Y = y
            } else if (kind == Kind.ARC) {
                ctrl1X = x; ctrl1Y = y
            } else if (kind == Kind.CURVE) {
                if (stage == 1) { ctrl1X = x; ctrl1Y = y } else { ctrl2X = x; ctrl2Y = y }
            }
        }
        startX = x
        startY = y
        active = true
        return ToolPlugin.NONE
    }

    override fun move(ctx: StrokeContext, x: Int, y: Int): StrokeResult {
        if (!active) return ToolPlugin.NONE
        lastMoveX = x
        lastMoveY = y
        when {
            kind == Kind.ARC && stage >= 1 -> { ctrl1X = x; ctrl1Y = y }
            kind == Kind.CURVE && stage == 1 -> { ctrl1X = x; ctrl1Y = y }
            kind == Kind.CURVE && stage >= 2 -> { ctrl2X = x; ctrl2Y = y }
        }
        val cel = ctx.layer
        preview.restore(cel, base)
        drawn = IntRect.EMPTY

        when (kind) {
            Kind.LINE -> drawLine(cel, ctx, startX, startY, x, y, snap)

            Kind.ARC -> {
                if (stage == 0) {
                    drawLine(cel, ctx, originX, originY, x, y, snap)
                } else {
                    stamp(
                        cel,
                        PixelAlgorithms.plotQuadBezier(
                            originX, originY, ctrl1X, ctrl1Y, firstEndX, firstEndY,
                        ),
                        ctx,
                    )
                }
            }

            Kind.CURVE -> {
                if (stage == 0) {
                    drawLine(cel, ctx, originX, originY, x, y, snap)
                } else if (stage == 1) {
                    val midX = (ctrl1X + firstEndX) / 2
                    val midY = (ctrl1Y + firstEndY) / 2
                    stamp(
                        cel,
                        PixelAlgorithms.plotCubicBezier(
                            originX, originY, ctrl1X, ctrl1Y, midX, midY, firstEndX, firstEndY,
                        ),
                        ctx,
                    )
                } else {
                    stamp(
                        cel,
                        PixelAlgorithms.plotCubicBezier(
                            originX, originY, ctrl1X, ctrl1Y, ctrl2X, ctrl2Y, firstEndX, firstEndY,
                        ),
                        ctx,
                    )
                }
            }

            Kind.ISO_LINE ->
                drawLine(cel, ctx, startX, startY, x, y, PixelAlgorithms.LineSnap.INTEGER_TAN)

            Kind.ISO_VERTICAL -> {
                if (stage == 0) {
                    firstSegment(cel, ctx, x, y)
                } else {
                    parallelogram(cel, ctx, y - startY, vertical = true)
                }
            }

            Kind.ISO_HORIZONTAL -> {
                if (stage == 0) {
                    firstSegment(cel, ctx, x, y)
                } else {
                    parallelogram(cel, ctx, x - startX, vertical = false)
                }
            }
        }

        val dirty = preview.commit(drawn)
        if (dirty.isEmpty) return ToolPlugin.NONE
        cel.markDirty(dirty)
        return StrokeResult(dirty, true)
    }

    /** Advances the click stage; the snapshot is dropped once the gesture finishes. */
    override fun end(): StrokeResult {
        val maxStage = when (kind) {
            Kind.CURVE -> 3
            Kind.ARC, Kind.ISO_VERTICAL, Kind.ISO_HORIZONTAL -> 2
            else -> 1
        }
        if (maxStage > 1) {
            if (stage == 0) {
                if (kind == Kind.ISO_VERTICAL || kind == Kind.ISO_HORIZONTAL) {
                    firstEndX = originX + sdx
                    firstEndY = originY + sdy
                } else {
                    firstEndX = lastMoveX
                    firstEndY = lastMoveY
                }
                stage = 1
            } else {
                stage = (stage + 1) % maxStage
                if (stage == 0) dropSnapshot()
            }
        } else {
            dropSnapshot()
        }
        active = false
        return ToolPlugin.NONE
    }

    private fun dropSnapshot() {
        base = null
        preview.reset()
    }

    override fun cancel(layer: PixelLayer): Boolean {
        val s = base ?: return false
        active = false
        base = null
        if (s.size != layer.pixels.size) return false
        layer.restorePixels(s)
        return true
    }

    override fun reset() {
        active = false
        base = null
        stage = 0
        preview.reset()
        drawn = IntRect.EMPTY
    }


    private fun needsStages(): Boolean = when (kind) {
        Kind.ISO_VERTICAL, Kind.ISO_HORIZONTAL, Kind.ARC, Kind.CURVE -> true
        else -> false
    }

    private fun firstSegment(cel: PixelLayer, ctx: StrokeContext, x: Int, y: Int) {
        val snapped = PixelAlgorithms.snapLine(
            originX, originY, x, y, PixelAlgorithms.LineSnap.INTEGER_TAN,
        )
        sdx = snapped.endX - originX
        sdy = snapped.endY - originY
        stamp(cel, PixelAlgorithms.bresenham(originX, originY, snapped.endX, snapped.endY), ctx)
    }

    /** Draws the four iso edges from the snapped first segment plus a drag offset. */
    private fun parallelogram(cel: PixelLayer, ctx: StrokeContext, offset: Int, vertical: Boolean) {
        val ax = originX; val ay = originY
        val bx = ax + sdx; val by = ay + sdy
        val cx: Int
        val cy: Int
        val dx2: Int
        val dy2: Int
        if (vertical) {
            cx = bx; cy = by + offset
            dx2 = ax; dy2 = ay + offset
        } else {
            cx = bx + offset; cy = by
            dx2 = ax + offset; dy2 = ay
        }
        stamp(cel, PixelAlgorithms.bresenham(ax, ay, bx, by), ctx)
        stamp(cel, PixelAlgorithms.bresenham(bx, by, cx, cy), ctx)
        stamp(cel, PixelAlgorithms.bresenham(cx, cy, dx2, dy2), ctx)
        stamp(cel, PixelAlgorithms.bresenham(dx2, dy2, ax, ay), ctx)
    }

    private fun drawLine(
        cel: PixelLayer,
        ctx: StrokeContext,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        mode: PixelAlgorithms.LineSnap,
    ) {
        val snapped = PixelAlgorithms.snapLine(x0, y0, x1, y1, mode)
        stamp(cel, PixelAlgorithms.bresenham(x0, y0, snapped.endX, snapped.endY), ctx)
    }

    private fun stamp(cel: PixelLayer, pts: IntArray, ctx: StrokeContext) {
        drawn = drawn.union(
            PixelPainter.stampPolyline(cel.pixels, cel.width, cel.height, pts, ctx.brushSize, ctx.color),
        )
    }
}
