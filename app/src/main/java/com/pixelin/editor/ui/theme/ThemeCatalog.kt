package com.pixelin.editor.ui.theme

import android.content.Context
import android.util.Xml
import androidx.compose.ui.graphics.Color
import com.pixelin.editor.R
import org.xmlpull.v1.XmlPullParser

/** One theme record parsed from res/raw/themes.xml; ARGB ints for the canvas plus Compose colours for the UI. */
class ThemePalette(
    val id: String,
    val isDark: Boolean,
    val canvasBackdrop: Int,
    val checkerColor1: Int,
    val checkerColor2: Int,
    val solidBackground: Int,
    override val background: Color,
    override val surface: Color,
    override val surfaceVariant: Color,
    override val onSurface: Color,
    override val onSurfaceDim: Color,
    override val border: Color,
    override val accent: Color,
    override val danger: Color,
) : UiColors

/** Parses res/raw/themes.xml once and caches the list, falling back to the built-in dark theme. */
object ThemeCatalog {

    val fallback: ThemePalette = ThemePalette(
        id = "dark",
        isDark = true,
        canvasBackdrop = 0xFF0E1015.toInt(),
        checkerColor1 = 0xFF2A2E38.toInt(),
        checkerColor2 = 0xFF23262E.toInt(),
        solidBackground = 0xFF1B1F27.toInt(),
        background = Color(0xFF14161A),
        surface = Color(0xFF1D2127),
        surfaceVariant = Color(0xFF262B33),
        onSurface = Color(0xFFE6E9EF),
        onSurfaceDim = Color(0xFF9AA1AC),
        border = Color(0xFF333A44),
        accent = Color(0xFF66E0C8),
        danger = Color(0xFFE06C75),
    )

    @Volatile
    private var cached: List<ThemePalette>? = null

    fun themes(context: Context): List<ThemePalette> {
        cached?.let { return it }
        val loaded = runCatching { parse(context.applicationContext) }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(fallback)
        cached = loaded
        return loaded
    }

    fun theme(context: Context, id: String): ThemePalette =
        themes(context).firstOrNull { it.id == id } ?: themes(context).first()

    private fun parse(context: Context): List<ThemePalette> {
        val result = ArrayList<ThemePalette>()
        val parser = Xml.newPullParser()
        context.resources.openRawResource(R.raw.themes).use { stream ->
            parser.setInput(stream, null)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "theme") {
                    val id = parser.getAttributeValue(null, "id").orEmpty()
                    if (id.isNotEmpty()) result += readTheme(context, parser, id)
                }
                event = parser.next()
            }
        }
        return result
    }

    private fun readTheme(context: Context, parser: XmlPullParser, id: String): ThemePalette =
        ThemePalette(
            id = id,
            isDark = parser.getAttributeValue(null, "dark").toBoolean(),
            canvasBackdrop = argb(parser.getAttributeValue(null, "canvasBackdrop"), fallback.canvasBackdrop),
            checkerColor1 = argb(parser.getAttributeValue(null, "checker1"), fallback.checkerColor1),
            checkerColor2 = argb(parser.getAttributeValue(null, "checker2"), fallback.checkerColor2),
            solidBackground = argb(parser.getAttributeValue(null, "solid"), fallback.solidBackground),
            background = Color(argb(parser.getAttributeValue(null, "background"), 0xFF14161A.toInt())),
            surface = Color(argb(parser.getAttributeValue(null, "surface"), 0xFF1D2127.toInt())),
            surfaceVariant = Color(argb(parser.getAttributeValue(null, "surfaceVariant"), 0xFF262B33.toInt())),
            onSurface = Color(argb(parser.getAttributeValue(null, "onSurface"), 0xFFE6E9EF.toInt())),
            onSurfaceDim = Color(argb(parser.getAttributeValue(null, "onSurfaceDim"), 0xFF9AA1AC.toInt())),
            border = Color(argb(parser.getAttributeValue(null, "border"), 0xFF333A44.toInt())),
            accent = Color(argb(parser.getAttributeValue(null, "accent"), 0xFF66E0C8.toInt())),
            danger = Color(argb(parser.getAttributeValue(null, "danger"), 0xFFE06C75.toInt())),
        )

    fun labelResId(id: String): Int = when (id) {
        "dark" -> R.string.theme_dark
        "light" -> R.string.theme_light
        "midnight" -> R.string.theme_midnight
        "paper" -> R.string.theme_paper
        "sepia" -> R.string.theme_sepia
        else -> 0
    }

    private fun argb(text: String?, fallback: Int): Int {
        val hex = text?.trim()?.removePrefix("#") ?: return fallback
        val parsed = hex.toLongOrNull(16) ?: return fallback
        return when (hex.length) {
            6 -> (0xFF000000L or parsed).toInt()
            8 -> parsed.toInt()
            else -> fallback
        }
    }
}
