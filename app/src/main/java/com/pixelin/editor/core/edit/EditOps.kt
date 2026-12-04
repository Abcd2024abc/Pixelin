package com.pixelin.editor.core.edit

import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.document.PixelLayer
import com.pixelin.editor.core.render.ColorBlend

/** Immutable copy of a rectangular pixel region. */
class PixelClip(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
)

/** Stateless pixel operations; each clamps to the layer and marks the touched rect dirty. */
object EditOps {

    /** Applies block to each pixel of the clamped rect that the mask allows. */
    private inline fun forEachPixel(
        layer: PixelLayer,
        rect: IntRect,
        mask: BooleanArray? = null,
        crossinline block: (index: Int, color: Int) -> Int,
    ) {
        val r = rect.clampTo(layer.width, layer.height)
        if (r.isEmpty) return
        for (y in r.top until r.bottom) {
            val row = y * layer.width
            for (x in r.left until r.right) {
                val i = row + x
                if (mask != null && (i >= mask.size || !mask[i])) continue
                layer.pixels[i] = block(i, layer.pixels[i])
            }
        }
        layer.markDirty(r)
    }


    fun grayscale(layer: PixelLayer, rect: IntRect, mask: BooleanArray? = null) =
        forEachPixel(layer, rect, mask) { _, c ->
            val a = ColorBlend.alpha(c)
            if (a == 0) return@forEachPixel c
            val v = ColorBlend.luma(c)
            (a shl 24) or (v shl 16) or (v shl 8) or v
        }

    fun invert(layer: PixelLayer, rect: IntRect, mask: BooleanArray? = null) =
        forEachPixel(layer, rect, mask) { _, c ->
            val a = ColorBlend.alpha(c)
            if (a == 0) return@forEachPixel c
            (a shl 24) or ((255 - ((c shr 16) and 0xFF)) shl 16) or
                ((255 - ((c shr 8) and 0xFF)) shl 8) or (255 - (c and 0xFF))
        }

    fun brightness(layer: PixelLayer, rect: IntRect, delta: Int, mask: BooleanArray? = null) =
        forEachPixel(layer, rect, mask) { _, c ->
            val a = ColorBlend.alpha(c)
            if (a == 0) return@forEachPixel c
            val r = (((c shr 16) and 0xFF) + delta).coerceIn(0, 255)
            val g = (((c shr 8) and 0xFF) + delta).coerceIn(0, 255)
            val b = ((c and 0xFF) + delta).coerceIn(0, 255)
            (a shl 24) or (r shl 16) or (g shl 8) or b
        }

    fun contrast(layer: PixelLayer, rect: IntRect, factor: Float, mask: BooleanArray? = null) =
        forEachPixel(layer, rect, mask) { _, c ->
            val a = ColorBlend.alpha(c)
            if (a == 0) return@forEachPixel c
            fun adj(v: Int): Int = (((v - 128) * factor) + 128).toInt().coerceIn(0, 255)
            (a shl 24) or (adj((c shr 16) and 0xFF) shl 16) or
                (adj((c shr 8) and 0xFF) shl 8) or adj(c and 0xFF)
        }

    fun hueShift(layer: PixelLayer, rect: IntRect, degrees: Float, mask: BooleanArray? = null) {
        forEachPixel(layer, rect, mask) { _, c ->
            val a = ColorBlend.alpha(c)
            if (a == 0) return@forEachPixel c
            val hsv = ColorBlend.rgbToHsv(c)
            val hue = (hsv[0] + degrees + 360f) % 360f
            (a shl 24) or (ColorBlend.hsvToRgb(hue, hsv[1], hsv[2]) and 0x00FFFFFF)
        }
    }

    fun saturation(layer: PixelLayer, rect: IntRect, factor: Float, mask: BooleanArray? = null) {
        forEachPixel(layer, rect, mask) { _, c ->
            val a = ColorBlend.alpha(c)
            if (a == 0) return@forEachPixel c
            val hsv = ColorBlend.rgbToHsv(c)
            val sat = (hsv[1] * factor).coerceIn(0f, 1f)
            (a shl 24) or (ColorBlend.hsvToRgb(hsv[0], sat, hsv[2]) and 0x00FFFFFF)
        }
    }

    fun posterize(layer: PixelLayer, rect: IntRect, levels: Int, mask: BooleanArray? = null) {
        val n = levels.coerceIn(2, 16)
        val step = 255f / (n - 1)
        forEachPixel(layer, rect, mask) { _, c ->
            val a = ColorBlend.alpha(c)
            if (a == 0) return@forEachPixel c
            fun q(v: Int): Int = (Math.round(v / step) * step).toInt().coerceIn(0, 255)
            (a shl 24) or (q((c shr 16) and 0xFF) shl 16) or
                (q((c shr 8) and 0xFF) shl 8) or q(c and 0xFF)
        }
    }


