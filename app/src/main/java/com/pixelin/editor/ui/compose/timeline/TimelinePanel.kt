package com.pixelin.editor.ui.compose.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.pixelin.editor.R
import com.pixelin.editor.ui.compose.common.AnchorPopupPosition
import com.pixelin.editor.ui.compose.common.EyeGlyph
import com.pixelin.editor.ui.compose.common.HintBox
import com.pixelin.editor.ui.compose.common.PanelMetrics
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.compose.common.PixelSlider
import com.pixelin.editor.ui.compose.common.PixelTextField
import com.pixelin.editor.ui.compose.common.VBar
import com.pixelin.editor.ui.compose.common.reorderGestures
import com.pixelin.editor.ui.dialog.RenameDialog
import com.pixelin.editor.ui.dialog.TagDialog
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType
import com.pixelin.editor.ui.vm.EditorUiState
import com.pixelin.editor.ui.vm.FrameTagUi
import com.pixelin.editor.ui.vm.LayerGroupUi
import com.pixelin.editor.ui.dialog.FrameDurationDialog
import com.pixelin.editor.ui.vm.LayerUi
import kotlin.math.roundToInt

private val FRAME_PITCH = PanelMetrics.FrameCellWidth + PanelMetrics.FrameCellPadding * 2
private val TAG_LANE_HEIGHT = 16.dp
private val MEMBER_INDENT = 14.dp
private const val MIN_FRAME_MS = 40
private const val MAX_FRAME_MS = 1000

/** Flattened timeline rows: a group header precedes its members; collapsed groups skip members. */
private sealed interface TimelineRow {
    data class Group(val group: LayerGroupUi) : TimelineRow
    data class Layer(val layer: LayerUi, val indented: Boolean) : TimelineRow
}

