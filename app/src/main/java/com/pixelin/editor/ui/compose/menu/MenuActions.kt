package com.pixelin.editor.ui.compose.menu

import com.pixelin.editor.ui.vm.FilterKind

/** Callbacks the dropdown menu invokes for file, selection and filter commands. */
data class MenuActions(
    val newDocument: () -> Unit,
    val openFormat: (String) -> Unit,
    val saveFile: () -> Unit,
    val saveAsProject: () -> Unit,
    val saveAsFile: () -> Unit,
    val openSettings: () -> Unit,
    val openAbout: () -> Unit,
    val selectAll: () -> Unit,
    val deselect: () -> Unit,
    val invertSelection: () -> Unit,
    val copySelection: () -> Unit,
    val cutSelection: () -> Unit,
    val pasteSelection: () -> Unit,
    val clearLayer: () -> Unit,
    val nextFrame: () -> Unit,
    val applyFilter: (FilterKind) -> Unit,
)
