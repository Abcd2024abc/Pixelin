package com.pixelin.editor.ui.compose.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelin.editor.ui.theme.PixelColors

/** Dimmed backdrop that centers a scrollable card and keeps it above the keyboard; content owns its own state. */
@Composable
fun DialogScaffold(
    maxWidth: Dp = 460.dp,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val imePx = WindowInsets.ime.getBottom(density)
    val screenPx = LocalWindowInfo.current.containerSize.height
    val imeHeight = with(density) { imePx.toDp() }
    val maxCardHeight = with(density) {
        (screenPx - imePx - 64.dp.toPx())
            .coerceAtLeast(160.dp.toPx())
            .toDp()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xCC000000))
            .clickable(onClick = onDismiss)
            .padding(bottom = imeHeight),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(horizontal = 12.dp)
                .widthIn(max = maxWidth)
                .heightIn(max = maxCardHeight)
                .background(PixelColors.surface, RoundedCornerShape(14.dp))
                .border(1.dp, PixelColors.border, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .verticalScroll(rememberScrollState())
                // Required so a tap inside the card does not reach the dismissing backdrop.
                .consumeTaps()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}
