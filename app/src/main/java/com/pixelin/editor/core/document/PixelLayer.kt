package com.pixelin.editor.core.document

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import com.pixelin.editor.core.IntRect

/** One cel's ARGB pixel buffer plus a lazily created bitmap mirror. */
class PixelLayer(
    val width: Int,
    val height: Int,
) {
    val pixels: IntArray = IntArray(width * height)
    val bitmap: Bitmap by lazy(LazyThreadSafetyMode.NONE) {
        createBitmap(width, height, Bitmap.Config.ARGB_8888)
    }

    private var dirtyLeft = Int.MAX_VALUE
    private var dirtyTop = Int.MAX_VALUE
    private var dirtyRight = Int.MIN_VALUE
    private var dirtyBottom = Int.MIN_VALUE
    val hasPendingUpload: Boolean
        get() = dirtyRight > dirtyLeft && dirtyBottom > dirtyTop

    /** Grows the pending upload region to include the clamped rect; empty rects are ignored. */
    fun markDirty(l: Int, t: Int, r: Int, b: Int) {
        val cl = l.coerceIn(0, width)
        val ct = t.coerceIn(0, height)
        val cr = r.coerceIn(0, width)
        val cb = b.coerceIn(0, height)
        if (cr <= cl || cb <= ct) return
        if (cl < dirtyLeft) dirtyLeft = cl
        if (ct < dirtyTop) dirtyTop = ct
        if (cr > dirtyRight) dirtyRight = cr
        if (cb > dirtyBottom) dirtyBottom = cb
    }

    fun markDirty(rect: IntRect) = markDirty(rect.left, rect.top, rect.right, rect.bottom)
    fun markPixelsChanged() = markDirty(0, 0, width, height)

    /** Copies only the pending region into the bitmap, then resets it. */
    fun syncBitmap() {
        if (!hasPendingUpload) return
        val l = dirtyLeft
        val t = dirtyTop
        val w = dirtyRight - l
        val h = dirtyBottom - t
        bitmap.setPixels(pixels, t * width + l, width, l, t, w, h)
        dirtyLeft = Int.MAX_VALUE
        dirtyTop = Int.MAX_VALUE
        dirtyRight = Int.MIN_VALUE
        dirtyBottom = Int.MIN_VALUE
    }

    fun copyPixels(): IntArray = pixels.copyOf()

    fun readRect(rect: IntRect): IntArray {
        val r = rect.clampTo(width, height)
        if (r.isEmpty) return IntArray(0)
        val out = IntArray(r.width * r.height)
        for (y in 0 until r.height) {
            System.arraycopy(pixels, (r.top + y) * width + r.left, out, y * r.width, r.width)
        }
        return out
    }

    fun writeRect(rect: IntRect, data: IntArray) {
        val r = rect.clampTo(width, height)
        if (r.isEmpty) return
        val rows = minOf(r.height, data.size / r.width)
        for (y in 0 until rows) {
            System.arraycopy(data, y * r.width, pixels, (r.top + y) * width + r.left, r.width)
        }
        markDirty(r)
    }

    fun restorePixels(source: IntArray) {
        val count = minOf(source.size, pixels.size)
        pixels.fill(0)
        System.arraycopy(source, 0, pixels, 0, count)
        markPixelsChanged()
    }

    fun clear(color: Int = 0) {
        pixels.fill(color)
        markPixelsChanged()
    }

    fun isEmpty(): Boolean {
        val px = pixels
        for (i in px.indices) if ((px[i] ushr 24) != 0) return false
        return true
    }
}
