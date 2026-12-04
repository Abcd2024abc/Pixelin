package com.pixelin.editor.ui.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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

/** Asks for a save name, starting empty for an untitled document; the caller performs the save. */
@Composable
fun SaveNameDialog(
    initialName: String,
    isUntitled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val accent = LocalAccent.current
    var name by remember { mutableStateOf(if (isUntitled) "" else initialName) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }

    DialogScaffold(onDismiss = onDismiss) {
        BasicText(t(R.string.save_name_title), style = PixelType.title)
        BasicText(t(R.string.save_name_hint), style = PixelType.caption)

        PixelTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            inputTransformation = InputTransformation {
                // Literal 40; keep in sync with MAX_NAME_LENGTH.
                if (length > 40) delete(40, length)
            },
            textStyle = PixelType.label,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = {
                if (name.isNotBlank()) onConfirm(name.trim())
                keyboard?.hide()
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .background(PixelColors.surface, RoundedCornerShape(8.dp))
                .border(1.dp, accent, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PixelButton(t(R.string.action_cancel), minWidth = 80.dp, onClick = onDismiss)
            PixelButton(
                label = t(R.string.action_save),
                accent = accent,
                enabled = name.isNotBlank(),
            ) { onConfirm(name.trim()) }
        }
    }
}
