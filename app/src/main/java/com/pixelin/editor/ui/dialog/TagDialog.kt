package com.pixelin.editor.ui.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pixelin.editor.R
import com.pixelin.editor.ui.compose.common.DialogScaffold
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.compose.common.PixelTextField
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType

/** Edits a frame tag name and range; frames are shown 1-based and reported 0-based with from <= to. */
@Composable
fun TagDialog(
    title: String,
    initialName: String,
    initialFrom: Int,
    initialTo: Int,
    frameCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (name: String, from: Int, to: Int) -> Unit,
) {
    val accent = LocalAccent.current
    var name by remember(initialName) { mutableStateOf(initialName) }
    var fromText by remember(initialFrom) { mutableStateOf((initialFrom + 1).toString()) }
    var toText by remember(initialTo) { mutableStateOf((initialTo + 1).toString()) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }

    // 1-based in the UI, 0-based in the model, and clamped to the frame count.
    fun parsed(text: String, fallback: Int): Int =
        (text.toIntOrNull() ?: (fallback + 1)).let { (it - 1).coerceIn(0, frameCount - 1) }

    fun submit() {
        if (name.isBlank()) return
        val a = parsed(fromText, initialFrom)
        val b = parsed(toText, initialTo)
        onConfirm(name.trim(), minOf(a, b), maxOf(a, b))
    }

    DialogScaffold(onDismiss = onDismiss) {
        BasicText(title, style = PixelType.title)
        BasicText(t(R.string.tl_tag_range, frameCount), style = PixelType.caption)

        PixelTextField(
            value = name,
            onValueChange = { name = it.take(MAX_NAME_LENGTH) },
            inputTransformation = InputTransformation {
                if (length > MAX_NAME_LENGTH) delete(MAX_NAME_LENGTH, length)
            },
            textStyle = PixelType.label,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = {
                submit()
                keyboard?.hide()
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .background(PixelColors.surface, RoundedCornerShape(8.dp))
                .border(1.dp, accent, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(t(R.string.tl_tag_from), style = PixelType.caption)
            NumberField(
                value = fromText,
                onValueChange = { fromText = it.take(4) },
                onDone = {
                    submit()
                    keyboard?.hide()
                },
            )
            BasicText(t(R.string.tl_tag_to), style = PixelType.caption)
            NumberField(
                value = toText,
                onValueChange = { toText = it.take(4) },
                onDone = {
                    submit()
                    keyboard?.hide()
                },
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PixelButton(t(R.string.action_cancel), minWidth = 80.dp, onClick = onDismiss)
            PixelButton(
                label = t(R.string.action_save),
                accent = accent,
                enabled = name.isNotBlank(),
            ) { submit() }
        }
    }
}

@Composable
private fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    PixelTextField(
        value = value,
        onValueChange = { next -> onValueChange(next.filter { it.isDigit() }) },
        inputTransformation = InputTransformation {
            if (length > 4) delete(4, length)
        },
        textStyle = PixelType.label,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        onKeyboardAction = { onDone() },
        modifier = Modifier
            .width(72.dp)
            .background(PixelColors.surface, RoundedCornerShape(8.dp))
            .border(1.dp, PixelColors.border, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    )
}
