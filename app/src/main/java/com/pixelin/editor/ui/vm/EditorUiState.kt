package com.pixelin.editor.ui.vm

import com.pixelin.editor.core.tools.ToolId
import com.pixelin.editor.data.AppSettings
import com.pixelin.editor.data.file.DisplayName

data class LayerUi(
    val index: Int,
    val name: String,
    val visible: Boolean,
    val opacity: Float,
    val active: Boolean,
    val groupId: Int = 0,
)

data class LayerGroupUi(
    val id: Int,
    val name: String,
    val memberCount: Int,
    val selected: Boolean,
    val visible: Boolean = true,
    val opacity: Float = 1f,
    val collapsed: Boolean = false,
)

data class FrameTagUi(
    val name: String,
    val from: Int,
    val to: Int,
    val active: Boolean,
)

data class FrameUi(
    val index: Int,
    val active: Boolean,
    val durationMs: Int = 120,
)

/** Immutable snapshot the Compose UI renders; the view model replaces it wholesale. */
data class EditorUiState(
    val tool: ToolId = ToolId.PEN,
    val color: Int = 0xFF000000.toInt(),
    /** HSV twin of color, written by the HSV picker; both triplets always move together. */
    val colorHue: Float = 0f,
    val colorSat: Float = 0f,
    val colorValue: Float = 0f,
    /** HSL mirror, kept so the HSL picker holds its hue and saturation across grey pixels. */
    val colorHslHue: Float = 0f,
    val colorHslSat: Float = 0f,
    val colorHslLight: Float = 0f,
    val secondaryColor: Int = 0xFFFFFFFF.toInt(),
    val brushSize: Int = 1,
    val roundBrush: Boolean = false,
    val selectBrushSubtract: Boolean = false,
    /** Colour sampled for select-and-replace; null until the canvas reports one. */
    val selectTargetColor: Int? = null,
    val lineSnap: String = "FREE",
    val shapeFilled: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val layers: List<LayerUi> = emptyList(),
    val groups: List<LayerGroupUi> = emptyList(),
    val tags: List<FrameTagUi> = emptyList(),
    val multiSelect: Boolean = false,
    val selectedLayers: Set<Int> = emptySet(),
    val selectedFrames: Set<Int> = emptySet(),
    val selectedGroupId: Int? = null,
    val frames: List<FrameUi> = emptyList(),
    val activeFrame: Int = 0,
    val isPlaying: Boolean = false,
    val paletteName: String = "",
    val palette: List<Int> = emptyList(),
    val palettePresets: List<String> = emptyList(),
    val userPalettes: Set<String> = emptySet(),
    val hiddenPalettes: Set<String> = emptySet(),
    val canUndoPalette: Boolean = false,
    val documentWidth: Int = 64,
    val documentHeight: Int = 64,
    /** Bumped when the document is replaced, so the canvas view drops its cached buffers. */
    val documentVersion: Int = 0,
    val status: StatusMsg? = null,
    val showSettings: Boolean = false,
    val showColorSettings: Boolean = false,
    val showAbout: Boolean = false,
    val pointerHint: Boolean = false,
    val showMenu: Boolean = false,
    /** Bumped to make the canvas abort a staged gesture, for example before an undo. */
    val stageEpoch: Int = 0,
    val currentFileName: DisplayName = DisplayName(""),
    /** True while the name was generated and nothing has been saved into it yet. */
    val isUntitled: Boolean = true,
    val showSaveNameDialog: Boolean = false,
    val internalFiles: List<DisplayName> = emptyList(),
    val selection: com.pixelin.editor.core.IntRect? = null,
    val canPaste: Boolean = false,
    val textDialog: TextDialogState? = null,
    val renameTarget: RenameTarget? = null,
    val tagEdit: FrameTagEdit? = null,
    val pendingPaletteDelete: String? = null,
    val settings: AppSettings = AppSettings(),
) {
    val showHud: Boolean get() = settings.showHud
    val frameCount: Int get() = frames.size
    val activeLayerIndex: Int get() = layers.firstOrNull { it.active }?.index ?: 0
}

data class StatusMsg(
    val res: Int,
    val args: List<Any> = emptyList(),
)

sealed interface RenameTarget {
    val initialName: String

    data class Layer(val index: Int, override val initialName: String) : RenameTarget
    data class Group(val id: Int, override val initialName: String) : RenameTarget

    data class File(val name: DisplayName) : RenameTarget {
        override val initialName: String get() = name.value
    }
}

data class FrameTagEdit(
    val name: String?,
    val from: Int,
    val to: Int,
)

data class TextDialogState(
    val visible: Boolean,
    val text: String,
    val sizePx: Float,
)
