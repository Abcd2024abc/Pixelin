package com.pixelin.editor.ui.compose.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.pixelin.editor.R
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.compose.common.consumeTaps
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType

/** Pointer hint sheet; explains one-hand and two-hand pointer modes. */
@Composable
fun PointerHintDialog(twoHand: Boolean, onDismiss: () -> Unit) {
    val accent = LocalAccent.current
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xD9000000))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth(0.86f)
                .background(PixelColors.surface, RoundedCornerShape(14.dp))
                .border(1.dp, PixelColors.border, RoundedCornerShape(14.dp))
                .consumeTaps()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(t(R.string.pointer_hint_title), style = PixelType.title)
            BasicText(
                t(if (twoHand) R.string.pointer_hint_two_body else R.string.pointer_hint_one_body),
                style = PixelType.caption,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                PixelButton(t(R.string.dialog_got_it), accent = accent, minWidth = 96.dp, onClick = onDismiss)
            }
        }
    }
}
