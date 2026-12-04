package com.pixelin.editor.ui.compose.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.pixelin.editor.R
import com.pixelin.editor.data.file.codec.CodecRegistry
import com.pixelin.editor.ui.compose.common.AnchorPopupPosition
import com.pixelin.editor.ui.i18n.t
import com.pixelin.editor.ui.theme.PixelColors
import com.pixelin.editor.ui.theme.PixelType
import com.pixelin.editor.ui.vm.EditorUiState
import com.pixelin.editor.ui.vm.FilterKind

/** Anchor-positioned main menu; owns submenu navigation and closes after each action. */
@Composable
fun MainDropdownMenu(
    state: EditorUiState,
    actions: MenuActions,
    anchorBounds: IntRect,
    onClose: () -> Unit,
) {
    var opened by remember { mutableStateOf<String?>(null) }
    val hasSelection = state.selection != null
    val hasClipboard = state.canPaste
    val codecs = CodecRegistry
    val openItems = codecs.openers().map { opener ->
        MenuItem(
            id = "open_${opener.id}",
            label = codecs.displayName(opener),
            enabled = opener.implemented,
            action = { actions.openFormat(opener.id) },
        )
    }
    val saveAsItems = codecs.exporters()
        .filter { it.id == "pixelin" || it.id == "png" }
        .map { exporter ->
            MenuItem(
                id = "save_${exporter.id}",
                label = codecs.displayName(exporter),
                enabled = exporter.implemented,
                action = if (exporter.id == "pixelin") actions.saveAsProject else actions.saveAsFile,
            )
        }
    val exportItems = codecs.exporters()
        .filter { it.id != "pixelin" && it.id != "png" && it.implemented }
        .map { exporter ->
            MenuItem(
                id = "export_${exporter.id}",
                label = codecs.displayName(exporter),
                enabled = true,
                action = actions.saveAsFile,
            )
        }

    val top = listOf(
        MenuItem("new", t(R.string.menu_new), opensDialog = true, action = actions.newDocument),
        MenuItem("open", t(R.string.menu_open), submenu = openItems),
        MenuItem("save", t(R.string.menu_save), opensDialog = true, action = actions.saveFile),
        MenuItem("save_as", t(R.string.menu_save_as), submenu = saveAsItems, enabled = saveAsItems.isNotEmpty()),
        MenuItem("export", t(R.string.menu_export), submenu = exportItems, enabled = exportItems.isNotEmpty()),
        MenuItem(
            "selection",
            t(R.string.menu_selection),
            submenu = listOf(
                MenuItem("select_all", t(R.string.menu_select_all), action = actions.selectAll),
                MenuItem("deselect", t(R.string.menu_deselect), enabled = hasSelection, action = actions.deselect),
                MenuItem("invert", t(R.string.menu_invert_selection), enabled = hasSelection, action = actions.invertSelection),
                MenuItem("copy", t(R.string.menu_copy), enabled = hasSelection, action = actions.copySelection),
                MenuItem("cut", t(R.string.menu_cut), enabled = hasSelection, action = actions.cutSelection),
                MenuItem("paste", t(R.string.menu_paste), enabled = hasClipboard, action = actions.pasteSelection),
            ),
        ),
        MenuItem(
            "color",
            t(R.string.menu_color),
            submenu = listOf(
                MenuItem("grayscale", t(R.string.menu_grayscale), action = { actions.applyFilter(FilterKind.GRAYSCALE) }),
                MenuItem("invert", t(R.string.menu_invert), action = { actions.applyFilter(FilterKind.INVERT) }),
                MenuItem("posterize", t(R.string.menu_posterize), action = { actions.applyFilter(FilterKind.POSTERIZE) }),
                MenuItem("hue_plus", t(R.string.menu_hue_plus), action = { actions.applyFilter(FilterKind.HUE_PLUS) }),
                MenuItem("hue_minus", t(R.string.menu_hue_minus), action = { actions.applyFilter(FilterKind.HUE_MINUS) }),
            ),
        ),
        MenuItem(
            "transform",
            t(R.string.menu_transform),
            submenu = listOf(
                MenuItem("flip_h", t(R.string.menu_flip_h), action = { actions.applyFilter(FilterKind.FLIP_H) }),
                MenuItem("flip_v", t(R.string.menu_flip_v), action = { actions.applyFilter(FilterKind.FLIP_V) }),
                MenuItem("clear", t(R.string.menu_clear), action = actions.clearLayer),
                MenuItem("next_frame", t(R.string.menu_next_frame), action = actions.nextFrame),
            ),
        ),
        MenuItem("settings", t(R.string.settings_title), opensDialog = true, action = actions.openSettings),
        MenuItem("about", t(R.string.menu_about), opensDialog = true, action = actions.openAbout),
    )

    val backLabel = "\u2039 " + t(R.string.menu_back)

    // Submenus replace the root list; leaves fire their action and close the menu.
    fun onItem(item: MenuItem) {
        if (!item.enabled) return
        when {
            item.submenu.isNotEmpty() -> opened = item.id
            item.action != null -> {
                item.action.invoke()
                onClose()
            }
            else -> onClose()
        }
    }

    // Anchored popup: it needs the caller-supplied bounds and a page-root slot.
    Popup(
        popupPositionProvider = remember(anchorBounds) { AnchorPopupPosition(anchor = anchorBounds) },
        onDismissRequest = onClose,
        properties = PopupProperties(focusable = true, dismissOnClickOutside = true),
    ) {
        Column(
            Modifier
                .width(220.dp)
                .background(PixelColors.surface, RoundedCornerShape(8.dp))
                .border(1.dp, PixelColors.onSurface.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                .padding(vertical = 6.dp),
        ) {
            val submenu = opened?.let { id -> top.firstOrNull { it.id == id }?.submenu }
            if (submenu == null) {
                top.forEach { item ->
                    MenuRow(
                        label = item.label + when {
                            item.submenu.isNotEmpty() -> "  >"
                            item.opensDialog -> "..."
                            else -> ""
                        },
                        enabled = item.enabled,
                        onClick = { onItem(item) },
                    )
                }
            } else {
                MenuRow(backLabel, enabled = true) { opened = null }
                submenu.forEach { item ->
                    MenuRow(
                        label = item.label,
                        enabled = item.enabled,
                        onClick = {
                            item.action?.let {
                                it.invoke()
                                onClose()
                            }
                        },
                    )
                }
            }
        }
    }
}

private class MenuItem(
    val id: String,
    val label: String,
    val opensDialog: Boolean = false,
    val submenu: List<MenuItem> = emptyList(),
    val enabled: Boolean = true,
    val action: (() -> Unit)? = null,
)

@Composable
private fun MenuRow(label: String, enabled: Boolean, onClick: () -> Unit) {
    val color = if (enabled) PixelColors.onSurface else PixelColors.onSurface.copy(alpha = 0.4f)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            BasicText(label, style = PixelType.label.copy(color = color))
        }
    }
}
