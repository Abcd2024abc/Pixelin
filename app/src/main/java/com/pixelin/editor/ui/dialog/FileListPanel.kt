package com.pixelin.editor.ui.dialog

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.pixelin.editor.R
import com.pixelin.editor.data.file.DisplayName
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.LocalUiColors
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType

/** Popup list of stored projects anchored at anchorX/anchorY; every action is reported through a callback. */
@Composable
fun FileListPanel(
    files: List<DisplayName>,
    current: DisplayName,
    currentUnsaved: Boolean,
    currentIsSaved: Boolean = true,
    anchorX: Int,
    anchorY: Int,
    onOpen: (DisplayName) -> Unit,
    onRequestRename: (DisplayName) -> Unit,
    onSave: (DisplayName) -> Unit,
    onDuplicate: (DisplayName) -> Unit,
    onDelete: (DisplayName) -> Unit,
    onReorder: (List<DisplayName>) -> Unit = {},
    onDismiss: () -> Unit,
) {
    var revealed by remember { mutableStateOf<DisplayName?>(null) }
    val orderState = remember { mutableStateOf(files.distinct()) }
    var order by orderState
    LaunchedEffect(files) { orderState.value = files.distinct() }
    var draggingName by remember { mutableStateOf<DisplayName?>(null) }
    val liveFiles by rememberUpdatedState(files.distinct())
    val colors = LocalUiColors.current

    Popup(
        alignment = Alignment.TopStart,
        offset = IntOffset(anchorX, anchorY),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true, dismissOnClickOutside = true),
    ) {
        Column(
            Modifier
                .widthIn(min = 280.dp, max = 420.dp)
                .background(colors.surface, RoundedCornerShape(10.dp))
                .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                BasicText(
                    t(R.string.files_title),
                    style = PixelType.caption.copy(color = colors.onSurfaceDim),
                )
            }

            if (currentUnsaved) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .background(colors.surface, RoundedCornerShape(8.dp))
                        .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                        .clickable { onSave(current) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    BasicText(
                        "${current.value}  (${t(R.string.files_unsaved)})",
                        style = PixelType.label,
                        maxLines = 1,
                    )
                }
            }

            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(order, key = { it.value }) { name ->
                    FileRow(
                        name = name,
                        isCurrent = currentIsSaved && name == current,
                        expanded = revealed == name,
                        onTap = {
                            if (revealed == name) revealed = null else onOpen(name)
                        },
                        onDoubleTap = { onRequestRename(name) },
                        onDrag = { dragged ->
                            revealed = if (dragged) name else null
                        },
                        onSave = { onSave(name); revealed = null },
                        onDuplicate = { onDuplicate(name); revealed = null },
                        onDelete = { onDelete(name); revealed = null },
                        dragging = draggingName == name,
                        onDragStep = { dir ->
                            val i = order.indexOf(name)
                            val j = (i + dir).coerceIn(0, order.lastIndex)
                            if (i >= 0 && i != j) {
                                val list = order.toMutableList()
                                val item = list.removeAt(i)
                                list.add(j, item)
                                order = list
                            }
                        },
                        onDragEnd = {
                            draggingName = null
                            // Keep the dragged order for known names, append any name that appeared meanwhile.
                            val merged = (order.filter { it in liveFiles } +
                                liveFiles.filter { it !in order }).distinct()
                            order = merged
                            if (merged != liveFiles) onReorder(merged)
                        },
                        onDragStart = { draggingName = name },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PixelButton(t(R.string.action_cancel), minWidth = 72.dp, onClick = onDismiss)
            }
        }
    }
}

/** One row: swipe left to reveal save/copy/delete, long-press drag to reorder. */
@Composable
private fun FileRow(
    name: DisplayName,
    isCurrent: Boolean,
    expanded: Boolean,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onDrag: (Boolean) -> Unit,
    onSave: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    dragging: Boolean = false,
    onDragStep: (Int) -> Unit = {},
    onDragStart: () -> Unit = {},
    onDragEnd: () -> Unit = {},
) {
    val colors = LocalUiColors.current
    val actionWidthDp = 196
    var dragOffset by remember(name) { mutableIntStateOf(if (expanded) -actionWidthDp else 0) }
    var swiping by remember(name) { mutableStateOf(false) }
    val offset by animateFloatAsState(
        targetValue = dragOffset.toFloat(),
        animationSpec = if (swiping) snap() else tween(durationMillis = 160),
        label = "fileRow",
    )
    LaunchedEffect(expanded) {
        dragOffset = if (expanded) -actionWidthDp else 0
    }

    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(8.dp)),
    ) {
        Row(
            Modifier
                .align(Alignment.CenterEnd)
                .width(actionWidthDp.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelButton(
                t(R.string.files_action_save),
                minWidth = 56.dp,
                enabled = isCurrent,
                onClick = onSave,
            )
            PixelButton(t(R.string.files_action_copy), minWidth = 56.dp, onClick = onDuplicate)
            PixelButton(t(R.string.files_action_delete), minWidth = 56.dp, onClick = onDelete)
        }

        Box(
            Modifier
                .graphicsLayer {
                    translationX = offset * density
                    val isDragging = dragging
                    scaleX = if (isDragging) 1.04f else 1f
                    scaleY = if (isDragging) 1.04f else 1f
                    alpha = if (isDragging) 0.96f else 1f
                    shadowElevation = if (isDragging) 12f else 0f
                }
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .background(colors.surface, RoundedCornerShape(8.dp))
                .border(
                    1.dp,
                    if (isCurrent) colors.onSurface.copy(alpha = 0.5f) else PixelColors.border,
                    RoundedCornerShape(8.dp),
                )
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        val next = (dragOffset + (delta / density)).coerceIn(-actionWidthDp.toFloat(), 0f)
                        dragOffset = next.toInt()
                    },
                    onDragStarted = { swiping = true },
                    onDragStopped = {
                        swiping = false
                        val opened = dragOffset < -actionWidthDp / 2f
                        onDrag(opened)
                        dragOffset = if (opened) -actionWidthDp else 0
                    },
                )
                .pointerInput(name, expanded) {
                    detectTapGestures(
                        onTap = { onTap() },
                        onDoubleTap = { onDoubleTap() },
                    )
                }
                .pointerInput(name) {
                    var acc = 0f
                    val threshold = 44f * density
                    detectDragGesturesAfterLongPress(
                        onDragStart = { onDragStart() },
                        onDrag = { change, drag ->
                            change.consume()
                            acc += drag.y
                            while (acc > threshold) { onDragStep(1); acc -= threshold }
                            while (acc < -threshold) { onDragStep(-1); acc += threshold }
                        },
                        onDragEnd = { acc = 0f; onDragEnd() },
                        onDragCancel = { acc = 0f; onDragEnd() },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicText(
                name.value,
                style = PixelType.label,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                maxLines = 1,
            )
        }
    }
}

private val density: Float
    get() = android.content.res.Resources.getSystem().displayMetrics.density
