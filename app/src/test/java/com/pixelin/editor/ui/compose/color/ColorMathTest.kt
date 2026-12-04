package com.pixelin.editor.ui.compose.color

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins palette index resolution: alpha-blind matching with a sticky current index. */
class ColorMathTest {

    private val red = 0xFFFF0000.toInt()
    private val green = 0xFF00FF00.toInt()
    private val blue = 0xFF0000FF.toInt()

    @Test
    fun emptyPaletteHasNoIndex() {
        assertEquals(-1, resolvePaletteIndex(emptyList(), red, 0))
        assertEquals(-1, paletteIndexOf(emptyList(), red))
    }

    @Test
    fun exactMatchFindsIndex() {
        assertEquals(1, paletteIndexOf(listOf(red, green, blue), green))
    }

    // Alpha is ignored so a translucent color still highlights its swatch.
    @Test
    fun alphaIsIgnored() {
        val translucent = 0x80FF0000.toInt()
        assertEquals(0, paletteIndexOf(listOf(red, green), translucent))
    }

    @Test
    fun unknownColorIsMinusOne() {
        assertEquals(-1, paletteIndexOf(listOf(red, green), blue))
    }

    @Test
    fun currentIndexIsKeptWhenStillMatching() {
        val palette = listOf(red, green, red)
        assertEquals(2, resolvePaletteIndex(palette, red, 2))
    }

    @Test
    fun currentIndexIsReleasedWhenColorChanged() {
        val palette = listOf(red, green, blue)
        assertEquals(1, resolvePaletteIndex(palette, green, 0))
    }

    @Test
    fun outOfRangeCurrentFallsBackToFirstMatch() {
        val palette = listOf(red, green)
        assertEquals(1, resolvePaletteIndex(palette, green, 99))
    }

    @Test
    fun duplicateColorsPreferCurrentOnlyWhenMatching() {
        val palette = listOf(blue, blue, red)
        assertEquals(0, resolvePaletteIndex(palette, blue, 0))
    }
}
