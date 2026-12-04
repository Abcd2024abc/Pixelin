package com.pixelin.editor.ui.canvas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.pixelin.editor.R
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType
import kotlin.math.roundToInt

@Composable
/** Draggable round button that stands in for the stylus button while pointer drawing is on. */
fun PointerDrawButton(
    onPressDown: () -> Unit,
    onPressUp: () -> Unit,
    onDragStart: () -> Unit = {},
) {
    val accent = LocalAccent.current
    var pressed by remember { mutableStateOf(false) }
    var offsetX by rememberSaveable { mutableStateOf(0f) }
    val density = LocalDensity.current
    val dragSlopPx = with(density) { DRAG_SLOP_DP.dp.toPx() }
    val screenWidthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    // Negative bound: the button slides left only as far as the screen edge allows.
    val minOffsetX = (with(density) { (EDGE_PADDING_DP + BUTTON_SIZE_DP + SCREEN_MARGIN_DP).dp.toPx() } -
        screenWidthPx).coerceAtMost(0f)

    Box(
        Modifier
            .offset { IntOffset(offsetX.roundToInt(), 0) }
            .size(BUTTON_SIZE_DP.dp)
            .background(
                if (pressed) accent.copy(alpha = 0.45f) else PixelColors.surface.copy(alpha = 0.92f),
                CircleShape,
            )
            .border(2.dp, accent, CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onPressDown()
                    try {
                        val start = down.position + Offset(offsetX, 0f)
                        var lastPos = start
                        var dragging = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val pos = change.position + Offset(offsetX, 0f)
                            // Past the slop the press stops drawing and turns into moving the button.
                            if (!dragging && (pos - start).getDistance() > dragSlopPx) {
                                dragging = true
                                onDragStart()
                            }
                            if (dragging) {
                                offsetX = (offsetX + (pos.x - lastPos.x)).coerceIn(minOffsetX, 0f)
                                change.consume()
                            }
                            lastPos = pos
                        }
                    } finally {
                        pressed = false
                        onPressUp()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(t(R.string.pointer_draw_button), style = PixelType.label.copy(color = accent))
    }
}

private const val DRAG_SLOP_DP = 24f
private const val BUTTON_SIZE_DP = 88f
private const val SCREEN_MARGIN_DP = 16f
private const val EDGE_PADDING_DP = 24f
