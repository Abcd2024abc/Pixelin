package com.pixelin.editor.ui.compose.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntRect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pixelin.editor.data.AccentPreset
import com.pixelin.editor.ui.canvas.EditorCanvasArea
import com.pixelin.editor.ui.canvas.LocalCanvasOverlay
import com.pixelin.editor.ui.canvas.PixelCanvasView
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.compose.overlay.EditorOverlays
import com.pixelin.editor.ui.compose.panel.bottom.EditorBottomPanel
import com.pixelin.editor.ui.compose.panel.tools.ToolActions
import com.pixelin.editor.ui.compose.panel.top.EditorTopPanel
import com.pixelin.editor.ui.compose.panel.top.TopPanelActions
import com.pixelin.editor.ui.i18n.LocalAppContext
import com.pixelin.editor.ui.i18n.localizedContext
import com.pixelin.editor.ui.theme.LocalUiColors
import com.pixelin.editor.ui.vm.EditorUiState
import com.pixelin.editor.ui.vm.EditorViewModel

/** Editor root: provides locale, accent and canvas-overlay locals, then hosts the content. */
@Composable
fun EditorScreen(vm: EditorViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val baseContext = LocalContext.current
    val localized = remember(state.settings.language) {
        localizedContext(baseContext, state.settings.language)
    }
    val accent = remember(state.settings.accent) {
        Color(AccentPreset.of(state.settings.accent).argb)
    }

    CompositionLocalProvider(
        LocalAppContext provides localized,
        LocalContext provides localized,
        LocalAccent provides accent,
        LocalCanvasOverlay provides vm.overlay,
    ) {
        EditorContent(vm = vm, state = state)
    }
}

/** Owns popup anchors and top-panel actions; lays out top panel, canvas, bottom panel and overlays. */
@Composable
private fun EditorContent(vm: EditorViewModel, state: EditorUiState) {
    val uiColors = LocalUiColors.current
    val canvasRef = remember { mutableStateOf<PixelCanvasView?>(null) }
    var showNewDocument by remember { mutableStateOf(false) }
    var showFileList by remember { mutableStateOf(false) }
    // Page-root popups are positioned from these anchors, so they live here.
    var fileAnchor by remember { mutableStateOf(0 to 0) }
    var menuAnchor by remember { mutableStateOf(IntRect.Zero) }
    val topActions = TopPanelActions(
        openFiles = { x, y ->
            fileAnchor = x to y
            showFileList = true
        },
        undo = vm::undo,
        redo = vm::redo,
        openMenu = vm::toggleMenu,
        zoomIn = { canvasRef.value?.zoomBy(1.25f) },
        zoomOut = { canvasRef.value?.zoomBy(1f / 1.25f) },
        fit = { canvasRef.value?.fitToView() },
        save = vm::quickSave,
        onMenuPositioned = { menuAnchor = it },
        setTopPanelOrder = vm::setTopPanelOrder,
        tools = remember(vm) { ToolActions.from(vm) },
    )

    Column(
        Modifier
            .fillMaxSize()
            .background(uiColors.background)
            .then(if (state.settings.immersiveMode) Modifier else Modifier.statusBarsPadding())
            .navigationBarsPadding(),
    ) {
        EditorTopPanel(state = state, actions = topActions)

        EditorCanvasArea(
            state = state,
            host = vm,
            canvasRef = canvasRef,
            modifier = Modifier.weight(1f),
        )

        EditorBottomPanel(
            state = state,
            vm = vm,
        )
    }

    EditorOverlays(
        state = state,
        vm = vm,
        showFileList = showFileList,
        fileAnchor = fileAnchor,
        menuAnchor = menuAnchor,
        onDismissFileList = { showFileList = false },
        showNewDocument = showNewDocument,
        onDismissNewDocument = { showNewDocument = false },
        onRequestNewDocument = { showNewDocument = true },
        onNewDocumentCreated = { width, height ->
            vm.createNewDocument(width, height)
            showNewDocument = false
        },
    )
}
