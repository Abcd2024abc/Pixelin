package com.pixelin.editor.ui.compose.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelin.editor.R
import com.pixelin.editor.core.tools.ToolGroup

/** Tinted drawable at a caller-chosen size; resource and tint stay with the caller. */
@Composable
fun PixelIcon(
    @DrawableRes icon: Int,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    Image(
        painter = painterResource(icon),
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier.size(size),
    )
}

enum class ActionIcon(@param:DrawableRes val icon: Int) {
    MENU(R.drawable.ic_action_menu),
    UNDO(R.drawable.ic_action_undo),
    REDO(R.drawable.ic_action_redo),
    ZOOM_IN(R.drawable.ic_action_zoom_in),
    ZOOM_OUT(R.drawable.ic_action_zoom_out),
    FIT(R.drawable.ic_action_fit),
    EXPORT(R.drawable.ic_action_export),
}

val ToolGroup.iconRes: Int
    get() = when (this) {
        ToolGroup.BRUSH -> R.drawable.ic_tool_brush
        ToolGroup.ERASER -> R.drawable.ic_tool_eraser
        ToolGroup.FILL -> R.drawable.ic_tool_fill
        ToolGroup.PICK -> R.drawable.ic_tool_pick
        ToolGroup.MOVE -> R.drawable.ic_tool_move
        ToolGroup.SELECT -> R.drawable.ic_tool_select
        ToolGroup.TEXT -> R.drawable.ic_tool_text
        ToolGroup.ISO -> R.drawable.ic_tool_iso
        ToolGroup.LINE -> R.drawable.ic_tool_line
        ToolGroup.SHAPE -> R.drawable.ic_tool_shape
    }

/** Top-bar action glyph at the 22.dp bar metric. */
@Composable
fun ActionGlyph(kind: ActionIcon, tint: Color, modifier: Modifier = Modifier) {
    PixelIcon(kind.icon, tint, modifier, size = 22.dp)
}

/** Tool glyph drawn one step smaller so tool rows stay compact. */
@Composable
fun ToolGroupGlyph(group: ToolGroup, tint: Color, modifier: Modifier = Modifier) {
    PixelIcon(group.iconRes, tint, modifier, size = 20.dp)
}
