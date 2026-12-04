package com.pixelin.editor.ui.tooloptions

import androidx.compose.runtime.Composable
import com.pixelin.editor.R
import com.pixelin.editor.core.render.ColorBlend
import com.pixelin.editor.core.tools.ToolGroup
import com.pixelin.editor.core.tools.ToolId
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.i18n.title
import com.pixelin.editor.ui.vm.EditorUiState
import com.pixelin.editor.ui.vm.EditorViewModel

/** Default option sets per tool group, and the mapping of their actions onto the view model. */
class DefaultToolOptionsProvider : ToolOptionsProvider {

    /** Builds the rows for a tool; a tool picker appears only for groups holding more than one tool. */
    @Composable
    override fun specFor(tool: ToolId, state: EditorUiState): ToolOptionsSpec {
        val group = tool.group
        val options = ArrayList<ToolOption>()

        if (ToolId.entries.count { it.group == group } > 1) {
            options += ToolOption(
                kind = OptionKind.TOOL_PICKER,
                label = t(R.string.tool_picker_label),
                choices = ToolId.entries.filter { it.group == group }.map {
                    Choice(it.name, it.title(), it == tool)
                },
            )
        }

        val sizeStepper = ToolOption(
            kind = OptionKind.STEPPER,
            key = KEY_SIZE,
            label = t(R.string.brush_size),
            valueText = "${state.brushSize}px",
            value = state.brushSize.toFloat(),
            min = 1f,
            max = 64f,
        )
        val fillToggle = ToolOption(
            kind = OptionKind.TOGGLE,
            key = KEY_FILL,
            label = t(R.string.tb_shape_mode),
            valueText = if (state.shapeFilled) t(R.string.bar_fill) else t(R.string.bar_stroke),
            value = if (state.shapeFilled) 1f else 0f,
        )
        val shapeToggle = ToolOption(
            kind = OptionKind.TOGGLE,
            key = KEY_ROUND,
            label = t(R.string.brush_shape),
            valueText = if (state.roundBrush) t(R.string.brush_round) else t(R.string.brush_square),
            value = if (state.roundBrush) 1f else 0f,
        )
        val perfectToggle = ToolOption(
            kind = OptionKind.TOGGLE,
            key = KEY_PERFECT,
            label = t(R.string.settings_perfect_pixel),
            valueText = if (state.settings.perfectPixel) "ON" else "OFF",
            value = if (state.settings.perfectPixel) 1f else 0f,
        )
        val swatches = ToolOption(
            kind = OptionKind.SWATCHES,
            key = KEY_COLORS,
            label = t(R.string.color_palette),
            swatches = state.palette.take(12),
            selectedSwatch = state.color,
        )

        when (group) {
            ToolGroup.BRUSH -> options += listOf(sizeStepper, shapeToggle, perfectToggle, swatches)
            ToolGroup.ERASER -> options += listOf(sizeStepper, shapeToggle, perfectToggle)
            ToolGroup.FILL -> options += listOf(fillToggle, swatches)
            ToolGroup.PICK, ToolGroup.MOVE -> Unit
            // SELECT rows differ per tool: brush shape and size, wand tolerance, or target color plus tolerance.
            ToolGroup.SELECT -> {
                if (tool == ToolId.SELECT_BRUSH) {
                    options += listOf(
                        sizeStepper,
                        shapeToggle,
                        ToolOption(
                            kind = OptionKind.TOGGLE,
                            key = KEY_SUBTRACT,
                            label = t(R.string.select_brush_mode),
                            valueText = if (state.selectBrushSubtract) {
                                t(R.string.select_brush_subtract)
                            } else {
                                t(R.string.select_brush_add)
                            },
                            value = if (state.selectBrushSubtract) 1f else 0f,
                        ),
                    )
                }
                if (tool == ToolId.MAGIC_WAND) {
                    options += ToolOption(
                        kind = OptionKind.STEPPER,
                        key = KEY_TOLERANCE,
                        label = t(R.string.select_tolerance),
                        valueText = "${state.settings.selectTolerance}",
                        value = state.settings.selectTolerance.toFloat(),
                        min = 0f,
                        max = 255f,
                    )
                }
                if (tool == ToolId.SELECT_COLOR) {
                    options += ToolOption(
                        kind = OptionKind.COLOR_SAMPLE,
                        key = KEY_TARGET_COLOR,
                        label = t(R.string.select_target_color),
                        valueText = state.selectTargetColor?.let { ColorBlend.hexRgb(it) } ?: "—",
                        sampleColor = state.selectTargetColor,
                    )
                    options += ToolOption(
                        kind = OptionKind.STEPPER,
                        key = KEY_TOLERANCE,
                        label = t(R.string.select_color_tolerance),
                        valueText = "${state.settings.selectTolerance}",
                        value = state.settings.selectTolerance.toFloat(),
                        min = 0f,
                        max = 255f,
                    )
                }
                val replaceChoice = Choice(ID_REPLACE_COLOR, t(R.string.select_replace_color), false)
                val selectionChoices = buildList {
                    if (tool == ToolId.SELECT_COLOR) add(replaceChoice)
                    add(Choice(ID_SELECT_ALL, t(R.string.menu_select_all), false))
                    add(Choice(ID_DESELECT, t(R.string.menu_deselect), false))
                    add(Choice(ID_INVERT, t(R.string.menu_invert_selection), false))
                    add(Choice(ID_COPY, t(R.string.menu_copy), false))
                    add(Choice(ID_CUT, t(R.string.menu_cut), false))
                    add(Choice(ID_PASTE, t(R.string.menu_paste), false))
                }
                options += ToolOption(
                    kind = OptionKind.CHOICES,
                    label = t(R.string.menu_selection),
                    choices = selectionChoices,
                )
            }
            ToolGroup.TEXT -> options += listOf(sizeStepper, swatches)
            ToolGroup.LINE -> {
                options += ToolOption(
                    kind = OptionKind.CHOICES,
                    key = KEY_LINE_SNAP,
                    label = t(R.string.line_snap),
                    choices = listOf(
                        Choice(SNAP_FREE, t(R.string.snap_free), state.lineSnap == SNAP_FREE),
                        Choice(SNAP_INTEGER_TAN, t(R.string.snap_integer_tan), state.lineSnap == SNAP_INTEGER_TAN),
                        Choice(SNAP_15, t(R.string.snap_15), state.lineSnap == SNAP_15),
                    ),
                )
                options += listOf(sizeStepper, swatches)
            }
            ToolGroup.ISO -> options += listOf(sizeStepper, swatches)
            ToolGroup.SHAPE -> options += listOf(fillToggle, sizeStepper, swatches)
        }

        return ToolOptionsSpec(
            title = tool.title(),
            subtitle = group.title(),
            options = options,
        )
    }

