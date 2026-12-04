package com.pixelin.editor.data

import com.pixelin.editor.core.document.PixelDocument

/** Builds in-memory documents only; persistence is handled by the file layer. */
class DocumentRepository {

    fun newDocument(
        width: Int = 64,
        height: Int = 64,
        background: Int = 0x00000000,
    ): PixelDocument = PixelDocument(width, height).also {
        if (background != 0) it.activeCel().clear(background)
    }
}
