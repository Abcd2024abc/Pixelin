package com.pixelin.editor.ui.compose.overlay

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntRect
import com.pixelin.editor.R
import com.pixelin.editor.ui.dialog.PaletteImportDialog
import com.pixelin.editor.ui.about.AboutPanel
import com.pixelin.editor.ui.compose.settings.SettingsPanel
import com.pixelin.editor.ui.compose.menu.MainDropdownMenu
import com.pixelin.editor.ui.compose.menu.MenuActions
import com.pixelin.editor.ui.dialog.RenameDialog
import com.pixelin.editor.ui.dialog.TagDialog
import com.pixelin.editor.ui.dialog.ColorPanelSettingsDialog
import com.pixelin.editor.ui.dialog.DeletePaletteDialog
import com.pixelin.editor.ui.dialog.TextDialog
import com.pixelin.editor.ui.compose.dialog.PointerHintDialog
import com.pixelin.editor.ui.file.rememberFileActions
import com.pixelin.editor.ui.dialog.FileListPanel
import com.pixelin.editor.ui.dialog.NewCanvasDialog
import com.pixelin.editor.ui.dialog.SaveNameDialog
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.vm.EditorUiState
import com.pixelin.editor.ui.vm.EditorViewModel
import com.pixelin.editor.ui.vm.RenameTarget
import kotlinx.coroutines.delay

