package com.pixelin.editor.ui.i18n

import androidx.compose.runtime.Composable
import com.pixelin.editor.R
import com.pixelin.editor.core.tools.ToolGroup
import com.pixelin.editor.core.tools.ToolId

@Composable
/** Localized display name for each tool. */
fun ToolId.title(): String = t(
    when (this) {
        ToolId.PEN -> R.string.tool_pen
        ToolId.RAINBOW -> R.string.tool_rainbow
        ToolId.SPRAY -> R.string.tool_spray
        ToolId.STAMP -> R.string.tool_stamp
        ToolId.TOGGLE -> R.string.tool_toggle
        ToolId.ERASER -> R.string.tool_eraser2
        ToolId.FILL -> R.string.tool_fill2
        ToolId.GRADIENT -> R.string.tool_gradient
        ToolId.PICK -> R.string.tool_pick2
        ToolId.MARQUEE -> R.string.tool_marquee2
        ToolId.MAGIC_WAND -> R.string.tool_magic
        ToolId.SELECT_COLOR -> R.string.tool_select_color
        ToolId.SELECT_BRUSH -> R.string.tool_select_brush
        ToolId.MOVE -> R.string.tool_move
        ToolId.TEXT -> R.string.tool_text2
        ToolId.ISO_LINE -> R.string.tool_iso_line
        ToolId.ISO_VERTICAL -> R.string.tool_iso_vertical
        ToolId.ISO_HORIZONTAL -> R.string.tool_iso_horizontal
        ToolId.ISO_PLANE -> R.string.tool_iso_plane
        ToolId.ISO_CUBE -> R.string.tool_iso_cube
        ToolId.LINE -> R.string.tool_line2
        ToolId.ARC -> R.string.tool_arc
        ToolId.CURVE -> R.string.tool_curve
        ToolId.RECT -> R.string.tool_rect2
        ToolId.ELLIPSE -> R.string.tool_ellipse2
        ToolId.CIRCLE -> R.string.tool_circle
        ToolId.POLYGON -> R.string.tool_polygon
    },
)

@Composable
/** Localized display name for each tool group. */
fun ToolGroup.title(): String = t(
    when (this) {
        ToolGroup.BRUSH -> R.string.group_brush
        ToolGroup.ERASER -> R.string.group_eraser
        ToolGroup.FILL -> R.string.group_fill
        ToolGroup.PICK -> R.string.group_pick
        ToolGroup.SELECT -> R.string.group_select
        ToolGroup.MOVE -> R.string.group_move
        ToolGroup.TEXT -> R.string.group_text
        ToolGroup.ISO -> R.string.group_iso
        ToolGroup.LINE -> R.string.group_line
        ToolGroup.SHAPE -> R.string.group_shape
    },
)

@Composable
fun ToolId.hint(): String = t(
    when (group) {
        ToolGroup.BRUSH -> R.string.hint_brush
        ToolGroup.ERASER -> R.string.hint_eraser
        ToolGroup.FILL -> R.string.hint_fill
        ToolGroup.PICK -> R.string.hint_pick
        ToolGroup.SELECT -> R.string.hint_marquee
        ToolGroup.MOVE -> R.string.hint_move
        ToolGroup.TEXT -> R.string.hint_text
        ToolGroup.ISO -> R.string.hint_iso
        ToolGroup.LINE -> R.string.hint_line
        ToolGroup.SHAPE -> R.string.hint_rect
    },
)
