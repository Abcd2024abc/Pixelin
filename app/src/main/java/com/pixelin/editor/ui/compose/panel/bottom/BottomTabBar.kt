package com.pixelin.editor.ui.compose.panel.bottom

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.theme.PixelColors

/** Docked tab row; the active panel is passed in and changes are reported back. */
@Composable
fun BottomTabBar(
    current: BottomPanel,
    onPick: (BottomPanel) -> Unit,
) {
    val accent = LocalAccent.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(PixelColors.surface)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Fixed tab width keeps the row from reflowing when a label changes length.
        BottomPanel.entries.forEach { panel ->
            PixelButton(
                label = panel.panelTitle(),
                selected = panel == current,
                accent = accent,
                minWidth = 64.dp,
                onClick = { onPick(panel) },
            )
        }
    }
}
