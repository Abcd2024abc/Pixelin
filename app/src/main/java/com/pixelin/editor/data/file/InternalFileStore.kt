package com.pixelin.editor.data.file

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.pixelin.editor.core.document.PixelDocument
import com.pixelin.editor.data.file.codec.ImportedDocument
import com.pixelin.editor.data.file.codec.PixelinCodec
import java.io.File

private const val MAX_NAME_LENGTH = 96
private const val NAMES_FILE = "_names.txt"
private val ID_PATTERN = Regex("^p\\d{4,}$")

data class InternalFile(val id: FileId, val name: DisplayName)

data class SaveOutcome(
    val local: Boolean,
    val id: FileId? = null,
    val displayName: DisplayName? = null,
)

data class Opened(val file: InternalFile, val document: ImportedDocument)

/** App-private project store: id-named .pixelin files plus a _names.txt sidecar; legacy name-based files are migrated to ids on first use. */
class InternalFileStore(private val context: Context) {

    private val dir: File
        get() = File(context.filesDir, "projects").also { if (!it.exists()) it.mkdirs() }

    var treeUri: Uri? = null
    private var names: MutableMap<FileId, DisplayName>? = null
    private var migrated = false


    private fun idFile(id: FileId): File = File(dir, id.value + PIXELIN_EXT)

    private fun isId(base: String): Boolean = ID_PATTERN.matches(base)

    private fun loadNames(): MutableMap<FileId, DisplayName> {
        names?.let { return it }
        val map = LinkedHashMap<FileId, DisplayName>()
        val file = File(dir, NAMES_FILE)
        if (file.exists()) {
            runCatching {
                file.forEachLine { line ->
                    val tab = line.indexOf('\t')
                    if (tab > 0) {
                        val id = line.substring(0, tab).trim()
                        val name = line.substring(tab + 1).trim()
                        if (id.isNotEmpty() && name.isNotEmpty()) map[FileId(id)] = DisplayName(name)
                    }
                }
            }
        }
        names = map
        return map
    }

    /** Rewrites the sidecar through a .part temp then renames; one tab-separated id/name pair per line, sorted by id. */
    private fun writeNames(map: Map<FileId, DisplayName>) {
        val file = File(dir, NAMES_FILE)
        val temp = File(dir, NAMES_FILE + ".part")
        val text = buildString {
            map.entries.sortedBy { it.key.value }.forEach { (id, name) ->
                append(id.value).append('\t').append(name.value).append('\n')
            }
        }
        runCatching {
            temp.writeText(text)
            if (!temp.renameTo(file)) {
                file.delete()
                temp.renameTo(file)
            }
        }
    }

    private fun migrateIfNeeded(map: MutableMap<FileId, DisplayName>) {
        if (migrated) return
        migrated = true
        val files = dir.listFiles { f -> f.isFile && hasProjectExt(f.name) } ?: return
        val used = files.map { stripExt(it.name) }.toMutableSet()
        var changed = false
        for (file in files) {
            val base = stripExt(file.name)
            if (isId(base)) continue
            val id = nextFreeId(used)
            if (!file.renameTo(idFile(FileId(id)))) continue
            used += id
            if (base.isNotBlank()) map[FileId(id)] = DisplayName(base)
            changed = true
        }
        if (changed) writeNames(map)
    }

    private fun nextFreeId(used: Set<String>): String {
        var n = 1
        while (true) {
            val candidate = "p" + n.toString().padStart(4, '0')
            if (candidate !in used && !idFile(FileId(candidate)).exists()) return candidate
            n++
        }
    }

    private fun usedIds(): Set<String> =
        dir.listFiles { f -> f.isFile && hasProjectExt(f.name) }
            ?.map { stripExt(it.name) }?.toSet().orEmpty()


