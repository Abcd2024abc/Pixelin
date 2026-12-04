package com.pixelin.editor.ui.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.pixelin.editor.R
import com.pixelin.editor.ui.compose.common.DialogScaffold
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.compose.common.PixelTextField
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType

/** Names a new user palette; the text and the error resource stay with the caller, which also stores the palette. */
@Composable
fun NewPaletteDialog(
    name: String,
    nameError: Int?,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }

    DialogScaffold(maxWidth = 420.dp, onDismiss = onDismiss) {
        BasicText(t(R.string.color_new_palette), style = PixelType.title)
        BasicText(
            t(R.string.color_palette_name),
            style = PixelType.caption.copy(color = PixelColors.onSurfaceDim),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .background(PixelColors.surfaceAlt, RoundedCornerShape(8.dp))
                .border(1.dp, PixelColors.border, RoundedCornerShape(8.dp))
                .padding(10.dp),
        ) {
            PixelTextField(
                value = name,
                onValueChange = onNameChange,
                textStyle = TextStyle(
                    color = PixelColors.onSurface,
                    fontSize = PixelType.label.fontSize,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                cursorBrush = SolidColor(LocalAccent.current),
            )
        }
        nameError?.let {
            BasicText(t(it), style = PixelType.caption.copy(color = PixelColors.danger))
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelButton(t(R.string.action_cancel), onClick = onDismiss)
            Box(Modifier.size(8.dp))
            PixelButton(
                t(R.string.color_create),
                accent = LocalAccent.current,
                onClick = onConfirm,
            )
        }
    }
}
