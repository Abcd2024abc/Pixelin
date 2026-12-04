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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.pixelin.editor.R
import com.pixelin.editor.ui.compose.common.DialogScaffold
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.compose.common.PixelSlider
import com.pixelin.editor.ui.compose.common.PixelTextField
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType

/** Live text-tool editing: each keystroke and slider move goes through onChange, so edits apply before the dialog closes. */
@Composable
fun TextDialog(
    text: String,
    sizePx: Float,
    onChange: (String, Float) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val accent = LocalAccent.current
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
        keyboard?.show()
    }
    DialogScaffold(maxWidth = 520.dp, onDismiss = onCancel) {
        BasicText(t(R.string.tool_text), style = PixelType.title)
        Box(
            Modifier
                .fillMaxWidth()
                .background(PixelColors.surfaceAlt, RoundedCornerShape(8.dp))
                .border(1.dp, PixelColors.border, RoundedCornerShape(8.dp))
                .padding(10.dp),
        ) {
            PixelTextField(
                value = text,
                onValueChange = { onChange(it, sizePx) },
                textStyle = TextStyle(color = PixelColors.onSurface, fontSize = PixelType.label.fontSize),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText("${sizePx.toInt()}px", style = PixelType.caption)
            Box(Modifier.weight(1f)) {
                PixelSlider(
                    value = sizePx,
                    range = 6f..48f,
                    accent = accent,
                    onValueChange = { onChange(text, it) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PixelButton(t(R.string.action_cancel), minWidth = 80.dp, onClick = onCancel)
            // onConfirm only closes the dialog; the text is already applied by onChange.
            PixelButton(t(R.string.settings_close), accent = accent, onClick = onConfirm)
        }
    }
}
