package com.pixelin.editor.ui.compose.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType
import kotlinx.coroutines.delay
import com.pixelin.editor.ui.theme.LocalAccent

/** Shows a tooltip on hover or long press; the bubble lives in its own popup window above the anchor. */
@Composable
fun HintBox(
    hint: String,
    modifier: Modifier = Modifier,
    showOnLongPress: Boolean = true,
    content: @Composable () -> Unit,
) {
    var pressStart by remember { mutableStateOf<Long?>(null) }
    var longPressed by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    LaunchedEffect(hint, showOnLongPress) {
        longPressed = false
    }

    // The hold time gates the long-press hint; lifting the pointer before it elapses cancels.
    LaunchedEffect(pressStart, showOnLongPress) {
        if (!showOnLongPress) {
            longPressed = false
        } else if (pressStart != null) {
            delay(430)
            longPressed = true
        } else if (longPressed) {
            delay(1200)
            longPressed = false
        }
    }

    val longPressListener = if (showOnLongPress) {
        Modifier.pointerInput(hint) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull() ?: continue
                    if (change.pressed) {
                        if (pressStart == null) pressStart = change.uptimeMillis
                    } else {
                        pressStart = null
                    }
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier
            .hoverable(interaction)
            .then(longPressListener),
    ) {
        content()
        if ((hovered || longPressed) && hint.isNotBlank()) {
            Popup(popupPositionProvider = HintPositionProvider, onDismissRequest = {}) {
                HintBubble(hint)
            }
        }
    }
}

@Composable
private fun HintBubble(text: String) {
    val accent = LocalAccent.current
    Box(
        Modifier
            .background(PixelColors.surfaceHigh, RoundedCornerShape(8.dp))
            .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        BasicText(text, style = PixelType.caption.copy(color = PixelColors.onSurface))
    }
}

/** Places the bubble at the anchor's left edge and clamps it inside the window. */
private object HintPositionProvider : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        val x = anchorBounds.left.coerceIn(0, maxX)
        val y = (anchorBounds.bottom + 8).coerceAtMost(
            (windowSize.height - popupContentSize.height).coerceAtLeast(0),
        )
        return IntOffset(x, y)
    }
}

