package com.pixelin.editor.core.render

/** Helpers for non-premultiplied ARGB integer colors. */
object ColorBlend {

    /** Blends every channel linearly; t is clamped to 0..1. */
    fun lerp(a: Int, b: Int, t: Float): Int {
        val tt = t.coerceIn(0f, 1f)
        val aa = (a ushr 24) and 0xFF
        val ba = (b ushr 24) and 0xFF
        val ar = (a shr 16) and 0xFF
        val br = (b shr 16) and 0xFF
        val ag = (a shr 8) and 0xFF
        val bg = (b shr 8) and 0xFF
        val ab = a and 0xFF
        val bb = b and 0xFF
        val oa = (aa + (ba - aa) * tt).toInt().coerceIn(0, 255)
        val or = (ar + (br - ar) * tt).toInt().coerceIn(0, 255)
        val og = (ag + (bg - ag) * tt).toInt().coerceIn(0, 255)
        val ob = (ab + (bb - ab) * tt).toInt().coerceIn(0, 255)
        return (oa shl 24) or (or shl 16) or (og shl 8) or ob
    }

    fun sourceOver(dst: Int, src: Int): Int {
        val sa = (src ushr 24) and 0xFF
        if (sa == 255) return src
        if (sa == 0) return dst
        val da = (dst ushr 24) and 0xFF
        val outA = sa + da * (255 - sa) / 255
        if (outA == 0) return 0

        val sr = (src shr 16) and 0xFF
        val sg = (src shr 8) and 0xFF
        val sb = src and 0xFF
        val dr = (dst shr 16) and 0xFF
        val dg = (dst shr 8) and 0xFF
        val db = dst and 0xFF
        val r = (sr * sa * 255 + dr * da * (255 - sa)) / (outA * 255)
        val g = (sg * sa * 255 + dg * da * (255 - sa)) / (outA * 255)
        val b = (sb * sa * 255 + db * da * (255 - sa)) / (outA * 255)

        return (outA shl 24) or (r.coerceIn(0, 255) shl 16) or
            (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    }

    fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    fun withRgb(color: Int, r: Int, g: Int, b: Int): Int =
        (color and 0xFF000000.toInt()) or
            (r.coerceIn(0, 255) shl 16) or
            (g.coerceIn(0, 255) shl 8) or
            b.coerceIn(0, 255)

    fun alpha(color: Int): Int = (color ushr 24) and 0xFF

    fun red(color: Int): Int = (color shr 16) and 0xFF

    fun green(color: Int): Int = (color shr 8) and 0xFF

    fun blue(color: Int): Int = color and 0xFF

    fun luma(color: Int): Int = (red(color) * 299 + green(color) * 587 + blue(color) * 114) / 1000

    fun sameRgb(a: Int, b: Int): Boolean = (a and 0x00FFFFFF) == (b and 0x00FFFFFF)

    fun matches(a: Int, b: Int, tolerance: Int): Boolean {
        if (tolerance <= 0) return a == b
        val t = tolerance.coerceAtMost(255)
        return kotlin.math.abs(alpha(a) - alpha(b)) <= t &&
            kotlin.math.abs(red(a) - red(b)) <= t &&
            kotlin.math.abs(green(a) - green(b)) <= t &&
            kotlin.math.abs(blue(a) - blue(b)) <= t
    }

    fun hexRgb(color: Int): String =
        "#" + (color and 0xFFFFFF).toString(16).uppercase().padStart(6, '0')


    /** Returns hue in 0..360 with saturation and value in 0..1. */
    fun rgbToHsv(color: Int): FloatArray {
        val r = ((color shr 16) and 0xFF) / 255f
        val g = ((color shr 8) and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        var h = 0f
        if (delta != 0f) {
            h = when (max) {
                r -> 60f * (((g - b) / delta) % 6f)
                g -> 60f * (((b - r) / delta) + 2f)
                else -> 60f * (((r - g) / delta) + 4f)
            }
            if (h < 0f) h += 360f
        }
        val s = if (max == 0f) 0f else delta / max
        return floatArrayOf(h, s.coerceIn(0f, 1f), max.coerceIn(0f, 1f))
    }

    fun hsvToRgb(h: Float, s: Float, v: Float, alpha: Int = 255): Int {
        val hue = ((h % 360f) + 360f) % 360f
        val chroma = v * s
        val x = chroma * (1f - kotlin.math.abs(((hue / 60f) % 2f) - 1f))
        val m = v - chroma
        val (r1, g1, b1) = when {
            hue < 60f -> Triple(chroma, x, 0f)
            hue < 120f -> Triple(x, chroma, 0f)
            hue < 180f -> Triple(0f, chroma, x)
            hue < 240f -> Triple(0f, x, chroma)
            hue < 300f -> Triple(x, 0f, chroma)
            else -> Triple(chroma, 0f, x)
        }
        fun channel(c: Float): Int =
            ((c + m) * 255f).roundToIntCompat().coerceIn(0, 255)
        return (alpha.coerceIn(0, 255) shl 24) or (channel(r1) shl 16) or (channel(g1) shl 8) or channel(b1)
    }

    fun hsvToHsl(h: Float, s: Float, v: Float): FloatArray {
        val l = v * (1f - s / 2f)
        val outS = if (l <= 0f || l >= 1f) 0f else (v - l) / minOf(l, 1f - l)
        return floatArrayOf(h, outS.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    fun toHsv(color: Int): FloatArray = rgbToHsv(color)
    fun fromHsv(h: Float, s: Float, v: Float, alpha: Int = 255): Int = hsvToRgb(h, s, v, alpha)

    fun hslToHsv(h: Float, s: Float, l: Float): FloatArray {
        val v = l + s * minOf(l, 1f - l)
        val outS = if (v <= 0f) 0f else 2f * (1f - l / v)
        return floatArrayOf(h, outS.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
    }


    fun toHsl(color: Int): FloatArray {
        val hsv = rgbToHsv(color)
        return hsvToHsl(hsv[0], hsv[1], hsv[2])
    }


    fun hslFromHsvKept(h: Float, s: Float, v: Float, prevHue: Float, prevSat: Float): FloatArray {
        val converted = hsvToHsl(h, s, v)
        return floatArrayOf(
            if (s == 0f) prevHue else converted[0],
            if (s == 0f || v == 0f) prevSat else converted[1],
            converted[2],
        )
    }

    fun hsvFromHslKept(h: Float, s: Float, l: Float, prevSat: Float): FloatArray {
        val converted = hslToHsv(h, s, l)
        return floatArrayOf(
            h,
            if (l <= 0f) prevSat else converted[1],
            converted[2],
        )
    }
}

private fun Float.roundToIntCompat(): Int = kotlin.math.floor(this + 0.5f).toInt()
