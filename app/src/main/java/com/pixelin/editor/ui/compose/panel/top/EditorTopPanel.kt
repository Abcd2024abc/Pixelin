package com.pixelin.editor.ui.compose.panel.top

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.pixelin.editor.core.tools.ToolGroup
import com.pixelin.editor.ui.compose.panel.tools.DrawingToolbar
import com.pixelin.editor.ui.compose.panel.tools.DrawingToolButton
import com.pixelin.editor.ui.vm.EditorUiState

/** Top panel; splits the stored component order into rows and owns the tool-options toggle. */
@Composable
fun EditorTopPanel(
    state: EditorUiState,
    actions: TopPanelActions,
) {
    val fullOrder = TopPanelOrder.parse(state.settings.topPanelOrder)
    val twoRows = state.settings.topPanelTwoRows
    val actionComponents = fullOrder.filterNot(TopPanelOrder::isToolComponent)
    val toolComponents = fullOrder.filter(TopPanelOrder::isToolComponent)
    // One row keeps every component; two rows give the tools a separate row.
    val toolbarComponents = if (twoRows) actionComponents else fullOrder
    var toolOptionsOpen by remember { mutableStateOf(false) }
    val toggleToolOptions = { toolOptionsOpen = !toolOptionsOpen }
    BackHandler(enabled = toolOptionsOpen) { toolOptionsOpen = false }

    fun moveComponents(components: List<String>) {
        actions.setTopPanelOrder(
            TopPanelOrder.encode(TopPanelOrder.reorderVisible(fullOrder, components)),
        )
    }

    Column {
        EditorToolbar(
            state = state,
            components = toolbarComponents,
            onMoveComponent = ::moveComponents,
            actions = actions,
            fileBar = {
                EditorFileBar(
                    fileName = state.currentFileName,
                    unsaved = state.isUntitled,
                    onOpenFiles = actions.openFiles,
                )
            },
            drawingTool = { group: ToolGroup ->
                DrawingToolButton(
                    group = group,
                    state = state,
                    actions = actions.tools,
                    optionsOpen = toolOptionsOpen,
                    onToggleOptions = toggleToolOptions,
                )
            },
        )

        DrawingToolbar(
            state = state,
            toolActions = actions.tools,
            components = toolComponents,
            onMoveComponent = ::moveComponents,
            showToolRow = twoRows,
            toolOptionsOpen = toolOptionsOpen,
            onToggleToolOptions = toggleToolOptions,
        )
    }
}
