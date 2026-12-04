package com.pixelin.editor.ui.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.pixelin.editor.R
import com.pixelin.editor.ui.compose.common.DialogScaffold
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.compose.common.PixelTextField
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType

/** Picks a canvas size with preset buttons; onCreate is the only exit that yields a result. */
@Composable
fun NewCanvasDialog(
    defaultSize: Int,
    onDismiss: () -> Unit,
    onCreate: (Int, Int) -> Unit,
) {
    val accent = LocalAccent.current
    var width by remember { mutableIntStateOf(defaultSize) }
    var height by remember { mutableIntStateOf(defaultSize) }
    val presets = listOf(16, 32, 64, 128, 256)

    DialogScaffold(maxWidth = 520.dp, onDismiss = onDismiss) {
        BasicText(t(R.string.new_canvas_title), style = PixelType.title)
        BasicText(t(R.string.new_canvas_hint), style = PixelType.caption)

        SizeInput(t(R.string.canvas_width), width) { width = it }
        SizeInput(t(R.string.canvas_height), height) { height = it }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            presets.forEach { preset ->
                PixelButton(
                    label = "$preset",
                    selected = width == preset && height == preset,
                    accent = accent,
                ) {
                    width = preset
                    height = preset
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PixelButton(t(R.string.action_cancel), minWidth = 80.dp, onClick = onDismiss)
            PixelButton(
                label = "${t(R.string.new_canvas_title)} ${width}×${height}",
                accent = accent,
            ) { onCreate(width, height) }
        }
    }
}

@Composable
private fun SizeInput(label: String, value: Int, onChange: (Int) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    fun commit(raw: String) {
        val parsed = raw.toIntOrNull()
        // Out-of-range input is ignored rather than clamped, so the last valid size stays.
        if (parsed != null && parsed in 1..1024) onChange(parsed)
        editing = false
    }

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BasicText(label, style = PixelType.label)

        if (!editing) {
            Box(
                Modifier
                    .width(96.dp)
                    .background(PixelColors.surface, RoundedCornerShape(6.dp))
                    .border(1.dp, PixelColors.border, RoundedCornerShape(6.dp))
                    .clickable { editing = true }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                BasicText("$value", style = PixelType.numeric)
            }
        } else {
            var text by remember { mutableStateOf("") }
            var wasFocused by remember { mutableStateOf(false) }
            PixelTextField(
                value = text,
                onValueChange = { raw ->
                    val digits = raw.filter { ch -> ch.isDigit() }.take(4)
                    text = digits
                    digits.toIntOrNull()?.let { v -> if (v in 1..1024) onChange(v) }
                },
                textStyle = PixelType.numeric,
                inputTransformation = InputTransformation {
                    for (index in length - 1 downTo 0) {
                        if (!charAt(index).isDigit()) delete(index, index + 1)
                    }
                    if (length > 4) delete(4, length)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                onKeyboardAction = {
                    commit(text)
                    keyboard?.hide()
                },
                modifier = Modifier
                    .width(96.dp)
                    .focusRequester(focus)
                    .onFocusChanged { state ->
                        if (state.isFocused) {
                            wasFocused = true
                        } else if (wasFocused) {
                            commit(text)
                            wasFocused = false
                        }
                    }
                    .background(PixelColors.surface, RoundedCornerShape(6.dp))
                    .border(1.dp, accentColor(), RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            )
            LaunchedEffect(Unit) {
                runCatching { focus.requestFocus() }
                keyboard?.show()
            }
        }

        if (editing) {
            BasicText("1-1024", style = PixelType.caption)
        }
    }
}

@Composable
private fun accentColor(): Color = LocalAccent.current