    /** Replaces pixels within tolerance of target; returns how many changed. */
    fun replaceColor(
        layer: PixelLayer,
        rect: IntRect,
        target: Int,
        tolerance: Int,
        replacement: Int,
        mask: BooleanArray? = null,
    ): Int {
        val r = rect.clampTo(layer.width, layer.height)
        if (r.isEmpty) return 0
        var count = 0
        for (y in r.top until r.bottom) {
            val row = y * layer.width
            for (x in r.left until r.right) {
                val i = row + x
                if (mask != null && (i >= mask.size || !mask[i])) continue
                if (!ColorBlend.matches(layer.pixels[i], target, tolerance)) continue
                layer.pixels[i] = replacement
                count++
            }
        }
        if (count > 0) layer.markDirty(r)
        return count
    }


    fun flipHorizontal(layer: PixelLayer, rect: IntRect, mask: BooleanArray? = null) {
        val r = rect.clampTo(layer.width, layer.height)
        if (r.isEmpty) return
        if (mask == null) {
            for (y in r.top until r.bottom) {
                var l = r.left
                var rr = r.right - 1
                while (l < rr) {
                    val i = y * layer.width + l
                    val j = y * layer.width + rr
                    val t = layer.pixels[i]
                    layer.pixels[i] = layer.pixels[j]
                    layer.pixels[j] = t
                    l++
                    rr--
                }
            }
            layer.markDirty(r)
            return
        }
        val src = layer.pixels.copyOf()
        for (y in r.top until r.bottom) {
            val row = y * layer.width
            for (x in r.left until r.right) {
                val i = row + x
                if (i >= mask.size || !mask[i]) continue
                val mi = row + (r.left + r.right - 1 - x)
                layer.pixels[i] = if (mi < mask.size && mask[mi]) src[mi] else 0
            }
        }
        layer.markDirty(r)
    }

    fun flipVertical(layer: PixelLayer, rect: IntRect, mask: BooleanArray? = null) {
        val r = rect.clampTo(layer.width, layer.height)
        if (r.isEmpty) return
        if (mask == null) {
            var top = r.top
            var bottom = r.bottom - 1
            while (top < bottom) {
                val rowA = top * layer.width
                val rowB = bottom * layer.width
                for (x in r.left until r.right) {
                    val t = layer.pixels[rowA + x]
                    layer.pixels[rowA + x] = layer.pixels[rowB + x]
                    layer.pixels[rowB + x] = t
                }
                top++
                bottom--
            }
            layer.markDirty(r)
            return
        }
        val src = layer.pixels.copyOf()
        for (y in r.top until r.bottom) {
            val row = y * layer.width
            val mirrorRow = (r.top + r.bottom - 1 - y) * layer.width
            for (x in r.left until r.right) {
                val i = row + x
                if (i >= mask.size || !mask[i]) continue
                val mi = mirrorRow + x
                layer.pixels[i] = if (mi < mask.size && mask[mi]) src[mi] else 0
            }
        }
        layer.markDirty(r)
    }


    fun copy(layer: PixelLayer, rect: IntRect): PixelClip {
        val r = rect.clampTo(layer.width, layer.height)
        val w = r.width.coerceAtLeast(0)
        val h = r.height.coerceAtLeast(0)
        return PixelClip(w, h, layer.readRect(r))
    }

    fun restoreOutsideSelection(
        layer: PixelLayer,
        rect: IntRect,
        selection: IntRect?,
        mask: BooleanArray?,
        snapshot: IntArray,
    ) {
        val sel = selection ?: return
        val r = rect.clampTo(layer.width, layer.height)
        if (r.isEmpty) return
        val useMask = mask != null && mask.size == layer.width * layer.height
        var any = false
        for (y in r.top until r.bottom) {
            val row = y * layer.width
            for (x in r.left until r.right) {
                val inside = if (useMask) {
                    mask[row + x]
                } else {
                    x >= sel.left && x < sel.right && y >= sel.top && y < sel.bottom
                }
                if (inside) continue
                val i = row + x
                if (i < snapshot.size && layer.pixels[i] != snapshot[i]) {
                    layer.pixels[i] = snapshot[i]
                    any = true
                }
            }
        }
        if (any) layer.markDirty(r)
    }

    fun clearRect(layer: PixelLayer, rect: IntRect, mask: BooleanArray? = null) {
        val r = rect.clampTo(layer.width, layer.height)
        if (r.isEmpty) return
        for (y in r.top until r.bottom) {
            val row = y * layer.width
            for (x in r.left until r.right) {
                val i = row + x
                if (mask != null && (i >= mask.size || !mask[i])) continue
                layer.pixels[i] = 0
            }
        }
        layer.markDirty(r)
    }

    fun paste(layer: PixelLayer, clip: PixelClip, dx: Int, dy: Int) {
        for (y in 0 until clip.height) {
            val ty = dy + y
            if (ty < 0 || ty >= layer.height) continue
            val row = ty * layer.width
            for (x in 0 until clip.width) {
                val tx = dx + x
                if (tx < 0 || tx >= layer.width) continue
                val src = clip.pixels[y * clip.width + x]
                if (ColorBlend.alpha(src) == 0) continue
                layer.pixels[row + tx] = ColorBlend.sourceOver(layer.pixels[row + tx], src)
            }
        }
        layer.markDirty(IntRect(dx, dy, dx + clip.width, dy + clip.height).clampTo(layer.width, layer.height))
    }
}
