package com.pixelin.editor.ui.compose.panel.top

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.pixelin.editor.data.file.DisplayName

/** File chip plus the anchor it reports, so the file list opens under the chip. */
@Composable
fun EditorFileBar(
    fileName: DisplayName,
    unsaved: Boolean,
    onOpenFiles: (Int, Int) -> Unit,
) {
    var anchorX by remember { mutableIntStateOf(0) }
    var anchorY by remember { mutableIntStateOf(0) }

    FileChip(
        fileName = fileName,
        unsaved = unsaved,
        onPositioned = { x, y ->
            anchorX = x
            anchorY = y
        },
        onClick = { onOpenFiles(anchorX, anchorY) },
    )
}