    /** Applies one sheet action to the view model; Step and Slide share the numeric path. */
    override fun apply(action: ToolOptionsAction, vm: EditorViewModel) {
        val group = vm.state.value.tool.group
        when (action) {
            is ToolOptionsAction.PickTool ->
                ToolId.entries.firstOrNull { it.name == action.id }?.let(vm::selectTool)

            is ToolOptionsAction.PickChoice -> when (action.choiceId) {
                SNAP_FREE, SNAP_INTEGER_TAN, SNAP_15 -> vm.setLineSnap(action.choiceId)
                ID_SELECT_ALL -> vm.selectAll()
                ID_DESELECT -> vm.deselect()
                ID_INVERT -> vm.invertSelection()

                ID_COPY -> vm.copySelection()
                ID_CUT -> vm.cutSelection()
                ID_PASTE -> vm.pasteClipboard()

                ID_REPLACE_COLOR -> vm.replaceSelectColor()
            }

            is ToolOptionsAction.Step -> applyNumeric(action.key, action.value, vm)
            is ToolOptionsAction.Slide -> applyNumeric(action.key, action.value, vm)

            is ToolOptionsAction.Toggle -> when (action.key) {
                KEY_FILL -> vm.setShapeFilled(!vm.state.value.shapeFilled)
                KEY_PERFECT -> vm.setPerfectPixel(!vm.state.value.settings.perfectPixel)
                KEY_ROUND -> vm.setRoundBrush(!vm.state.value.roundBrush)
                KEY_SUBTRACT -> vm.setSelectBrushSubtract(!vm.state.value.selectBrushSubtract)
            }

            is ToolOptionsAction.PickSwatch -> vm.selectColor(action.color)
        }
    }

    /** Routes numeric edits by option key; KEY_SIZE means text size only for the TEXT group. */
    private fun applyNumeric(key: String, value: Float, vm: EditorViewModel) {
        when (key) {
            KEY_TOLERANCE -> vm.setSelectTolerance(value.toInt())
            KEY_SIZE -> {
                val group = vm.state.value.tool.group
                if (group == ToolGroup.TEXT) vm.setTextSize(value) else vm.setBrushSize(value.toInt())
            }
        }
    }

    private companion object {
        const val KEY_SIZE = "size"
        const val KEY_FILL = "fill"
        const val KEY_PERFECT = "perfect"
        const val KEY_ROUND = "round"
        const val KEY_SUBTRACT = "subtract"
        const val KEY_COLORS = "colors"
        const val KEY_LINE_SNAP = "line_snap"
        const val KEY_TOLERANCE = "tolerance"
        const val KEY_TARGET_COLOR = "target_color"
        const val SNAP_FREE = "FREE"
        const val SNAP_INTEGER_TAN = "INTEGER_TAN"
        const val SNAP_15 = "SNAP_15"
        const val ID_SELECT_ALL = "select_all"
        const val ID_INVERT = "invert_selection"
        const val ID_DESELECT = "deselect"
        const val ID_COPY = "copy"
        const val ID_CUT = "cut"
        const val ID_PASTE = "paste"
        const val ID_REPLACE_COLOR = "replace_color"
    }
}
