package com.pixelin.editor.ui.canvas

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** Cursor and zoom values published from the canvas View to the Compose overlay; read-only outside. */
class CanvasOverlayState {
    var cursorX by mutableIntStateOf(-1)
        private set
    var cursorY by mutableIntStateOf(-1)
        private set
    var zoom by mutableFloatStateOf(1f)
        private set

    fun setCursor(x: Int, y: Int) {
        if (cursorX == x && cursorY == y) return
        cursorX = x
        cursorY = y
    }

    fun updateZoom(scale: Float) {
        if (!scale.isFinite() || kotlin.math.abs(scale - zoom) < 0.001f) return
        zoom = scale
    }
}

/** Static local: one overlay instance per app, so writers are the View only. */
val LocalCanvasOverlay = staticCompositionLocalOf { CanvasOverlayState() }
