package com.pixelin.editor.ui.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.pixelin.editor.R
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.compose.common.PixelTextField
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType

/** Edits one frame duration in ms; digits only, clamped into minMs..maxMs when submitted. */
@Composable
fun FrameDurationDialog(
    initialMs: Int,
    minMs: Int,
    maxMs: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val accent = LocalAccent.current
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var text by remember { mutableStateOf(initialMs.toString()) }
    var error by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }

    fun submit() {
        val parsed = text.toIntOrNull()
        if (parsed == null || parsed <= 0) {
            error = true
            return
        }
        // Clamp rather than reject, so typing a too small value still yields the minimum.
        onConfirm(parsed.coerceIn(minMs, maxMs))
    }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier
                .background(PixelColors.surface, RoundedCornerShape(14.dp))
                .border(1.dp, PixelColors.border, RoundedCornerShape(14.dp))
                .padding(18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(t(R.string.tl_duration_hint), style = PixelType.caption)
                Box(
                    Modifier
                        .background(PixelColors.surfaceAlt, RoundedCornerShape(8.dp))
                        .border(
                            1.dp,
                            if (error) PixelColors.danger else PixelColors.border,
                            RoundedCornerShape(8.dp),
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    PixelTextField(
                        value = text,
                        onValueChange = { next ->
                            text = next.filter { it.isDigit() }.take(4)
                            error = false
                        },
                        textStyle = TextStyle(
                            color = PixelColors.onSurface,
                            fontSize = PixelType.label.fontSize,
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        onKeyboardAction = { submit() },
                        modifier = Modifier
                            .fillMaxWidth(0.35f)
                            .focusRequester(focusRequester),
                        cursorBrush = SolidColor(accent),
                    )
                }
                BasicText("ms", style = PixelType.caption)
                Box(Modifier.weight(1f))
                PixelButton(t(R.string.action_cancel), onClick = onDismiss)
                PixelButton(t(R.string.action_ok), accent = accent, onClick = { submit() })
            }
        }
    }
}
