package com.pixelin.editor.ui.file

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/** Intents raised by the file menu; the activity owns the actual SAF launchers. */
class FileActions(
    val openFormat: (String) -> Unit,
    val saveAs: () -> Unit,
)

@Composable
fun rememberFileActions(): FileActions = remember {
    FileActions(
        openFormat = { formatId -> FileLaunchers.open(formatId, mimeFor(formatId)) },
        saveAs = { FileLaunchers.saveAs() },
    )
}

private fun mimeFor(formatId: String): Array<String> = when (formatId) {
    "png" -> arrayOf("image/*")
    else -> arrayOf("*/*")
}
