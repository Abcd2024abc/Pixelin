package com.pixelin.editor.ui.compose.panel.top

import androidx.compose.ui.unit.IntRect
import com.pixelin.editor.ui.compose.panel.tools.ToolActions

/** Actions the top panel reports; onMenuPositioned feeds the anchored dropdown menu. */
data class TopPanelActions(
    val openFiles: (x: Int, y: Int) -> Unit,
    val undo: () -> Unit,
    val redo: () -> Unit,
    val openMenu: () -> Unit,
    val zoomIn: () -> Unit,
    val zoomOut: () -> Unit,
    val fit: () -> Unit,
    val save: () -> Unit,
    val onMenuPositioned: (IntRect) -> Unit,
    val setTopPanelOrder: (order: String) -> Unit,
    val tools: ToolActions,
)
