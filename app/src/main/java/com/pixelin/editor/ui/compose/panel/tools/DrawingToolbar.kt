package com.pixelin.editor.ui.compose.panel.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.pixelin.editor.core.tools.ToolGroup
import com.pixelin.editor.core.tools.ToolId
import com.pixelin.editor.ui.compose.common.HintBox
import com.pixelin.editor.ui.compose.common.ToolGroupGlyph
import com.pixelin.editor.ui.compose.panel.top.ReorderableToolbarRow
import com.pixelin.editor.ui.compose.panel.top.TopPanelOrder
import com.pixelin.editor.ui.i18n.title
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.vm.EditorUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Second toolbar row of drawing tools, rendered only when the top panel uses two rows. */
@Composable
fun DrawingToolbar(
    state: EditorUiState,
    toolActions: ToolActions,
    components: List<String>,
    onMoveComponent: (List<String>) -> Unit,
    showToolRow: Boolean,
    toolOptionsOpen: Boolean,
    onToggleToolOptions: () -> Unit,
) {
    if (showToolRow) {
        ReorderableToolbarRow(
            components = components,
            onMove = onMoveComponent,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(PixelColors.surface),
        ) { component, _ ->
            TopPanelOrder.toolGroup(component)?.let { group ->
                DrawingToolButton(
                    group = group,
                    state = state,
                    actions = toolActions,
                    optionsOpen = toolOptionsOpen,
                    onToggleOptions = onToggleToolOptions,
                )
            }
        }
    }
}

/** One tool-group button; tapping the active group opens the options popup anchored to this Box. */
@Composable
internal fun DrawingToolButton(
    group: ToolGroup,
    state: EditorUiState,
    actions: ToolActions,
    optionsOpen: Boolean,
    onToggleOptions: () -> Unit,
) {
    val accent = LocalAccent.current
    val scope = rememberCoroutineScope()
    val toolNow = rememberUpdatedState(state.tool)
    // pointerInput is keyed by group only, so taps read live state through updated values.
    val openNow = rememberUpdatedState(optionsOpen)
    val active = group == state.tool.group
    val names = buildString {
        ToolId.entries.filter { it.group == group }.forEachIndexed { index, tool ->
            if (index > 0) append(" / ")
            append(tool.title())
        }
    }

    Box {
        HintBox("${group.title()}\n$names", showOnLongPress = false) {
            Box(
                Modifier
                    .size(38.dp)
                    .background(
                        if (active) accent.copy(alpha = 0.18f) else Color.Transparent,
                        RoundedCornerShape(8.dp),
                    )
                    .border(
                        1.dp,
                        if (active) accent else PixelColors.border,
                        RoundedCornerShape(8.dp),
                    )
                    .pointerInput(group) {
                        var wasOpenAtDown = false
                        detectTapGestures(
                            onPress = {
                                wasOpenAtDown = openNow.value
                                tryAwaitRelease()
                            },
                            onTap = {
                                if (toolNow.value.group == group) {
                                    if (!wasOpenAtDown) {
                                        scope.launch {
                                            delay(80)
                                            onToggleOptions()
                                        }
                                    }
                                } else {
                                    actions.selectTool(actions.toolForGroup(group))
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                ToolGroupGlyph(group, if (active) accent else PixelColors.onSurface)
            }
        }

        if (active && optionsOpen) {
            ToolOptionsPanel(
                state = state,
                provider = actions.provider,
                onAction = actions.applyOptions,
                onClose = onToggleOptions,
            )
        }
    }
}
