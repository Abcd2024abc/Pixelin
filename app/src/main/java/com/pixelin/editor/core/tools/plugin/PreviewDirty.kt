package com.pixelin.editor.core.tools.plugin

import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.document.PixelLayer

/** Restores the previously previewed area so redraws do not accumulate. */
internal class PreviewDirty {

    private var last: IntRect = IntRect.EMPTY

    /** Copies snapshot pixels back over the last previewed rect. */
    fun restore(cel: PixelLayer, snapshot: IntArray?) {
        if (snapshot == null || snapshot.size != cel.pixels.size) return
        if (last.isEmpty) return
        val w = cel.width
        for (y in last.top until last.bottom) {
            val src = y * w + last.left
            System.arraycopy(snapshot, src, cel.pixels, src, last.width)
        }
    }

    /** Records the drawn rect and returns the union that must be repainted. */
    fun commit(drawn: IntRect): IntRect {
        val union = last.union(drawn)
        last = drawn
        return union
    }

    fun reset() {
        last = IntRect.EMPTY
    }
}