    fun list(): List<InternalFile> {
        val map = loadNames()
        migrateIfNeeded(map)
        val files = dir.listFiles { f -> f.isFile && hasProjectExt(f.name) } ?: return emptyList()
        val alive = HashSet<FileId>()
        val out = ArrayList<InternalFile>(files.size)
        for (f in files) {
            val id = FileId(stripExt(f.name))
            alive += id
            out += InternalFile(id, map[id] ?: DisplayName(id.value))
        }
        val stale = map.keys.filter { it !in alive }
        if (stale.isNotEmpty()) {
            stale.forEach { map.remove(it) }
            writeNames(map)
        }
        return out.sortedWith(
            compareByDescending<InternalFile> { idFile(it.id).lastModified() },
        )
    }

    fun exists(name: DisplayName): Boolean = idOf(name) != null

    fun idOf(name: DisplayName): FileId? {
        val key = name.value.trim()
        if (key.isEmpty()) return null
        val map = loadNames()
        migrateIfNeeded(map)
        map.entries.firstOrNull { it.value.value == key }?.let { return it.key }
        val id = FileId(key)
        if (isId(key) && idFile(id).exists()) return id
        return null
    }

    fun nameOf(id: FileId): DisplayName = loadNames()[id] ?: DisplayName(id.value)

    fun displayNameTaken(name: DisplayName, exceptId: FileId? = null): Boolean {
        val key = name.value.trim()
        return loadNames().entries.any { it.value.value == key && it.key != exceptId }
    }

    fun safeName(name: DisplayName): DisplayName = DisplayName(safeNameOf(name.value))


    fun setDisplayName(id: FileId, newName: DisplayName): DisplayName? {
        if (!idFile(id).exists()) return null
        val map = loadNames()
        val base = safeName(newName).value.ifBlank { id.value }
        if (map[id]?.value == base) return DisplayName(base)
        var candidate = base
        var i = 2
        while (map.entries.any { it.value.value == candidate && it.key != id }) {
            candidate = "$base ($i)".take(MAX_NAME_LENGTH)
            i++
        }
        map[id] = DisplayName(candidate)
        writeNames(map)
        return DisplayName(candidate)
    }


    fun duplicate(id: FileId): DisplayName? = runCatching {
        val from = idFile(id)
        if (!from.exists()) return@runCatching null
        val map = loadNames()
        val newId = FileId(nextFreeId(usedIds()))
        from.copyTo(idFile(newId))
        val base = nameOf(id).value + " copy"
        var candidate = safeNameOf(base)
        var i = 2
        while (map.entries.any { it.value.value == candidate }) {
            candidate = "$base $i".take(MAX_NAME_LENGTH)
            i++
        }
        map[newId] = DisplayName(candidate)
        writeNames(map)
        DisplayName(candidate)
    }.getOrNull()

    fun delete(id: FileId): Boolean {
        val ok = idFile(id).delete()
        val map = loadNames()
        if (map.remove(id) != null) writeNames(map)
        return ok
    }


    fun save(document: PixelDocument, name: DisplayName): SaveOutcome {
        val display = safeName(name)
        idOf(display)?.let { return saveInto(document, it) }
        val map = loadNames()
        val id = FileId(nextFreeId(usedIds()))
        val finalName = uniqueDisplayName(map, display, id)
        map[id] = finalName
        writeNames(map)
        return writeTo(document, id, finalName)
    }

    fun saveInto(document: PixelDocument, id: FileId): SaveOutcome {
        return writeTo(document, id, nameOf(id))
    }

    private fun writeTo(
        document: PixelDocument,
        id: FileId,
        displayName: DisplayName,
    ): SaveOutcome {
        val okLocal = writeDocumentFile(idFile(id), document)
        return SaveOutcome(okLocal, id = id, displayName = displayName)
    }

    fun writeExternalCopy(document: PixelDocument, displayName: DisplayName): Boolean? {
        val tree = treeUri ?: return null
        val (ok, _) = saveToTree(tree, document, displayName)
        return ok
    }

    private fun uniqueDisplayName(
        map: Map<FileId, DisplayName>,
        base: DisplayName,
        selfId: FileId,
    ): DisplayName {
        if (map.entries.none { it.value == base && it.key != selfId }) return base
        var i = 2
        while (map.entries.any { it.value.value == "${base.value} ($i)" && it.key != selfId }) i++
        return DisplayName("${base.value} ($i)".take(MAX_NAME_LENGTH))
    }

