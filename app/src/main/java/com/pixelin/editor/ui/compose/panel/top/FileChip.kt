package com.pixelin.editor.ui.compose.panel.top

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.pixelin.editor.data.file.DisplayName
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType
import com.pixelin.editor.ui.dialog.FileListPanel

/** File chip that reports its bottom edge position for anchored popups. */
@Composable
fun FileChip(
    fileName: DisplayName,
    unsaved: Boolean = false,
    onPositioned: (Int, Int) -> Unit = { _, _ -> },
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .onGloballyPositioned { coords ->
                val pos = coords.localToRoot(androidx.compose.ui.geometry.Offset.Zero)
                onPositioned(pos.x.toInt(), (pos.y + coords.size.height).toInt() + 4)
            }
            .height(34.dp)
            .widthIn(min = 120.dp)
            .background(PixelColors.surface, RoundedCornerShape(6.dp))
            .border(1.dp, PixelColors.onSurface.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            if (unsaved) "${fileName.value} •  ▾" else "${fileName.value}  ▾",
            style = PixelType.label,
            maxLines = 1,
        )
    }
}
