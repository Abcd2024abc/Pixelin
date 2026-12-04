package com.pixelin.editor.data.file.codec

import com.pixelin.editor.core.document.FrameTag
import com.pixelin.editor.core.document.LayerGroup
import com.pixelin.editor.core.document.PixelDocument
import java.io.InputStream
import java.io.OutputStream

const val MAX_DOCUMENT_DIMENSION: Int = 4096

class ImageTooLargeException(val width: Int, val height: Int) :
    Exception("image too large ${width}x$height")

interface DocumentOpener {
    val id: String
    val extensions: List<String>
    val implemented: Boolean get() = true

    fun open(input: InputStream): ImportedDocument?
}

interface DocumentExporter {
    val id: String
    val extension: String
    val implemented: Boolean get() = true

    fun export(document: PixelDocument, frame: Int, out: OutputStream): Boolean
}

/** Single transport shape every opener fills; the per-frame fields stay empty for flat raster formats. */
data class ImportedDocument(
    val width: Int,
    val height: Int,
    val name: String,
    val pixels: IntArray? = null,
    val frames: List<List<IntArray>> = emptyList(),
    val frameDurations: List<Int> = emptyList(),
    val layerNames: List<String> = emptyList(),
    val layerVisible: List<Boolean> = emptyList(),
    val layerOpacity: List<Float> = emptyList(),
    val layerGroupIds: List<Int> = emptyList(),
    val groups: List<LayerGroup> = emptyList(),
    val tags: List<FrameTag> = emptyList(),
) {
    val layerCount: Int
        get() = maxOf(layerNames.size, layerVisible.size, maxOf(frames.firstOrNull()?.size ?: 0, 1))

    fun visibleAt(index: Int): Boolean = layerVisible.getOrNull(index) ?: true

    fun opacityAt(index: Int): Float = layerOpacity.getOrNull(index) ?: 1f

    fun groupIdAt(index: Int): Int = layerGroupIds.getOrNull(index) ?: 0
}

/** Process-wide codec table keyed by id; registering the same id again replaces the earlier entry. */
object CodecRegistry {

    private val openers = ArrayList<DocumentOpener>()
    private val exporters = ArrayList<DocumentExporter>()

    fun registerOpener(opener: DocumentOpener) {
        openers.removeAll { it.id == opener.id }
        openers += opener
    }

    fun registerExporter(exporter: DocumentExporter) {
        exporters.removeAll { it.id == exporter.id }
        exporters += exporter
    }

    fun openers(): List<DocumentOpener> = openers.toList()
    fun exporters(): List<DocumentExporter> = exporters.toList()

    fun openerFor(fileName: String): DocumentOpener? {
        val lower = fileName.lowercase()
        return openers.firstOrNull { opener -> opener.extensions.any { lower.endsWith(it) } }
    }

    fun openerForId(id: String): DocumentOpener? = openers.firstOrNull { it.id == id }

    fun displayName(opener: DocumentOpener): String {
        val shown = opener.extensions.take(2).joinToString("/") +
            if (opener.extensions.size > 2) "…" else ""
        return "${opener.id.replaceFirstChar { it.uppercase() }} ($shown)" +
            if (opener.implemented) "" else "  未实现"
    }

    fun displayName(exporter: DocumentExporter): String =
        "${exporter.id.replaceFirstChar { it.uppercase() }} (${exporter.extension})" +
            if (exporter.implemented) "" else "  未实现"

}
