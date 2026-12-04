package com.pixelin.editor.ui.compose.timeline

import com.pixelin.editor.ui.vm.EditorViewModel

/** Timeline callbacks handed to the panels, so panels never touch the view model directly. */
data class TimelineActions(
    val togglePlayback: () -> Unit,
    val previousFrame: () -> Unit,
    val nextFrame: () -> Unit,
    val addFrame: (duplicate: Boolean) -> Unit,
    val deleteFrame: () -> Unit,
    val toggleOnionSkin: () -> Unit,
    val setActiveFrameDuration: (ms: Int) -> Unit,
    val applyDurationToAll: () -> Unit,
    val selectFrame: (index: Int) -> Unit,
    val selectCel: (frameIndex: Int, layerIndex: Int) -> Unit,
    val selectLayer: (index: Int) -> Unit,
    val addLayer: () -> Unit,
    val deleteLayer: () -> Unit,
    val toggleLayerVisibility: (index: Int) -> Unit,
    val requestLayerRename: (index: Int) -> Unit,
    val requestTagEdit: (name: String?) -> Unit,
    val moveLayer: (from: Int, to: Int) -> Unit,
    val moveFrame: (from: Int, to: Int) -> Unit,
    val toggleMultiSelect: () -> Unit,
    val createLayerGroup: () -> Unit,
    val dissolveLayerGroup: () -> Unit,
    val deleteFrameTag: (name: String) -> Unit,
    val toggleGroupVisible: (id: Int, visible: Boolean) -> Unit,
    val toggleGroupCollapsed: (id: Int) -> Unit,
) {
    companion object {
        fun from(vm: EditorViewModel): TimelineActions = TimelineActions(
            togglePlayback = vm::togglePlayback,
            previousFrame = vm::previousFrame,
            nextFrame = vm::nextFrame,
            addFrame = vm::addFrame,
            deleteFrame = vm::deleteFrame,
            toggleOnionSkin = vm::toggleOnionSkin,
            setActiveFrameDuration = vm::setActiveFrameDuration,
            applyDurationToAll = vm::applyDurationToAllFrames,
            selectFrame = vm::selectFrame,
            selectCel = vm::selectCel,
            selectLayer = vm::selectLayer,
            addLayer = vm::addLayer,
            deleteLayer = { vm.deleteLayer() },
            toggleLayerVisibility = vm::toggleLayerVisibility,
            requestLayerRename = vm::requestLayerRename,
            requestTagEdit = vm::requestTagEdit,
            moveLayer = vm::moveLayer,
            moveFrame = vm::moveFrame,
            toggleMultiSelect = vm::toggleMultiSelect,
            createLayerGroup = vm::createLayerGroup,
            dissolveLayerGroup = vm::dissolveLayerGroup,
            deleteFrameTag = vm::deleteFrameTag,
            toggleGroupVisible = vm::setGroupVisible,
            toggleGroupCollapsed = vm::toggleGroupCollapsed,
        )
    }
}
