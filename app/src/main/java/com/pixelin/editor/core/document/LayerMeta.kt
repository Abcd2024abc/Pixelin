package com.pixelin.editor.core.document

/** Per-layer name, visibility and opacity; groupId 0 marks an ungrouped layer. */
class LayerMeta(
    var name: String,
    var visible: Boolean = true,
    var opacity: Float = 1f,
    var groupId: Int = 0,
)
