package com.pixelin.editor.ui.file

import android.app.Activity
import androidx.activity.result.contract.ActivityResultContracts
import com.pixelin.editor.ui.vm.EditorViewModel

/** Holds the SAF launchers registered by the activity; the registered callbacks stay valid across configuration changes. */
object FileLaunchers {

    private var openWith: ((Array<String>) -> Unit)? = null
    private var folderAction: (() -> Unit)? = null
    private var saveAction: (() -> Unit)? = null
    private var paletteAction: (() -> Unit)? = null

    // Lives only across the picker round-trip, so the result callback knows which codec to try.
    private var pendingFormatId: String? = null

    fun attach(activity: Activity, vm: EditorViewModel) {
        if (activity !is androidx.activity.ComponentActivity) return

        val open = activity.registerForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            val format = pendingFormatId
            pendingFormatId = null
            uri?.let { vm.importDocument(it, format) }
        }

        val save = activity.registerForActivityResult(
            ActivityResultContracts.CreateDocument("image/png"),
        ) { uri -> uri?.let { vm.exportPngTo(it) } }

        val folder = activity.registerForActivityResult(
            ActivityResultContracts.OpenDocumentTree(),
        ) { uri -> uri?.let { vm.setSaveDir(it.toString()) } }

        val palette = activity.registerForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri -> uri?.let { vm.importPaletteFile(it) } }

        folderAction = { runCatching { folder.launch(null) } }
        openWith = { mimes -> runCatching { open.launch(mimes) } }
        saveAction = { runCatching { save.launch("pixel_${System.currentTimeMillis()}.png") } }
        paletteAction = { runCatching { palette.launch(arrayOf("*/*")) } }
    }

    fun open(formatId: String? = null, mimes: Array<String> = arrayOf("*/*")) {
        val launch = openWith
        if (launch == null) {
            pendingFormatId = null
            return
        }
        pendingFormatId = formatId
        launch(mimes)
    }

    fun saveAs() { saveAction?.invoke() }

    fun pickFolder() { folderAction?.invoke() }

    fun openPalette() { paletteAction?.invoke() }
}
