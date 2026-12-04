package com.pixelin.editor.ui.compose.color

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.pixelin.editor.ui.compose.common.PanelMetrics
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.theme.PixelColors
import kotlinx.coroutines.withTimeoutOrNull

private val SWATCH_SIZE = PanelMetrics.SwatchSize
private val SWATCH_GAP = PanelMetrics.SwatchGap
private const val LIFT_SCALE = 0.16f
private const val GHOST_ALPHA = 0.38f

// A double tap only arms a range drag on the same swatch within this window.
private const val DOUBLE_TAP_GUARD_MS = 500L

private data class PaletteSlot(
    val originalIndex: Int,
    val color: Int,
)

/** Exclusive gesture modes; a gesture settles in exactly one before its state is cleared. */
private enum class PaletteGestureMode { TAP, REORDER, RANGE, HANDLE, INSERT, IGNORED }

/** Swatch grid: tap picks, double tap starts a range, long press reorders, dragging the selected handle inserts copies; palette data is owned by the caller. */
@Composable
internal fun PaletteStrip(
    colors: List<Int>,
    selectedIndex: Int,
    rangeStart: Int,
    rangeEnd: Int,
    onPick: (Int, Int) -> Unit,
    onRange: (Int, Int) -> Unit,
    onInsert: (Int, Int, Int) -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    val density = LocalDensity.current
    val cellPx = with(density) { SWATCH_SIZE.toPx() }
    val gapPx = with(density) { SWATCH_GAP.toPx() }
    val rowPx = cellPx + gapPx
    val accent = LocalAccent.current
    val scroll = rememberScrollState()
    var lastTapTime by remember { mutableLongStateOf(0L) }
    var lastTapIndex by remember { mutableIntStateOf(-1) }
    var activeDragIndex by remember { mutableIntStateOf(-1) }
    var dropTargetSlot by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var inserting by remember { mutableStateOf(false) }
    var insertSourceIndex by remember { mutableIntStateOf(-1) }
    var insertCount by remember { mutableIntStateOf(0) }
    // Bounds are frozen at insert start so moving ghosts cannot shift the hit mapping.
    var insertFrozen by remember { mutableStateOf<List<Rect>>(emptyList()) }
    var insertFrozenScroll by remember { mutableIntStateOf(0) }
    var insertFrameOrigin by remember { mutableStateOf(Offset.Zero) }
    var boxOrigin by remember { mutableStateOf(Offset.Zero) }

    // Index -1 marks an insert ghost; ghosts render but never map back to a palette entry.
    val slots: List<PaletteSlot> = remember(colors, inserting, insertSourceIndex, insertCount) {
        val ghostCount = if (inserting && insertSourceIndex in colors.indices) insertCount else 0
        if (ghostCount <= 0) {
            colors.mapIndexed { index, color -> PaletteSlot(index, color) }
        } else {
            buildList(colors.size + ghostCount) {
                for (index in 0..insertSourceIndex) add(PaletteSlot(index, colors[index]))
                val ghostColor = colors[insertSourceIndex]
                repeat(ghostCount) { add(PaletteSlot(-1, ghostColor)) }
                for (index in insertSourceIndex + 1..colors.lastIndex) add(PaletteSlot(index, colors[index]))
            }
        }
    }

    var swatchBounds by remember { mutableStateOf<List<Rect>>(emptyList()) }
    val slotsNow = rememberUpdatedState(slots)
    val selectedNow = rememberUpdatedState(selectedIndex)

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val perRow = ((widthPx + gapPx) / rowPx).toInt().coerceAtLeast(1)
        val totalRows = (slots.size + perRow - 1) / perRow
        val visibleRows = totalRows.coerceIn(1, PanelMetrics.PaletteRows)
        val windowHeight = PanelMetrics.paletteWindowHeight(visibleRows)
        val windowPx = with(density) { windowHeight.toPx() }
        val perRowNow = rememberUpdatedState(perRow)
        val windowPxNow = rememberUpdatedState(windowPx)

        fun boundAt(slotIndex: Int): Rect? =
            swatchBounds.getOrNull(slotIndex)?.takeIf { it.width > 0f && it.height > 0f }

        fun visibleInWindow(bounds: Rect, scrollPx: Int): Boolean {
            val top = scrollPx.toFloat()
            return bounds.bottom > top && bounds.top < top + windowPxNow.value
        }

        val liftProgress by animateFloatAsState(
            targetValue = if (activeDragIndex >= 0) 1f else 0f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "paletteSwatchLift",
        )

        fun slotAt(position: Offset): Int {
            val current = slotsNow.value
            if (current.isEmpty()) return -1
            val scrollPx = scroll.value
            var nearest = -1
            var bestDistance = Float.MAX_VALUE
            for (index in current.indices) {
                val bounds = boundAt(index) ?: continue
                if (!visibleInWindow(bounds, scrollPx)) continue
                if (position.x in bounds.left..bounds.right && position.y in bounds.top..bounds.bottom) {
                    return index
                }
                val dx = position.x - bounds.center.x
                val dy = position.y - bounds.center.y
                val distance = dx * dx + dy * dy
                if (distance < bestDistance) {
                    bestDistance = distance
                    nearest = index
                }
            }
            return nearest
        }

        fun slotInFrozen(position: Offset, scrollPx: Int): Int {
            if (insertFrozen.isEmpty()) return -1
            var nearest = -1
            var bestDistance = Float.MAX_VALUE
            for (index in insertFrozen.indices) {
                val bounds = insertFrozen[index]
                if (bounds.width <= 0f || bounds.height <= 0f) continue
                if (!visibleInWindow(bounds, scrollPx)) continue
                if (position.x in bounds.left..bounds.right && position.y in bounds.top..bounds.bottom) {
                    return index
                }
                val dx = position.x - bounds.center.x
                val dy = position.y - bounds.center.y
                val distance = dx * dx + dy * dy
                if (distance < bestDistance) {
                    bestDistance = distance
                    nearest = index
                }
            }
            return nearest
        }

        fun isInsertHandle(position: Offset): Boolean {
            val selected = selectedNow.value
            if (selected !in colors.indices) return false
            val bounds = boundAt(selected) ?: return false
            if (!visibleInWindow(bounds, scroll.value)) return false
            val padY = with(density) { 6.dp.toPx() }
            val left = bounds.left + cellPx - with(density) { 9.dp.toPx() }
            return position.x in left..(bounds.right - 1f) &&
                position.y in (bounds.top - padY)..(bounds.bottom + padY)
        }

        // Keeps the selected swatch scrolled inside the fixed-height window.
        LaunchedEffect(selectedIndex, colors.size, swatchBounds.size) {
            val bounds = boundAt(selectedIndex) ?: return@LaunchedEffect
            val top = scroll.value.toFloat()
            if (bounds.top < top) {
                scroll.animateScrollTo(bounds.top.toInt().coerceAtLeast(0))
            } else if (bounds.bottom > top + windowPx) {
                scroll.animateScrollTo((bounds.bottom - windowPx).toInt().coerceAtLeast(0))
            }
        }

        Box(Modifier.fillMaxWidth().height(windowHeight)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .onGloballyPositioned { boxOrigin = it.positionInRoot() },
            ) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SWATCH_GAP),
                    verticalArrangement = Arrangement.spacedBy(SWATCH_GAP),
                ) {
                    slots.forEachIndexed { slotIndex, slot ->
                        val ghost = slot.originalIndex < 0
                        val original = slot.originalIndex
                        val inRange = !ghost &&
                            rangeStart in colors.indices &&
                            rangeEnd in colors.indices &&
                            original in rangeStart..rangeEnd
                        val isSelected = !ghost && original == selectedIndex
                        val lifted = slotIndex == activeDragIndex
                        Box(
                            Modifier
                                .size(SWATCH_SIZE)
                                .onGloballyPositioned { coordinates ->
                                    val position = coordinates.positionInParent()
                                    val bounds = Rect(
                                        position.x,
                                        position.y,
                                        position.x + coordinates.size.width,
                                        position.y + coordinates.size.height,
                                    )
                                    if (swatchBounds.getOrNull(slotIndex) != bounds) {
                                        val next = swatchBounds.toMutableList()
                                        while (next.size <= slotIndex) next += Rect.Zero
                                        next[slotIndex] = bounds
                                        swatchBounds = next
                                    }
                                },
                        ) {
                            Box(
                                Modifier
                                    .align(Alignment.CenterStart)
                                    .size(SWATCH_SIZE)
                                    .graphicsLayer {
                                        translationX = if (lifted) dragOffset.x else 0f
                                        translationY = if (lifted) dragOffset.y else 0f
                                        val scale = if (lifted) 1f + LIFT_SCALE * liftProgress else 1f
                                        scaleX = scale
                                        scaleY = scale
                                        shadowElevation = if (lifted) 12.dp.toPx() else 0f
                                        shape = RoundedCornerShape(6.dp)
                                        clip = true
                                    }
                                    .zIndex(if (lifted) 1f else 0f)
                                    .background(
                                        Color(slot.color).copy(alpha = if (ghost) GHOST_ALPHA else 1f),
                                        RoundedCornerShape(6.dp),
                                    )
                                    .border(
                                        width = when {
                                            ghost -> 1.dp
                                            inRange -> 3.dp
                                            isSelected -> 2.dp
                                            else -> 1.dp
                                        },
                                        color = when {
                                            ghost -> accent.copy(alpha = 0.85f)
                                            inRange -> accent
                                            isSelected -> PixelColors.onSurface
                                            else -> PixelColors.border
                                        },
                                        shape = RoundedCornerShape(6.dp),
                                    ),
                            )
                            if (isSelected) {
                                Box(
                                    Modifier
                                        .align(Alignment.CenterStart)
                                        .offset(x = SWATCH_SIZE - 6.dp)
                                        .size(width = 4.dp, height = 18.dp)
                                        .background(accent, RoundedCornerShape(2.dp))
                                        .border(1.dp, PixelColors.surface, RoundedCornerShape(2.dp)),
                                )
                            }
                        }
                    }
                }

                Canvas(Modifier.matchParentSize()) {
                    if (inserting || activeDragIndex < 0) return@Canvas
                    val target = dropTargetSlot
                    if (target !in swatchBounds.indices) return@Canvas
                    val bounds = swatchBounds[target]
                    if (bounds.width <= 0f || bounds.height <= 0f) return@Canvas
                    val stroke = 2.5.dp.toPx()
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(bounds.left + stroke / 2f, bounds.top + stroke / 2f),
                        size = Size(bounds.width - stroke, bounds.height - stroke),
                        cornerRadius = CornerRadius(6.dp.toPx()),
                        style = Stroke(stroke),
                    )
                    val barWidth = 4.dp.toPx()
                    val barX = if (target < activeDragIndex) {
                        bounds.left - barWidth - 2.dp.toPx()
                    } else {
                        bounds.right + 2.dp.toPx()
                    }
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(barX, bounds.top - 5.dp.toPx()),
                        size = Size(barWidth, bounds.height + 10.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                }

                Box(
                    Modifier
                        .matchParentSize()
                        .pointerInput(colors) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val onHandle = isInsertHandle(down.position)
                                val downSlot = if (onHandle) selectedNow.value else slotAt(down.position)
                                val downSlots = slotsNow.value
                                if (downSlot !in downSlots.indices) return@awaitEachGesture
                                val sourceIdx = downSlots[downSlot].originalIndex
                                if (sourceIdx !in colors.indices) return@awaitEachGesture
                                val now = System.currentTimeMillis()
                                val isDouble = now - lastTapTime < DOUBLE_TAP_GUARD_MS &&
                                    sourceIdx == lastTapIndex
                                val downTime = now
                                val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                                var mode = when {
                                    isDouble -> PaletteGestureMode.TAP
                                    onHandle -> PaletteGestureMode.HANDLE
                                    else -> PaletteGestureMode.TAP
                                }
                                var moved = false
                                var targetSlot = downSlot
                                val rowCount = perRowNow.value
                                val insertMax = (rowCount - 1 - sourceIdx % rowCount).coerceAtLeast(0)
                                while (true) {
                                    val remaining = longPressTimeout - (System.currentTimeMillis() - downTime)
                                    val event = if (mode == PaletteGestureMode.TAP && !moved) {
                                        withTimeoutOrNull(remaining.coerceAtLeast(1L)) { awaitPointerEvent() }
                                    } else {
                                        awaitPointerEvent()
                                    }
                                    if (event == null) {
                                        dragOffset = Offset.Zero
                                        mode = PaletteGestureMode.REORDER
                                        activeDragIndex = downSlot
                                        continue
                                    }
                                    val change = event.changes.firstOrNull() ?: break
                                    if (mode == PaletteGestureMode.TAP && !moved &&
                                        System.currentTimeMillis() - downTime >= longPressTimeout
                                    ) {
                                        mode = PaletteGestureMode.REORDER
                                        activeDragIndex = downSlot
                                    }
                                    if (change.pressed &&
                                        (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                                    ) {
                                        moved = true
                                        when (mode) {
                                            PaletteGestureMode.TAP ->
                                                mode = if (isDouble) PaletteGestureMode.RANGE else PaletteGestureMode.IGNORED
                                            PaletteGestureMode.HANDLE -> {
                                                mode = PaletteGestureMode.INSERT
                                                inserting = true
                                                insertSourceIndex = sourceIdx
                                                insertCount = 0
                                                insertFrozen = swatchBounds.toList()
                                                insertFrameOrigin = boxOrigin
                                                insertFrozenScroll = scroll.value
                                            }
                                            else -> Unit
                                        }
                                    }
                                    when (mode) {
                                        PaletteGestureMode.REORDER, PaletteGestureMode.INSERT -> {
                                            dragOffset = change.position - down.position
                                            val slot = slotAt(change.position)
                                            if (slot >= 0) {
                                                targetSlot = slot
                                                if (mode == PaletteGestureMode.REORDER) dropTargetSlot = slot
                                            }
                                            if (mode == PaletteGestureMode.INSERT) {
                                                val frozenPointer = change.position + boxOrigin - insertFrameOrigin
                                                val frozenIdx = slotInFrozen(frozenPointer, insertFrozenScroll)
                                                val raw = (frozenIdx - sourceIdx).coerceAtLeast(0)
                                                insertCount = raw.coerceIn(0, insertMax)
                                            }
                                        }
                                        PaletteGestureMode.RANGE -> if (moved) {
                                            val slot = slotAt(change.position)
                                            if (slot >= 0 && slot != targetSlot) {
                                                targetSlot = slot
                                                val toOriginal = slotsNow.value.getOrNull(slot)?.originalIndex ?: -1
                                                if (toOriginal in colors.indices) onRange(sourceIdx, toOriginal)
                                            }
                                        }
                                        else -> Unit
                                    }
                                    if (moved && mode != PaletteGestureMode.IGNORED) change.consume()
                                    if (!change.pressed) break
                                }
                                when (mode) {
                                    PaletteGestureMode.TAP -> {
                                        onPick(sourceIdx, colors[sourceIdx])
                                        lastTapTime = System.currentTimeMillis()
                                        lastTapIndex = sourceIdx
                                    }
                                    PaletteGestureMode.REORDER -> {
                                        val toOriginal = slotsNow.value.getOrNull(targetSlot)?.originalIndex ?: -1
                                        if (toOriginal in colors.indices && toOriginal != sourceIdx) {
                                            onMove(sourceIdx, toOriginal)
                                        }
                                        lastTapTime = 0L
                                        lastTapIndex = -1
                                    }
                                    PaletteGestureMode.INSERT -> {
                                        if (insertCount > 0 && sourceIdx in colors.indices) {
                                            onInsert(sourceIdx, sourceIdx + insertCount, colors[sourceIdx])
                                        }
                                        lastTapTime = 0L
                                        lastTapIndex = -1
                                    }
                                    else -> {
                                        lastTapTime = 0L
                                        lastTapIndex = -1
                                    }
                                }
                                activeDragIndex = -1
                                dropTargetSlot = -1
                                dragOffset = Offset.Zero
                                inserting = false
                                insertSourceIndex = -1
                                insertCount = 0
                                insertFrozen = emptyList()
                                insertFrozenScroll = 0
                            }
                        },
                )
            }
        }
    }
}
