package com.pixelin.editor.ui.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.pixelin.editor.R
import com.pixelin.editor.core.render.ColorBlend
import com.pixelin.editor.ui.compose.color.ChannelSlider
import com.pixelin.editor.ui.compose.common.DialogScaffold
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.compose.common.PixelTextField
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType

/** Edits the current colour across RGB/HSV/HSL/gray; each change is pushed out through the callbacks as it happens. */
@Composable
fun ColorPanelSettingsDialog(
    color: Int,
    hue: Float,
    sat: Float,
    brightness: Float,
    hslHue: Float,
    hslSat: Float,
    hslLight: Float,
    onColorChange: (Int) -> Unit,
    onColorAlphaChange: (Int) -> Unit,
    onColorHsvChange: (Float, Float, Float) -> Unit,
    onColorHslChange: (Float, Float, Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by remember { mutableStateOf(ChannelMode.RGB) }
    var alphaEnabled by remember { mutableStateOf(ColorBlend.alpha(color) < 255) }
    // Turning alpha off forces 255 but remembers the old value, so toggling back restores it.
    var retainedAlpha by remember { mutableIntStateOf(ColorBlend.alpha(color).takeIf { it < 255 } ?: 255) }
    var hex by remember { mutableStateOf("#%08X".format(color)) }
    var hexFocused by remember { mutableStateOf(false) }

    fun emitArgb(next: Int) {
        val argb = ColorBlend.withAlpha(next, if (alphaEnabled) ColorBlend.alpha(next) else 255)
        onColorChange(argb)
    }

    LaunchedEffect(color, hexFocused) {
        if (!hexFocused) hex = "#%08X".format(color)
    }

    DialogScaffold(maxWidth = 560.dp, onDismiss = onDismiss) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ChannelMode.entries.forEach { item ->
                PixelButton(
                    label = item.label,
                    selected = mode == item,
                    accent = LocalAccent.current,
                    minWidth = 48.dp,
                    onClick = { mode = item },
                )
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .height(36.dp)
                    .width(112.dp)
                    .background(PixelColors.surfaceAlt, RoundedCornerShape(8.dp))
                    .border(1.dp, PixelColors.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                PixelTextField(
                    value = hex,
                    onValueChange = { raw ->
                        hex = raw
                        val body = raw.trim().removePrefix("#")
                        val parsed = body.toLongOrNull(16)?.toInt()
                        if (parsed != null && (body.length == 6 || body.length == 8)) {
                            val argb = if (body.length == 6) parsed or 0xFF000000.toInt() else parsed
                            if (body.length == 8 && !alphaEnabled) {
                                alphaEnabled = true
                                retainedAlpha = ColorBlend.alpha(argb)
                            }
                            onColorChange(argb)
                        }
                    },
                    modifier = Modifier.onFocusChanged { hexFocused = it.isFocused },
                    textStyle = PixelType.numeric,
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(LocalAccent.current),
                )
            }

            Box(
                Modifier
                    .size(44.dp)
                    .background(Color(color), RoundedCornerShape(8.dp))
                    .border(1.dp, PixelColors.onSurface, RoundedCornerShape(8.dp)),
            )

            PixelButton(
                label = "Alpha",
                selected = alphaEnabled,
                accent = LocalAccent.current,
                minWidth = 64.dp,
                onClick = {
                    alphaEnabled = !alphaEnabled
                    if (alphaEnabled) {
                        onColorAlphaChange(retainedAlpha)
                    } else {
                        retainedAlpha = ColorBlend.alpha(color)
                        onColorAlphaChange(255)
                    }
                },
            )
        }

        when (mode) {
            ChannelMode.RGB -> {
                val red = ColorBlend.red(color)
                val green = ColorBlend.green(color)
                val blue = ColorBlend.blue(color)
                ChannelSlider("R", red, 255, ChannelColors.R) { value ->
                    emitArgb(ColorBlend.withRgb(color, value, green, blue))
                }
                ChannelSlider("G", green, 255, ChannelColors.G) { value ->
                    emitArgb(ColorBlend.withRgb(color, red, value, blue))
                }
                ChannelSlider("B", blue, 255, ChannelColors.B) { value ->
                    emitArgb(ColorBlend.withRgb(color, red, green, value))
                }
            }

            ChannelMode.HSV -> {
                ChannelSlider("H", hue.toInt(), 360, LocalAccent.current) { value ->
                    onColorHsvChange(value.toFloat(), sat, brightness)
                }
                ChannelSlider("S", (sat * 100f).toInt(), 100, ChannelColors.S) { value ->
                    onColorHsvChange(hue, value / 100f, brightness)
                }
                ChannelSlider("V", (brightness * 100f).toInt(), 100, PixelColors.onSurface) { value ->
                    onColorHsvChange(hue, sat, value / 100f)
                }
            }

            ChannelMode.HSL -> {
                ChannelSlider("H", hslHue.toInt(), 360, LocalAccent.current) { value ->
                    onColorHslChange(value.toFloat(), hslSat, hslLight)
                }
                ChannelSlider("S", (hslSat * 100f).toInt(), 100, ChannelColors.S) { value ->
                    onColorHslChange(hslHue, value / 100f, hslLight)
                }
                ChannelSlider("L", (hslLight * 100f).toInt(), 100, PixelColors.onSurface) { value ->
                    onColorHslChange(hslHue, hslSat, value / 100f)
                }
            }

            ChannelMode.GRAY -> {
                val gray = ColorBlend.luma(color)
                ChannelSlider("Gray", gray, 255, PixelColors.onSurface) { value ->
                    emitArgb(ColorBlend.withRgb(color, value, value, value))
                }
            }
        }

        if (alphaEnabled) {
            ChannelSlider("A", ColorBlend.alpha(color), 255, PixelColors.onSurface) { value ->
                retainedAlpha = value
                onColorAlphaChange(value)
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            PixelButton(t(R.string.settings_close), onClick = onDismiss)
        }
    }
}

private enum class ChannelMode(val label: String) {
    RGB("RGB"),
    HSV("HSV"),
    HSL("HSL"),
    GRAY("Gray"),
}

private object ChannelColors {
    val R = Color(0xFFE05A5A)
    val G = Color(0xFF58B96B)
    val B = Color(0xFF4A86D9)
    val S = Color(0xFF66B6CC)
}
