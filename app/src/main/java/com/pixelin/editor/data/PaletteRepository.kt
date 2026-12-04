package com.pixelin.editor.data

import android.content.Context
import android.graphics.Color
import androidx.core.content.edit

data class Palette(
    val name: String,
    val colors: List<Int>,
)

/** Presets from assets/palettes plus user palettes and per-palette edits, stored in one SharedPreferences file. */
class PaletteRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("pixel-palette", Context.MODE_PRIVATE)

    fun palettes(): List<Palette> {
        cache?.let { return it }
        diskCache()?.let {
            cache = it
            return it
        }
        val hidden = hiddenPresets()
        val presets = mutableListOf<Palette>()
        runCatching {
            context.assets.list("palettes")?.sorted()?.forEach { fileName ->
                val name = fileName.substringBeforeLast('.')
                if (name in hidden) return@forEach
                val colors = context.assets.open("palettes/$fileName").use { readJascPal(it.readBytes()) }
                if (colors.isNotEmpty()) presets += Palette(name, colors)
            }
        }
        if (presets.isEmpty() && hidden.isEmpty()) presets += builtIn()
        val users = userPaletteNames()
            .sorted()
            .map { Palette(it, readOrderedColors(it).orEmpty()) }
        val result = presets + users
        cache = result
        saveDiskCache(result)
        return result
    }


    /** One cached line per palette, "name|argb,argb"; any unparsable line voids the whole cache. */
    private fun diskCache(): List<Palette>? {
        val raw = prefs.getString(CACHE_KEY, null) ?: return null
        return runCatching {
            raw.split('\n')
                .filter { it.isNotEmpty() }
                .map { line ->
                    val bar = line.indexOf('|')
                    if (bar <= 0) return@map null
                    val name = line.substring(0, bar)
                    val stored = line.substring(bar + 1)
                    val colors = if (stored.isEmpty()) emptyList() else stored.split(',').map { it.toInt() }
                    Palette(name, colors)
                }
                .filterNotNull()
                .takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun saveDiskCache(list: List<Palette>) {
        runCatching {
            val sb = StringBuilder()
            list.forEach { p -> sb.append(p.name).append('|').append(p.colors.joinToString(",")).append('\n') }
            prefs.edit { putString(CACHE_KEY, sb.toString()) }
        }
    }

    private fun invalidateCache() {
        cache = null
        prefs.edit { remove(CACHE_KEY) }
    }


    fun defaultPalette(): Palette = palettes().firstOrNull { it.name.equals("DB16", true) }
        ?: palettes().firstOrNull()
        ?: Palette("PICO-8", emptyList())

    fun defaultColorsFor(presetName: String): List<Int> {
        if (presetName in userPaletteNames()) return emptyList()
        return palettes().firstOrNull { it.name == presetName && it.name !in userPaletteNames() }
            ?.colors.orEmpty()
    }

    fun colorsFor(presetName: String): List<Int> {
        readOrderedColors(presetName)?.let { return it }
        val base = palettes().firstOrNull { it.name == presetName }?.colors ?: emptyList()
        return base + customColors(presetName)
    }

    private fun readOrderedColors(presetName: String): List<Int>? =
        prefs.getString(orderedKey(presetName), null)
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull() }

    fun customColors(presetName: String): List<Int> {
        val raw = prefs.getString(key(presetName), null) ?: return emptyList()
        return raw.split(',')
            .mapNotNull { it.trim().toIntOrNull() }
    }

    fun savePalette(presetName: String, colors: List<Int>) {
        prefs.edit { putString(orderedKey(presetName), colors.joinToString(",")) }
        invalidateCache()
    }

    fun createUserPalette(name: String): Boolean {
        val normalized = name.trim()
        if (normalized.isEmpty() || palettes().any { it.name.equals(normalized, ignoreCase = true) }) return false
        val names = userPaletteNames().toMutableSet()
        names += normalized
        prefs.edit {
            putStringSet(USER_PALETTE_NAMES_KEY, names)
            putString(orderedKey(normalized), "")
        }
        invalidateCache()
        return true
    }

    fun userPalettes(): Set<String> = userPaletteNames()
    fun isUserPalette(name: String): Boolean = name in userPaletteNames()
    fun hiddenPresets(): Set<String> = prefs.getStringSet(HIDDEN_PRESET_NAMES_KEY, emptySet())?.toSet().orEmpty()

    fun hidePreset(name: String): Boolean {
        if (name in userPaletteNames()) return false
        if (palettes().none { it.name == name }) return false
        val hidden = hiddenPresets().toMutableSet()
        hidden += name
        prefs.edit { putStringSet(HIDDEN_PRESET_NAMES_KEY, hidden) }
        invalidateCache()
        return true
    }

    fun restoreHiddenPresets(): Boolean {
        if (hiddenPresets().isEmpty()) return false
        prefs.edit { remove(HIDDEN_PRESET_NAMES_KEY) }
        invalidateCache()
        return true
    }

    fun deleteUserPalette(name: String): Boolean {
        val names = userPaletteNames().toMutableSet()
        if (!names.remove(name)) return false
        prefs.edit {
            putStringSet(USER_PALETTE_NAMES_KEY, names)
            remove(orderedKey(name))
            remove(key(name))
        }
        invalidateCache()
        return true
    }

    fun importPalette(name: String, text: String): Boolean {
        val colors = parsePaletteText(text)
        if (colors.isEmpty()) return false
        if (!createUserPalette(name)) return false
        savePalette(name.trim(), colors)
        return true
    }

    /** Accepts JASC-PAL, GIMP palette and plain hex lists; lines it cannot read are skipped, not rejected. */
    fun parsePaletteText(text: String): List<Int> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.startsWith("JASC-PAL", ignoreCase = true)) {
            return readJascPal(trimmed.toByteArray(Charsets.ISO_8859_1))
        }
        val colors = mutableListOf<Int>()
        trimmed.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith("#")) {
                parseColorToken(line)?.let { colors += it }
                return@forEach
            }
            if (line.startsWith(";") || line.startsWith("//")) return@forEach
            if (line.startsWith("GIMP Palette", true) ||
                line.startsWith("Name:", true) ||
                line.startsWith("Columns:", true) ||
                line.startsWith("Channels:", true)
            ) {
                return@forEach
            }
            if (line.contains(',')) {
                line.split(',').forEach { part -> parseColorToken(part)?.let { colors += it } }
                return@forEach
            }
            val tokens = line.split(Regex("[\\s\\t]+")).filter { it.isNotEmpty() }
            val rgb = if (tokens.size >= 3 && tokens[0].toIntOrNull() != null &&
                tokens[1].toIntOrNull() != null && tokens[2].toIntOrNull() != null
            ) {
                Color.rgb(
                    tokens[0].toInt().coerceIn(0, 255),
                    tokens[1].toInt().coerceIn(0, 255),
                    tokens[2].toInt().coerceIn(0, 255),
                )
            } else {
                null
            }
            if (rgb != null) colors += rgb else parseColorToken(tokens.firstOrNull().orEmpty())?.let { colors += it }
        }
        return colors
    }

    private fun parseColorToken(token: String): Int? {
        var value = token.trim()
        if (value.startsWith("0x", true)) value = value.substring(2)
        value = value.removePrefix("#")
        if (value.length != 6 && value.length != 8) return null
        val parsed = value.toLongOrNull(16)?.toInt() ?: return null
        return if (value.length == 6) 0xFF000000.toInt() or parsed else parsed
    }

    fun restoreDefaultPalette(presetName: String): Boolean {
        if (isUserPalette(presetName)) return false
        prefs.edit {
            remove(orderedKey(presetName))
            remove(key(presetName))
        }
        invalidateCache()
        return true
    }

    private fun userPaletteNames(): Set<String> =
        prefs.getStringSet(USER_PALETTE_NAMES_KEY, emptySet())?.toSet().orEmpty()

    private fun key(preset: String) = "custom_$preset"
    private fun orderedKey(preset: String) = "ordered_$preset"

    private fun readJascPal(bytes: ByteArray): List<Int> {
        val text = String(bytes, Charsets.ISO_8859_1)
        if (!text.startsWith("JASC-PAL", ignoreCase = true)) {
            return text.lineSequence()
                .map { it.trim() }
                .filter { it.matches(Regex("^[0-9A-Fa-f]{6}$")) }
                .map { 0xFF000000.toInt() or Integer.parseInt(it, 16) }
                .toList()
        }
        val lines = text.lines()
        val count = lines.getOrNull(2)?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: return emptyList()
        val colors = mutableListOf<Int>()
        lines.drop(3).take(count).forEach { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size >= 3) {
                val r = parts[0].toIntOrNull()?.coerceIn(0, 255) ?: return@forEach
                val g = parts[1].toIntOrNull()?.coerceIn(0, 255) ?: return@forEach
                val b = parts[2].toIntOrNull()?.coerceIn(0, 255) ?: return@forEach
                colors += Color.rgb(r, g, b)
            }
        }
        return colors
    }

    private fun builtIn(): List<Palette> = listOf(
        Palette(
            "PICO-8",
            listOf(
                0xFF000000.toInt(), 0xFF1D2B53.toInt(), 0xFF7E2553.toInt(), 0xFF008751.toInt(),
                0xFFAB5236.toInt(), 0xFF5F574F.toInt(), 0xFFC2C3C7.toInt(), 0xFFFFF1E8.toInt(),
                0xFFFF004D.toInt(), 0xFFFFA300.toInt(), 0xFFFFEC27.toInt(), 0xFF00E436.toInt(),
                0xFF29ADFF.toInt(), 0xFF83769C.toInt(), 0xFFFF77A8.toInt(), 0xFFFFCCAA.toInt(),
            ),
        ),
    )

    private companion object {
        const val USER_PALETTE_NAMES_KEY = "user_palette_names"
        const val HIDDEN_PRESET_NAMES_KEY = "hidden_preset_names"
        const val CACHE_KEY = "palettes_cache_v1"

        @Volatile
        var cache: List<Palette>? = null
    }
}



