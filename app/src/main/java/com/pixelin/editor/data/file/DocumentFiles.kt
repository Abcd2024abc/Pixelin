package com.pixelin.editor.data.file

import com.pixelin.editor.core.document.PixelDocument
import com.pixelin.editor.data.file.codec.ImportedDocument
import com.pixelin.editor.data.file.codec.PixelinCodec
import java.io.File
import java.io.FileOutputStream

internal const val PIXELIN_EXT = ".pixelin"
private const val TEMP_EXT = ".part"
private const val BACKUP_EXT = ".bak"

/** Atomic save: write a .part temp, fsync it, then rename over the target; false on any failure. */
internal fun writeDocumentFile(target: File, document: PixelDocument): Boolean {
    val parent = target.parentFile ?: return false
    if (!parent.exists() && !parent.mkdirs()) return false
    val temp = File(parent, target.name + TEMP_EXT)
    val written = runCatching {
        FileOutputStream(temp).use { out ->
            val ok = PixelinCodec.export(document, document.activeFrameIndex, out)
            out.flush()
            out.fd.sync()
            ok
        }
    }.getOrDefault(false)
    if (!written) {
        temp.delete()
        return false
    }
    return replaceFile(temp, target)
}

internal fun readDocumentFile(file: File): ImportedDocument? = runCatching {
    if (!file.exists()) return@runCatching null
    file.inputStream().buffered().use { PixelinCodec.open(it) }
}.getOrNull()

/** Renames over the target, falling back to a .bak swap and restoring it when the rename fails. */
private fun replaceFile(temp: File, target: File): Boolean = runCatching {
    if (temp.renameTo(target)) return@runCatching true
    val backup = File(target.parentFile, target.name + BACKUP_EXT)
    backup.delete()
    if (target.exists() && !target.renameTo(backup)) return@runCatching false
    if (!temp.renameTo(target)) {
        if (backup.exists()) backup.renameTo(target)
        return@runCatching false
    }
    backup.delete()
    true
}.getOrDefault(false)
