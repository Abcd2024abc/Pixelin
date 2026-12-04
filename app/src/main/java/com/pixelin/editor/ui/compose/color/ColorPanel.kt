package com.pixelin.editor.ui.compose.color

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.pixelin.editor.ui.compose.common.AnchorPopupPosition
import com.pixelin.editor.R
import com.pixelin.editor.core.render.ColorBlend
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType
import com.pixelin.editor.ui.compose.common.HintBox
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.dialog.NewPaletteDialog

private val HUE_COLORS = listOf(
    Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00),
    Color(0xFF00FFFF), Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000),
)

/** Keeps the hue strip readable when saturation or brightness reaches zero. */
private const val HUE_STRIP_MIN_SAT = 0.05f

/** Picker region: SV area or hue wheel, hue/brightness strip, alpha strip and palette strip; color state is owned by the caller. */
@Composable
fun ColorPanel(
    color: Int,
    secondary: Int,
    hue: Float,
    sat: Float,
    brightness: Float,
    presetName: String,
    presets: List<String>,
    userPalettes: Set<String>,
    palette: List<Int>,
    canUndoPalette: Boolean,
    onColorChange: (Int) -> Unit,
    onColorAlphaChange: (Int) -> Unit,
    onColorHsvChange: (Float, Float, Float) -> Unit,
    onSecondaryChange: (Int) -> Unit,
    onSwap: () -> Unit,
    onSelectPreset: (String) -> Unit,
    onCreatePalette: (String) -> Boolean,
    onRequestDeletePalette: (String) -> Unit,
    onAddCurrentColor: () -> Unit,
    onDeleteColors: (Int, Int) -> Unit,
    onRestoreDefaultPalette: () -> Unit,
    onUndoPalette: () -> Unit,
    onInsertColors: (Int, Int, Int) -> Unit,
    onMoveColor: (Int, Int) -> Unit,
    onGradient: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    onOpenColorSettings: (() -> Unit)? = null,
    showAlphaSlider: Boolean = false,
    onToggleAlphaSlider: () -> Unit = {},
    pickerMode: String = "SV",
    onTogglePickerMode: () -> Unit = {},
) {
    val wheelMode = pickerMode == "WHEEL"
    var alpha by remember { mutableIntStateOf(ColorBlend.alpha(color)) }
    // Mirrors the panel color so an external change refreshes alpha without echoing back.
    var lastPanelColor by remember { mutableIntStateOf(color) }
    val hueState = rememberUpdatedState(hue)
    val satState = rememberUpdatedState(sat)
    val valState = rememberUpdatedState(brightness)
    val colorState = rememberUpdatedState(color)

    LaunchedEffect(color) {
        if (color != lastPanelColor) {
            lastPanelColor = color
            alpha = ColorBlend.alpha(color)
        }
    }

    fun emitColor(nextColor: Int) {
        lastPanelColor = nextColor
        alpha = ColorBlend.alpha(nextColor)
        onColorChange(nextColor)
    }

    fun emit(s: Float, v: Float) {
        onColorHsvChange(hueState.value, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
    }

    var rangeStart by remember { mutableIntStateOf(-1) }
    var rangeEnd by remember { mutableIntStateOf(-1) }
    // Palette lookup keeps the current slot when duplicate RGB entries exist.
    var selectedPaletteIndex by remember(presetName) {
        mutableIntStateOf(resolvePaletteIndex(palette, color, -1))
    }
    var createPaletteOpen by remember { mutableStateOf(false) }
    var newPaletteName by remember { mutableStateOf("") }
    var paletteNameError by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(palette, color, presetName) {
        selectedPaletteIndex = resolvePaletteIndex(palette, color, selectedPaletteIndex)
    }
    LaunchedEffect(palette, presetName) {
        if (rangeStart !in palette.indices ||
            rangeEnd !in palette.indices ||
            rangeEnd <= rangeStart
        ) {
            rangeStart = -1
            rangeEnd = -1
        }
    }

    val hueColor = Color(ColorBlend.fromHsv(hue, 1f, 1f, 255))

    Column(
        modifier
            .fillMaxWidth()
            .background(PixelColors.surface)
            .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .size(28.dp)
                    .background(Color(color), RoundedCornerShape(6.dp))
                    .border(1.dp, PixelColors.onSurface, RoundedCornerShape(6.dp)),
            )
            Box(
                Modifier
                    .size(22.dp)
                    .background(Color(secondary), RoundedCornerShape(6.dp))
                    .border(1.dp, PixelColors.border, RoundedCornerShape(6.dp))
                    .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(); onSwap() } },
            )
            BasicText("#%06X".format(color and 0xFFFFFF), style = PixelType.caption)
            Box(Modifier.weight(1f))
            BasicText("#%06X".format(secondary and 0xFFFFFF), style = PixelType.caption)
            if (onOpenColorSettings != null) {
                HintBox(t(R.string.color_alpha_hint)) {
                    PixelButton(
                        "A",
                        minWidth = 30.dp,
                        selected = showAlphaSlider,
                        onClick = onToggleAlphaSlider,
                    )
                }
                HintBox(if (wheelMode) t(R.string.color_picker_sv) else t(R.string.color_picker_wheel)) {
                    PixelButton(
                        if (wheelMode) "◱" else "◑",
                        minWidth = 30.dp,
                        selected = wheelMode,
                        onClick = onTogglePickerMode,
                    )
                }
                HintBox(t(R.string.color_title)) {
                    PixelButton("⚙", minWidth = 30.dp, onClick = onOpenColorSettings)
                }
            }
        }

        if (wheelMode) {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            fun emitWheel(position: Offset) {
                                val radius = (minOf(size.width, size.height) / 2f - 2.dp.toPx())
                                    .coerceAtLeast(1f)
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val dx = position.x - cx
                                val dy = position.y - cy
                                val dist = kotlin.math.hypot(dx, dy)
                                var angle = Math.toDegrees(kotlin.math.atan2(dy, dx).toDouble()).toFloat()
                                if (angle < 0f) angle += 360f
                                val s = (dist / radius).coerceIn(0f, 1f)
                                onColorHsvChange(angle, s, valState.value)
                            }
                            emitWheel(down.position)
                            down.consume()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull() ?: break
                                if (!change.pressed) break
                                change.consume()
                                emitWheel(change.position)
                            }
                        }
                    },
            ) {
                val radius = (minOf(size.width, size.height) / 2f - 2.dp.toPx()).coerceAtLeast(1f)
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(brush = Brush.sweepGradient(HUE_COLORS), radius = radius, center = center)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White, Color.White.copy(alpha = 0f)),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
                if (brightness < 1f) {
                    drawCircle(
                        color = Color.Black.copy(alpha = 1f - brightness),
                        radius = radius,
                        center = center,
                    )
                }
                drawCircle(PixelColors.border, radius = radius, center = center, style = Stroke(1.dp.toPx()))
                val rad = Math.toRadians(hue.toDouble())
                val px = center.x + radius * sat * kotlin.math.cos(rad).toFloat()
                val py = center.y + radius * sat * kotlin.math.sin(rad).toFloat()
                drawCircle(Color.White, radius = 8.dp.toPx(), center = Offset(px, py), style = Stroke(2.dp.toPx()))
                drawCircle(
                    Color.Black.copy(alpha = 0.6f),
                    radius = 9.5.dp.toPx(),
                    center = Offset(px, py),
                    style = Stroke(1.dp.toPx()),
                )
            }
        } else {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            fun emitPosition(position: Offset) {
                                val x = position.x.coerceIn(0f, w)
                                val y = position.y.coerceIn(0f, h)
                                emit(x / w, 1f - y / h)
                            }
                            emitPosition(down.position)
                            down.consume()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull() ?: break
                                if (!change.pressed) break
                                change.consume()
                                emitPosition(change.position)
                            }
                        }
                    },
            ) {
                drawRect(Brush.horizontalGradient(listOf(Color.White, hueColor)))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                val cx = sat * size.width
                val cy = (1f - brightness) * size.height
                drawCircle(Color.White, radius = 8.dp.toPx(), center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
                drawCircle(
                    Color.Black.copy(alpha = 0.6f),
                    radius = 9.5.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(1.dp.toPx()),
                )
            }
        }

        Canvas(
            Modifier
                .fillMaxWidth()
                .height(20.dp)
                .pointerInput(wheelMode) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val w = size.width.toFloat()
                        fun emitAt(x: Float) {
                            val ratio = (x / w).coerceIn(0f, 1f)
                            if (wheelMode) {
                                onColorHsvChange(
                                    hueState.value,
                                    satState.value,
                                    ratio.coerceIn(0f, 1f),
                                )
                            } else {
                                onColorHsvChange(
                                    ratio * 360f,
                                    satState.value.coerceAtLeast(HUE_STRIP_MIN_SAT),
                                    valState.value.coerceAtLeast(HUE_STRIP_MIN_SAT),
                                )
                            }
                        }
                        emitAt(down.position.x.coerceIn(0f, w))
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (!change.pressed) break
                            change.consume()
                            emitAt(change.position.x.coerceIn(0f, w))
                        }
                    }
                },
        ) {
            if (wheelMode) {
                val full = Color(ColorBlend.fromHsv(hue, sat.coerceAtLeast(HUE_STRIP_MIN_SAT), 1f, 255))
                drawRect(Brush.horizontalGradient(listOf(Color.Black, full)), size = Size(size.width, size.height))
                val mx = brightness * size.width
                drawRect(Color.White, Offset(mx - 2.dp.toPx(), 0f), Size(4.dp.toPx(), size.height))
            } else {
                drawRect(Brush.horizontalGradient(HUE_COLORS), size = Size(size.width, size.height))
                val mx = (hue / 360f) * size.width
                drawRect(Color.White, Offset(mx - 2.dp.toPx(), 0f), Size(4.dp.toPx(), size.height))
            }
        }
        if (showAlphaSlider) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Canvas(
                    Modifier
                        .weight(1f)
                        .height(20.dp)
                        .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val w = size.width.toFloat()
                            fun emitAlpha(x: Float) {
                                val nextAlpha = ((x.coerceIn(0f, w) / w) * 255f).toInt().coerceIn(0, 255)
                                alpha = nextAlpha
                                lastPanelColor = ColorBlend.withAlpha(colorState.value, nextAlpha)
                                onColorAlphaChange(nextAlpha)
                            }
                            emitAlpha(down.position.x)
                            down.consume()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull() ?: break
                                if (!change.pressed) break
                                change.consume()
                                emitAlpha(change.position.x)
                            }
                        }
                        },
                ) {
                    val checkerSize = 5.dp.toPx()
                    clipRect(
                        left = 0f,
                        top = 0f,
                        right = size.width,
                        bottom = size.height,
                    ) {
                        var row = 0
                        var y = 0f
                        while (y < size.height) {
                            val cellBottom = (y + checkerSize).coerceAtMost(size.height)
                            var column = 0
                            var x = 0f
                            while (x < size.width) {
                                val cellRight = (x + checkerSize).coerceAtMost(size.width)
                                drawRect(
                                    color = if ((row + column) % 2 == 0) Color(0xFFE0E0E0) else Color(0xFF707070),
                                    topLeft = Offset(x, y),
                                    size = Size(cellRight - x, cellBottom - y),
                                )
                                column++
                                x = cellRight
                            }
                            row++
                            y = cellBottom
                        }
                        val rgb = color and 0x00FFFFFF
                        val opaque = Color(rgb or 0xFF000000.toInt())
                        drawRect(
                            Brush.horizontalGradient(listOf(Color.Transparent, opaque)),
                            size = Size(size.width, size.height),
                        )
                        val mx = (alpha / 255f) * size.width
                        drawRect(
                            color = PixelColors.onSurface,
                            topLeft = Offset(mx - 2.dp.toPx(), 0f),
                            size = Size(4.dp.toPx(), size.height),
                        )
                    }
                }
                BasicText("A=$alpha", style = PixelType.caption)
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(t(R.string.color_palette), style = PixelType.caption)
            var presetOpen by remember { mutableStateOf(false) }
            // Anchors on the enclosing Box; the provider positions only and never measures.
            val presetPopupPosition = remember { AnchorPopupPosition(gapPx = 4) }
            Box {
                PixelButton(presetName + " ▾", onClick = { presetOpen = true })
                if (presetOpen) {
                    androidx.compose.ui.window.Popup(
                        popupPositionProvider = presetPopupPosition,
                        onDismissRequest = { presetOpen = false },
                        properties = androidx.compose.ui.window.PopupProperties(
                            focusable = true,
                            dismissOnClickOutside = true,
                        ),
                    ) {
                        Column(
                            Modifier
                                .height(280.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(PixelColors.surfaceHigh, RoundedCornerShape(10.dp))
                                .border(1.dp, LocalAccent.current, RoundedCornerShape(10.dp))
                                .verticalScroll(rememberScrollState())
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            presets.forEach { name ->
                                Box(
                                    Modifier
                                        .sizeIn(minWidth = 96.dp, minHeight = 36.dp)
                                        .background(
                                            if (name == presetName) LocalAccent.current.copy(alpha = 0.20f)
                                            else PixelColors.surfaceAlt,
                                            RoundedCornerShape(8.dp),
                                        )
                                        .border(
                                            1.dp,
                                            if (name == presetName) LocalAccent.current else PixelColors.border,
                                            RoundedCornerShape(8.dp),
                                        )
                                        .combinedClickable(
                                            onClick = {
                                                onSelectPreset(name)
                                                presetOpen = false
                                            },
                                            onLongClickLabel = t(R.string.color_delete_palette),
                                            onLongClick = {
                                                onRequestDeletePalette(name)
                                                presetOpen = false
                                            },
                                        )
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    BasicText(
                                        name,
                                        style = PixelType.label.copy(
                                            color = if (name == presetName) LocalAccent.current else PixelColors.onSurface,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                            PixelButton(
                                label = "+",
                                minWidth = 40.dp,
                                onClick = {
                                    presetOpen = false
                                    newPaletteName = ""
                                    paletteNameError = null
                                    createPaletteOpen = true
                                },
                            )
                        }
                    }
                }
            }
            BasicText("${palette.size}", style = PixelType.caption)
            if (rangeStart in palette.indices && rangeEnd in palette.indices && rangeEnd > rangeStart) {
                PixelButton(
                    label = "${t(R.string.color_gradient)} ${rangeStart + 1}-${rangeEnd + 1}",
                    accent = LocalAccent.current,
                    onClick = {
                        onGradient(rangeStart, rangeEnd)
                        rangeStart = -1
                        rangeEnd = -1
                    },
                )
            }
            Box(Modifier.weight(1f))
            if (presetName !in userPalettes) {
                HintBox(t(R.string.color_restore_default)) {
                    PixelButton(
                        "⟲",
                        minWidth = 30.dp,
                        onClick = onRestoreDefaultPalette,
                    )
                }
            }
            HintBox(t(R.string.color_add)) {
                PixelButton("+", minWidth = 30.dp, onClick = onAddCurrentColor)
            }
            HintBox(t(R.string.color_delete)) {
                PixelButton(
                    "−",
                    minWidth = 30.dp,
                    enabled = (rangeStart in palette.indices && rangeEnd in palette.indices) ||
                        selectedPaletteIndex in palette.indices,
                    onClick = {
                        if (rangeStart in palette.indices && rangeEnd in palette.indices) {
                            onDeleteColors(rangeStart, rangeEnd)
                            rangeStart = -1
                            rangeEnd = -1
                            selectedPaletteIndex = -1
                        } else {
                            selectedPaletteIndex.takeIf { it in palette.indices }
                                ?.let { onDeleteColors(it, it) }
                            selectedPaletteIndex = -1
                        }
                    },
                )
            }
            HintBox(t(R.string.color_undo)) {
                PixelButton(
                    "↶",
                    minWidth = 30.dp,
                    enabled = canUndoPalette,
                    onClick = onUndoPalette,
                )
            }
        }

        if (createPaletteOpen) {
            NewPaletteDialog(
                name = newPaletteName,
                nameError = paletteNameError,
                onNameChange = {
                    newPaletteName = it
                    paletteNameError = null
                },
                onDismiss = { createPaletteOpen = false },
                onConfirm = {
                    if (newPaletteName.isBlank()) {
                        paletteNameError = R.string.color_palette_name_required
                    } else if (onCreatePalette(newPaletteName)) {
                        createPaletteOpen = false
                    } else {
                        paletteNameError = R.string.color_palette_name_exists
                    }
                },
            )
        }

        PaletteStrip(
            colors = palette,
            selectedIndex = selectedPaletteIndex,
            rangeStart = rangeStart,
            rangeEnd = rangeEnd,
            onPick = { index, picked ->
                selectedPaletteIndex = index
                emitColor(picked)
                rangeStart = -1
                rangeEnd = -1
            },
            onRange = { a, b -> rangeStart = minOf(a, b); rangeEnd = maxOf(a, b) },
            onInsert = onInsertColors,
            onMove = onMoveColor,
        )
    }
}
