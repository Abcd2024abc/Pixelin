package com.pixelin.editor.ui.compose.panel.bottom

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pixelin.editor.R
import com.pixelin.editor.ui.compose.color.ColorPanel
import com.pixelin.editor.ui.compose.common.HintBox
import com.pixelin.editor.ui.compose.layer.LayersPanel
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.compose.timeline.TimelineActions
import com.pixelin.editor.ui.compose.timeline.TimelinePanel
import com.pixelin.editor.ui.compose.brush.BrushPanel
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.vm.EditorUiState
import com.pixelin.editor.ui.vm.EditorViewModel

/** Picks the docked tab bar or the floating dock from the panel mode setting; the open panel is local state. */
@Composable
fun EditorBottomPanel(
    state: EditorUiState,
    vm: EditorViewModel,
) {
    val floatingMode = state.settings.panelMode == "FLOATING"
    // Switching panel mode rebuilds this state, so the docked tab resets to brush.
    var activePanel by remember(floatingMode) { mutableStateOf(BottomPanel.BRUSH) }
    // At most one floating card is open at a time.
    var openFloating by remember { mutableStateOf<BottomPanel?>(null) }

    if (floatingMode) {
        BottomDock(
            current = openFloating,
            onPick = { panel -> openFloating = if (openFloating == panel) null else panel },
            onDismiss = { openFloating = null },
        ) { panel ->
            FloatingPanelCard(
                title = panel.panelTitle(),
                onClose = { openFloating = null },
                actions = {
                    if (panel == BottomPanel.COLOR) {
                        ColorPanelHeaderActions(
                            state = state,
                            vm = vm,
                            onSettings = vm::openColorSettings,
                        )
                    }
                },
            ) {
                PanelBody(
                    panel = panel,
                    state = state,
                    vm = vm,
                    onOpenColorSettings = null,
                    onOpenColor = { openFloating = BottomPanel.COLOR },
                )
            }
        }
    } else {
        BottomTabBar(current = activePanel, onPick = { activePanel = it })
        PanelBody(
            panel = activePanel,
            state = state,
            vm = vm,
            onOpenColorSettings = vm::openColorSettings,
            onOpenColor = { activePanel = BottomPanel.COLOR },
        )
    }
}

@Composable
private fun ColorPanelHeaderActions(
    state: EditorUiState,
    vm: EditorViewModel,
    onSettings: () -> Unit,
) {
    HintBox(t(R.string.color_alpha_hint)) {
        PixelButton(
            "A",
            minWidth = 30.dp,
            selected = state.settings.showColorAlphaSlider,
            onClick = { vm.setShowColorAlphaSlider(!state.settings.showColorAlphaSlider) },
        )
    }
    val wheel = state.settings.pickerMode == "WHEEL"
    HintBox(t(if (wheel) R.string.color_picker_sv else R.string.color_picker_wheel)) {
        PixelButton(
            if (wheel) "◱" else "◑",
            minWidth = 30.dp,
            selected = wheel,
            onClick = vm::togglePickerMode,
        )
    }
    HintBox(t(R.string.settings_title)) {
        PixelButton("⚙", minWidth = 30.dp, onClick = onSettings)
    }
}

@Composable
private fun PanelBody(
    panel: BottomPanel,
    state: EditorUiState,
    vm: EditorViewModel,
    onOpenColorSettings: (() -> Unit)?,
    onOpenColor: () -> Unit,
) {
    val panelBodyModifier = Modifier.fillMaxWidth()
    when (panel) {
        BottomPanel.COLOR -> ColorPanel(
            color = state.color,
            secondary = state.secondaryColor,
            hue = state.colorHue,
            sat = state.colorSat,
            brightness = state.colorValue,
            presetName = state.paletteName,
            presets = state.palettePresets,
            userPalettes = state.userPalettes,
            palette = state.palette,
            canUndoPalette = state.canUndoPalette,
            onColorChange = vm::selectColor,
            onColorAlphaChange = vm::setColorAlpha,
            onColorHsvChange = vm::selectColorHsv,
            onSecondaryChange = vm::selectSecondaryColor,
            onSwap = vm::swapColors,
            onSelectPreset = vm::selectPalette,
            onCreatePalette = vm::createPalette,
            onRequestDeletePalette = vm::requestPaletteDelete,
            onAddCurrentColor = vm::addCurrentColorToPalette,
            onDeleteColors = vm::deletePaletteColors,
            onRestoreDefaultPalette = vm::restoreDefaultPalette,
            onUndoPalette = vm::undoPaletteChange,
            onInsertColors = vm::insertPaletteColorsAfter,
            onMoveColor = vm::movePaletteColor,
            onGradient = vm::createPaletteGradient,
            modifier = panelBodyModifier,
            onOpenColorSettings = onOpenColorSettings,
            showAlphaSlider = state.settings.showColorAlphaSlider,
            onToggleAlphaSlider = { vm.setShowColorAlphaSlider(!state.settings.showColorAlphaSlider) },
            pickerMode = state.settings.pickerMode,
            onTogglePickerMode = vm::togglePickerMode,
        )
        BottomPanel.BRUSH -> BrushPanel(
            state = state,
            onColorClick = onOpenColor,
            onBrushSize = vm::setBrushSize,
            onToggleFill = { vm.setShapeFilled(!state.shapeFilled) },
            onPickPaletteColor = vm::selectColor,
        )
        BottomPanel.LAYERS -> LayersPanel(
            state = state,
            onSelect = vm::selectLayer,
            onRequestRename = vm::requestLayerRename,
            onRequestGroupRename = vm::requestGroupRename,
            onMove = vm::moveLayer,
            onToggleVisible = vm::toggleLayerVisibility,
            onOpacity = vm::setLayerOpacity,
            onSelectGroup = vm::selectGroup,
            onToggleGroupVisible = vm::setGroupVisible,
            onGroupOpacity = vm::setGroupOpacity,
            onToggleGroupCollapsed = vm::toggleGroupCollapsed,
            onAdd = vm::addLayer,
            onDuplicate = vm::duplicateLayer,
            onDelete = { vm.deleteLayer() },
            onMerge = vm::mergeDown,
            onClear = vm::clearLayer,
            modifier = panelBodyModifier,
        )
        BottomPanel.FRAMES -> TimelinePanel(
            state = state,
            actions = remember(vm) { TimelineActions.from(vm) },
            modifier = panelBodyModifier,
        )
    }
}
