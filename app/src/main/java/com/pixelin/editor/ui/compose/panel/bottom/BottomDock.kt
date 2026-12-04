package com.pixelin.editor.ui.compose.panel.bottom

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType

/** Chip row plus the popup card of the open panel; the open panel is owned by the caller. */
@Composable
fun BottomDock(
    current: BottomPanel?,
    onPick: (BottomPanel) -> Unit,
    onDismiss: () -> Unit,
    card: @Composable (BottomPanel) -> Unit,
) {
    val dockOffsetPx = with(LocalDensity.current) { 52.dp.roundToPx() }

    Row(
        Modifier
            .fillMaxWidth()
            .background(PixelColors.surface)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BottomPanel.entries.forEach { panel ->
            DockChip(
                label = panel.dockLabel(),
                selected = current == panel,
                onClick = { onPick(panel) },
            )
        }
    }

    val open = current ?: return
    Popup(
        alignment = Alignment.BottomCenter,
        offset = IntOffset(0, -dockOffsetPx),
        onDismissRequest = onDismiss,
        // Non-focusable so the editor keeps focus while the card floats over the dock.
        properties = PopupProperties(focusable = false, dismissOnClickOutside = false),
    ) {
        card(open)
    }
}

@Composable
private fun DockChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Box(
        Modifier
            .size(width = 64.dp, height = 38.dp)
            .background(
                if (selected) accent.copy(alpha = 0.2f) else PixelColors.surface.copy(alpha = 0.92f),
                RoundedCornerShape(10.dp),
            )
            .border(1.dp, if (selected) accent else PixelColors.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = PixelType.label.copy(color = if (selected) accent else PixelColors.onSurface))
    }
}

/** Framed card for a floating panel: title, caller-supplied actions, close button and body. */
@Composable
fun FloatingPanelCard(
    title: String,
    onClose: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val accent = LocalAccent.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth(0.96f)
            .background(PixelColors.surface, shape)
            .border(1.dp, accent.copy(alpha = 0.55f), shape)
            .clip(shape),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(title, style = PixelType.caption.copy(color = accent))
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                actions()
                PixelButton("×", minWidth = 30.dp, onClick = onClose)
            }
        }
        content()
    }
}
