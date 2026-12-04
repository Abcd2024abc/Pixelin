package com.pixelin.editor.core.edit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.document.PixelLayer

/** Renders monospace text into a cel by thresholding an offscreen bitmap. */
object TextRenderer {

    private const val ALPHA_THRESHOLD = 96
    private const val MIN_TEXT_SIZE_PX = 4f

    /** Draws text at x/y and returns the touched rect, or null when no pixel passed the threshold. */
    fun draw(cel: PixelLayer, text: String, x: Int, y: Int, color: Int, sizePx: Float): IntRect? {
        if (text.isBlank() || sizePx < MIN_TEXT_SIZE_PX) return null
        val bmp = createBitmap(cel.width, cel.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint().apply {
            this.color = 0xFFFFFFFF.toInt()
            textSize = sizePx
            typeface = Typeface.MONOSPACE
            isAntiAlias = false
            isSubpixelText = false
        }
        canvas.drawText(text, x.toFloat(), (y + sizePx).coerceAtMost(cel.height.toFloat()), paint)
        val pixels = IntArray(cel.width * cel.height)
        bmp.getPixels(pixels, 0, cel.width, 0, 0, cel.width, cel.height)

        var l = Int.MAX_VALUE
        var t = Int.MAX_VALUE
        var r = Int.MIN_VALUE
        var b = Int.MIN_VALUE
        for (i in pixels.indices) {
            if ((pixels[i] ushr 24) <= ALPHA_THRESHOLD) continue
            cel.pixels[i] = color
            val px = i % cel.width
            val py = i / cel.width
            if (px < l) l = px
            if (px > r) r = px
            if (py < t) t = py
            if (py > b) b = py
        }
        bmp.recycle()
        if (r < l || b < t) return null
        val dirty = IntRect(l, t, r + 1, b + 1)
        cel.markDirty(dirty)
        return dirty
    }
}
