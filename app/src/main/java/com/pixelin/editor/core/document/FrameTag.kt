package com.pixelin.editor.core.document

/** Named animation tag covering an inclusive frame range. */
class FrameTag(
    var name: String,
    var from: Int,
    var to: Int,
) {
    val span: Int get() = to - from + 1

    fun covers(frame: Int): Boolean = frame in from..to
}