/** Renders transport, tag lanes, frame header and cel grid; owns drag state and local dialogs. */
@Composable
fun TimelinePanel(
    state: EditorUiState,
    actions: TimelineActions,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccent.current
    val density = LocalDensity.current
    val activeDuration = state.frames.getOrNull(state.activeFrame)?.durationMs
        ?: state.settings.frameDurationMs
    val scroll = rememberScrollState()
    val rowListState = rememberLazyListState()
    // Drag deltas become cells and rows through the measured pitch, never constants.
    val framePitchPx = with(density) { FRAME_PITCH.toPx() }
    val rowPitchPx = with(density) {
        (PanelMetrics.FrameRowHeight + PanelMetrics.FrameRowGap).toPx()
    }

    var menuOpen by remember { mutableStateOf(false) }
    var tagsCollapsed by remember { mutableStateOf(false) }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var durationDialogOpen by remember { mutableStateOf(false) }

    if (durationDialogOpen) {
        FrameDurationDialog(
            initialMs = activeDuration,
            minMs = MIN_FRAME_MS,
            maxMs = MAX_FRAME_MS,
            onDismiss = { durationDialogOpen = false },
            onConfirm = { ms ->
                durationDialogOpen = false
                actions.setActiveFrameDuration(ms)
            },
        )
    }

    var draggingFrame by remember { mutableIntStateOf(-1) }
    val frameOffset = remember { mutableStateOf(Offset.Zero) }
    var frameDrop by remember { mutableIntStateOf(-1) }
    var draggingLayer by remember { mutableIntStateOf(-1) }
    val layerOffset = remember { mutableStateOf(Offset.Zero) }
    var layerDrop by remember { mutableIntStateOf(-1) }
    var layerStartRow by remember { mutableIntStateOf(-1) }
    val frameCount = state.frames.size
    val rows: List<TimelineRow> = remember(state.layers, state.groups) {
        buildList {
            val seen = mutableSetOf<Int>()
            state.layers.asReversed().forEach { layer ->
                val groupId = layer.groupId
                if (groupId != 0) {
                    if (groupId !in seen) {
                        val group = state.groups.firstOrNull { it.id == groupId }
                        if (group != null) {
                            add(TimelineRow.Group(group))
                            seen += groupId
                        }
                    }
                    if (state.groups.firstOrNull { it.id == groupId }?.collapsed == true) return@forEach
                }
                add(TimelineRow.Layer(layer, indented = groupId != 0))
            }
        }
    }

    fun endFrameDrag() {
        val from = draggingFrame
        val to = frameDrop
        draggingFrame = -1
        frameDrop = -1
        frameOffset.value = Offset.Zero
        if (from >= 0 && to >= 0 && to != from) actions.moveFrame(from, to)
    }

    fun endLayerDrag(groupId: Int) {
        val from = draggingLayer
        val to = if (layerDrop >= 0) nearestLayerInGroup(layerDrop, groupId, rows) else -1
        draggingLayer = -1
        layerDrop = -1
        layerStartRow = -1
        layerOffset.value = Offset.Zero
        if (from >= 0 && to >= 0 && to != from) actions.moveLayer(from, to)
    }

    Column(
        modifier
            .fillMaxWidth()
            .background(PixelColors.surface)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FlowRow(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                HintBox(t(if (state.isPlaying) R.string.tl_pause else R.string.tl_play)) {
                    PixelButton(
                        label = if (state.isPlaying) "■" else "▶",
                        minWidth = 34.dp,
                        accent = accent,
                        onClick = actions.togglePlayback,
                    )
                }
                HintBox(t(R.string.tl_prev)) { PixelButton("‹", minWidth = 30.dp, onClick = actions.previousFrame) }
                HintBox(t(R.string.tl_next)) { PixelButton("›", minWidth = 30.dp, onClick = actions.nextFrame) }
                HintBox(t(R.string.tl_add_frame)) {
                    PixelButton("+F", minWidth = 32.dp, onClick = { actions.addFrame(false) })
                }
                HintBox(t(R.string.tl_dup_frame)) {
                    PixelButton("⧉", minWidth = 32.dp, onClick = { actions.addFrame(true) })
                }
                HintBox(t(R.string.tl_del_frame)) {
                    PixelButton("−F", minWidth = 32.dp, accent = PixelColors.danger, onClick = actions.deleteFrame)
                }
                HintBox(t(R.string.tl_onion)) {
                    PixelButton(
                        "◐",
                        selected = state.settings.onionSkin,
                        minWidth = 32.dp,
                        onClick = actions.toggleOnionSkin,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VBar()
                    BasicText("⏱", style = PixelType.caption)
                    HintBox(t(R.string.tl_duration_hint)) {
                        PixelButton(
                            label = "$activeDuration ms",
                            minWidth = 78.dp,
                            onClick = { durationDialogOpen = true },
                        )
                    }
                    BasicText("ms", style = PixelType.caption)
                    Box(Modifier.width(110.dp)) {
                        PixelSlider(
                            value = activeDuration.toFloat(),
                            range = 40f..1000f,
                            accent = accent,
                            onValueChange = { actions.setActiveFrameDuration(it.toInt()) },
                        )
                    }
                    HintBox(t(R.string.tl_apply_all)) {
                        PixelButton(t(R.string.tl_apply_all), minWidth = 40.dp, onClick = actions.applyDurationToAll)
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Box {
                HintBox(t(R.string.tl_menu)) {
                    PixelButton(
                        "⋯",
                        minWidth = 32.dp,
                        selected = state.multiSelect,
                        onClick = { menuOpen = true },
                    )
                }
                if (menuOpen) {
                    TimelineMenu(
                        state = state,
                        canDissolve = state.selectedGroupId != null,
                        canDeleteTag = state.tags.isNotEmpty(),
                        onDismiss = { menuOpen = false },
                        onToggleMultiSelect = {
                            actions.toggleMultiSelect()
                            menuOpen = false
                        },
                        onCreateGroup = {
                            actions.createLayerGroup()
                            menuOpen = false
                        },
                        onDissolveGroup = {
                            actions.dissolveLayerGroup()
                            menuOpen = false
                        },
                        onCreateTag = {
                            actions.requestTagEdit(null)
                            menuOpen = false
                        },
                        onEditTag = {
                            val name = selectedTag ?: state.tags.firstOrNull { it.active }?.name
                            name?.let { actions.requestTagEdit(it) }
                            menuOpen = false
                        },
                        onDeleteTag = {
                            val target = selectedTag ?: state.tags.firstOrNull { it.active }?.name
                            target?.let { actions.deleteFrameTag(it) }
                            if (selectedTag == target) selectedTag = null
                            menuOpen = false
                        },
                    )
                }
            }
        }

        if (state.tags.isNotEmpty()) {
            val lanes = tagLanes(state.tags)
            val laneCount = (lanes.maxOfOrNull { it.lane } ?: -1) + 1
            if (tagsCollapsed) {
                Row(
                    Modifier
                        .widthIn(max = PanelMetrics.FrameGridMaxWidth)
                        .fillMaxWidth()
                        .horizontalScroll(scroll),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TagCollapseToggle(tagsCollapsed = true, accent = accent) { tagsCollapsed = false }
                    BasicText(
                        "${t(R.string.tl_tags_collapse)} (${state.tags.size})",
                        style = PixelType.caption.copy(color = PixelColors.onSurfaceDim),
                    )
                }
            } else {
                for (lane in 0 until laneCount) {
                    Row(
                        Modifier
                            .widthIn(max = PanelMetrics.FrameGridMaxWidth)
                            .fillMaxWidth()
                            .horizontalScroll(scroll),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (lane == 0) {
                            Row(
                                Modifier.width(PanelMetrics.FrameLabelWidth),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                TagCollapseToggle(tagsCollapsed = false, accent = accent) {
                                    tagsCollapsed = true
                                }
                                BasicText(t(R.string.tl_tags_collapse), style = PixelType.caption)
                            }
                        } else {
                            Spacer(Modifier.width(PanelMetrics.FrameLabelWidth))
                        }
                        // Chips are placed by width spacers, so lanes must stay on the frame grid.
                        var cursor = 0
                        lanes.filter { it.lane == lane }.sortedBy { it.tag.from }.forEach { item ->
                            if (item.tag.from > cursor) {
                                Spacer(Modifier.width(FRAME_PITCH * (item.tag.from - cursor)))
                            }
                            TagChip(
                                tag = item.tag,
                                accent = accent,
                                selected = selectedTag == item.tag.name,
                                onTap = {
                                    selectedTag = item.tag.name
                                    actions.selectFrame(item.tag.from)
                                },
                                onEdit = { actions.requestTagEdit(item.tag.name) },
                            )
                            cursor = item.tag.to + 1
                        }
                        if (cursor < frameCount) {
                            Spacer(Modifier.width(FRAME_PITCH * (frameCount - cursor)))
                        }
                    }
                }
            }
        }

        Row(
            Modifier
                .widthIn(max = PanelMetrics.FrameGridMaxWidth)
                .fillMaxWidth()
                .horizontalScroll(scroll),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.width(PanelMetrics.FrameLabelWidth),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BasicText("L/F", style = PixelType.caption)
                HintBox(t(R.string.layers_add)) {
                    PixelButton("+L", minWidth = 26.dp, onClick = actions.addLayer)
                }
                HintBox(t(R.string.layers_delete)) {
                    PixelButton("−L", minWidth = 26.dp, accent = PixelColors.danger, onClick = actions.deleteLayer)
                }
            }
            state.frames.forEach { frame ->
                val isActive = frame.index == state.activeFrame
                val selected = frame.index in state.selectedFrames
                val dragging = frame.index == draggingFrame
                val dropTarget = draggingFrame >= 0 && frame.index == frameDrop && !dragging
                Box(
                    Modifier
                        .padding(horizontal = PanelMetrics.FrameCellPadding)
                        .size(width = PanelMetrics.FrameCellWidth, height = 24.dp)
                        .graphicsLayer {
                            translationX = if (dragging) frameOffset.value.x else 0f
                        }
                        .zIndex(if (dragging) 1f else 0f)
                        .background(
                            when {
                                dropTarget -> accent.copy(alpha = 0.35f)
                                isActive -> accent.copy(alpha = 0.25f)
                                selected -> accent.copy(alpha = 0.15f)
                                else -> PixelColors.surfaceAlt
                            },
                            RoundedCornerShape(4.dp),
                        )
                        .border(
                            width = if (dropTarget) 2.dp else 1.dp,
                            color = when {
                                dropTarget -> accent
                                isActive || selected -> accent.copy(alpha = 0.7f)
                                else -> Color.Transparent
                            },
                            shape = RoundedCornerShape(4.dp),
                        )
                        .reorderGestures(
                            onTap = { actions.selectFrame(frame.index) },
                            onDoubleTap = {
                                val tag = state.tags.firstOrNull { frame.index in it.from..it.to }
                                actions.requestTagEdit(tag?.name)
                            },
                            onDragStart = {
                                actions.selectFrame(frame.index)
                                draggingFrame = frame.index
                                frameDrop = frame.index
                                frameOffset.value = Offset.Zero
                            },
                            onDrag = { offset ->
                                frameOffset.value = offset
                                val steps = (offset.x / framePitchPx).roundToInt()
                                frameDrop = (draggingFrame + steps).coerceIn(0, frameCount - 1)
                            },
                            onDragEnd = { endFrameDrag() },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "${frame.index + 1}",
                        style = PixelType.caption.copy(
                            color = if (isActive) accent else PixelColors.onSurfaceDim,
                        ),
                    )
                }
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(PanelMetrics.frameRowsHeight(rows.size)),
        ) {
            LazyColumn(
                state = rowListState,
                modifier = Modifier
                    .widthIn(max = PanelMetrics.FrameGridMaxWidth)
                    .fillMaxWidth(),
                // A layer drag owns vertical movement, so list scrolling is suspended.
                userScrollEnabled = draggingLayer < 0,
                verticalArrangement = Arrangement.spacedBy(PanelMetrics.FrameRowGap),
            ) {
                itemsIndexed(rows, key = { _, row -> rowKey(row) }) { rowIndex, row ->
                    when (row) {
                        is TimelineRow.Group -> {
                            val group = row.group
                            val dropTarget = draggingLayer >= 0 && rowIndex == layerDrop
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(scroll),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    Modifier
                                        .width(PanelMetrics.FrameLabelWidth)
                                        .background(
                                            if (dropTarget) accent.copy(alpha = 0.2f)
                                            else PixelColors.surfaceHigh.copy(alpha = 0.55f),
                                            RoundedCornerShape(4.dp),
                                        )
                                        .border(
                                            1.dp,
                                            if (group.selected) accent.copy(alpha = 0.6f) else PixelColors.border,
                                            RoundedCornerShape(4.dp),
                                        )
                                        .padding(horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(width = 20.dp, height = 22.dp)
                                            .reorderGestures(
                                                onTap = { actions.toggleGroupCollapsed(group.id) },
                                                onDoubleTap = { actions.toggleGroupCollapsed(group.id) },
                                                onDragStart = {},
                                                onDrag = {},
                                                onDragEnd = {},
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        BasicText(
                                            if (group.collapsed) "▸" else "▾",
                                            style = PixelType.caption.copy(color = accent),
                                        )
                                    }
                                    Box(
                                        Modifier
                                            .size(20.dp)
                                            .reorderGestures(
                                                onTap = { actions.toggleGroupVisible(group.id, !group.visible) },
                                                onDoubleTap = {
                                                    actions.toggleGroupVisible(group.id, !group.visible)
                                                },
                                                onDragStart = {},
                                                onDrag = {},
                                                onDragEnd = {},
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        EyeGlyph(visible = group.visible)
                                    }
                                    BasicText(
                                        group.name,
                                        style = PixelType.caption.copy(color = accent),
                                    )
                                    BasicText("${group.memberCount}", style = PixelType.caption)
                                }
                                Spacer(Modifier.width(FRAME_PITCH * frameCount))
                            }
                        }
                        is TimelineRow.Layer -> {
                            val layer = row.layer
                            val layerDragging = layer.index == draggingLayer
                            val layerDropTarget = draggingLayer >= 0 &&
                                rowIndex == layerDrop && !layerDragging
                            val layerSelected = layer.index in state.selectedLayers
                            val layerStartPadding = if (row.indented) MEMBER_INDENT else 2.dp
                            val eyeEndPx = with(density) { (layerStartPadding + 22.dp).toPx() }
                            val memberRange = groupRowRangeOf(layer.groupId, rows)
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(scroll),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    Modifier
                                        .width(PanelMetrics.FrameLabelWidth)
                                        .graphicsLayer {
                                            translationY = if (layerDragging) layerOffset.value.y else 0f
                                        }
                                        .zIndex(if (layerDragging) 1f else 0f)
                                        .background(
                                            when {
                                                layerDropTarget -> accent.copy(alpha = 0.28f)
                                                layer.active -> PixelColors.surfaceHigh
                                                layerSelected -> accent.copy(alpha = 0.12f)
                                                else -> Color.Transparent
                                            },
                                            RoundedCornerShape(4.dp),
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = when {
                                                layerDropTarget -> accent
                                                layerSelected -> accent.copy(alpha = 0.6f)
                                                else -> Color.Transparent
                                            },
                                            shape = RoundedCornerShape(4.dp),
                                        )
                                        .reorderGestures(
                                            onTap = { position ->
                                                if (position.x <= eyeEndPx) {
                                                    actions.toggleLayerVisibility(layer.index)
                                                } else {
                                                    actions.selectLayer(layer.index)
                                                }
                                            },
                                            onDoubleTap = { actions.requestLayerRename(layer.index) },
                                            onDragStart = {
                                                actions.selectLayer(layer.index)
                                                draggingLayer = layer.index
                                                layerDrop = rowIndex
                                                layerStartRow = rowIndex
                                                layerOffset.value = Offset.Zero
                                            },
                                            onDrag = { offset ->
                                                layerOffset.value = offset
                                                val steps = (offset.y / rowPitchPx).roundToInt()
                                                layerDrop = (layerStartRow + steps).coerceIn(
                                                    memberRange.first.coerceAtLeast(0),
                                                    memberRange.last.coerceAtLeast(0),
                                                )
                                            },
                                            onDragEnd = { endLayerDrag(layer.groupId) },
                                        )
                                        .padding(start = layerStartPadding, end = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                                        EyeGlyph(layer.visible)
                                    }
                                    BasicText(
                                        layer.name,
                                        style = PixelType.caption.copy(
                                            color = if (layer.active) accent else PixelColors.onSurface,
                                        ),
                                    )
                                }
                                state.frames.forEach { frame ->
                                    val isActiveCel = frame.index == state.activeFrame &&
                                        layer.index == state.activeLayerIndex
                                    Box(
                                        Modifier
                                            .padding(horizontal = PanelMetrics.FrameCellPadding)
                                            .size(
                                                width = PanelMetrics.FrameCellWidth,
                                                height = PanelMetrics.FrameRowHeight,
                                            )
                                            .graphicsLayer {
                                                translationX = if (frame.index == draggingFrame) {
                                                    frameOffset.value.x
                                                } else {
                                                    0f
                                                }
                                            }
                                            .background(
                                                when {
                                                    frame.index == draggingFrame -> accent.copy(alpha = 0.18f)
                                                    frame.index == frameDrop && draggingFrame >= 0 ->
                                                        accent.copy(alpha = 0.12f)
                                                    isActiveCel -> accent.copy(alpha = 0.3f)
                                                    layer.visible -> PixelColors.surfaceAlt
                                                    else -> PixelColors.surface.copy(alpha = 0.6f)
                                                },
                                                RoundedCornerShape(4.dp),
                                            )
                                            .border(
                                                1.dp,
                                                if (isActiveCel) accent else PixelColors.border,
                                                RoundedCornerShape(4.dp),
                                            )
                                            .reorderGestures(
                                                onTap = { actions.selectCel(frame.index, layer.index) },
                                                onDoubleTap = { actions.selectCel(frame.index, layer.index) },
                                                onDragStart = {
                                                    actions.selectCel(frame.index, layer.index)
                                                    draggingFrame = frame.index
                                                    frameDrop = frame.index
                                                    frameOffset.value = Offset.Zero
                                                },
                                                onDrag = { offset ->
                                                    frameOffset.value = offset
                                                    val steps = (offset.x / framePitchPx).roundToInt()
                                                    frameDrop = (draggingFrame + steps)
                                                        .coerceIn(0, frameCount - 1)
                                                },
                                                onDragEnd = { endFrameDrag() },
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class TagLane(val tag: FrameTagUi, val lane: Int)

/** Stable key per row; the LazyColumn item keys must stay unique and survive reordering. */
private fun rowKey(row: TimelineRow): String = when (row) {
    is TimelineRow.Group -> "g${row.group.id}"
    is TimelineRow.Layer -> "l${row.layer.index}"
}

private fun tagLanes(tags: List<FrameTagUi>): List<TagLane> {
    val laneEnds = ArrayList<Int>()
    val out = ArrayList<TagLane>(tags.size)
    tags.sortedBy { it.from }.forEach { tag ->
        var lane = laneEnds.indexOfFirst { end -> end < tag.from }
        if (lane < 0) {
            laneEnds += tag.to
            lane = laneEnds.lastIndex
        } else {
            laneEnds[lane] = tag.to
        }
        out += TagLane(tag, lane)
    }
    return out
}

private fun groupRowRangeOf(groupId: Int, rows: List<TimelineRow>): IntRange {
    if (groupId == 0) return rows.indices
    val memberRows = rows.indices.filter { index ->
        (rows[index] as? TimelineRow.Layer)?.layer?.groupId == groupId
    }
    return if (memberRows.isEmpty()) rows.indices else memberRows.first()..memberRows.last()
}

private fun nearestLayerInGroup(row: Int, groupId: Int, rows: List<TimelineRow>): Int {
    if (rows.isEmpty()) return -1
    for (offset in 0..rows.size) {
        val forward = row + offset
        if (forward in rows.indices) {
            (rows[forward] as? TimelineRow.Layer)
                ?.takeIf { it.layer.groupId == groupId }
                ?.let { return it.layer.index }
        }
        val backward = row - offset
        if (backward in rows.indices) {
            (rows[backward] as? TimelineRow.Layer)
                ?.takeIf { it.layer.groupId == groupId }
                ?.let { return it.layer.index }
        }
    }
    return -1
}

@Composable
private fun TagCollapseToggle(tagsCollapsed: Boolean, accent: Color, onToggle: () -> Unit) {
    Box(
        Modifier
            .size(width = 26.dp, height = 20.dp)
            .reorderGestures(
                onTap = { onToggle() },
                onDoubleTap = { onToggle() },
                onDragStart = {},
                onDrag = {},
                onDragEnd = {},
            ),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            if (tagsCollapsed) "▸" else "▾",
            style = PixelType.caption.copy(color = accent),
        )
    }
}

@Composable
private fun TagChip(
    tag: FrameTagUi,
    accent: Color,
    selected: Boolean,
    onTap: () -> Unit,
    onEdit: () -> Unit,
) {
    val span = (tag.to - tag.from + 1).coerceAtLeast(1)
    Box(
        Modifier
            .width(FRAME_PITCH * span)
            .height(TAG_LANE_HEIGHT)
            .background(
                accent.copy(alpha = if (selected) 0.5f else 0.22f),
                RoundedCornerShape(3.dp),
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) accent else accent.copy(alpha = 0.5f),
                shape = RoundedCornerShape(3.dp),
            )
            .reorderGestures(
                onTap = { onTap() },
                onDoubleTap = { onEdit() },
                onDragStart = {},
                onDrag = {},
                onDragEnd = {},
            )
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicText(
            tag.name,
            style = PixelType.caption.copy(color = PixelColors.onSurface),
            maxLines = 1,
        )
    }
}

/** Overflow menu for multi-select, groups and tags; every row reports one action and closes. */
@Composable
private fun TimelineMenu(
    state: EditorUiState,
    canDissolve: Boolean,
    canDeleteTag: Boolean,
    onDismiss: () -> Unit,
    onToggleMultiSelect: () -> Unit,
    onCreateGroup: () -> Unit,
    onDissolveGroup: () -> Unit,
    onCreateTag: () -> Unit,
    onEditTag: () -> Unit,
    onDeleteTag: () -> Unit,
) {
    val accent = LocalAccent.current
    androidx.compose.ui.window.Popup(
        popupPositionProvider = remember {
            AnchorPopupPosition(gapPx = 4)
        },
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.PopupProperties(
            focusable = true,
            dismissOnClickOutside = true,
        ),
    ) {
        Column(
            Modifier
                .width(210.dp)
                .background(PixelColors.surface, RoundedCornerShape(8.dp))
                .border(1.dp, PixelColors.onSurface.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                .padding(vertical = 6.dp),
        ) {
            TimelineMenuRow(
                label = t(R.string.tl_multi_select),
                enabled = true,
                selected = state.multiSelect,
                accent = accent,
                onClick = onToggleMultiSelect,
            )
            TimelineMenuRow(
                label = t(R.string.layers_group_new),
                enabled = true,
                selected = false,
                accent = accent,
                onClick = onCreateGroup,
            )
            TimelineMenuRow(
                label = t(R.string.layers_group_dissolve),
                enabled = canDissolve,
                selected = false,
                accent = accent,
                onClick = onDissolveGroup,
            )
            TimelineMenuRow(
                label = t(R.string.tl_tag_new),
                enabled = true,
                selected = false,
                accent = accent,
                onClick = onCreateTag,
            )
            TimelineMenuRow(
                label = t(R.string.tl_tag_edit),
                enabled = canDeleteTag,
                selected = false,
                accent = accent,
                onClick = onEditTag,
            )
            TimelineMenuRow(
                label = t(R.string.tl_tag_delete),
                enabled = canDeleteTag,
                selected = false,
                accent = accent,
                onClick = onDeleteTag,
            )
        }
    }
}

@Composable
private fun TimelineMenuRow(
    label: String,
    enabled: Boolean,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val color = when {
        !enabled -> PixelColors.onSurface.copy(alpha = 0.35f)
        selected -> accent
        else -> PixelColors.onSurface
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            if (selected) "✓ $label" else label,
            style = PixelType.label.copy(color = color),
        )
    }
}
