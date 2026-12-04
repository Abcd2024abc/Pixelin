package com.pixelin.editor.ui.tooloptions

import androidx.compose.runtime.Composable
import com.pixelin.editor.core.tools.ToolId
import com.pixelin.editor.ui.vm.EditorUiState
import com.pixelin.editor.ui.vm.EditorViewModel

/** Kind of control the options sheet renders for one ToolOption. */
enum class OptionKind {
    // TOOL_PICKER = tool switch; STEPPER = bounded number; TOGGLE = bool; CHOICES = one-shot actions; SWATCHES = palette; COLOR_SAMPLE = read-only color.
    TOOL_PICKER,
    STEPPER,
    TOGGLE,
    CHOICES,
    SWATCHES,
    COLOR_SAMPLE,
}

/** One options row; min and max are inclusive bounds and only STEPPER reads them. */
data class ToolOption(
    val kind: OptionKind,
    val key: String = "",
    val label: String,
    val valueText: String = "",
    val value: Float = 0f,
    val min: Float = 1f,
    val max: Float = 64f,
    val enabled: Boolean = true,
    val choices: List<Choice> = emptyList(),
    val swatches: List<Int> = emptyList(),
    val selectedSwatch: Int = 0,
    val sampleColor: Int? = null,
)

data class Choice(val id: String, val label: String, val selected: Boolean)

/** Resolved sheet content: heading, subheading and the rows in display order. */
data class ToolOptionsSpec(
    val title: String,
    val subtitle: String,
    val options: List<ToolOption>,
)

/** Action raised by the sheet; Step and Slide both carry an option key plus a numeric value. */
sealed interface ToolOptionsAction {
    data class PickTool(val id: String) : ToolOptionsAction

    data class PickChoice(val choiceId: String) : ToolOptionsAction

    data class Step(val key: String, val value: Float) : ToolOptionsAction

    data class Slide(val key: String, val value: Float) : ToolOptionsAction

    data class Toggle(val key: String) : ToolOptionsAction

    data class PickSwatch(val color: Int) : ToolOptionsAction
}

/** Supplies the rows for a tool and applies the actions those rows emit. */
interface ToolOptionsProvider {
    @Composable
    fun specFor(tool: ToolId, state: EditorUiState): ToolOptionsSpec
    fun apply(action: ToolOptionsAction, vm: EditorViewModel)
}
