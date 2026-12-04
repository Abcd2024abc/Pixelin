package com.pixelin.editor.ui.compose.panel.top

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import com.pixelin.editor.R
import com.pixelin.editor.core.tools.ToolGroup
import com.pixelin.editor.ui.canvas.LocalCanvasOverlay
import com.pixelin.editor.ui.compose.common.ActionGlyph
import com.pixelin.editor.ui.compose.common.ActionIcon
import com.pixelin.editor.ui.compose.common.HintBox
import com.pixelin.editor.ui.compose.common.VBar
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType
import com.pixelin.editor.ui.vm.EditorUiState
import kotlin.math.roundToInt

/** Action and tool strip driven by TopPanelOrder; drag reorders are reported upward. */
@Composable
fun EditorToolbar(
    state: EditorUiState,
    components: List<String>,
    onMoveComponent: (List<String>) -> Unit,
    actions: TopPanelActions,
    fileBar: @Composable () -> Unit,
    drawingTool: @Composable (ToolGroup) -> Unit,
) {
    ReorderableToolbarRow(
        components = components,
        onMove = onMoveComponent,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(PixelColors.surface),
    ) { component, currentComponents ->
        val index = currentComponents.indexOf(component)
        val previous = currentComponents.getOrNull(index - 1)
        val isTool = TopPanelOrder.isToolComponent(component)
        val previousIsTool = previous?.let(TopPanelOrder::isToolComponent) == true

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (index > 0 && (isTool != previousIsTool || !isTool)) {
                VBar(Modifier.padding(horizontal = 2.dp))
            }

            when (component) {
                TopPanelOrder.MENU -> GlyphButton(
                    kind = ActionIcon.MENU,
                    hint = t(R.string.menu_title),
                    selected = state.showMenu,
                    onClick = actions.openMenu,
                    onPositioned = actions.onMenuPositioned,
                )
                TopPanelOrder.HISTORY -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    GlyphButton(ActionIcon.UNDO, t(R.string.tb_undo), enabled = state.canUndo, onClick = actions.undo)
                    GlyphButton(ActionIcon.REDO, t(R.string.tb_redo), enabled = state.canRedo, onClick = actions.redo)
                }
                TopPanelOrder.FILES -> fileBar()
                TopPanelOrder.ZOOM -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    GlyphButton(ActionIcon.ZOOM_OUT, t(R.string.tb_zoom_out), onClick = actions.zoomOut)
                    ZoomLabel()
                    GlyphButton(ActionIcon.ZOOM_IN, t(R.string.tb_zoom_in), onClick = actions.zoomIn)
                    GlyphButton(ActionIcon.FIT, t(R.string.tb_fit), onClick = actions.fit)
                }
                TopPanelOrder.SAVE -> GlyphButton(ActionIcon.EXPORT, t(R.string.tb_save), onClick = actions.save)
                else -> {
                    val group = TopPanelOrder.toolGroup(component)
                    if (group != null) drawingTool(group)
                }
            }
        }
    }
}

@Composable
private fun ZoomLabel() {
    BasicText("${(LocalCanvasOverlay.current.zoom * 100).toInt()}%", style = PixelType.numeric)
}

@Composable
internal fun GlyphButton(
    kind: ActionIcon,
    hint: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
    onPositioned: ((IntRect) -> Unit)? = null,
) {
    val accent = LocalAccent.current
    // pointerInput keeps its key block alive, so taps must read state via rememberUpdatedState.
    val selectedNow = rememberUpdatedState(selected)
    val tint = when {
        !enabled -> PixelColors.onSurfaceDim.copy(alpha = 0.4f)
        selected -> accent
        else -> PixelColors.onSurface
    }
    HintBox(hint, showOnLongPress = false) {
        Box(
            Modifier
                .size(38.dp)
                .then(
                    if (onPositioned != null) {
                        Modifier.onGloballyPositioned { coordinates ->
                            val bounds = coordinates.boundsInWindow()
                            onPositioned(
                                IntRect(
                                    bounds.left.roundToInt(),
                                    bounds.top.roundToInt(),
                                    bounds.right.roundToInt(),
                                    bounds.bottom.roundToInt(),
                                ),
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .background(
                    if (selected) accent.copy(alpha = 0.18f) else Color.Transparent,
                    RoundedCornerShape(8.dp),
                )
                .pointerInput(kind, enabled) {
                    if (!enabled) return@pointerInput
                    var selectedAtDown = false
                    detectTapGestures(
                        onPress = {
                            selectedAtDown = selectedNow.value
                            tryAwaitRelease()
                        },
                        onTap = {
                            if (!(selectedNow.value && selectedAtDown)) onClick()
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            ActionGlyph(kind, tint)
        }
    }
}




