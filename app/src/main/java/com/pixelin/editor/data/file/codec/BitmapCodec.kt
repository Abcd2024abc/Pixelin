package com.pixelin.editor.data.file.codec

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.pixelin.editor.core.document.PixelDocument
import java.io.InputStream
import java.io.OutputStream

/** Raster import and PNG export through the platform decoders; imported pixels stay plain ARGB ints. */
object BitmapCodec : DocumentOpener, DocumentExporter {
    override val implemented: Boolean = true
    override val id: String = "png"
    override val extensions: List<String> = listOf(".png", ".jpg", ".jpeg", ".webp")
    override val extension: String = ".png"

    override fun open(input: InputStream): ImportedDocument? {
        val bmp = BitmapFactory.decodeStream(input) ?: return null
        val w = bmp.width
        val h = bmp.height
        if (w !in 1..MAX_DOCUMENT_DIMENSION || h !in 1..MAX_DOCUMENT_DIMENSION) {
            bmp.recycle()
            throw ImageTooLargeException(w, h)
        }
        try {
            val pixels = IntArray(w * h)
            bmp.getPixels(pixels, 0, w, 0, 0, w, h)
            return ImportedDocument(width = w, height = h, name = "", pixels = pixels)
        } finally {
            bmp.recycle()
        }
    }

    override fun export(document: PixelDocument, frame: Int, out: OutputStream): Boolean = runCatching {
        document.exportBitmap(frame).compress(Bitmap.CompressFormat.PNG, 100, out)
    }.isSuccess

    object PngExporter : DocumentExporter {
        override val id: String = "png"
        override val extension: String = ".png"
        override fun export(document: PixelDocument, frame: Int, out: OutputStream): Boolean =
            BitmapCodec.export(document, frame, out)
    }
}

object GifExporter : DocumentExporter {
    override val implemented: Boolean = false
    override val id: String = "gif"
    override val extension: String = ".gif"
    override fun export(document: PixelDocument, frame: Int, out: OutputStream): Boolean = false
}

object SpriteSheetCodec : DocumentExporter {
    override val implemented: Boolean = false
    override val id: String = "spritesheet"
    override val extension: String = ".png"
    override fun export(document: PixelDocument, frame: Int, out: OutputStream): Boolean = false
}

object AsepriteCodec : DocumentOpener, DocumentExporter {
    override val implemented: Boolean = false
    override val id: String = "aseprite"
    override val extensions: List<String> = listOf(".aseprite", ".ase")
    override val extension: String = ".aseprite"
    override fun open(input: InputStream): ImportedDocument? = null
    override fun export(document: PixelDocument, frame: Int, out: OutputStream): Boolean = false
}

/** Startup registration of every codec; unimplemented ones stay listed so the UI can show them as unavailable. */
object Codecs {
    fun install() {
        CodecRegistry.registerOpener(PixelinCodec)
        CodecRegistry.registerOpener(BitmapCodec)
        CodecRegistry.registerOpener(AsepriteCodec)
        CodecRegistry.registerExporter(PixelinCodec)
        CodecRegistry.registerExporter(BitmapCodec.PngExporter)
        CodecRegistry.registerExporter(GifExporter)
        CodecRegistry.registerExporter(SpriteSheetCodec)
        CodecRegistry.registerExporter(AsepriteCodec)
    }
}
