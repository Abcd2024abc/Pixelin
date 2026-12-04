package com.pixelin.editor.core.document

/** Layer group; layers reference it by groupId, where 0 means ungrouped. */
class LayerGroup(
    val id: Int,
    var name: String,
    var visible: Boolean = true,
    var opacity: Float = 1f,
    var collapsed: Boolean = false,
)
