package com.pixelin.editor.ui.compose.panel.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.pixelin.editor.ui.compose.common.AnchorPopupPosition
import com.pixelin.editor.ui.compose.common.PixelButton
import com.pixelin.editor.ui.compose.common.PixelDivider
import com.pixelin.editor.ui.compose.common.PixelSlider
import com.pixelin.editor.ui.theme.LocalAccent
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType
import com.pixelin.editor.ui.tooloptions.OptionKind
import com.pixelin.editor.ui.tooloptions.ToolOption
import com.pixelin.editor.ui.tooloptions.ToolOptionsAction
import com.pixelin.editor.ui.tooloptions.ToolOptionsProvider
import com.pixelin.editor.ui.vm.EditorUiState

/** Anchored tool options popup; renders the provider spec and reports one action per control. */
@Composable
fun ToolOptionsPanel(
    state: EditorUiState,
    provider: ToolOptionsProvider,
    onAction: (ToolOptionsAction) -> Unit,
    onClose: () -> Unit,
) {
    val accent = LocalAccent.current
    val spec = provider.specFor(state.tool, state)
    val openedAt = remember(state.tool) { System.currentTimeMillis() }
    val gapPx = with(LocalDensity.current) { 8.dp.roundToPx() }
    val positionProvider = remember(gapPx) { AnchorPopupPosition(gapPx = gapPx, centerHorizontally = true) }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = {
            // Grace period stops the tap that opened the popup from closing it.
            if (System.currentTimeMillis() - openedAt > 300) onClose()
        },
        properties = PopupProperties(focusable = false, dismissOnClickOutside = true),
    ) {
        Column(
            Modifier
                .width(210.dp)
                .background(PixelColors.surfaceHigh, RoundedCornerShape(14.dp))
                .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    BasicText(spec.title, style = PixelType.title)
                    BasicText(spec.subtitle, style = PixelType.caption)
                }
                PixelButton("×", minWidth = 28.dp, onClick = onClose)
            }

            PixelDivider()

            spec.options.forEach { option -> OptionRow(option, accent, onAction) }
        }
    }
}

/** OptionKind rendering: picker and choices pick, stepper steps or slides, toggle toggles, swatches pick a color. */
@Composable
private fun OptionRow(
    option: ToolOption,
    accent: Color,
    onAction: (ToolOptionsAction) -> Unit,
) {
    when (option.kind) {
        OptionKind.TOOL_PICKER, OptionKind.CHOICES -> {
            BasicText(option.label, style = PixelType.caption)
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                option.choices.forEach { choice ->
                    PixelButton(
                        label = choice.label,
                        selected = choice.selected,
                        accent = accent,
                        onClick = {
                            onAction(
                                if (option.kind == OptionKind.TOOL_PICKER) {
                                    ToolOptionsAction.PickTool(choice.id)
                                } else {
                                    ToolOptionsAction.PickChoice(choice.id)
                                },
                            )
                        },
                    )
                }
            }
        }

        OptionKind.STEPPER -> {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText(option.label, style = PixelType.caption)
                BasicText(option.valueText, style = PixelType.numeric)
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PixelButton("−", minWidth = 30.dp, onClick = {
                    onAction(ToolOptionsAction.Step(option.key, (option.value - 1f).coerceAtLeast(option.min)))
                })
                Box(Modifier.weight(1f)) {
                    PixelSlider(
                        value = option.value,
                        range = option.min..option.max,
                        accent = accent,
                        onValueChange = { onAction(ToolOptionsAction.Slide(option.key, it)) },
                    )
                }
                PixelButton("+", minWidth = 30.dp, onClick = {
                    onAction(ToolOptionsAction.Step(option.key, (option.value + 1f).coerceAtMost(option.max)))
                })
            }
        }

        OptionKind.TOGGLE -> {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText(option.label, style = PixelType.caption)
                Box(Modifier.weight(1f))
                PixelButton(
                    label = option.valueText,
                    selected = option.value > 0.5f,
                    minWidth = 56.dp,
                    accent = accent,
                    onClick = { onAction(ToolOptionsAction.Toggle(option.key)) },
                )
            }
        }

        OptionKind.SWATCHES -> {
            BasicText(option.label, style = PixelType.caption)
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                option.swatches.forEach { swatch ->
                    Box(
                        Modifier
                            .size(22.dp)
                            .background(Color(swatch), RoundedCornerShape(5.dp))
                            .border(
                                if (swatch == option.selectedSwatch) 2.dp else 1.dp,
                                if (swatch == option.selectedSwatch) accent else PixelColors.border,
                                RoundedCornerShape(5.dp),
                            )
                            .clickable { onAction(ToolOptionsAction.PickSwatch(swatch)) },
                    )
                }
            }
        }

        OptionKind.COLOR_SAMPLE -> {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText(option.label, style = PixelType.caption)
                Box(Modifier.weight(1f))
                val sample = option.sampleColor
                if (sample != null) {
                    Box(
                        Modifier
                            .size(22.dp)
                            .background(Color(sample), RoundedCornerShape(5.dp))
                            .border(1.dp, PixelColors.border, RoundedCornerShape(5.dp)),
                    )
                }
                BasicText(option.valueText, style = PixelType.numeric)
            }
        }
    }
}
