package com.pixelin.editor.core.tools.plugin

import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.document.PixelLayer

/** Per-gesture inputs for a plugin; selectionMask is width*height when set. */
class StrokeContext(
    var layer: PixelLayer,
    var color: Int,
    var secondaryColor: Int,
    var brushSize: Int,
    var shapeFilled: Boolean,
    var perfectPixel: Boolean,
    var selection: IntRect? = null,
    var selectionMask: BooleanArray? = null,
    var tolerance: Int = 0,
    var roundBrush: Boolean = false,
    var selectionSubtract: Boolean = false,
    var baseSnapshot: IntArray? = null,
)

/** Dirty rect the plugin touched and whether any pixel changed. */
data class StrokeResult(
    val dirty: IntRect,
    val changed: Boolean,
)

/** Gesture contract: begin then move then end (or cancel); dirty must cover every touched pixel. */
interface ToolPlugin {
    fun begin(ctx: StrokeContext, x: Int, y: Int): StrokeResult
    fun move(ctx: StrokeContext, x: Int, y: Int): StrokeResult
    fun end(): StrokeResult
    fun reset()

    fun cancel(layer: PixelLayer): Boolean = false

    companion object {
        val NONE = StrokeResult(IntRect.EMPTY, false)
    }
}
