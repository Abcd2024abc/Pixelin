package com.pixelin.editor.data

import android.content.Context
import androidx.core.content.edit

/** Whole settings record with defaults; a missing preference key falls back to these values. */
data class AppSettings(
    val language: String = "",
    val tool: String = "PEN",
    val toolBrushSizes: String = "",
    val toolByGroup: String = "",
    val roundBrushTools: String = "",
    val selectBrushSubtract: Boolean = false,
    val selectionMaskMode: String = "SELECTED",
    val zoomOverlay: Boolean = true,
    val pointerDraw: Boolean = false,
    val pointerTwoHand: Boolean = false,
    val palmRejection: Boolean = true,
    val saveDir: String = "",
    val fileOrder: String = "",
    val themeMode: String = "dark",
    val accent: String = "mint",
    val defaultCanvas: Int = 64,
    val backgroundMode: String = "CHECKERED",
    val checkerCell: Int = 8,
    val showGrid: Boolean = true,
    val gridMinZoom: Float = 6f,
    val gridSize: Int = 8,
    val gridOverlay: Boolean = false,
    val perfectPixel: Boolean = true,
    val onionSkin: Boolean = false,
    val frameDurationMs: Int = 120,
    val panelMode: String = "DOCKED",
    val topPanelTwoRows: Boolean = true,
    val topPanelOrder: String = "",
    val immersiveMode: Boolean = true,
    val showColorAlphaSlider: Boolean = false,
    val pickerMode: String = "SV",
    val showHud: Boolean = true,
    val paletteName: String = "",
    val lastFile: String = "",
    val selectTolerance: Int = 0,
)

