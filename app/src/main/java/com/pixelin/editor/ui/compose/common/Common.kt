package com.pixelin.editor.ui.compose.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType

/** Bordered label button; colors derive from accent, selection and enabled state. */
@Composable
fun PixelButton(
    label: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    accent: Color = LocalAccent.current,
    minWidth: Dp = 40.dp,
    onClick: () -> Unit,
) {
    val bg = when {
        !enabled -> PixelColors.surface.copy(alpha = 0.4f)
        selected -> accent.copy(alpha = 0.20f)
        else -> PixelColors.surfaceAlt
    }
    val fg = when {
        !enabled -> PixelColors.onSurfaceDim.copy(alpha = 0.5f)
        selected -> accent
        else -> PixelColors.onSurface
    }
    Box(
        modifier
            .sizeIn(minWidth = minWidth, minHeight = 36.dp)
            .background(bg, RoundedCornerShape(8.dp))
            .border(1.dp, if (selected) accent else PixelColors.border, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = label, style = PixelType.label.copy(color = fg))
    }
}

@Composable
fun ColorSwatch(
    color: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val accent = LocalAccent.current
    Box(
        modifier
            .size(28.dp)
            .background(Color(color), RoundedCornerShape(6.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) accent else PixelColors.border,
                shape = RoundedCornerShape(6.dp),
            )
            .clickable { onClick() },
    )
}

/** Drag-to-value slider; range and callback are read via rememberUpdatedState so the gesture never restarts. */
@Composable
fun PixelSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    trackColor: Color = PixelColors.surfaceHigh,
    accent: Color = LocalAccent.current,
    height: Dp = 30.dp,
    onValueChange: (Float) -> Unit,
) {
    val rangeNow by rememberUpdatedState(range)
    val onValueChangeNow by rememberUpdatedState(onValueChange)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val widthPx = size.width.toFloat()
                    if (widthPx <= 0f) return@awaitEachGesture
                    emitValue(widthPx, rangeNow, onValueChangeNow, down.position.x)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        change.consume()
                        emitValue(widthPx, rangeNow, onValueChangeNow, change.position.x)
                    }
                }
            },
    ) {
        val span = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
        val h = size.height
        val trackH = 6.dp.toPx()
        val cy = h / 2f
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, cy - trackH / 2f),
            size = Size(size.width, trackH),
            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
        )
        val ratio = ((value - range.start) / span).coerceIn(0f, 1f)
        val knobX = size.width * ratio
        drawRoundRect(
            color = accent,
            topLeft = Offset(0f, cy - trackH / 2f),
            size = Size(knobX, trackH),
            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
        )
        drawCircle(color = accent, radius = 9.dp.toPx(), center = Offset(knobX, cy))
        drawCircle(
            color = PixelColors.background,
            radius = 9.dp.toPx(),
            center = Offset(knobX, cy),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

private fun emitValue(
    widthPx: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    x: Float,
) {
    val span = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
    val ratio = (x / widthPx).coerceIn(0f, 1f)
    onValueChange(range.start + ratio * span)
}

@Composable
fun PixelDivider(modifier: Modifier = Modifier, color: Color = PixelColors.border) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

@Composable
fun PixelTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = TextStyle.Default,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    inputTransformation: InputTransformation? = null,
    onKeyboardAction: KeyboardActionHandler? = null,
    cursorBrush: Brush? = null,
    onFocusChanged: ((Boolean) -> Unit)? = null,
) {
    val state = rememberTextFieldState(value)
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    var programmaticText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { text ->
            if (text == programmaticText) {
                programmaticText = null
                return@collect
            }
            if (text != currentValue) currentOnValueChange(text)
        }
    }

    LaunchedEffect(value) {
        if (state.text.toString() != value) {
            programmaticText = value
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }

    BasicTextField(
        state = state,
        modifier = if (onFocusChanged == null) {
            modifier
        } else {
            modifier.onFocusChanged { onFocusChanged(it.isFocused) }
        },
        textStyle = textStyle,
        keyboardOptions = keyboardOptions,
        inputTransformation = inputTransformation,
        onKeyboardAction = onKeyboardAction,
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = cursorBrush ?: SolidColor(PixelColors.onSurface),
    )
}

/** Eats the first down so taps on a popup card never reach the dimmed backdrop. */
fun Modifier.consumeTaps(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()
    }
}
