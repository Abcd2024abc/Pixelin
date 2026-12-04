package com.pixelin.editor.ui.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pixelin.editor.R
import com.pixelin.editor.ui.compose.common.DialogScaffold
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType

/** Confirms removing a palette; it only reports the choice, the caller performs the removal. */
@Composable
fun DeletePaletteDialog(
    name: String,
    isUserPalette: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DialogScaffold(onDismiss = onDismiss) {
        BasicText(t(R.string.color_delete_palette_title), style = PixelType.title)
        BasicText(t(R.string.color_delete_palette_message, name), style = PixelType.label)
        // Built-in presets get an extra note; user palettes only see the plain warning.
        if (!isUserPalette) {
            BasicText(
                t(R.string.color_delete_preset_message, name),
                style = PixelType.caption.copy(color = PixelColors.onSurfaceDim),
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PixelButton(t(R.string.action_cancel), minWidth = 80.dp, onClick = onDismiss)
            PixelButton(
                label = t(R.string.color_delete_confirm),
                accent = PixelColors.danger,
                minWidth = 80.dp,
                onClick = onConfirm,
            )
        }
    }
}
