package com.pixelin.editor.ui.compose.layer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.pixelin.editor.R
import com.pixelin.editor.ui.compose.common.EyeGlyph
import com.pixelin.editor.ui.compose.common.HintBox
import com.pixelin.editor.ui.compose.common.PanelMetrics
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.compose.common.PixelDivider
import com.pixelin.editor.ui.compose.common.PixelSlider
import com.pixelin.editor.ui.compose.common.reorderGestures
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType
import com.pixelin.editor.ui.vm.EditorUiState
import com.pixelin.editor.ui.vm.LayerGroupUi
import com.pixelin.editor.ui.vm.LayerUi
import kotlin.math.roundToInt

private val INDENT = 22.dp
private val EYE_WIDTH = 24.dp
private val EYE_GAP = 10.dp

/** Flattened layer rows: a group header precedes its members; collapsed groups skip members. */
private sealed interface LayerRow {
    data class Group(val group: LayerGroupUi) : LayerRow
    data class Layer(val layer: LayerUi, val indented: Boolean) : LayerRow
}

/** Renders the layer and group list with reordering, visibility and opacity; edits delegate upward. */
@Composable
fun LayersPanel(
    state: EditorUiState,
    onSelect: (Int) -> Unit,
    onRequestRename: (Int) -> Unit,
    onRequestGroupRename: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onToggleVisible: (Int) -> Unit,
    onOpacity: (Int, Float) -> Unit,
    onSelectGroup: (Int) -> Unit,
    onToggleGroupVisible: (Int, Boolean) -> Unit,
    onGroupOpacity: (Int, Float) -> Unit,
    onToggleGroupCollapsed: (Int) -> Unit,
    onAdd: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onMerge: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccent.current
    val density = LocalDensity.current
    // Drag steps use the measured row pitch, never a constant.
    val rowPitchPx = with(density) {
        (PanelMetrics.LayerRowHeight + PanelMetrics.LayerRowGap).toPx()
    }

    val rows: List<LayerRow> = remember(state.layers, state.groups) {
        buildList {
            val seenGroups = mutableSetOf<Int>()
            state.layers.asReversed().forEach { layer ->
                val groupId = layer.groupId
                if (groupId != 0) {
                    if (groupId !in seenGroups) {
                        val group = state.groups.firstOrNull { it.id == groupId }
                        if (group != null) {
                            add(LayerRow.Group(group))
                            seenGroups += groupId
                        }
                    }
                    if (state.groups.firstOrNull { it.id == groupId }?.collapsed == true) return@forEach
                }
                add(LayerRow.Layer(layer, indented = groupId != 0))
            }
        }
    }

    var draggingLayerIndex by remember { mutableIntStateOf(-1) }
    val dragOffset = remember { mutableStateOf(Offset.Zero) }
    var dropRow by remember { mutableIntStateOf(-1) }
    var dragStartRow by remember { mutableIntStateOf(-1) }

    fun layerIndexAtRow(row: Int, groupId: Int): Int {
        if (rows.isEmpty()) return -1
        for (offset in 0..rows.size) {
            val forward = row + offset
            if (forward in rows.indices) {
                (rows[forward] as? LayerRow.Layer)
                    ?.takeIf { it.layer.groupId == groupId }
                    ?.let { return it.layer.index }
            }
            val backward = row - offset
            if (backward in rows.indices) {
                (rows[backward] as? LayerRow.Layer)
                    ?.takeIf { it.layer.groupId == groupId }
                    ?.let { return it.layer.index }
            }
        }
        return -1
    }

    fun groupRowRange(groupId: Int): IntRange {
        if (groupId == 0) return rows.indices
        val memberRows = rows.indices.filter { index ->
            (rows[index] as? LayerRow.Layer)?.layer?.groupId == groupId
        }
        return if (memberRows.isEmpty()) rows.indices else memberRows.first()..memberRows.last()
    }

    Column(
        modifier
            .fillMaxWidth()
            .background(PixelColors.surface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(t(R.string.layers_title), style = PixelType.caption)
            BasicText("${state.layers.size}", style = PixelType.numeric)
            if (state.multiSelect) {
                BasicText(
                    "${state.selectedLayers.size}",
                    style = PixelType.numeric.copy(color = accent),
                )
            }
            Box(Modifier.weight(1f))
            PixelButton(t(R.string.layers_add), onClick = onAdd)
            PixelButton(t(R.string.layers_duplicate), onClick = onDuplicate)
            PixelButton(t(R.string.layers_merge), onClick = onMerge)
            PixelButton(t(R.string.layers_clear), onClick = onClear)
            PixelButton(t(R.string.layers_delete), accent = PixelColors.danger, onClick = onDelete)
        }

        PixelDivider()

        Box(
            Modifier
                .fillMaxWidth()
                .height(PanelMetrics.layerListHeight(rows.size)),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    // Scrolling is locked mid-drag so the row pitch stays valid.
                    .verticalScroll(rememberScrollState(), enabled = draggingLayerIndex < 0),
                verticalArrangement = Arrangement.spacedBy(PanelMetrics.LayerRowGap),
            ) {
                rows.forEachIndexed { rowIndex, row ->
                    when (row) {
                        is LayerRow.Group -> GroupRow(
                            group = row.group,
                            accent = accent,
                            selected = row.group.selected,
                            highlighted = draggingLayerIndex >= 0 && rowIndex == dropRow,
                            onTap = { onSelectGroup(row.group.id) },
                            onDoubleTap = { onRequestGroupRename(row.group.id) },
                            onToggleVisible = { onToggleGroupVisible(row.group.id, !row.group.visible) },
                            onOpacity = { onGroupOpacity(row.group.id, it) },
                            onToggleCollapsed = { onToggleGroupCollapsed(row.group.id) },
                        )
                        is LayerRow.Layer -> {
                            val layer = row.layer
                            val startPadding = if (row.indented) INDENT else 8.dp
                            // Eye hit area is measured from the row start, not a fixed constant.
                            val eyeEndPx = with(density) { (startPadding + EYE_WIDTH + EYE_GAP).toPx() }
                            val memberRange = groupRowRange(layer.groupId)
                            LayerRowView(
                                layer = layer,
                                startPadding = startPadding,
                                selected = layer.index in state.selectedLayers,
                                multiSelect = state.multiSelect,
                                highlighted = draggingLayerIndex >= 0 &&
                                    rowIndex == dropRow && layer.index != draggingLayerIndex,
                                dragging = layer.index == draggingLayerIndex,
                                dragOffset = dragOffset,
                                modifier = Modifier.reorderGestures(
                                    onTap = { position ->
                                        if (position.x <= eyeEndPx) {
                                            onToggleVisible(layer.index)
                                        } else {
                                            onSelect(layer.index)
                                        }
                                    },
                                    onDoubleTap = { onRequestRename(layer.index) },
                                    onDragStart = {
                                        draggingLayerIndex = layer.index
                                        dragStartRow = rows.indexOfFirst {
                                            it is LayerRow.Layer && it.layer.index == layer.index
                                        }
                                        dropRow = dragStartRow
                                        dragOffset.value = Offset.Zero
                                    },
                                    onDrag = { offset ->
                                        dragOffset.value = offset
                                        val steps = (offset.y / rowPitchPx).roundToInt()
                                        dropRow = (dragStartRow + steps).coerceIn(
                                            memberRange.first.coerceAtLeast(0),
                                            memberRange.last.coerceAtLeast(0),
                                        )
                                    },
                                    onDragEnd = {
                                        val from = draggingLayerIndex
                                        val to = if (dropRow >= 0) layerIndexAtRow(dropRow, layer.groupId) else -1
                                        draggingLayerIndex = -1
                                        dropRow = -1
                                        dragStartRow = -1
                                        dragOffset.value = Offset.Zero
                                        if (from >= 0 && to >= 0 && to != from) onMove(from, to)
                                    },
                                ),
                                onOpacity = { onOpacity(layer.index, it) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupRow(
    group: LayerGroupUi,
    accent: Color,
    selected: Boolean,
    highlighted: Boolean,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onToggleVisible: () -> Unit,
    onOpacity: (Float) -> Unit,
    onToggleCollapsed: () -> Unit,
) {
    val background = when {
        highlighted -> accent.copy(alpha = 0.22f)
        selected -> accent.copy(alpha = 0.14f)
        else -> PixelColors.surfaceHigh.copy(alpha = 0.6f)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(PanelMetrics.LayerRowHeight)
            .background(background, RoundedCornerShape(6.dp))
            .border(
                width = 1.dp,
                color = when {
                    highlighted -> accent
                    selected -> accent.copy(alpha = 0.7f)
                    else -> PixelColors.border
                },
                shape = RoundedCornerShape(6.dp),
            )
            .reorderGestures(
                onTap = { onTap() },
                onDoubleTap = onDoubleTap,
                onDragStart = {},
                onDrag = {},
                onDragEnd = {},
            )
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HintBox(t(R.string.layers_group_collapse)) {
            Box(
                Modifier
                    .size(width = 22.dp, height = 24.dp)
                    .reorderGestures(
                        onTap = { onToggleCollapsed() },
                        onDoubleTap = { onToggleCollapsed() },
                        onDragStart = {},
                        onDrag = {},
                        onDragEnd = {},
                    ),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    if (group.collapsed) "▸" else "▾",
                    style = PixelType.label.copy(color = accent),
                )
            }
        }
        HintBox(t(R.string.layers_group_visible)) {
            Box(
                Modifier
                    .size(22.dp)
                    .reorderGestures(
                        onTap = { onToggleVisible() },
                        onDoubleTap = { onToggleVisible() },
                        onDragStart = {},
                        onDrag = {},
                        onDragEnd = {},
                    ),
                contentAlignment = Alignment.Center,
            ) {
                EyeGlyph(visible = group.visible)
            }
        }
        BasicText(
            group.name,
            style = PixelType.label.copy(color = if (selected) accent else PixelColors.onSurface),
            modifier = Modifier.alpha(if (group.visible) 1f else 0.55f),
        )
        BasicText("${group.memberCount}", style = PixelType.caption)
        Box(Modifier.weight(1f))
        BasicText("${(group.opacity * 100).toInt()}%", style = PixelType.caption)
        Box(Modifier.size(width = 70.dp, height = PanelMetrics.LayerOpacitySliderHeight)) {
            PixelSlider(
                value = group.opacity,
                range = 0f..1f,
                trackColor = PixelColors.surfaceHigh,
                height = PanelMetrics.LayerOpacitySliderHeight,
                onValueChange = onOpacity,
            )
        }
    }
}

@Composable
private fun LayerRowView(
    layer: LayerUi,
    startPadding: Dp,
    selected: Boolean,
    multiSelect: Boolean,
    highlighted: Boolean,
    dragging: Boolean,
    dragOffset: MutableState<Offset>,
    modifier: Modifier,
    onOpacity: (Float) -> Unit,
) {
    val accent = LocalAccent.current
    val background = when {
        highlighted -> accent.copy(alpha = 0.22f)
        layer.active -> PixelColors.surfaceHigh
        selected -> accent.copy(alpha = 0.10f)
        else -> PixelColors.surfaceAlt.copy(alpha = 0.5f)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationY = if (dragging) dragOffset.value.y else 0f
                if (dragging) {
                    shadowElevation = 10.dp.toPx()
                    shape = RoundedCornerShape(6.dp)
                    clip = true
                }
            }
            .zIndex(if (dragging) 1f else 0f)
            .height(PanelMetrics.LayerRowHeight)
            .background(background, RoundedCornerShape(6.dp))
            .border(
                width = 1.dp,
                color = when {
                    highlighted -> accent
                    selected -> accent.copy(alpha = 0.75f)
                    else -> Color.Transparent
                },
                shape = RoundedCornerShape(6.dp),
            )
            .then(modifier)
            .padding(start = startPadding, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            EyeGlyph(visible = layer.visible)
        }
        BasicText(
            layer.name,
            style = if (multiSelect && selected) {
                PixelType.label.copy(color = accent)
            } else {
                PixelType.label.copy(
                    color = if (layer.active) PixelColors.accent else PixelColors.onSurface,
                )
            },
            modifier = Modifier.alpha(if (layer.visible) 1f else 0.55f),
        )
        Box(Modifier.weight(1f))
        BasicText("${(layer.opacity * 100).toInt()}%", style = PixelType.caption)
        Box(Modifier.size(width = 90.dp, height = PanelMetrics.LayerOpacitySliderHeight)) {
            PixelSlider(
                value = layer.opacity,
                range = 0f..1f,
                trackColor = PixelColors.surfaceHigh,
                height = PanelMetrics.LayerOpacitySliderHeight,
                onValueChange = onOpacity,
            )
        }
    }
}