/** Renders every editor overlay and owns only its local visibility flags. */
@Composable
fun EditorOverlays(
    state: EditorUiState,
    vm: EditorViewModel,
    showFileList: Boolean,
    fileAnchor: Pair<Int, Int>,
    menuAnchor: IntRect,
    onDismissFileList: () -> Unit,
    showNewDocument: Boolean,
    onDismissNewDocument: () -> Unit,
    onRequestNewDocument: () -> Unit,
    onNewDocumentCreated: (Int, Int) -> Unit,
) {
    LaunchedEffect(state.status) {
        if (state.status != null) {
            delay(2600)
            vm.clearStatus()
        }
    }

    val fileActions = rememberFileActions()
    var paletteImportOpen by remember { mutableStateOf(false) }

    // Any new overlay must be added here and handled in the BackHandler below.
    val overlayOpen = showFileList || showNewDocument || paletteImportOpen ||
        state.textDialog != null || state.showSaveNameDialog || state.showMenu ||
        state.showSettings || state.renameTarget != null || state.tagEdit != null ||
        state.pendingPaletteDelete != null || state.showColorSettings ||
        state.pointerHint || state.showAbout
    BackHandler(enabled = overlayOpen) {
        // Order matters: the topmost overlay is dismissed first.
        when {
            state.showSaveNameDialog -> vm.dismissSaveNameDialog()
            state.textDialog != null -> vm.dismissTextDialog()
            state.renameTarget != null -> vm.dismissRename()
            state.tagEdit != null -> vm.dismissTagEdit()
            state.pendingPaletteDelete != null -> vm.dismissPaletteDelete()
            state.showColorSettings -> vm.closeColorSettings()
            paletteImportOpen -> paletteImportOpen = false
            showNewDocument -> onDismissNewDocument()
            showFileList -> onDismissFileList()
            state.showMenu -> vm.toggleMenu()
            state.showSettings -> vm.closeSettingsPanel()
            state.pointerHint -> vm.dismissPointerHint()
            state.showAbout -> vm.closeAbout()
        }
    }

    state.renameTarget?.let { target ->
        RenameDialog(
            title = t(
                when (target) {
                    is RenameTarget.Layer -> R.string.layers_rename
                    is RenameTarget.Group -> R.string.layers_group_rename
                    is RenameTarget.File -> R.string.files_rename
                },
            ),
            initialName = target.initialName,
            onDismiss = vm::dismissRename,
            onConfirm = vm::confirmRename,
        )
    }

    state.pendingPaletteDelete?.let { name ->
        DeletePaletteDialog(
            name = name,
            isUserPalette = name in state.userPalettes,
            onDismiss = vm::dismissPaletteDelete,
            onConfirm = vm::confirmPaletteDelete,
        )
    }

    if (state.showColorSettings) {
        ColorPanelSettingsDialog(
            color = state.color,
            hue = state.colorHue,
            sat = state.colorSat,
            brightness = state.colorValue,
            hslHue = state.colorHslHue,
            hslSat = state.colorHslSat,
            hslLight = state.colorHslLight,
            onColorChange = vm::selectColor,
            onColorAlphaChange = vm::setColorAlpha,
            onColorHsvChange = vm::selectColorHsv,
            onColorHslChange = vm::selectColorHsl,
            onDismiss = vm::closeColorSettings,
        )
    }

    state.tagEdit?.let { edit ->
        TagDialog(
            title = t(if (edit.name == null) R.string.tl_tag_new else R.string.tl_tag_rename),
            initialName = edit.name.orEmpty(),
            initialFrom = edit.from,
            initialTo = edit.to,
            frameCount = maxOf(state.frames.size, 1),
            onDismiss = vm::dismissTagEdit,
            onConfirm = vm::confirmTagEdit,
        )
    }

    if (state.showSaveNameDialog) {
        SaveNameDialog(
            initialName = state.currentFileName.value,
            isUntitled = state.isUntitled,
            onDismiss = vm::dismissSaveNameDialog,
            onConfirm = vm::submitSaveName,
        )
    }

    if (state.showAbout) {
        AboutPanel(onClose = vm::closeAbout)
    }

    if (showFileList) {
        FileListPanel(
            files = state.internalFiles,
            current = state.currentFileName,
            currentUnsaved = state.isUntitled || state.currentFileName !in state.internalFiles,
            currentIsSaved = !state.isUntitled,
            anchorX = fileAnchor.first,
            anchorY = fileAnchor.second,
            onOpen = { name ->
                onDismissFileList()
                vm.openInternal(name)
            },
            onRequestRename = { name ->
                onDismissFileList()
                vm.requestFileRename(name)
            },
            onSave = vm::saveAsName,
            onDuplicate = vm::duplicateFile,
            onDelete = vm::deleteFile,
            onReorder = vm::reorderFiles,
            onDismiss = onDismissFileList,
        )
    }

    if (showNewDocument) {
        NewCanvasDialog(
            defaultSize = state.settings.defaultCanvas,
            onDismiss = onDismissNewDocument,
            onCreate = onNewDocumentCreated,
        )
    }

    state.textDialog?.let { dialog ->
        TextDialog(
            text = dialog.text,
            sizePx = dialog.sizePx,
            onChange = vm::updateTextDialog,
            onCancel = vm::dismissTextDialog,
            onConfirm = vm::commitText,
        )
    }

    if (state.showMenu) {
        MainDropdownMenu(
            state = state,
            actions = MenuActions(
                newDocument = onRequestNewDocument,
                openFormat = fileActions.openFormat,
                saveFile = vm::requestSave,
                saveAsProject = vm::saveAsProject,
                saveAsFile = fileActions.saveAs,
                openSettings = vm::toggleSettingsPanel,
                openAbout = vm::openAbout,
                selectAll = vm::selectAll,
                deselect = vm::deselect,
        invertSelection = vm::invertSelection,
                copySelection = vm::copySelection,
                cutSelection = vm::cutSelection,
                pasteSelection = vm::pasteClipboard,
                clearLayer = vm::clearLayer,
                nextFrame = vm::nextFrame,
                applyFilter = vm::applyFilter,
            ),
            anchorBounds = menuAnchor,
            onClose = vm::toggleMenu,
        )
    }

    if (state.showSettings) {
        SettingsPanel(
            settings = state.settings,
            onLanguage = vm::setLanguage,
            onAccent = vm::setAccent,
            onDefaultCanvas = vm::setDefaultCanvas,
            onBackgroundMode = vm::setBackgroundMode,
            onSelectionMaskMode = vm::setSelectionMaskMode,
            onCheckerCell = vm::setCheckerCell,
            onToggleGrid = vm::toggleGrid,
            onToggleGridOverlay = vm::toggleGridOverlay,
            onGridSize = vm::setGridSize,
            onGridMinZoom = vm::setGridMinZoom,
            onToggleHud = vm::setShowHud,
            onZoomOverlay = vm::setZoomOverlay,
            onPointerDraw = vm::setPointerDraw,
            onPointerHand = vm::setPointerTwoHand,
            onTogglePalm = vm::setPalmRejection,
            onTheme = vm::setThemeMode,
            onTogglePerfectPixel = vm::togglePerfectPixel,
            onToggleOnion = vm::toggleOnionSkin,
            onFrameDuration = vm::setDefaultFrameDuration,
            onPanelMode = vm::setPanelMode,
            onTopPanelTwoRows = vm::setTopPanelTwoRows,
            onImmersiveMode = vm::setImmersiveMode,
            onReset = vm::resetSettings,
            onClose = vm::closeSettingsPanel,
            onImportPalette = { paletteImportOpen = true },
            onRestoreHiddenPalettes = vm::restoreHiddenPalettes,
            hiddenPaletteCount = state.hiddenPalettes.size,
        )
    }

    if (state.pointerHint) {
        PointerHintDialog(
            twoHand = state.settings.pointerTwoHand,
            onDismiss = vm::dismissPointerHint,
        )
    }

    if (paletteImportOpen) {
        PaletteImportDialog(
            onDismiss = { paletteImportOpen = false },
            onPickFile = { com.pixelin.editor.ui.file.FileLaunchers.openPalette() },
            onImport = { name, text -> vm.importPalette(name, text) },
        )
    }
}
