package com.pixelin.editor.ui.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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

/** Imports palette text; onImport returns an error string resource, or null once the palette is stored. */
@Composable
fun PaletteImportDialog(
    onDismiss: () -> Unit,
    onPickFile: () -> Unit,
    onImport: (name: String, text: String) -> Int?,
) {
    val accent = LocalAccent.current
    val focusRequester = remember { FocusRequester() }
    var name by remember { mutableStateOf("") }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    val textState = rememberTextFieldState("")

    DialogScaffold(maxWidth = 560.dp, onDismiss = onDismiss) {
        BasicText(t(R.string.palette_import_title), style = PixelType.title)

        BasicText(t(R.string.palette_import_name), style = PixelType.caption)
        Box(
            Modifier
                .fillMaxWidth()
                .background(PixelColors.surfaceAlt, RoundedCornerShape(8.dp))
                .border(1.dp, PixelColors.border, RoundedCornerShape(8.dp))
                .padding(10.dp),
        ) {
            PixelTextField(
                value = name,
                onValueChange = {
                    name = it
                    errorRes = null
                },
                textStyle = TextStyle(
                    color = PixelColors.onSurface,
                    fontSize = PixelType.label.fontSize,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                cursorBrush = SolidColor(accent),
            )
        }

        BasicText(
            t(R.string.palette_import_hint),
            style = PixelType.caption.copy(color = PixelColors.onSurfaceDim),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .background(PixelColors.surfaceAlt, RoundedCornerShape(8.dp))
                .border(1.dp, PixelColors.border, RoundedCornerShape(8.dp))
                .padding(10.dp),
        ) {
            BasicTextField(
                state = textState,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(
                    color = PixelColors.onSurface,
                    fontSize = PixelType.caption.fontSize,
                ),
                lineLimits = TextFieldLineLimits.MultiLine(
                    minHeightInLines = 6,
                    maxHeightInLines = 6,
                ),
                cursorBrush = SolidColor(accent),
            )
        }

        errorRes?.let {
            BasicText(t(it), style = PixelType.caption.copy(color = PixelColors.danger))
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PixelButton(t(R.string.palette_import_file), minWidth = 96.dp) {
                // Close first so the SAF picker is not stacked behind this dialog.
                onDismiss()
                onPickFile()
            }
            Box(Modifier.weight(1f))
            PixelButton(t(R.string.action_cancel), minWidth = 72.dp, onClick = onDismiss)
            PixelButton(t(R.string.palette_import_do), accent = accent, minWidth = 72.dp) {
                val result = onImport(name, textState.text.toString())
                if (result == null) onDismiss() else errorRes = result
            }
        }
    }
}
