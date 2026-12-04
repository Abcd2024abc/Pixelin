package com.pixelin.editor.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf

/** Accent colour of the active theme; static, so a theme switch recomposes every reader. */
val LocalAccent = staticCompositionLocalOf { PixelColors.accent }
