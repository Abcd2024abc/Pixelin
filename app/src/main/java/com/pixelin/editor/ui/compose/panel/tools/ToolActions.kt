package com.pixelin.editor.ui.compose.panel.tools

import com.pixelin.editor.core.tools.ToolGroup
import com.pixelin.editor.core.tools.ToolId
import com.pixelin.editor.ui.tooloptions.DefaultToolOptionsProvider
import com.pixelin.editor.ui.tooloptions.ToolOptionsAction
import com.pixelin.editor.ui.tooloptions.ToolOptionsProvider
import com.pixelin.editor.ui.vm.EditorViewModel

/** Tool selection and option actions; applyOptions routes UI actions back into the view model. */
data class ToolActions(
    val provider: ToolOptionsProvider,
    val toolForGroup: (ToolGroup) -> ToolId,
    val selectTool: (ToolId) -> Unit,
    val applyOptions: (ToolOptionsAction) -> Unit,
) {
    companion object {
        fun from(vm: EditorViewModel): ToolActions {
            val provider = DefaultToolOptionsProvider()
            return ToolActions(
                provider = provider,
                toolForGroup = vm::toolForGroup,
                selectTool = vm::selectTool,
                applyOptions = { action -> provider.apply(action, vm) },
            )
        }
    }
}
