package com.pixelin.editor.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Global theme holder so non-composable code can read colours; written by ProvideUiTheme. */
object AppPalette {
    @Volatile
    var current: UiColors = ThemeCatalog.fallback
}

object PixelColors {
    val background: Color get() = AppPalette.current.background
    val surface: Color get() = AppPalette.current.surface
    val surfaceAlt: Color get() = AppPalette.current.surfaceVariant
    val surfaceHigh: Color get() = AppPalette.current.surfaceVariant
    val border: Color get() = AppPalette.current.border
    val accent: Color get() = AppPalette.current.accent
    val danger: Color get() = AppPalette.current.danger
    val onSurface: Color get() = AppPalette.current.onSurface
    val onSurfaceDim: Color get() = AppPalette.current.onSurfaceDim
}

/** Monospace type scale for the pixel look; the colour is taken from the active theme on each read. */
object PixelType {
    private val titleBase = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        letterSpacing = 1.sp,
    )
    private val labelBase = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        fontFamily = FontFamily.Monospace,
    )
    private val captionBase = TextStyle(
        fontSize = 10.sp,
        fontFamily = FontFamily.Monospace,
    )
    private val numericBase = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
    )

    val title: TextStyle get() = titleBase.copy(color = PixelColors.onSurface)
    val label: TextStyle get() = labelBase.copy(color = PixelColors.onSurface)
    val caption: TextStyle get() = captionBase.copy(color = PixelColors.onSurfaceDim)
    val numeric: TextStyle get() = numericBase.copy(color = PixelColors.accent)
}

