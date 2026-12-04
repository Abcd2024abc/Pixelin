package com.pixelin.editor.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** Colour roles every theme supplies; read from LocalUiColors during composition. */
interface UiColors {
    val background: Color
    val surface: Color
    val surfaceVariant: Color
    val onSurface: Color
    val onSurfaceDim: Color
    val border: Color
    val accent: Color
    val danger: Color
}

val LocalUiColors = staticCompositionLocalOf<UiColors> { ThemeCatalog.fallback }

/** Resolves the theme for themeId and publishes it to LocalUiColors and to the global AppPalette. */
@Composable
fun ProvideUiTheme(themeId: String, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = ThemeCatalog.theme(context, themeId)
    AppPalette.current = colors
    CompositionLocalProvider(
        LocalUiColors provides colors,
        content = content,
    )
}
