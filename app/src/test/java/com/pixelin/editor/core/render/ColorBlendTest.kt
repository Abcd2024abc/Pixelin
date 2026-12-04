package com.pixelin.editor.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the channel, alpha and tolerance rules the renderer depends on. */
class ColorBlendTest {

    @Test
    fun lerpEndpointsAreExact() {
        val a = 0xFF102030.toInt()
        val b = 0xFF405060.toInt()
        assertEquals(a, ColorBlend.lerp(a, b, 0f))
        assertEquals(b, ColorBlend.lerp(a, b, 1f))
        assertEquals(a, ColorBlend.lerp(a, b, -3f))
        assertEquals(b, ColorBlend.lerp(a, b, 9f))
    }

    @Test
    fun lerpMidpointKeepsChannelsInOrder() {
        val mid = ColorBlend.lerp(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f)
        val r = (mid shr 16) and 0xFF
        val g = (mid shr 8) and 0xFF
        val b = mid and 0xFF
        assertTrue(r in 127..128)
        assertEquals(r, g)
        assertEquals(g, b)
        assertEquals(255, ColorBlend.alpha(mid))
    }

    @Test
    fun sourceOverOpaqueReplaces() {
        val dst = 0xFF112233.toInt()
        val src = 0xFFAABBCC.toInt()
        assertEquals(src, ColorBlend.sourceOver(dst, src))
    }

    @Test
    fun sourceOverTransparentKeepsDestination() {
        val dst = 0xFF112233.toInt()
        assertEquals(dst, ColorBlend.sourceOver(dst, 0x00FFFFFF))
        assertEquals(dst, ColorBlend.sourceOver(dst, 0))
    }

    // Half-alpha over opaque black lands mid-range, so only a range is asserted.
    @Test
    fun sourceOverHalfAlphaBlends() {
        val dst = 0xFF000000.toInt()
        val src = 0x80FFFFFF.toInt()
        val out = ColorBlend.sourceOver(dst, src)
        assertEquals(255, ColorBlend.alpha(out))
        val r = (out shr 16) and 0xFF
        assertTrue("r=$r", r in 120..135)
    }

    // Alpha is clamped to a byte and never leaks into the rgb bytes.
    @Test
    fun withAlphaAndRgbOnlyTouchTheirChannels() {
        val c = 0xFF112233.toInt()
        assertEquals(0x80112233.toInt(), ColorBlend.withAlpha(c, 0x80))
        assertEquals(0xFF44AA55.toInt(), ColorBlend.withRgb(c, 0x44, 0xAA, 0x55))
        assertEquals(0xFF, ColorBlend.alpha(c))
        assertEquals(0x11, (c shr 16) and 0xFF)
        assertEquals(0xFF112233.toInt(), ColorBlend.withAlpha(c, 999))
    }

    @Test
    fun hsvRoundTripForPrimaries() {
        assertArrayEquals(floatArrayOf(0f, 1f, 1f), ColorBlend.rgbToHsv(0xFFFF0000.toInt()))
        assertArrayEquals(floatArrayOf(120f, 1f, 1f), ColorBlend.rgbToHsv(0xFF00FF00.toInt()))
        assertArrayEquals(floatArrayOf(240f, 1f, 1f), ColorBlend.rgbToHsv(0xFF0000FF.toInt()))

        assertEquals(0xFFFF0000.toInt(), ColorBlend.hsvToRgb(0f, 1f, 1f))
        assertEquals(0xFF00FF00.toInt(), ColorBlend.hsvToRgb(120f, 1f, 1f))
        assertEquals(0xFF0000FF.toInt(), ColorBlend.hsvToRgb(240f, 1f, 1f))
    }

    @Test
    fun hsvIgnoresAlpha() {
        val opaque = ColorBlend.rgbToHsv(0xFF336699.toInt())
        val translucent = ColorBlend.rgbToHsv(0x00336699)
        assertArrayEquals(opaque, translucent)
    }

    @Test
    fun grayHasNoHue() {
        val hsv = ColorBlend.rgbToHsv(0xFF808080.toInt())
        assertEquals(0f, hsv[0])
        assertEquals(0f, hsv[1])
    }

    @Test
    fun hslRoundTripOfSaturatedColor() {
        val hsl = ColorBlend.toHsl(0xFFFF0000.toInt())
        assertEquals(0f, hsl[0])
        assertEquals(1f, hsl[1])
        assertEquals(0.5f, hsl[2])
        val back = ColorBlend.hslToHsv(hsl[0], hsl[1], hsl[2])
        assertEquals(1f, back[1])
        assertEquals(1f, back[2])
    }

    @Test
    fun keptVariantsPreserveHueWhenDegenerate() {
        val kept = ColorBlend.hslFromHsvKept(200f, 0f, 0f, prevHue = 42f, prevSat = 0.7f)
        assertEquals(42f, kept[0])
        assertEquals(0.7f, kept[1])
        val hsv = ColorBlend.hsvFromHslKept(42f, 0f, 0f, prevSat = 0.7f)
        assertEquals(42f, hsv[0])
        assertEquals(0.7f, hsv[1])
    }

    @Test
    fun hueShiftDoesNotChangeOtherChannelsUnexpectedly() {
        val before = 0xFF3C8CD2.toInt()
        val hsv = ColorBlend.rgbToHsv(before)
        val after = ColorBlend.hsvToRgb(hsv[0] + 360f, hsv[1], hsv[2])
        assertChannelClose(before, after, 1)
    }

    private fun assertChannelClose(expected: Int, actual: Int, tolerance: Int) {
        for (shift in intArrayOf(0, 8, 16)) {
            val e = (expected shr shift) and 0xFF
            val a = (actual shr shift) and 0xFF
            assertTrue("通道 $shift: $e vs $a", kotlin.math.abs(e - a) <= tolerance)
        }
    }

    private fun assertArrayEquals(expected: FloatArray, actual: FloatArray) {
        assertEquals("长度", expected.size, actual.size)
        for (i in expected.indices) {
            assertEquals("第 $i 项", expected[i], actual[i], 0.01f)
        }
    }

    @Test
    fun alphaAndRgbDoNotInterfere() {
        val a = ColorBlend.withRgb(0x80112233.toInt(), 1, 2, 3)
        assertEquals(0x80, ColorBlend.alpha(a))
        assertNotEquals(0, a)
    }

    @Test
    fun matchesUsesPerChannelMaxDifference() {
        val base = 0xFF808080.toInt()

        assertTrue(ColorBlend.matches(base, 0xFF808080.toInt(), 0))
        assertFalse(ColorBlend.matches(base, 0xFF818080.toInt(), 0))
        assertFalse(ColorBlend.matches(base, 0xFE808080.toInt(), 0))

        assertTrue(ColorBlend.matches(base, 0xFF848484.toInt(), 4))
        assertFalse(ColorBlend.matches(base, 0xFF858585.toInt(), 4))
        assertFalse(ColorBlend.matches(base, 0x40808080, 4))

        assertTrue(ColorBlend.matches(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 999))
    }

    @Test
    fun hexRgbIsAlwaysSixUpperDigits() {
        assertEquals("#000000", ColorBlend.hexRgb(0xFF000000.toInt()))
        assertEquals("#00FF7F", ColorBlend.hexRgb(0xFF00FF7F.toInt()))
        assertEquals("#112233", ColorBlend.hexRgb(0x80112233.toInt()))
    }
}
