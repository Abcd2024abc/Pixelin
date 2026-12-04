package com.pixelin.editor.ui.compose.common

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.PopupPositionProvider

/** Positions a popup under a supplied anchor rect, falling back to the composable's own bounds. */
class AnchorPopupPosition(
    private val anchor: IntRect? = null,
    private val gapPx: Int = 0,
    private val centerHorizontally: Boolean = false,
) : PopupPositionProvider {

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val base = anchor ?: anchorBounds
        val maxX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        val maxY = (windowSize.height - popupContentSize.height).coerceAtLeast(0)
        val x = if (centerHorizontally) {
            (base.left + (base.width - popupContentSize.width) / 2).coerceIn(0, maxX)
        } else {
            base.left.coerceIn(0, maxX)
        }

        // Flips above the anchor when the popup would overflow the bottom of the window.
        val below = base.bottom + gapPx
        val above = base.top - gapPx - popupContentSize.height
        val y = if (below + popupContentSize.height <= windowSize.height) {
            below.coerceIn(0, maxY)
        } else {
            above.coerceIn(0, maxY)
        }
        return IntOffset(x, y)
    }
}
