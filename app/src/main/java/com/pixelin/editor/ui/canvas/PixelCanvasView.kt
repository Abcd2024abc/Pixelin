package com.pixelin.editor.ui.canvas

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.pixelin.editor.core.document.PixelDocument
import com.pixelin.editor.core.render.BackgroundMode
import com.pixelin.editor.core.render.CanvasBackground
import com.pixelin.editor.core.render.CanvasGrid
import com.pixelin.editor.core.render.CanvasScene
import com.pixelin.editor.core.render.CanvasSceneRenderer
import com.pixelin.editor.core.render.SelectionOutline
import com.pixelin.editor.core.render.Viewport
import com.pixelin.editor.core.tools.StrokeEngine
import com.pixelin.editor.core.tools.ToolId
import com.pixelin.editor.ui.host.CanvasHost
import kotlin.math.abs
import kotlin.math.hypot

/** Canvas View that draws the document, owns the viewport and routes touch, palm and pointer input. */
class PixelCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val renderer = CanvasSceneRenderer()
    private val viewport = Viewport()
    private val defaultCanvasBackground = CanvasBackground()
    private val defaultCanvasGrid = CanvasGrid()
    private var host: CanvasHost? = null
    private var document: PixelDocument? = null
    private var renderScene: CanvasScene? = null
    private var engine: StrokeEngine? = null

    /** Re-records the cached content layer, then redraws. */
    private fun refreshContent() {
        renderer.invalidate()
        invalidate()
    }

    /** Redraws the overlay only; the cached content layer stays valid. */
    private fun refreshOverlay() {
        invalidate()
    }

    fun refreshFromHost() {
        val h = host
        if (h != null) syncPointerMode(h)
        refreshContent()
    }

    /** Mirrors the host pointer flags and resets the pointer gesture when they change. */
    private fun syncPointerMode(h: CanvasHost) {
        val on = h.pointerDraw()
        val twoHand = h.pointerTwoHand()
        if (on != pointerDraw || (on && twoHand != pointerTwoHand)) {
            resetPointerGesture(h, entering = on)
        }
        pointerDraw = on
        pointerTwoHand = twoHand
    }

    /** Drops all pointer gesture state, ending a running stroke first. */
    private fun resetPointerGesture(h: CanvasHost?, entering: Boolean) {
        if (pointerDrawing) endPointerStroke(h)
        pointerButtonHeld = false
        pointerDrawing = false
        pointerPointerId = -1
        pointerArmed = false
        pointerArmedAt = 0L
        armedAtDown = false
        pendingDotUp = false
        clickCandidate = false
        lastTapAt = 0L
        multiTouch = false
        strokeWasEraser = false
        if (entering) h?.let { ensurePointer(it) }
    }

    /** Clamps the pointer into the document and reports the cursor to the host. */
    private fun ensurePointer(h: CanvasHost) {
        val doc = document ?: return
        if (pointerX < 0f || pointerY < 0f) {
            val cx = if (cursorX in 0 until doc.width) cursorX else doc.width / 2
            val cy = if (cursorY in 0 until doc.height) cursorY else doc.height / 2
            pointerX = cx.toFloat()
            pointerY = cy.toFloat()
        } else {
            pointerX = pointerX.coerceIn(0f, (doc.width - 1).toFloat())
            pointerY = pointerY.coerceIn(0f, (doc.height - 1).toFloat())
        }
        val nx = pointerX.toInt()
        val ny = pointerY.toInt()
        if (nx != cursorX || ny != cursorY) {
            cursorX = nx
            cursorY = ny
            h.onCursorChanged(nx, ny)
        }
    }

    /** Stylus button down: starts a pointer stroke when pointer drawing is enabled. */
    fun pointerPressDown() {
        val h = host ?: return
        val eng = engine ?: return
        if (!pointerDraw) return
        pointerButtonHeld = true
        startPointerStroke(h, eng)
    }

    /** Stylus button up: finishes the pointer stroke. */
    fun pointerPressUp() {
        pointerButtonHeld = false
        endPointerStroke(host)
    }

    /** Ends the pointer stroke where it stands; pixels already applied stay committed. */
    fun pointerCancelStroke() {
        if (!pointerDrawing) return
        if (drawing) {
            engine?.cancel()
            drawing = false
            if (strokeLayerIndex >= 0) host?.onStrokeFinished(strokeLayerIndex, null)
            strokeLayerIndex = -1
        }
        pointerDrawing = false
        pointerButtonHeld = false
        refreshContent()
    }

    /** Opens a pointer stroke at the cursor, or only samples the color when the tool is PICK. */
    private fun startPointerStroke(h: CanvasHost, eng: StrokeEngine) {
        if (pointerDrawing) return
        ensurePointer(h)
        val doc = document ?: return
        val activeTool = if (strokeWasEraser) ToolId.ERASER else h.currentTool()
        if (activeTool == ToolId.PICK) {
            refreshPickPreview(doc, h, activeTool, cursorX, cursorY)
            postDelayed(pickPreviewHide, PICK_PREVIEW_MS)
            return
        }
        beginStrokeAtDoc(cursorX, cursorY, h, eng)
        if (drawing) {
            eng.move(cursorX, cursorY)
        }
        pointerDrawing = drawing
        if (pointerDrawing) {
            if (showsPickPreview(activeTool)) {
                refreshPickPreview(doc, h, activeTool, cursorX, cursorY)
                postDelayed(pickPreviewHide, PICK_PREVIEW_MS)
            }
            refreshContent()
        }
    }

    /** Flushes and commits the running pointer stroke, if any. */
    private fun endPointerStroke(h: CanvasHost?) {
        if (!pointerDrawing) return
        val eng = engine
        if (drawing) {
            eng?.move(cursorX, cursorY)
            eng?.end()
            drawing = false
            if (strokeLayerIndex >= 0) h?.onStrokeFinished(strokeLayerIndex, eng?.strokeBounds())
            strokeLayerIndex = -1
        }
        pointerDrawing = false
        refreshContent()
    }

    /** Moves the pointer by a screen delta converted through the current viewport scale. */
    private fun movePointerBy(dxScreen: Float, dyScreen: Float, h: CanvasHost) {
        val doc = document ?: return
        ensurePointer(h)
        val scale = viewport.scale.coerceAtLeast(0.01f)
        pointerX = (pointerX + dxScreen / scale).coerceIn(0f, (doc.width - 1).toFloat())
        pointerY = (pointerY + dyScreen / scale).coerceIn(0f, (doc.height - 1).toFloat())
        val nx = pointerX.toInt()
        val ny = pointerY.toInt()
        if (nx == cursorX && ny == cursorY) return
        cursorX = nx
        cursorY = ny
        h.onCursorChanged(nx, ny)
        refreshOverlay()
    }

    private fun drawCrosshair(canvas: Canvas) {
        if (pointerX < 0f || pointerY < 0f) return
        val size = host?.currentBrushSize() ?: engine?.brushSize ?: 1
        val half = (size - 1) / 2
        val sx = (viewport.docToScreenX((cursorX - half).toFloat()) +
            viewport.docToScreenX((cursorX - half + size).toFloat())) * 0.5f
        val sy = (viewport.docToScreenY((cursorY - half).toFloat()) +
            viewport.docToScreenY((cursorY - half + size).toFloat())) * 0.5f
        val inner = crosshairInner
        val outer = crosshairOuter
        crosshairPaint.strokeWidth = 3f
        crosshairPaint.color = 0x99000000.toInt()
        canvas.drawLine(sx + inner, sy, sx + outer, sy, crosshairPaint)
        canvas.drawLine(sx - inner, sy, sx - outer, sy, crosshairPaint)
        canvas.drawLine(sx, sy + inner, sx, sy + outer, crosshairPaint)
        canvas.drawLine(sx, sy - inner, sx, sy - outer, crosshairPaint)
        crosshairPaint.strokeWidth = 1.2f
        crosshairPaint.color = 0xFFFFFFFF.toInt()
        canvas.drawLine(sx + inner, sy, sx + outer, sy, crosshairPaint)
        canvas.drawLine(sx - inner, sy, sx - outer, sy, crosshairPaint)
        canvas.drawLine(sx, sy + inner, sx, sy + outer, crosshairPaint)
        canvas.drawLine(sx, sy - inner, sx, sy - outer, crosshairPaint)
    }

    // Cleared on rebind so the next layout pass refits; while true the user zoom survives resizes.
    private var fittedOnce = false
    private var cursorX = -1
    private var cursorY = -1
    private var pointerDraw = false
    private var pointerTwoHand = false
    private var pointerX = -1f
    private var pointerY = -1f
    private var lastTapAt = 0L
    // Two-step arming: one tap arms drawing so the next tap or drag paints without the button held.
    private var pointerArmed = false
    private var pointerArmedAt = 0L
    private var pendingDotUp = false
    private var armedAtDown = false
    private var lastTapX = 0f
    private var lastTapY = 0f
    private val doubleTapSlop = 48f * resources.displayMetrics.density
    private var pointerPointerId = -1
    private var pointerDrawing = false
    private var pointerButtonHeld = false
    private var appliedX = 0f
    private var appliedY = 0f
    private val crosshairPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
    }
    private val crosshairInner = 3f * resources.displayMetrics.density
    private val crosshairOuter = 11f * resources.displayMetrics.density
    private var drawing = false
    private var multiTouch = false
    private var pickPreviewX = -1
    private var pickPreviewY = -1
    private var pickPreviewColor = 0
    private var pickPreviewHasColor = false
    private var pickPreviewVisible = false
    private var pickPreviewTopPx = 72f * resources.displayMetrics.density
    private val pickCellPaint = Paint().apply { isAntiAlias = false }
    private val pickPanelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xF0222530.toInt() }
    private val pickGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x665E6675
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density
    }
    private val pickOuterFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF101218.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 4f * resources.displayMetrics.density
    }
    private val pickInnerFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * resources.displayMetrics.density
    }
    private val pickTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            12f,
            resources.displayMetrics,
        )
    }
    private var pinchStartSpan = 0f
    private var pinchStartScale = 1f
    private var pinchFocusX = 0f
    private var pinchFocusY = 0f
    private var strokeLayerIndex = -1
    private var strokeWasEraser = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var clickCandidate = false
    private var clickDownX = 0f
    private var clickDownY = 0f
    private val selectionOutline = SelectionOutline()
    private var antPhase = 0f
    private var antLastTick = 0L
    private var antsPosted = false
    private val antsTick = object : Runnable {
        override fun run() {
            antsPosted = false
            val doc = document
            if (doc?.selection == null || !isAttachedToWindow || windowVisibility != VISIBLE) {
                return
            }
            val now = SystemClock.uptimeMillis()
            val dt = if (antLastTick == 0L) 0f else (now - antLastTick).coerceIn(0L, 120L) / 1000f
            antLastTick = now
            val dp = resources.displayMetrics.density
            antPhase = (antPhase + dt * ANT_SPEED_DP * dp) % (ANT_CYCLE_DP * dp)
            postAntsTick()
            invalidate()
        }
    }

    private fun postAntsTick() {
        if (antsPosted || !isAttachedToWindow) return
        antsPosted = true
        postDelayed(antsTick, ANT_FRAME_MS)
    }

    init {
        isFocusable = true
        isClickable = true
        selectionOutline.density = resources.displayMetrics.density
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun clampDocX(x: Int): Int {
        val w = document?.width ?: return x
        return x.coerceIn(-MARGIN, w + MARGIN)
    }

    private fun clampDocY(y: Int): Int {
        val h = document?.height ?: return y
        return y.coerceIn(-MARGIN, h + MARGIN)
    }

    private var lastStageToken = -1

    private fun toolTypeOf(event: MotionEvent, index: Int): Int = event.getToolType(index)

    private fun isStylusLike(event: MotionEvent, index: Int): Boolean {
        val t = toolTypeOf(event, index)
        return t == 2 || t == 4      
    }

    private var lastStylusAt = 0L

    /** Palm rejection: a lone touch within 3 s of real stylus input is treated as a palm. */
    private fun isPalm(event: MotionEvent, index: Int, enabled: Boolean): Boolean {
        if (!enabled) return false
        if (isStylusLike(event, index)) {
            lastStylusAt = SystemClock.uptimeMillis()
            return false
        }
        if (event.pointerCount > 1) return false          
        val recentlyUsedStylus = SystemClock.uptimeMillis() - lastStylusAt < 3_000L
        if (recentlyUsedStylus) return true               
        return false                                      
    }

    private companion object {
        const val MARGIN = 64
        const val DOUBLE_TAP_MS = 600L
        const val ARM_WINDOW_MS = 4000L
        const val ANT_SPEED_DP = 14f
        const val ANT_CYCLE_DP = 8f
        const val ANT_FRAME_MS = 80L
        const val PICK_PREVIEW_MS = 700L
    }

    /** Attaches the host; rebinds document, engine and scale whenever the document changes. */
    fun bind(host: CanvasHost) {
        this.host = host
        val token = host.stageResetToken()
        if (token != lastStageToken) {
            lastStageToken = token
            engine?.resetStaging()
            host.onStagingCanceled()
        }
        val incoming = host.document
        if (document === incoming) {
            return
        }
        document?.let { it.onChanged = null }
        document = incoming
        drawing = false
        strokeLayerIndex = -1
        pointerDrawing = false
        pointerButtonHeld = false
        pointerArmed = false
        armedAtDown = false
        pendingDotUp = false
        clickCandidate = false
        multiTouch = false
        strokeWasEraser = false
        val scene = renderScene
        if (scene == null) {
            renderScene = CanvasScene(
                document = incoming,
                viewport = viewport,
                background = defaultCanvasBackground,
                grid = defaultCanvasGrid,
            )
        } else {
            scene.document = incoming
        }
        engine = StrokeEngine(incoming).also { created ->
            created.onSelectionColorSampled = { color ->
                this@PixelCanvasView.host?.onSelectionColorSampled(color)
            }
        }
        incoming.onChanged = {
            renderer.invalidate()
            postInvalidateOnAnimation()
        }
        if (pointerX >= 0f || pointerY >= 0f) {
            pointerX = pointerX.coerceIn(0f, (incoming.width - 1).toFloat())
            pointerY = pointerY.coerceIn(0f, (incoming.height - 1).toFloat())
            cursorX = pointerX.toInt()
            cursorY = pointerY.toInt()
        }
        fittedOnce = false
        renderer.invalidate()
        post { fitToView() }
    }

    /** Commits the staged stroke, then resets engine staging; an in-progress stroke is never rolled back. */
    fun cancelStaging() {
        val h = host
        if (pointerDrawing) {
            endPointerStroke(h)
        } else if (drawing) {
            val eng = engine
            eng?.end()
            drawing = false
            if (strokeLayerIndex >= 0) h?.onStrokeFinished(strokeLayerIndex, eng?.strokeBounds())
            strokeLayerIndex = -1
        }
        engine?.resetStaging()
        refreshContent()
    }

    /** Fits the whole document into the view and reports the resulting zoom. */
    fun fitToView() {
        val doc = document ?: return
        if (width == 0 || height == 0) return
        viewport.fit(width.toFloat(), height.toFloat(), doc)
        fittedOnce = true
        host?.onZoomChanged(viewport.scale)
        refreshOverlay()
    }

    /** Multiplies the zoom around the view centre. */
    fun zoomBy(factor: Float) {
        viewport.zoomAround(width / 2f, height / 2f, factor)
        host?.onZoomChanged(viewport.scale)
        refreshOverlay()
    }

    fun setPickPreviewTopWindowY(windowY: Float) {
        if (!windowY.isFinite()) return
        val location = IntArray(2)
        getLocationInWindow(location)
        val top = windowY - location[1] + 8f * resources.displayMetrics.density
        if (abs(top - pickPreviewTopPx) < 0.5f) return
        pickPreviewTopPx = top
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val doc = document ?: return
        if (!fittedOnce || oldw <= 0 || oldh <= 0) {
            viewport.fit(w.toFloat(), h.toFloat(), doc)
            fittedOnce = true
        } else {
            viewport.pan((w - oldw) / 2f, (h - oldh) / 2f)
        }
        refreshOverlay()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refreshContent()
        if (document?.selection != null) postAntsTick()
    }

    override fun onDetachedFromWindow() {
        if (pointerDrawing) {
            endPointerStroke(host)
        } else if (drawing) {
            val eng = engine
            eng?.end()
            drawing = false
            if (strokeLayerIndex >= 0) host?.onStrokeFinished(strokeLayerIndex, eng?.strokeBounds())
            strokeLayerIndex = -1
        }
        removeCallbacks(antsTick)
        removeCallbacks(pickPreviewHide)
        antsPosted = false
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) {
            refreshContent()
            if (document?.selection != null) postAntsTick()
        } else {
            removeCallbacks(antsTick)
            antsPosted = false
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val doc = document ?: return
        if (!fittedOnce && width > 0 && height > 0) {
            viewport.fit(width.toFloat(), height.toFloat(), doc)
            fittedOnce = true
        }
        val h = host
        val scene = renderScene ?: return
        scene.document = doc
        scene.backgroundColor = h?.canvasBackdropColor() ?: scene.backgroundColor
        scene.frameIndex = doc.activeFrameIndex
        scene.cursorX = cursorX
        scene.cursorY = cursorY
        scene.brushSize = h?.currentBrushSize() ?: engine?.brushSize ?: 1
        scene.roundBrush = h?.currentBrushRound() ?: false
        scene.selectionMaskMode = h?.selectionMaskMode() ?: "SELECTED"
        scene.background = h?.canvasBackground() ?: defaultCanvasBackground
        scene.grid = h?.canvasGrid() ?: defaultCanvasGrid
        scene.onionSkin = h?.onionSkinEnabled() ?: false

        val restore = canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())
        renderer.draw(canvas, scene)
        if (doc.selection != null) {
            selectionOutline.draw(canvas, doc, viewport, antPhase)
            postAntsTick()
        }
        if (pointerDraw) drawCrosshair(canvas)
        if (pickPreviewVisible && h != null && showsPickPreview(h.currentTool())) {
            drawPickPreview(canvas, doc, scene.background, scene.backgroundColor, scene.grid)
        }
        canvas.restoreToCount(restore)
    }

    /** Draws the 9x9 magnifier above the finger: backdrop, samples, grid, frame and hex label. */
    private fun drawPickPreview(
        canvas: Canvas,
        doc: PixelDocument,
        background: CanvasBackground,
        backdropColor: Int,
        grid: CanvasGrid,
    ) {
        if (!pickPreviewVisible) return

        val density = resources.displayMetrics.density
        val cells = 9
        val radius = cells / 2
        val cellSize = 12f * density
        val padding = 6f * density
        val labelHeight = 24f * density
        val gridSize = cells * cellSize
        val panelWidth = gridSize + padding * 2
        val panelHeight = gridSize + labelHeight + padding * 2
        val margin = 8f * density
        val panelLeft = if (width >= panelWidth + margin * 2) {
            margin
        } else {
            (width - panelWidth).coerceAtLeast(0f) / 2f
        }
        val panelTop = if (height >= panelHeight + margin * 2) {
            pickPreviewTopPx.coerceIn(margin, height - panelHeight - margin)
        } else {
            (height - panelHeight).coerceAtLeast(0f) / 2f
        }

        val panelRect = RectF(panelLeft, panelTop, panelLeft + panelWidth, panelTop + panelHeight)
        canvas.drawRoundRect(panelRect, 8f * density, 8f * density, pickPanelPaint)

        val gridLeft = panelLeft + padding
        val gridTop = panelTop + padding
        val originDocX = pickPreviewX - radius
        val originDocY = pickPreviewY - radius

        fun cellRect(row: Int, column: Int) = RectF(
            gridLeft + column * cellSize,
            gridTop + row * cellSize,
            gridLeft + (column + 1) * cellSize,
            gridTop + (row + 1) * cellSize,
        )

        when (background.mode) {
            BackgroundMode.SOLID -> {
                pickCellPaint.color = background.solidColor
                canvas.drawRect(RectF(gridLeft, gridTop, gridLeft + gridSize, gridTop + gridSize), pickCellPaint)
            }
            BackgroundMode.TRANSPARENT -> {
                pickCellPaint.color = backdropColor
                canvas.drawRect(RectF(gridLeft, gridTop, gridLeft + gridSize, gridTop + gridSize), pickCellPaint)
            }
            BackgroundMode.CHECKERED -> {
                val checker = background.cell.coerceIn(1, 64)
                for (row in 0 until cells) {
                    for (column in 0 until cells) {
                        val docX = originDocX + column
                        val docY = originDocY + row
                        val even = ((Math.floorDiv(docX, checker) + Math.floorDiv(docY, checker)) and 1) == 0
                        pickCellPaint.color = if (even) background.color1 else background.color2
                        canvas.drawRect(cellRect(row, column), pickCellPaint)
                    }
                }
            }
        }

        for (row in 0 until cells) {
            for (column in 0 until cells) {
                val sampleX = originDocX + column
                val sampleY = originDocY + row
                if (sampleX in 0 until doc.width && sampleY in 0 until doc.height) {
                    val sampleColor = doc.compositeColorAt(sampleX, sampleY)
                    if ((sampleColor ushr 24) != 0) {
                        pickCellPaint.color = sampleColor
                        canvas.drawRect(cellRect(row, column), pickCellPaint)
                    }
                }
            }
        }

        if (grid.pixelGrid) {
            pickGridPaint.color = grid.pixelGridColor
            pickGridPaint.strokeWidth = 1f
            for (row in 0 until cells) {
                for (column in 0 until cells) {
                    canvas.drawRect(cellRect(row, column), pickGridPaint)
                }
            }
        }
        if (grid.gridVisible && grid.gridSize > 1) {
            pickGridPaint.color = grid.gridColor
            pickGridPaint.strokeWidth = cellSize * 0.08f
            for (step in 0..cells) {
                if (Math.floorMod(originDocX + step, grid.gridSize) == 0) {
                    val x = gridLeft + step * cellSize
                    canvas.drawLine(x, gridTop, x, gridTop + gridSize, pickGridPaint)
                }
                if (Math.floorMod(originDocY + step, grid.gridSize) == 0) {
                    val y = gridTop + step * cellSize
                    canvas.drawLine(gridLeft, y, gridLeft + gridSize, y, pickGridPaint)
                }
            }
        }

        val selectedRect = RectF(
            gridLeft + radius * cellSize,
            gridTop + radius * cellSize,
            gridLeft + (radius + 1) * cellSize,
            gridTop + (radius + 1) * cellSize,
        )
        canvas.drawRect(selectedRect, pickOuterFramePaint)
        canvas.drawRect(selectedRect, pickInnerFramePaint)

        val swatchSize = 12f * density
        val swatchTop = gridTop + gridSize + (labelHeight - swatchSize) / 2f
        val swatchRect = RectF(panelLeft + padding, swatchTop, panelLeft + padding + swatchSize, swatchTop + swatchSize)
        if (pickPreviewHasColor) {
            pickCellPaint.color = pickPreviewColor
            canvas.drawRect(swatchRect, pickCellPaint)
        } else {
            pickGridPaint.color = 0x99FFFFFF.toInt()
            pickGridPaint.strokeWidth = 1.5f * density
            canvas.drawLine(swatchRect.left, swatchRect.bottom, swatchRect.right, swatchRect.top, pickGridPaint)
        }
        pickGridPaint.color = 0x665E6675
        pickGridPaint.strokeWidth = 1f
        canvas.drawRect(swatchRect, pickGridPaint)
        val label = if (pickPreviewHasColor) "#%06X".format(pickPreviewColor and 0xFFFFFF) else "—"
        canvas.drawText(label, swatchRect.right + 6f * density, swatchTop + swatchSize - 1f * density, pickTextPaint)
    }

    private fun refreshPickPreview(doc: PixelDocument, h: CanvasHost, tool: ToolId, x: Int, y: Int) {
        removeCallbacks(pickPreviewHide)
        pickPreviewVisible = true
        pickPreviewX = x
        pickPreviewY = y
        val color = colorForPreview(doc, tool, x, y)
        val opaque = (color ushr 24) != 0
        pickPreviewHasColor = opaque
        if (opaque) {
            pickPreviewColor = color
            if (tool == ToolId.PICK) h.onColorPicked(color)
        }
        invalidate()
    }

    private fun showsPickPreview(tool: ToolId): Boolean =
        tool == ToolId.PICK || tool == ToolId.SELECT_COLOR

    private fun colorForPreview(doc: PixelDocument, tool: ToolId, x: Int, y: Int): Int {
        if (tool != ToolId.SELECT_COLOR) return doc.compositeColorAt(x, y)
        val cel = doc.activeCel()
        if (x !in 0 until cel.width || y !in 0 until cel.height) return 0
        return cel.pixels[y * cel.width + x]
    }

    private fun hidePickPreviewSoon() {
        if (!pickPreviewVisible) return
        removeCallbacks(pickPreviewHide)
        postDelayed(pickPreviewHide, PICK_PREVIEW_MS)
    }

    private fun hidePickPreviewNow() {
        removeCallbacks(pickPreviewHide)
        if (!pickPreviewVisible) return
        pickPreviewVisible = false
        invalidate()
    }

    private val pickPreviewHide = Runnable { hidePickPreviewNow() }

    /** Pointer-mode gestures: tap arms, second tap or drag paints, two fingers pinch into zoom. */
    private fun onPointerTouchEvent(
        event: MotionEvent,
        h: CanvasHost,
        eng: StrokeEngine,
    ): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                strokeWasEraser = event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER
                if (!pointerButtonHeld && isPalm(event, 0, h.palmRejectionEnabled())) {
                    pointerPointerId = -1
                    clickCandidate = false
                    return true
                }
                if (pointerTwoHand && pointerButtonHeld && !pointerDrawing) {
                    startPointerStroke(h, eng)
                }
                pointerPointerId = event.getPointerId(0)
                clickCandidate = true
                clickDownX = event.x
                clickDownY = event.y
                appliedX = event.x
                appliedY = event.y
                parent?.requestDisallowInterceptTouchEvent(true)
                ensurePointer(h)
                if (!pointerTwoHand && !pointerDrawing) {
                    val now = SystemClock.uptimeMillis()
                    armedAtDown = pointerArmed && now - pointerArmedAt <= ARM_WINDOW_MS
                    if (doubleTapHit(event)) {
                        lastTapAt = 0L
                        pendingDotUp = true
                    }
                }
                refreshOverlay()
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                clickCandidate = false
                if (pointerDrawing) return true
                if (event.pointerCount >= 2) {
                    multiTouch = true
                    pinchStartSpan = span(event)
                    pinchStartScale = viewport.scale
                    pinchFocusX = focusX(event)
                    pinchFocusY = focusY(event)
                    hidePickPreviewNow()
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (event.pointerCount - 1 == 1) {
                    for (p in 0 until event.pointerCount) {
                        if (p != event.actionIndex) {
                            pointerPointerId = event.getPointerId(p)
                            appliedX = event.getX(p)
                            appliedY = event.getY(p)
                            break
                        }
                    }
                }
                if (event.pointerCount - 1 < 2) multiTouch = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (multiTouch && event.pointerCount >= 2 && !pointerDrawing) {
                    handlePinch(event)
                    appliedX = event.x
                    appliedY = event.y
                    return true
                }
                val index = event.findPointerIndex(pointerPointerId)
                if (index < 0) return true
                val x = event.getX(index)
                val y = event.getY(index)
                if (clickCandidate && hypot(
                        (x - clickDownX).toDouble(),
                        (y - clickDownY).toDouble(),
                    ) > touchSlop
                ) {
                    clickCandidate = false
                    pendingDotUp = false
                }
                val dx = x - appliedX
                val dy = y - appliedY
                if (hypot(dx.toDouble(), dy.toDouble()) > 2.0) {
                    if (armedAtDown && !pointerDrawing) {
                        armedAtDown = false
                        pointerArmed = false
                        startPointerStroke(h, eng)
                    }
                    movePointerBy(dx, dy, h)
                    appliedX = x
                    appliedY = y
                    if (pointerDrawing) {
                        eng.move(cursorX, cursorY)
                        refreshContent()
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                val wasStroke = pointerDrawing
                if (wasStroke && !pointerButtonHeld) endPointerStroke(h)
                if (!pointerTwoHand && !wasStroke) {
                    when {
                        pendingDotUp -> {
                            pendingDotUp = false
                            startPointerStroke(h, eng)
                            endPointerStroke(h)
                            pointerArmed = true
                            pointerArmedAt = SystemClock.uptimeMillis()
                        }
                        clickCandidate -> {
                            if (pointerArmed) {
                                pointerArmedAt = SystemClock.uptimeMillis()
                                startPointerStroke(h, eng)
                                endPointerStroke(h)
                            } else {
                                lastTapAt = SystemClock.uptimeMillis()
                                lastTapX = event.x
                                lastTapY = event.y
                            }
                        }
                        else -> lastTapAt = 0L
                    }
                }
                pendingDotUp = false
                clickCandidate = false
                armedAtDown = false
                multiTouch = false
                strokeWasEraser = false
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                if (pointerDrawing && !pointerButtonHeld) endPointerStroke(h)
                clickCandidate = false
                pendingDotUp = false
                armedAtDown = false
                multiTouch = false
                strokeWasEraser = false
                lastTapAt = 0L
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return true
    }

    private fun doubleTapHit(event: MotionEvent): Boolean {
        if (lastTapAt == 0L) return false
        val now = SystemClock.uptimeMillis()
        if (now - lastTapAt > DOUBLE_TAP_MS) return false
        return hypot(
            (event.x - lastTapX).toDouble(),
            (event.y - lastTapY).toDouble(),
        ) <= doubleTapSlop
    }

    /** Touch routing: fingers draw or pinch, palms are dropped, pointer mode is delegated. */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val doc = document ?: return false
        val h = host ?: return false
        val eng = engine ?: return false
        syncPointerMode(h)
        if (pointerDraw) return onPointerTouchEvent(event, h, eng)


        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                multiTouch = false
                clickCandidate = true
                clickDownX = event.x
                clickDownY = event.y
                if (isPalm(event, 0, h.palmRejectionEnabled())) {
                    clickCandidate = false
                    return true
                }
                parent?.requestDisallowInterceptTouchEvent(true)
                strokeWasEraser = event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER
                beginStroke(event.x, event.y, h, eng)
                val activeTool = if (strokeWasEraser) ToolId.ERASER else h.currentTool()
                if (showsPickPreview(activeTool)) {
                    refreshPickPreview(doc, h, activeTool, cursorX, cursorY)
                }
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                clickCandidate = false
                if (event.pointerCount >= 2) {
                    if (drawing) {
                        eng.cancel()
                        drawing = false
                        if (strokeLayerIndex >= 0) h.onStrokeFinished(strokeLayerIndex, eng.strokeBounds())
                        strokeLayerIndex = -1
                    }
                    multiTouch = true
                    pinchStartSpan = span(event)
                    pinchStartScale = viewport.scale
                    pinchFocusX = focusX(event)
                    pinchFocusY = focusY(event)
                    hidePickPreviewNow()
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (clickCandidate && hypot(
                        (event.x - clickDownX).toDouble(),
                        (event.y - clickDownY).toDouble(),
                    ) > touchSlop
                ) {
                    clickCandidate = false
                }
                for (p in 0 until event.pointerCount) {
                    if (isStylusLike(event, p)) lastStylusAt = SystemClock.uptimeMillis()
                }
                if (multiTouch && event.pointerCount >= 2) {
                    handlePinch(event)
                    return true
                }
                if (!drawing && !multiTouch && !strokeWasEraser && showsPickPreview(h.currentTool())) {
                    val nx = viewport.screenToDocX(event.x).toInt()
                    val ny = viewport.screenToDocY(event.y).toInt()
                    if (nx != cursorX || ny != cursorY) {
                        cursorX = nx
                        cursorY = ny
                        h.onCursorChanged(nx, ny)
                        refreshPickPreview(doc, h, h.currentTool(), nx, ny)
                    }
                }
                if (drawing) {
                    val nx = viewport.screenToDocX(event.x).toInt()
                    val ny = viewport.screenToDocY(event.y).toInt()
                    if (nx != cursorX || ny != cursorY) {
                        cursorX = nx
                        cursorY = ny
                        h.onCursorChanged(nx, ny)
                        eng.move(nx, ny)
                        val activeTool = if (strokeWasEraser) ToolId.ERASER else h.currentTool()
                        if (showsPickPreview(activeTool)) {
                            refreshPickPreview(doc, h, activeTool, nx, ny)
                        }
                        refreshContent()
                    }
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                return true
            }

            MotionEvent.ACTION_UP -> {
                val shouldPerformClick = clickCandidate && !multiTouch
                val nx = viewport.screenToDocX(event.x).toInt()
                val ny = viewport.screenToDocY(event.y).toInt()
                if (nx != cursorX || ny != cursorY) {
                    cursorX = nx
                    cursorY = ny
                    h.onCursorChanged(nx, ny)
                }
                if (drawing) {
                    eng.move(nx, ny)
                    eng.end()
                    drawing = false
                    if (strokeLayerIndex >= 0) {
                        h.onStrokeFinished(strokeLayerIndex, eng.strokeBounds())
                    }
                    strokeLayerIndex = -1
                    val activeTool = if (strokeWasEraser) ToolId.ERASER else h.currentTool()
                    if (showsPickPreview(activeTool)) {
                        refreshPickPreview(doc, h, activeTool, nx, ny)
                    }
                    refreshContent()
                } else if (!multiTouch) {
                    if (!strokeWasEraser && showsPickPreview(h.currentTool())) {
                        refreshPickPreview(doc, h, h.currentTool(), nx, ny)
                    }
                }
                hidePickPreviewSoon()
                if (shouldPerformClick) performClick()
                clickCandidate = false
                multiTouch = false
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                clickCandidate = false
                if (drawing) {
                    eng.cancel()
                    drawing = false
                    if (strokeLayerIndex >= 0) h.onStrokeFinished(strokeLayerIndex, null)
                    strokeLayerIndex = -1
                }
                multiTouch = false
                hidePickPreviewNow()
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_HOVER_MOVE) {
            host?.let { syncPointerMode(it) }
            val doc = document
            if (doc != null) {
                val nx = clampDocX(viewport.screenToDocX(event.x).toInt())
                val ny = clampDocY(viewport.screenToDocY(event.y).toInt())
                if (pointerDraw) {
                    pointerX = nx.toFloat()
                    pointerY = ny.toFloat()
                }
                cursorX = nx
                cursorY = ny
            }
            host?.onCursorChanged(cursorX, cursorY)
            refreshOverlay()
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun beginStroke(x: Float, y: Float, h: CanvasHost, eng: StrokeEngine) {
        beginStrokeAtDoc(
            clampDocX(viewport.screenToDocX(x).toInt()),
            clampDocY(viewport.screenToDocY(y).toInt()),
            h,
            eng,
        )
    }

    /** Copies host tool settings into the engine and opens the stroke; TEXT only requests text input. */
    private fun beginStrokeAtDoc(docX: Int, docY: Int, h: CanvasHost, eng: StrokeEngine) {
        cursorX = docX
        cursorY = docY
        h.onCursorChanged(docX, docY)

        val tool = if (strokeWasEraser) ToolId.ERASER else h.currentTool()
        eng.tool = tool
        eng.color = h.currentColor()
        eng.brushSize = h.currentBrushSize()
        eng.shapeFilled = h.isShapeFilled()
        eng.secondaryColor = h.currentSecondaryColor()
        eng.lineSnapMode = when (h.currentLineSnap()) {
            "INTEGER_TAN" -> com.pixelin.editor.core.tools.PixelAlgorithms.LineSnap.INTEGER_TAN
            "SNAP_15" -> com.pixelin.editor.core.tools.PixelAlgorithms.LineSnap.SNAP_15
            else -> com.pixelin.editor.core.tools.PixelAlgorithms.LineSnap.FREE
        }
        eng.perfectPixel = h.perfectPixelEnabled()
        eng.tolerance = h.selectionTolerance()
        eng.roundBrush = h.currentBrushRound()
        eng.selectionSubtract = h.selectBrushSubtract()

        if (tool == ToolId.TEXT) {
            post { h.onTextRequest(docX, docY) }
            return
        }
        if (!tool.paints && !tool.isSelection) {
            return
        }
        if (eng.begin(docX, docY)) {
            drawing = true
            strokeLayerIndex = document?.activeLayerIndex ?: -1
            h.onStrokeStarted(strokeLayerIndex, eng.strokeSnapshot())
            refreshContent()
        }
    }

    /** Pinch: pans by focus delta and scales relative to the span captured at gesture start. */
    private fun handlePinch(event: MotionEvent) {
        val span = span(event)
        if (!span.isFinite() || span <= 0f) return
        if (pinchStartSpan <= 0f || !pinchStartSpan.isFinite()) {
            pinchStartSpan = span
            pinchStartScale = viewport.scale
            return
        }
        val fx = focusX(event)
        val fy = focusY(event)
        if (!fx.isFinite() || !fy.isFinite()) return

        viewport.pan(fx - pinchFocusX, fy - pinchFocusY)
        pinchFocusX = fx
        pinchFocusY = fy

        val target = pinchStartScale * (span / pinchStartSpan)
        if (!target.isFinite()) return
        viewport.setScaleAt(fx, fy, target)
        host?.onZoomChanged(viewport.scale)
        refreshOverlay()
    }

    private fun span(event: MotionEvent): Float {
        if (event.pointerCount < 2) return 0f
        return hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1))
    }

    private fun focusX(event: MotionEvent): Float =
        if (event.pointerCount >= 2) (event.getX(0) + event.getX(1)) / 2f else event.x

    private fun focusY(event: MotionEvent): Float =
        if (event.pointerCount >= 2) (event.getY(0) + event.getY(1)) / 2f else event.y
}
