package com.pixelin.editor.ui.compose.panel.top

import com.pixelin.editor.core.tools.ToolGroup

/** Component order encoding: comma-separated ids; parse drops unknown and duplicate entries. */
internal object TopPanelOrder {
    const val MENU = "menu"
    const val HISTORY = "history"
    const val FILES = "files"
    const val ZOOM = "zoom"
    const val SAVE = "save"
    private const val TOOL_PREFIX = "tool:"
    private val defaults = listOf(MENU) +
        ToolGroup.entries.map(::toolComponent) +
        listOf(HISTORY, FILES, ZOOM, SAVE)

    fun parse(serialized: String): List<String> {
        val known = defaults.toSet()
        val stored = serialized.split(',')
            .filter { it in known }
            .distinct()
        return stored + defaults.filterNot { it in stored }
    }

    fun encode(order: List<String>): String = order.joinToString(",")
    fun isToolComponent(component: String): Boolean = component.startsWith(TOOL_PREFIX)

    fun toolGroup(component: String): ToolGroup? {
        if (!isToolComponent(component)) return null
        return ToolGroup.entries.firstOrNull {
            toolComponent(it) == component
        }
    }

    // A visible-only reorder is merged back into the full row order.
    fun reorderVisible(
        fullOrder: List<String>,
        reorderedVisible: List<String>,
    ): List<String> {
        val visible = reorderedVisible.toSet()
        if (visible.size != reorderedVisible.size || visible.any { it !in fullOrder }) return fullOrder
        if (fullOrder.count { it in visible } != reorderedVisible.size) return fullOrder
        var index = 0
        return fullOrder.map { component ->
            if (component in visible) reorderedVisible[index++] else component
        }
    }

    private fun toolComponent(group: ToolGroup): String = "$TOOL_PREFIX${group.name}"
}
