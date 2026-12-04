package com.pixelin.editor.ui.compose.color

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.pixelin.editor.ui.compose.common.PixelSlider
import com.pixelin.editor.ui.compose.common.PixelTextField
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType

/** One channel row: label, 0..max slider and a numeric field clamped to the same range. */
@Composable
internal fun ChannelSlider(
    label: String,
    value: Int,
    max: Int,
    accent: Color,
    onValueChange: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            label,
            style = PixelType.caption,
            modifier = Modifier.widthIn(min = 36.dp),
        )
        PixelSlider(
            value = value.toFloat(),
            range = 0f..max.toFloat(),
            modifier = Modifier.weight(1f),
            trackColor = PixelColors.surfaceHigh,
            accent = accent,
            onValueChange = { onValueChange(it.toInt().coerceIn(0, max)) },
        )
        Box(
            Modifier
                .widthIn(min = 56.dp)
                .background(PixelColors.surfaceAlt, RoundedCornerShape(6.dp))
                .border(1.dp, PixelColors.border, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
            PixelTextField(
                value = value.toString(),
                onValueChange = { raw ->
                    // Three digits cover every channel value up to 255; everything else is dropped.
                    raw.filter { it.isDigit() }.take(3).toIntOrNull()?.let {
                        onValueChange(it.coerceIn(0, max))
                    }
                },
                textStyle = PixelType.numeric,
                cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
            )
        }
    }
}
