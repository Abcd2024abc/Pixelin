package com.pixelin.editor.ui.i18n

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

val LocalAppContext = compositionLocalOf<Context?> { null }

/** Builds a context with the given BCP 47 tag applied; a blank tag returns the base context. */
fun localizedContext(base: Context, languageTag: String): Context {
    if (languageTag.isBlank()) return base
    val locale = Locale.forLanguageTag(languageTag)
    val config = Configuration(base.resources.configuration)
    config.setLocale(locale)
    config.setLayoutDirection(locale)
    return base.createConfigurationContext(config)
}

@Composable
/** Resolves a string resource through LocalAppContext, falling back to the Compose context. */
fun t(@StringRes id: Int, vararg args: Any): String {
    val ctx = LocalAppContext.current ?: LocalContext.current
    return ctx.getString(id, *args)
}
