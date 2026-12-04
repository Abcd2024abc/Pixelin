package com.pixelin.editor.ui.compose.panel.top

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Horizontal strip reorderable by long-press drag; reports the new visible component order. */
@Composable
internal fun ReorderableToolbarRow(
    components: List<String>,
    modifier: Modifier = Modifier,
    onMove: (List<String>) -> Unit,
    content: @Composable (String, List<String>) -> Unit,
) {
    val centers = remember { mutableStateMapOf<String, Float>() }
    val widths = remember { mutableStateMapOf<String, Float>() }
    val itemOffsets = remember {
        mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>()
    }
    val releasedOffsets = remember { mutableStateMapOf<String, Float>() }
    val scope = rememberCoroutineScope()
    val spacingPx = with(LocalDensity.current) { 4.dp.toPx() }
    var orderedComponents by remember { mutableStateOf(components) }
    var draggedComponent by remember { mutableStateOf<String?>(null) }
    var draggedCenter by remember { mutableFloatStateOf(0f) }
    val currentOnMove = rememberUpdatedState(onMove)
    // Drag callbacks would capture a stale order without these updated-state reads.
    val currentComponents = rememberUpdatedState(orderedComponents)

    LaunchedEffect(components) {
        orderedComponents = components
    }

    Row(
        modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        orderedComponents.forEach { component ->
            key(component) {
                val itemOffset = remember(component) { Animatable(0f) }
                SideEffect {
                    itemOffsets[component] = itemOffset
                }

                Box(
                    Modifier
                        .zIndex(if (draggedComponent == component) 1f else 0f)
                        .onGloballyPositioned { coordinates ->
                            val nextCenter =
                                coordinates.positionInParent().x + coordinates.size.width / 2f
                            val previousCenter = centers[component]
                            widths[component] = coordinates.size.width.toFloat()
                            centers[component] = nextCenter
                            if (
                                previousCenter != null &&
                                abs(previousCenter - nextCenter) > 0.5f &&
                                draggedComponent != component
                            ) {
                                scope.launch {
                                    itemOffset.snapTo(previousCenter - nextCenter + itemOffset.value)
                                    itemOffset.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    )
                                }
                            }
                        }
                        .pointerInput(component) {
                            var dragOrder = emptyList<String>()
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragOrder = currentComponents.value.toList()
                                    val layoutCenter = centers[component] ?: 0f
                                    draggedCenter = layoutCenter + itemOffset.value
                                    draggedComponent = component
                                    scope.launch {
                                        itemOffset.stop()
                                        itemOffset.snapTo(0f)
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    draggedCenter += dragAmount.x
                                    val from = dragOrder.indexOf(component)
                                    val predictedCenters =
                                        calculateItemCenters(dragOrder, centers, widths, spacingPx)
                                    val to = dragOrder.indices.minByOrNull { index ->
                                        abs(
                                            (predictedCenters[dragOrder[index]]
                                                ?: centers[dragOrder[index]]
                                                ?: draggedCenter) - draggedCenter,
                                        )
                                    }
                                    if (from >= 0 && to != null && to != from) {
                                        dragOrder = dragOrder.toMutableList().apply {
                                            add(to, removeAt(from))
                                        }
                                        orderedComponents = dragOrder
                                        currentOnMove.value(dragOrder)
                                    }
                                },
                                onDragEnd = {
                                    finishDrag(component, draggedComponent, draggedCenter, centers, itemOffsets, releasedOffsets, scope) {
                                        draggedComponent = null
                                    }
                                },
                                onDragCancel = {
                                    finishDrag(component, draggedComponent, draggedCenter, centers, itemOffsets, releasedOffsets, scope) {
                                        draggedComponent = null
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.graphicsLayer {
                            val isDragged = draggedComponent == component
                            translationX = if (isDragged) {
                                draggedCenter - (centers[component] ?: draggedCenter)
                            } else {
                                releasedOffsets[component] ?: itemOffset.value
                            }
                            val scale = if (isDragged) 1.08f else 1f
                            scaleX = scale
                            scaleY = scale
                            alpha = if (isDragged) 0.92f else 1f
                            shadowElevation = if (isDragged) 8.dp.toPx() else 0f
                        },
                    ) {
                        content(component, orderedComponents)
                    }
                }
            }
        }
    }
}

private fun calculateItemCenters(
    order: List<String>,
    centers: Map<String, Float>,
    widths: Map<String, Float>,
    spacing: Float,
): Map<String, Float> {
    val firstLeft = order.mapNotNull { component ->
        val center = centers[component]
        val width = widths[component]
        if (center != null && width != null) center - width / 2f else null
    }.minOrNull() ?: return emptyMap()

    var left = firstLeft
    return buildMap {
        order.forEach { component ->
            val width = widths[component] ?: return@forEach
            put(component, left + width / 2f)
            left += width + spacing
        }
    }
}

private fun finishDrag(
    component: String,
    activeComponent: String?,
    draggedCenter: Float,
    centers: Map<String, Float>,
    itemOffsets: Map<String, Animatable<Float, AnimationVector1D>>,
    releasedOffsets: MutableMap<String, Float>,
    scope: kotlinx.coroutines.CoroutineScope,
    onFinished: () -> Unit,
) {
    if (activeComponent != component) return
    val releaseOffset = draggedCenter - (centers[component] ?: draggedCenter)
    releasedOffsets[component] = releaseOffset
    onFinished()
    val itemOffset = itemOffsets[component] ?: return
    scope.launch {
        itemOffset.snapTo(releaseOffset)
        releasedOffsets.remove(component)
        itemOffset.animateTo(
            targetValue = 0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }
}
