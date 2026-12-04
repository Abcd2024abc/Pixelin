package com.pixelin.editor.ui.compose.brush

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.pixelin.editor.R
import com.pixelin.editor.ui.compose.common.ColorSwatch
import com.pixelin.editor.ui.compose.common.HintBox
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.compose.common.PixelSlider
import com.pixelin.editor.ui.compose.color.paletteIndexOf
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType
import com.pixelin.editor.ui.vm.EditorUiState

/** Brush region: current color, size slider and palette row; brush state is read from EditorUiState and reported through callbacks. */
@Composable
fun BrushPanel(
    state: EditorUiState,
    onColorClick: () -> Unit,
    onBrushSize: (Int) -> Unit,
    onToggleFill: () -> Unit,
    onPickPaletteColor: (Int) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(PixelColors.surface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BrushRow(
            state = state,
            onColorClick = onColorClick,
            onBrushSize = onBrushSize,
            onToggleFill = onToggleFill,
        )
        PaletteRow(state, onPickPaletteColor)
    }
}

@Composable
private fun BrushRow(
    state: EditorUiState,
    onColorClick: () -> Unit,
    onBrushSize: (Int) -> Unit,
    onToggleFill: () -> Unit,
) {
    val accent = LocalAccent.current
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HintBox(t(R.string.color_title)) {
            Box(
                Modifier
                    .size(34.dp)
                    .background(Color(state.color), RoundedCornerShape(8.dp))
                    .border(1.dp, PixelColors.border, RoundedCornerShape(8.dp))
                    .clickable(onClick = onColorClick),
            )
        }
        BasicText("${t(R.string.brush_size)} ${state.brushSize}", style = PixelType.caption)
        PixelButton("−", minWidth = 28.dp, onClick = { onBrushSize((state.brushSize - 1).coerceAtLeast(1)) })
        Box(Modifier.weight(1f)) {
            PixelSlider(
                value = state.brushSize.toFloat(),
                range = 1f..64f,
                accent = accent,
                onValueChange = { onBrushSize(it.toInt().coerceIn(1, 64)) },
            )
        }
        PixelButton("+", minWidth = 28.dp, onClick = { onBrushSize((state.brushSize + 1).coerceAtMost(64)) })
        PixelButton(
            label = if (state.shapeFilled) t(R.string.shape_filled) else t(R.string.shape_outline),
            selected = state.shapeFilled,
            onClick = onToggleFill,
        )
    }
}

@Composable
private fun PaletteRow(state: EditorUiState, onPickPaletteColor: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(state.paletteName, style = PixelType.caption)
        Spacer(Modifier.size(2.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.weight(1f),
        ) {
            // Match ignores alpha so a transparent pick still highlights its swatch.
            val selectedIndex = paletteIndexOf(state.palette, state.color)
            itemsIndexed(state.palette, key = { index, _ -> index }) { index, swatch ->
                ColorSwatch(
                    color = swatch,
                    selected = index == selectedIndex,
                    onClick = { onPickPaletteColor(swatch) },
                )
            }
        }
    }
}
