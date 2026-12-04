package com.pixelin.editor.data.file

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.pixelin.editor.core.document.PixelDocument
import com.pixelin.editor.data.file.codec.ImageTooLargeException
import com.pixelin.editor.data.file.codec.MAX_DOCUMENT_DIMENSION
import java.io.InputStream

data class LoadedImage(
    val pixels: IntArray,
    val width: Int,
    val height: Int,
    val name: String,
)

/** PNG in and out through SAF content URIs; nothing is written to app storage. */
class ImageFileService(private val context: Context) {

    fun exportPngTo(document: PixelDocument, frame: Int, uri: Uri): Boolean = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            document.exportBitmap(frame).compress(Bitmap.CompressFormat.PNG, 100, out)
            true
        } ?: false
    }.getOrDefault(false)

    fun load(uri: Uri): LoadedImage? =
        decode { context.contentResolver.openInputStream(uri) }?.let { toLoaded(it, uri.lastPathSegment ?: "import.png") }

    /** Two passes over the stream: bounds first to reject oversize images, then the pixels. */
    private fun decode(open: () -> InputStream?): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return null
        if (w > MAX_DOCUMENT_DIMENSION || h > MAX_DOCUMENT_DIMENSION) throw ImageTooLargeException(w, h)
        return open()?.use { BitmapFactory.decodeStream(it) }
    }

    private fun toLoaded(bmp: Bitmap, name: String): LoadedImage {
        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        bmp.recycle()
        return LoadedImage(pixels, w, h, name)
    }
}
