package com.pixelin.editor.ui.canvas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.pixelin.editor.R
import com.pixelin.editor.ui.compose.common.HintBox
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.host.CanvasHost
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.i18n.title
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType
import com.pixelin.editor.ui.vm.EditorUiState

@Composable
/** Hosts the canvas View together with the HUD chips, zoom chips and pointer button overlays. */
fun EditorCanvasArea(
    state: EditorUiState,
    host: CanvasHost,
    canvasRef: MutableState<PixelCanvasView?>,
    modifier: Modifier = Modifier,
) {
    /** Stage changes abort staging, they never roll back a committed stroke. */
    LaunchedEffect(state.stageEpoch, state.tool, state.activeFrame, state.activeLayerIndex) {
        canvasRef.value?.cancelStaging()
        host.onStagingCanceled()
    }

    val overlay = LocalCanvasOverlay.current

    /** A new document version rebinds the View so the engine follows the new document. */
    LaunchedEffect(state.documentVersion) {
        canvasRef.value?.bind(host)
    }

    /** Settings edits only need a host re-sync, not a full rebind. */
    LaunchedEffect(state.settings) {
        canvasRef.value?.refreshFromHost()
    }

    Box(
        modifier
            .fillMaxWidth()
            .background(PixelColors.background),
    ) {
        /** update() rebinds on every recomposition; bind is a no-op while the document is unchanged. */
        AndroidView(
            factory = { context ->
                PixelCanvasView(context).also { view ->
                    view.bind(host)
                    canvasRef.value = view
                }
            },
            update = { view -> view.bind(host) },
            modifier = Modifier.fillMaxSize(),
        )

        if (state.showHud) {
            FlowRow(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .onGloballyPositioned { coordinates ->
                        canvasRef.value?.setPickPreviewTopWindowY(
                            coordinates.positionInWindow().y + coordinates.size.height,
                        )
                    },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatChip("${state.documentWidth}×${state.documentHeight}")
                StatChip("${state.tool.title()} · ${state.brushSize}px")
                StatChip("F ${state.activeFrame + 1}/${state.frameCount}")
                if (overlay.cursorX >= 0) StatChip("${overlay.cursorX},${overlay.cursorY}")
                ColorStatChip(state.color)
            }
        }

        if (state.settings.zoomOverlay) {
            Column(
                Modifier.align(Alignment.CenterEnd).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HintBox(t(R.string.tb_zoom_in)) {
                    FloatingChip("+") { canvasRef.value?.zoomBy(1.5f) }
                }
                HintBox(t(R.string.tb_zoom_out)) {
                    FloatingChip("−") { canvasRef.value?.zoomBy(1f / 1.5f) }
                }
                HintBox(t(R.string.tb_fit)) {
                    FloatingChip("⤢") { canvasRef.value?.fitToView() }
                }
            }
        }

        if (state.settings.pointerDraw && state.settings.pointerTwoHand) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(24.dp),
            ) {
                PointerDrawButton(
                    onPressDown = { canvasRef.value?.pointerPressDown() },
                    onPressUp = { canvasRef.value?.pointerPressUp() },
                    onDragStart = { canvasRef.value?.pointerCancelStroke() },
                )
            }
        }

        state.status?.let { status ->
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .background(PixelColors.surfaceHigh, RoundedCornerShape(10.dp))
                    .border(1.dp, LocalAccent.current.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                BasicText(t(status.res, *status.args.toTypedArray()), style = PixelType.label)
            }
        }
    }
}

@Composable
private fun StatChip(text: String) {
    Box(
        Modifier
            .background(PixelColors.surface.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
            .border(1.dp, PixelColors.border, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        BasicText(text, style = PixelType.caption.copy(color = PixelColors.onSurfaceDim))
    }
}

@Composable
private fun ColorStatChip(color: Int) {
    Row(
        Modifier
            .background(PixelColors.surface.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
            .border(1.dp, PixelColors.border, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            Modifier
                .size(12.dp)
                .background(Color(color), RoundedCornerShape(2.dp))
                .border(1.dp, PixelColors.border, RoundedCornerShape(2.dp)),
        )
        BasicText("#%06X".format(color and 0xFFFFFF), style = PixelType.caption.copy(color = PixelColors.onSurfaceDim))
    }
}

@Composable
private fun FloatingChip(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .background(PixelColors.surface.copy(alpha = 0.9f), RoundedCornerShape(8.dp))
            .border(1.dp, PixelColors.border, RoundedCornerShape(8.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = PixelType.label.copy(color = LocalAccent.current),
            maxLines = 1,
            softWrap = false,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}
