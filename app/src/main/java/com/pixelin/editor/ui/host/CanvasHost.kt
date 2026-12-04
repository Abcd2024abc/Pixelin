package com.pixelin.editor.ui.host

import com.pixelin.editor.core.document.PixelDocument
import com.pixelin.editor.core.render.CanvasBackground
import com.pixelin.editor.core.render.CanvasGrid
import com.pixelin.editor.core.tools.ToolId

/** Contract the canvas view uses to read editor state and report gestures back. */
interface CanvasHost {
    val document: PixelDocument

    fun currentTool(): ToolId
    fun currentColor(): Int
    fun currentSecondaryColor(): Int
    fun currentLineSnap(): String

    /** Increments whenever the view must discard its staged gesture state. */
    fun stageResetToken(): Int

    /** Called after the view dropped a staged gesture; a queued undo or redo may run now. */
    fun onStagingCanceled() {}

    fun selectionTolerance(): Int = 0

    fun palmRejectionEnabled(): Boolean = false

    fun currentBrushSize(): Int

    fun currentBrushRound(): Boolean = false

    fun selectBrushSubtract(): Boolean = false

    fun selectionMaskMode(): String = "SELECTED"

    fun pointerDraw(): Boolean = false

    fun pointerTwoHand(): Boolean = false

    fun isShapeFilled(): Boolean
    fun canvasBackground(): CanvasBackground
    fun canvasGrid(): CanvasGrid
    fun onionSkinEnabled(): Boolean
    fun perfectPixelEnabled(): Boolean
    fun canvasBackdropColor(): Int = 0xFF0E1015.toInt()

    /** before may be null when the gesture only touches the selection. */
    fun onStrokeStarted(layerIndex: Int, before: IntArray?)

    /** bounds may be null when the gesture changed only the selection. */
    fun onStrokeFinished(layerIndex: Int, bounds: com.pixelin.editor.core.IntRect? = null)
    fun onTextRequest(x: Int, y: Int)
    fun onColorPicked(color: Int)

    /** Reports a sampled selection colour; the foreground colour must not change. */
    fun onSelectionColorSampled(color: Int) {}

    fun onCursorChanged(x: Int, y: Int)
    fun onZoomChanged(scale: Float)
}
