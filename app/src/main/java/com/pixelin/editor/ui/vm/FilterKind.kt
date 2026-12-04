package com.pixelin.editor.ui.vm

/** One-click filters applied to the selection or the whole cel by applyFilter. */
enum class FilterKind {
    GRAYSCALE,
    INVERT,
    POSTERIZE,
    BRIGHT_UP,
    BRIGHT_DOWN,
    HUE_PLUS,
    HUE_MINUS,
    SAT_PLUS,
    SAT_MINUS,
    CONTRAST_PLUS,
    FLIP_H,
    FLIP_V,
}