/** Reads and writes every setting in one SharedPreferences file; load and save always cover the full record. */
class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences("pixel-settings", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            language = prefs.getString(KEY_LANGUAGE, "") ?: "",
            tool = prefs.getString(KEY_TOOL, defaults.tool) ?: defaults.tool,
            toolBrushSizes = prefs.getString(KEY_BRUSH_SIZES, "") ?: "",
            toolByGroup = prefs.getString(KEY_TOOL_BY_GROUP, "") ?: "",
            roundBrushTools = prefs.getString(KEY_ROUND_BRUSH, "") ?: "",
            selectBrushSubtract = prefs.getBoolean(KEY_SELECT_SUBTRACT, false),
            selectionMaskMode = prefs.getString(KEY_SELECTION_MASK, defaults.selectionMaskMode)
                ?: defaults.selectionMaskMode,
            zoomOverlay = prefs.getBoolean(KEY_ZOOM_OVERLAY, defaults.zoomOverlay),
            pointerDraw = prefs.getBoolean(KEY_POINTER_DRAW, defaults.pointerDraw),
            pointerTwoHand = prefs.getBoolean(KEY_POINTER_TWO_HAND, defaults.pointerTwoHand),
            palmRejection = prefs.getBoolean(KEY_PALM, true),
            saveDir = prefs.getString(KEY_SAVE_DIR, "") ?: "",
            fileOrder = prefs.getString(KEY_FILE_ORDER, "") ?: "",
            themeMode = prefs.getString(KEY_THEME, "dark") ?: "dark",
            accent = prefs.getString(KEY_ACCENT, defaults.accent) ?: defaults.accent,
            defaultCanvas = prefs.getInt(KEY_CANVAS, defaults.defaultCanvas),
            backgroundMode = prefs.getString(KEY_BG_MODE, defaults.backgroundMode) ?: defaults.backgroundMode,
            checkerCell = prefs.getInt(KEY_CHECKER_CELL, defaults.checkerCell),
            showGrid = prefs.getBoolean(KEY_GRID, defaults.showGrid),
            gridMinZoom = prefs.getFloat(KEY_GRID_ZOOM, defaults.gridMinZoom),
            gridSize = prefs.getInt(KEY_GRID_SIZE, defaults.gridSize),
            gridOverlay = prefs.getBoolean(KEY_GRID_OVERLAY, defaults.gridOverlay),
            perfectPixel = prefs.getBoolean(KEY_PERFECT, defaults.perfectPixel),
            onionSkin = prefs.getBoolean(KEY_ONION, defaults.onionSkin),
            frameDurationMs = prefs.getInt(KEY_FRAME_MS, defaults.frameDurationMs),
            panelMode = prefs.getString(KEY_PANEL_MODE, defaults.panelMode) ?: defaults.panelMode,
            topPanelTwoRows = prefs.getBoolean(KEY_TOP_PANEL_TWO_ROWS, defaults.topPanelTwoRows),
            topPanelOrder = prefs.getString(KEY_TOP_PANEL_ORDER, defaults.topPanelOrder) ?: defaults.topPanelOrder,
            immersiveMode = prefs.getBoolean(KEY_IMMERSIVE_MODE, defaults.immersiveMode),
            showColorAlphaSlider = prefs.getBoolean(KEY_COLOR_ALPHA_SLIDER, defaults.showColorAlphaSlider),
            pickerMode = prefs.getString(KEY_PICKER_MODE, defaults.pickerMode) ?: defaults.pickerMode,
            showHud = prefs.getBoolean(KEY_HUD, defaults.showHud),
            paletteName = prefs.getString(KEY_PALETTE_NAME, defaults.paletteName) ?: defaults.paletteName,
            lastFile = prefs.getString(KEY_LAST_FILE, "") ?: "",
            selectTolerance = prefs.getInt(KEY_SELECT_TOLERANCE, defaults.selectTolerance),
        )
    }

    fun save(settings: AppSettings) {
        prefs.edit {
            putString(KEY_LANGUAGE, settings.language)
            putString(KEY_TOOL, settings.tool)
            putString(KEY_BRUSH_SIZES, settings.toolBrushSizes)
            putString(KEY_TOOL_BY_GROUP, settings.toolByGroup)
            putString(KEY_ROUND_BRUSH, settings.roundBrushTools)
            putBoolean(KEY_SELECT_SUBTRACT, settings.selectBrushSubtract)
            putString(KEY_SELECTION_MASK, settings.selectionMaskMode)
            putBoolean(KEY_ZOOM_OVERLAY, settings.zoomOverlay)
            putBoolean(KEY_POINTER_DRAW, settings.pointerDraw)
            putBoolean(KEY_POINTER_TWO_HAND, settings.pointerTwoHand)
            putBoolean(KEY_PALM, settings.palmRejection)
            putString(KEY_SAVE_DIR, settings.saveDir)
            putString(KEY_FILE_ORDER, settings.fileOrder)
            putString(KEY_THEME, settings.themeMode)
            putString(KEY_ACCENT, settings.accent)
            putInt(KEY_CANVAS, settings.defaultCanvas)
            putString(KEY_BG_MODE, settings.backgroundMode)
            putInt(KEY_CHECKER_CELL, settings.checkerCell)
            putBoolean(KEY_GRID, settings.showGrid)
            putFloat(KEY_GRID_ZOOM, settings.gridMinZoom)
            putInt(KEY_GRID_SIZE, settings.gridSize)
            putBoolean(KEY_GRID_OVERLAY, settings.gridOverlay)
            putBoolean(KEY_PERFECT, settings.perfectPixel)
            putBoolean(KEY_ONION, settings.onionSkin)
            putInt(KEY_FRAME_MS, settings.frameDurationMs)
            putString(KEY_PANEL_MODE, settings.panelMode)
            putBoolean(KEY_TOP_PANEL_TWO_ROWS, settings.topPanelTwoRows)
            putString(KEY_TOP_PANEL_ORDER, settings.topPanelOrder)
            putBoolean(KEY_IMMERSIVE_MODE, settings.immersiveMode)
            putBoolean(KEY_COLOR_ALPHA_SLIDER, settings.showColorAlphaSlider)
            putString(KEY_PICKER_MODE, settings.pickerMode)
            putBoolean(KEY_HUD, settings.showHud)
            putString(KEY_PALETTE_NAME, settings.paletteName)
            putString(KEY_LAST_FILE, settings.lastFile)
            putInt(KEY_SELECT_TOLERANCE, settings.selectTolerance)
        }
    }

    fun reset(): AppSettings = AppSettings().also { save(it) }

    private companion object {
        const val KEY_TOOL = "tool"
        const val KEY_BRUSH_SIZES = "toolBrushSizes"
        const val KEY_TOOL_BY_GROUP = "toolByGroup"
        const val KEY_ROUND_BRUSH = "roundBrushTools"
        const val KEY_SELECT_SUBTRACT = "selectBrushSubtract"
        const val KEY_SELECTION_MASK = "selectionMaskMode"
        const val KEY_ZOOM_OVERLAY = "zoomOverlay"
        const val KEY_POINTER_DRAW = "pointerDraw"
        const val KEY_POINTER_TWO_HAND = "pointerTwoHand"
        const val KEY_PALM = "palmRejection"
        const val KEY_SAVE_DIR = "saveDir"
        const val KEY_FILE_ORDER = "fileOrder"
        const val KEY_THEME = "themeMode"
        const val KEY_LANGUAGE = "language"
        const val KEY_ACCENT = "accent"
        const val KEY_CANVAS = "defaultCanvas"
        const val KEY_BG_MODE = "backgroundMode"
        const val KEY_CHECKER_CELL = "checkerCell"
        const val KEY_GRID = "showGrid"
        const val KEY_GRID_ZOOM = "gridMinZoom"
        const val KEY_GRID_SIZE = "gridSize"
        const val KEY_GRID_OVERLAY = "gridOverlay"
        const val KEY_PERFECT = "perfectPixel"
        const val KEY_ONION = "onionSkin"
        const val KEY_FRAME_MS = "frameDurationMs"
        const val KEY_PANEL_MODE = "panelMode"
        const val KEY_TOP_PANEL_TWO_ROWS = "topPanelTwoRows"
        const val KEY_TOP_PANEL_ORDER = "topPanelOrder"
        const val KEY_IMMERSIVE_MODE = "immersiveMode"
        const val KEY_COLOR_ALPHA_SLIDER = "showColorAlphaSlider"
        const val KEY_PICKER_MODE = "pickerMode"
        const val KEY_HUD = "showHud"
        const val KEY_PALETTE_NAME = "paletteName"
        const val KEY_LAST_FILE = "lastFile"
        const val KEY_SELECT_TOLERANCE = "selectTolerance"
    }
}

enum class AccentPreset(val key: String, val argb: Int) {
    MINT("mint", 0xFF35D0A5.toInt()),
    AMBER("amber", 0xFFFFC24E.toInt()),
    SKY("sky", 0xFF6FA8FF.toInt()),
    ROSE("rose", 0xFFE2607A.toInt()),
    ;

    companion object {
        fun of(key: String): AccentPreset = entries.firstOrNull { it.key == key } ?: MINT
    }
}
