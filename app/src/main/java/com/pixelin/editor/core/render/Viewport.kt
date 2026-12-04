package com.pixelin.editor.core.render

import com.pixelin.editor.core.document.PixelDocument

/** Uniform document-to-screen transform: screen = doc * scale + offset. */
class Viewport {
    var scale: Float = 1f
        private set
    var offsetX: Float = 0f
        private set
    var offsetY: Float = 0f
        private set

    fun docToScreenX(x: Float): Float = x * scale + offsetX
    fun docToScreenY(y: Float): Float = y * scale + offsetY
    fun screenToDocX(x: Float): Float = (x - offsetX) / scale
    fun screenToDocY(y: Float): Float = (y - offsetY) / scale

    fun pan(dx: Float, dy: Float) {
        offsetX += dx
        offsetY += dy
    }

    fun zoomAround(pivotX: Float, pivotY: Float, factor: Float) {
        if (!factor.isFinite() || !pivotX.isFinite() || !pivotY.isFinite()) return
        val newScale = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        if (!newScale.isFinite() || newScale == scale) return
        setScaleAt(pivotX, pivotY, newScale)
    }

    /** Rescales while keeping the document point under the pivot fixed. */
    fun setScaleAt(pivotX: Float, pivotY: Float, newScale: Float) {
        if (!newScale.isFinite() || !pivotX.isFinite() || !pivotY.isFinite()) return
        val docX = screenToDocX(pivotX)
        val docY = screenToDocY(pivotY)
        scale = newScale.coerceIn(MIN_SCALE, MAX_SCALE)
        offsetX = pivotX - docX * scale
        offsetY = pivotY - docY * scale
    }

    /** Centers the document in the view with padding; scale is clamped to the allowed range. */
    fun fit(viewWidth: Float, viewHeight: Float, doc: PixelDocument, padding: Float = 48f) {
        if (viewWidth <= 0f || viewHeight <= 0f) return
        val sx = (viewWidth - padding * 2) / doc.width
        val sy = (viewHeight - padding * 2) / doc.height
        scale = minOf(sx, sy).coerceIn(MIN_SCALE, MAX_SCALE)
        offsetX = (viewWidth - doc.width * scale) / 2f
        offsetY = (viewHeight - doc.height * scale) / 2f
    }

    fun reset() {
        scale = 1f
        offsetX = 0f
        offsetY = 0f
    }

    companion object {
        const val MIN_SCALE = 0.5f
        const val MAX_SCALE = 64f
    }
}
