package com.pixelin.editor.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.pixelin.editor.ui.i18n.LocalAppContext

/** Resolves a theme id to its localised label, falling back to the raw id. */
@Composable
fun themeLabel(id: String): String {
    val context = LocalAppContext.current ?: LocalContext.current
    val resId = remember(id) { ThemeCatalog.labelResId(id) }
    return if (resId != 0) context.getString(resId) else id
}
