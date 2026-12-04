package com.pixelin.editor.ui.compose.common

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Single source of panel row and cell sizes; panels must take their heights from here. */
object PanelMetrics {

    /** Caps visible swatch rows so the palette window keeps a fixed height. */
    const val PaletteRows: Int = 5
    const val LayerRows: Int = 10
    const val FrameColumns: Int = 10
    val SwatchSize: Dp = 30.dp
    val SwatchGap: Dp = 4.dp

    fun paletteWindowHeight(rows: Int): Dp = rowsHeight(rows, SwatchSize, SwatchGap, PaletteRows)


    val LayerRowHeight: Dp = 30.dp
    val LayerRowGap: Dp = 3.dp
    val LayerOpacitySliderHeight: Dp = 22.dp

    fun layerListHeight(rows: Int): Dp = rowsHeight(rows, LayerRowHeight, LayerRowGap, LayerRows)


    val FrameRowHeight: Dp = 26.dp
    val FrameRowGap: Dp = 4.dp

    fun frameRowsHeight(rows: Int): Dp = rowsHeight(rows, FrameRowHeight, FrameRowGap, LayerRows)

    val FrameCellWidth: Dp = 30.dp
    val FrameCellPadding: Dp = 1.dp
    val FrameLabelWidth: Dp = 120.dp
    val FrameGridMaxWidth: Dp =
        FrameLabelWidth + (FrameCellWidth + FrameCellPadding * 2) * FrameColumns

    private fun rowsHeight(rows: Int, rowHeight: Dp, gap: Dp, maxRows: Int): Dp {
        val visible = rows.coerceIn(1, maxRows)
        return rowHeight * visible + gap * (visible - 1)
    }
}
