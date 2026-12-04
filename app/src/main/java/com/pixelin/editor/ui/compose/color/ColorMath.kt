package com.pixelin.editor.ui.compose.color


private fun sameRgb(a: Int, b: Int): Boolean = (a and 0x00FFFFFF) == (b and 0x00FFFFFF)

/** Palette index for a color: keeps the current slot on equal RGB, else exact ARGB, else RGB-only match, else -1. */
internal fun resolvePaletteIndex(colors: List<Int>, color: Int, current: Int): Int {
    if (colors.isEmpty()) return -1
    if (current in colors.indices && sameRgb(colors[current], color)) return current
    val exact = colors.indexOf(color)
    if (exact >= 0) return exact
    return colors.indexOfFirst { sameRgb(it, color) }
}

/** Selection-free lookup for callers with no current slot to preserve. */
internal fun paletteIndexOf(colors: List<Int>, color: Int): Int = resolvePaletteIndex(colors, color, -1)