    /** SAF copy: deletes a same-named child first, then creates and streams it; providers offer no atomic swap. */
    private fun saveToTree(
        tree: Uri,
        document: PixelDocument,
        name: DisplayName,
    ): Pair<Boolean, String?> = runCatching {
        val resolver = context.contentResolver
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
        val fileName = safeName(name).value + PIXELIN_EXT

        runCatching { findChild(tree, rootId, fileName) }
            .getOrNull()
            ?.let { existing -> runCatching { DocumentsContract.deleteDocument(resolver, existing) } }

        val target = DocumentsContract.createDocument(
            resolver, root, "application/octet-stream", fileName,
        ) ?: return@runCatching false to "createDocument"

        val ok = runCatching {
            resolver.openOutputStream(target)?.use { out ->
                PixelinCodec.export(document, document.activeFrameIndex, out)
            } ?: false
        }.getOrDefault(false)
        ok to if (ok) null else "write"
    }.getOrElse { error -> false to (error::class.java.simpleName) }

    private fun findChild(tree: Uri, rootId: String, fileName: String): Uri? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, rootId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        )
        context.contentResolver.query(children, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
                val displayName = cursor.getString(1)
                if (displayName != null && displayName.equals(fileName, ignoreCase = true)) {
                    return DocumentsContract.buildDocumentUriUsingTree(tree, id)
                }
            }
        }
        return null
    }

    fun open(name: DisplayName): Opened? {
        val id = idOf(name) ?: return null
        return openById(id)
    }

    fun openById(id: FileId): Opened? {
        val document = readDocumentFile(idFile(id)) ?: return null
        return Opened(InternalFile(id, nameOf(id)), document)
    }


    /** Takes a persistable read/write grant so the tree outlives the process; only persisted grants satisfy hasTreeAccess. */
    fun adoptTree(uri: Uri): Boolean {
        val ok = runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            true
        }.getOrDefault(false)
        treeUri = uri
        return ok
    }

    fun hasTreeAccess(uri: Uri): Boolean = runCatching {
        context.contentResolver.persistedUriPermissions.any { it.isWritePermission && sameTree(it.uri, uri) }
    }.getOrDefault(false)

    private fun sameTree(a: Uri, b: Uri): Boolean {
        if (a == b) return true
        if (a.authority != b.authority) return false
        val idA = runCatching { DocumentsContract.getTreeDocumentId(a) }.getOrNull()
        val idB = runCatching { DocumentsContract.getTreeDocumentId(b) }.getOrNull()
        return idA != null && idA == idB
    }

    companion object {
        const val NAME_PREFIX = "pixelin"
        const val FIRST_INDEX = 1
        const val LAST_INDEX = 999

        fun defaultName(index: Int): String =
            NAME_PREFIX + index.coerceAtLeast(FIRST_INDEX).toString().padStart(3, '0')

        fun nextFreeName(taken: Set<String>, avoid: String? = null): String {
            var index = FIRST_INDEX
            while (index <= LAST_INDEX) {
                val candidate = defaultName(index)
                if (candidate !in taken && candidate != avoid) return candidate
                index++
            }
            index = LAST_INDEX + 1
            while (defaultName(index) in taken || defaultName(index) == avoid) index++
            return defaultName(index)
        }

        fun safeName(name: String): String = safeNameOf(name)
    }
}

/** Filesystem-safe name: control and reserved characters become underscores, edge dots and spaces are trimmed, length is capped. */
internal fun safeNameOf(name: String): String {
    val cleaned = name
        .trim()
        .replace(Regex("[\\u0000-\\u001F\\u007F\\\\/:*?\"<>|]"), "_")
        .trim('.', ' ')
        .take(MAX_NAME_LENGTH)
        .trim('.', ' ')
    return cleaned.ifEmpty { InternalFileStore.NAME_PREFIX }
}

internal fun hasProjectExt(fileName: String): Boolean =
    fileName.length > PIXELIN_EXT.length && fileName.endsWith(PIXELIN_EXT, ignoreCase = true)

internal fun stripExt(fileName: String): String = fileName.dropLast(PIXELIN_EXT.length)
