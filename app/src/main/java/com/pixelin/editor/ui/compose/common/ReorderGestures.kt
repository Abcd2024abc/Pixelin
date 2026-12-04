package com.pixelin.editor.ui.compose.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.withTimeoutOrNull

private const val DOUBLE_TAP_MS = 320L

/** Tap, double-tap and long-press drag recognizer; callbacks go through rememberUpdatedState so the gesture survives recomposition. */
@Composable
fun Modifier.reorderGestures(
    onTap: (Offset) -> Unit,
    onDoubleTap: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (offsetFromDown: Offset) -> Unit,
    onDragEnd: () -> Unit,
): Modifier {
    val tapNow = rememberUpdatedState(onTap)
    val doubleTapNow = rememberUpdatedState(onDoubleTap)
    val dragStartNow = rememberUpdatedState(onDragStart)
    val dragNow = rememberUpdatedState(onDrag)
    val dragEndNow = rememberUpdatedState(onDragEnd)
    var lastTapAt by remember { mutableLongStateOf(0L) }

    return this.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val ownedByChild = down.isConsumed
            val downTime = System.currentTimeMillis()
            val isDouble = downTime - lastTapAt < DOUBLE_TAP_MS
            val longPressTimeout = viewConfiguration.longPressTimeoutMillis
            var dragging = false
            var moved = false
            var lastPosition = down.position

            while (true) {
                val remaining = longPressTimeout - (System.currentTimeMillis() - downTime)
                val event = if (!dragging && !moved && remaining > 0L) {
                    withTimeoutOrNull(remaining) { awaitPointerEvent() }
                } else {
                    awaitPointerEvent()
                }
                if (event == null) {
                    // A child that consumed the down still taps but never starts a drag.
                    if (ownedByChild) continue
                    dragging = true
                    dragStartNow.value()
                    continue
                }
                val change = event.changes.firstOrNull() ?: break
                if (!dragging && !moved &&
                    (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                ) {
                    moved = true
                }
                if (dragging) {
                    dragNow.value(change.position - down.position)
                    change.consume()
                }
                lastPosition = change.position
                if (!change.pressed) break
            }

            if (dragging) {
                lastTapAt = 0L
                dragEndNow.value()
            } else if (!moved) {
                if (isDouble) {
                    lastTapAt = 0L
                    doubleTapNow.value()
                } else {
                    lastTapAt = System.currentTimeMillis()
                    tapNow.value(lastPosition)
                }
            }
        }
    }
}
