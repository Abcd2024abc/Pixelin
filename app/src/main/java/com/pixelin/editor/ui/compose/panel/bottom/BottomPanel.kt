package com.pixelin.editor.ui.compose.panel.bottom

import androidx.compose.runtime.Composable
import com.pixelin.editor.R
import com.pixelin.editor.ui.i18n.t

enum class BottomPanel { BRUSH, COLOR, LAYERS, FRAMES }

/** Short chip label; the docked tabs use the longer title instead. */
@Composable
fun BottomPanel.dockLabel(): String = t(
    when (this) {
        BottomPanel.BRUSH -> R.string.dock_brush
        BottomPanel.COLOR -> R.string.dock_color
        BottomPanel.LAYERS -> R.string.dock_layers
        BottomPanel.FRAMES -> R.string.dock_frames
    },
)

/** Title for the floating card header and the docked tabs. */
@Composable
fun BottomPanel.panelTitle(): String = t(
    when (this) {
        BottomPanel.BRUSH -> R.string.brush_size
        BottomPanel.COLOR -> R.string.color_title
        BottomPanel.LAYERS -> R.string.layers_title
        BottomPanel.FRAMES -> R.string.tl_frames
    },
)
