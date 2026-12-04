package com.pixelin.editor.ui.compose.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.pixelin.editor.ui.theme.PixelColors

/** Layer visibility eye; the crossed variant marks a hidden layer. */
@Composable
fun EyeGlyph(visible: Boolean, modifier: Modifier = Modifier) {
    val tint = if (visible) PixelColors.accent else PixelColors.onSurfaceDim
    Canvas(modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        drawOval(
            color = tint,
            topLeft = Offset(w * 0.1f, h * 0.28f),
            size = Size(w * 0.8f, h * 0.44f),
            style = Stroke(width = w * 0.1f),
        )
        if (visible) {
            drawCircle(tint, radius = w * 0.14f, center = Offset(w / 2f, h / 2f))
        } else {
            drawLine(tint, Offset(w * 0.2f, h * 0.78f), Offset(w * 0.8f, h * 0.22f), strokeWidth = w * 0.1f)
        }
    }
}

/** One pixel vertical rule between toolbar icon groups. */
@Composable
fun VBar(modifier: Modifier = Modifier) {
    Box(modifier.width(1.dp).height(22.dp).background(PixelColors.border))
}
