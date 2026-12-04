package com.pixelin.editor.ui.compose.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pixelin.editor.R
import com.pixelin.editor.data.AccentPreset
import com.pixelin.editor.data.AppSettings
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType
import com.pixelin.editor.ui.theme.ThemeCatalog
import com.pixelin.editor.ui.theme.themeLabel
import kotlin.math.roundToInt
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.compose.common.PixelDivider
import com.pixelin.editor.ui.compose.common.PixelSlider
import com.pixelin.editor.ui.compose.common.consumeTaps
import com.pixelin.editor.ui.theme.LocalAccent

/** Full-screen settings sheet; renders grouped rows and forwards each change to its callback. */
@Composable
fun SettingsPanel(
    settings: AppSettings,
    onLanguage: (String) -> Unit,
    onAccent: (String) -> Unit,
    onTheme: (String) -> Unit,
    onDefaultCanvas: (Int) -> Unit,
    onBackgroundMode: (String) -> Unit,
    onSelectionMaskMode: (String) -> Unit,
    onCheckerCell: (Int) -> Unit,
    onToggleGrid: () -> Unit,
    onToggleGridOverlay: () -> Unit,
    onGridSize: (Int) -> Unit,
    onGridMinZoom: (Float) -> Unit,
    onToggleHud: (Boolean) -> Unit,
    onZoomOverlay: (Boolean) -> Unit,
    onPointerDraw: (Boolean) -> Unit,
    onPointerHand: (Boolean) -> Unit,
    onTogglePalm: (Boolean) -> Unit,
    onTogglePerfectPixel: () -> Unit,
    onToggleOnion: () -> Unit,
    onFrameDuration: (Int) -> Unit,
    onPanelMode: (String) -> Unit,
    onTopPanelTwoRows: (Boolean) -> Unit,
    onImmersiveMode: (Boolean) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    onImportPalette: () -> Unit = {},
    onRestoreHiddenPalettes: () -> Unit = {},
    hiddenPaletteCount: Int = 0,
) {
    val accent = LocalAccent.current

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xD9000000))
            // Tapping the scrim closes; the card below consumes its own taps.
            .clickable(onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(0.94f)
                .background(PixelColors.surface, RoundedCornerShape(16.dp))
                .border(1.dp, PixelColors.border, RoundedCornerShape(16.dp))
                .consumeTaps()
                .padding(18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(t(R.string.settings_title), style = PixelType.title)
                PixelButton(t(R.string.settings_close), accent = accent, onClick = onClose)
            }

            PixelDivider()

            SectionTitle(t(R.string.settings_language))
            ChoiceRow(
                options = listOf(
                    "" to t(R.string.language_system),
                    "en" to t(R.string.language_en),
                    "zh" to t(R.string.language_zh),
                    "ja" to t(R.string.language_ja),
                ),
                selected = settings.language,
                onSelect = onLanguage,
            )

            SectionTitle(t(R.string.settings_accent))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccentPreset.entries.forEach { preset ->
                    val selected = settings.accent == preset.key
                    Box(
                        Modifier
                            .size(34.dp)
                            .background(Color(preset.argb), CircleShape)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) PixelColors.onSurface else PixelColors.border,
                                shape = CircleShape,
                            )
                            .clickable { onAccent(preset.key) },
                    )
                }
            }

            SectionTitle(t(R.string.settings_theme))
            val themes = ThemeCatalog.themes(LocalContext.current)
            // A stored theme id that no longer exists falls back to the first theme.
            val activeTheme = settings.themeMode.takeIf { id -> themes.any { it.id == id } }
                ?: themes.first().id
            ChoiceRow(
                options = themes.map { it.id to themeLabel(it.id) },
                selected = activeTheme,
                onSelect = onTheme,
            )

            SectionTitle(t(R.string.settings_canvas))
            ChoiceRow(
                options = listOf(16, 32, 64, 128, 256).map { it to "$it" },
                selected = settings.defaultCanvas,
                onSelect = onDefaultCanvas,
            )

            PixelDivider()

            SectionTitle(t(R.string.settings_background))
            ChoiceRow(
                options = listOf(
                    "CHECKERED" to t(R.string.bg_checkered),
                    "SOLID" to t(R.string.bg_solid),
                    "TRANSPARENT" to t(R.string.bg_transparent),
                ),
                selected = settings.backgroundMode,
                onSelect = onBackgroundMode,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(t(R.string.settings_checker_cell), style = PixelType.caption)
                ChoiceRow(
                    options = listOf(4, 8, 16).map { it to "$it" },
                    selected = settings.checkerCell,
                    onSelect = onCheckerCell,
                )
            }

            PixelDivider()

            SectionTitle(t(R.string.settings_selection_mask))
            ChoiceRow(
                options = listOf(
                    "SELECTED" to t(R.string.sel_mask_selected),
                    "UNSELECTED" to t(R.string.sel_mask_unselected),
                    "OFF" to t(R.string.sel_mask_off),
                ),
                selected = settings.selectionMaskMode,
                onSelect = onSelectionMaskMode,
            )

            PixelDivider()

            SectionTitle(t(R.string.settings_display))
            ToggleRow(t(R.string.settings_show_grid), settings.showGrid) { onToggleGrid() }
            ToggleRow(t(R.string.settings_grid_overlay), settings.gridOverlay) { onToggleGridOverlay() }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(t(R.string.settings_grid_size), style = PixelType.caption)
                ChoiceRow(
                    options = listOf(2, 4, 8, 16, 32).map { it to "$it" },
                    selected = settings.gridSize,
                    onSelect = onGridSize,
                )
            }
            ToggleRow(t(R.string.settings_zoom_overlay), settings.zoomOverlay) { onZoomOverlay(it) }
            ToggleRow(t(R.string.settings_hud), settings.showHud) { onToggleHud(it) }
            ToggleRow(t(R.string.settings_pointer_draw), settings.pointerDraw) { onPointerDraw(it) }
            if (settings.pointerDraw) {
                BasicText(t(R.string.settings_pointer_hand), style = PixelType.caption)
                ChoiceRow(
                    options = listOf(
                        false to t(R.string.pointer_one_hand),
                        true to t(R.string.pointer_two_hand),
                    ),
                    selected = settings.pointerTwoHand,
                    onSelect = onPointerHand,
                )
            }
            ToggleRow(t(R.string.settings_immersive_mode), settings.immersiveMode, onImmersiveMode)
            ToggleRow(t(R.string.settings_palm), settings.palmRejection) { onTogglePalm(it) }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                androidx.compose.foundation.text.BasicText(t(R.string.settings_save_dir), style = PixelType.label)
                PixelButton(label = t(R.string.settings_save_dir_change), minWidth = 96.dp) {
                    com.pixelin.editor.ui.file.FileLaunchers.pickFolder()
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BasicText(
                    t(R.string.settings_grid_zoom, "×${settings.gridMinZoom.roundToInt()}"),
                    style = PixelType.caption,
                )
                PixelSlider(
                    value = settings.gridMinZoom,
                    range = 1f..24f,
                    accent = accent,
                    onValueChange = onGridMinZoom,
                )
            }

            PixelDivider()

            SectionTitle(t(R.string.settings_drawing))
            ToggleRow(t(R.string.settings_perfect), settings.perfectPixel) { onTogglePerfectPixel() }

            SectionTitle(t(R.string.settings_animation))
            ToggleRow(t(R.string.tl_onion), settings.onionSkin) { onToggleOnion() }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BasicText(
                    t(R.string.settings_frame_ms, settings.frameDurationMs),
                    style = PixelType.caption,
                )
                PixelSlider(
                    value = settings.frameDurationMs.toFloat(),
                    range = 40f..500f,
                    accent = accent,
                    onValueChange = { onFrameDuration(it.roundToInt()) },
                )
            }

            PixelDivider()

            SectionTitle(t(R.string.settings_panels))
            ChoiceRow(
                options = listOf(
                    "DOCKED" to t(R.string.panels_docked),
                    "FLOATING" to t(R.string.panels_floating),
                ),
                selected = settings.panelMode,
                onSelect = onPanelMode,
            )
            ToggleRow(t(R.string.settings_top_panel_two_rows), settings.topPanelTwoRows, onTopPanelTwoRows)

            PixelDivider()

            SectionTitle(t(R.string.settings_palette))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PixelButton(t(R.string.settings_palette_import), accent = accent, minWidth = 110.dp) {
                    onImportPalette()
                }
                if (hiddenPaletteCount > 0) {
                    PixelButton(
                        t(R.string.settings_palette_restore_hidden, hiddenPaletteCount),
                        minWidth = 96.dp,
                    ) {
                        onRestoreHiddenPalettes()
                    }
                }
            }

            PixelDivider()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PixelButton(t(R.string.settings_reset), accent = PixelColors.danger, onClick = onReset)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    BasicText(text, style = PixelType.caption.copy(color = PixelColors.onSurfaceDim))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { (value, label) ->
            PixelButton(
                label = label,
                selected = value == selected,
                onClick = { onSelect(value) },
            )
        }
    }
}

@Composable
private fun ToggleRow(label: String, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(34.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(label, style = PixelType.label)
        PixelButton(
            label = if (enabled) "ON" else "OFF",
            selected = enabled,
            minWidth = 56.dp,
            onClick = { onToggle(!enabled) },
        )
    }
}
