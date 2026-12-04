package com.pixelin.editor.ui.vm

import android.app.Application
import androidx.annotation.StringRes
import androidx.core.graphics.scale
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.pixelin.editor.R
import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.document.FrameTag
import com.pixelin.editor.core.document.LayerGroup
import com.pixelin.editor.core.document.PixelDocument
import com.pixelin.editor.core.edit.EditOps
import com.pixelin.editor.core.edit.TextRenderer
import com.pixelin.editor.core.edit.PixelClip
import com.pixelin.editor.core.history.EditHistory
import com.pixelin.editor.core.render.ColorBlend
import com.pixelin.editor.core.render.BackgroundMode
import com.pixelin.editor.core.render.CanvasBackground
import com.pixelin.editor.core.render.CanvasGrid
import com.pixelin.editor.core.tools.ToolGroup
import com.pixelin.editor.core.tools.ToolId
import com.pixelin.editor.data.AppSettings
import com.pixelin.editor.data.DocumentRepository
import com.pixelin.editor.data.PaletteRepository
import com.pixelin.editor.data.SettingsRepository
import com.pixelin.editor.data.file.DisplayName
import com.pixelin.editor.data.file.FileId
import com.pixelin.editor.data.file.ImageFileService
import com.pixelin.editor.data.file.InternalFile
import com.pixelin.editor.data.file.InternalFileStore
import com.pixelin.editor.data.file.codec.CodecRegistry
import com.pixelin.editor.data.file.codec.ImageTooLargeException
import com.pixelin.editor.data.file.codec.ImportedDocument
import com.pixelin.editor.data.file.codec.MAX_DOCUMENT_DIMENSION
import com.pixelin.editor.ui.host.CanvasHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Owns the document, the UI state mirror and undo history; serves the canvas through CanvasHost. */
class EditorViewModel(
    private val app: Application,
    private val documentRepository: DocumentRepository = DocumentRepository(),
    private val paletteRepository: PaletteRepository = PaletteRepository(app),
    private val settingsRepository: SettingsRepository = SettingsRepository(app),
) : ViewModel(), CanvasHost {

    private val imageFiles = ImageFileService(app)
    private val internalStore = InternalFileStore(app)
    private val fileLock = Mutex()
    private var savedRevision = -1
    private var currentFileId: FileId? = null

    init { com.pixelin.editor.data.file.codec.Codecs.install() }

    private val history = EditHistory(maxSteps = 24)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var doc: PixelDocument = documentRepository.newDocument(64, 64)
    override val document: PixelDocument get() = doc
    private var settings: AppSettings = settingsRepository.load()
    private var paletteList = paletteRepository.palettes()
    private var activePresetName: String = settings.paletteName
        .takeIf { saved -> saved.isNotEmpty() && paletteList.any { it.name == saved } }
        ?: paletteList.firstOrNull { it.name.equals("DB16", true) }?.name
        ?: paletteList.firstOrNull()?.name
        ?: "PICO-8"

    private var activePaletteColors = paletteRepository.colorsFor(activePresetName)
    private val paletteUndoHistory = mutableListOf<List<Int>>()
    private val initialColor = activePaletteColors.firstOrNull() ?: 0xFF000000.toInt()
    private val initialHsv = ColorBlend.rgbToHsv(initialColor)
    private val initialHsl = ColorBlend.toHsl(initialColor)
    private val _state = MutableStateFlow(
        EditorUiState(
            documentWidth = doc.width,
            documentHeight = doc.height,
            currentFileName = DisplayName(InternalFileStore.defaultName(InternalFileStore.FIRST_INDEX)),
            paletteName = activePresetName,
            palette = activePaletteColors,
            palettePresets = paletteList.map { it.name },
            userPalettes = paletteRepository.userPalettes(),
            hiddenPalettes = paletteRepository.hiddenPresets(),
            color = initialColor,
            colorHue = initialHsv[0],
            colorSat = initialHsv[1],
            colorValue = initialHsv[2],
            colorHslHue = initialHsl[0],
            colorHslSat = initialHsl[1],
            colorHslLight = initialHsl[2],
            secondaryColor = activePaletteColors.lastOrNull() ?: 0xFFFFFFFF.toInt(),
            settings = settings,
            brushSize = 1,
            selectBrushSubtract = settings.selectBrushSubtract,
        ),
    )
    val state: StateFlow<EditorUiState> = _state.asStateFlow()
    val overlay = com.pixelin.editor.ui.canvas.CanvasOverlayState()
    private var cachedBackground: CanvasBackground? = null
    private var cachedFor: AppSettings? = null
    private var cachedGrid: CanvasGrid? = null
    private var cachedGridFor: AppSettings? = null
    private var cachedThemeFor: com.pixelin.editor.ui.theme.ThemePalette? = null
    private var cachedThemeSettings: AppSettings? = null
    private var pendingBefore: IntArray? = null
    private var pendingSelection: com.pixelin.editor.core.document.SelectionSnapshot? = null
    private var pendingLayer = -1
    private var pendingFrame = -1
    private var playJob: Job? = null
    private var refreshGeneration = 0
    private var clipboard: PixelClip? = null
    private var stageReset = 0
    private var pendingUndo = false
    private var pendingRedo = false
    private val brushSizes = HashMap<String, Int>()
    private val groupTools = HashMap<String, String>()
    private val roundTools = HashSet<String>()

    init {
        reloadToolMirrors(settings)
        ToolId.entries.firstOrNull { it.name == settings.tool }?.let { restored ->
            _state.update {
                it.copy(
                    tool = restored,
                    brushSize = brushSizes[restored.name] ?: DEFAULT_BRUSH_SIZE,
                    roundBrush = roundTools.contains(restored.name),
                )
            }
        }
        doc.defaultFrameDurationMs = settings.frameDurationMs
        refreshMeta()
        internalStore.treeUri = settings.saveDir
            .takeIf { it.isNotEmpty() }
            ?.toUri()
            ?.takeIf { cached -> runCatching { internalStore.hasTreeAccess(cached) }.getOrDefault(false) }
        savedRevision = doc.revision
        refreshFiles()
        scope.launch {
            val initial = uniqueName()
            _state.update { if (it.isUntitled) it.copy(currentFileName = initial) else it }
            val lastFile = settings.lastFile
            if (lastFile.isNotEmpty()) restoreLastFile(lastFile)
        }
    }

    private fun reloadToolMirrors(from: AppSettings) {
        brushSizes.clear()
        groupTools.clear()
        roundTools.clear()
        from.toolBrushSizes.split(';').forEach { entry ->
            val parts = entry.split('=')
            if (parts.size == 2) {
                val name = parts[0].trim()
                val size = parts[1].trim().toIntOrNull()
                if (name.isNotEmpty() && size != null) brushSizes[name] = size.coerceIn(1, 64)
            }
        }
        from.toolByGroup.split(';').forEach { entry ->
            val parts = entry.split('=')
            if (parts.size == 2) groupTools[parts[0].trim()] = parts[1].trim()
        }
        from.roundBrushTools.split(',').forEach { name ->
            val key = name.trim()
            if (key.isNotEmpty()) roundTools += key
        }
    }


    override fun currentTool(): ToolId = _state.value.tool
    override fun currentColor(): Int = _state.value.color
    override fun currentSecondaryColor(): Int = _state.value.secondaryColor
    override fun currentLineSnap(): String = _state.value.lineSnap
    override fun stageResetToken(): Int = stageReset
    override fun currentBrushSize(): Int = brushSizes[_state.value.tool.name] ?: _state.value.brushSize
    override fun currentBrushRound(): Boolean = roundTools.contains(_state.value.tool.name)
    override fun selectBrushSubtract(): Boolean = settings.selectBrushSubtract
    override fun selectionMaskMode(): String = settings.selectionMaskMode
    override fun pointerDraw(): Boolean = settings.pointerDraw
    override fun pointerTwoHand(): Boolean = settings.pointerTwoHand
    override fun isShapeFilled(): Boolean = _state.value.shapeFilled

    override fun canvasBackground(): CanvasBackground {
        val cached = cachedBackground
        if (cached != null && cachedFor === settings) return cached
        val theme = cachedTheme()
        val built = CanvasBackground(
            mode = runCatching { BackgroundMode.valueOf(settings.backgroundMode) }
                .getOrDefault(BackgroundMode.CHECKERED),
            cell = settings.checkerCell,
            color1 = theme.checkerColor1,
            color2 = theme.checkerColor2,
            solidColor = theme.solidBackground,
        )
        cachedBackground = built
        cachedFor = settings
        return built
    }

    override fun canvasGrid(): CanvasGrid {
        val cached = cachedGrid
        if (cached != null && cachedGridFor === settings) return cached
        val built = CanvasGrid(
            pixelGrid = settings.showGrid,
            pixelGridMinZoom = settings.gridMinZoom,
            gridSize = settings.gridSize,
            gridVisible = settings.gridOverlay,
            gridMinZoom = 2f,
        )
        cachedGrid = built
        cachedGridFor = settings
        return built
    }

    override fun onionSkinEnabled(): Boolean = settings.onionSkin
    override fun perfectPixelEnabled(): Boolean = settings.perfectPixel

    override fun selectionTolerance(): Int = settings.selectTolerance

    override fun canvasBackdropColor(): Int = cachedTheme().canvasBackdrop

    private fun cachedTheme(): com.pixelin.editor.ui.theme.ThemePalette {
        val cached = cachedThemeFor
        if (cached != null && cachedThemeSettings === settings) return cached
        val built = com.pixelin.editor.ui.theme.ThemeCatalog.theme(app, settings.themeMode)
        cachedThemeFor = built
        cachedThemeSettings = settings
        return built
    }

    /** Records the pre-gesture snapshot the canvas hands back when the gesture ends. */
    override fun onStrokeStarted(layerIndex: Int, before: IntArray?) {
        pendingBefore = before
        pendingLayer = layerIndex
        pendingFrame = doc.activeFrameIndex
        val toolNow = _state.value.tool
        pendingSelection = if (toolNow.isSelection || toolNow == ToolId.MOVE) {
            doc.selectionSnapshot()
        } else {
            null
        }
    }

    /** Commits one history step; returns early when neither pixels nor selection changed. */
    override fun onStrokeFinished(layerIndex: Int, bounds: IntRect?) {
        val before = pendingBefore
        val selBefore = pendingSelection
        val layer = if (pendingLayer >= 0) pendingLayer else layerIndex
        val frame = if (pendingFrame >= 0) pendingFrame else doc.activeFrameIndex
        pendingBefore = null
        pendingSelection = null
        pendingLayer = -1
        pendingFrame = -1
        if (before == null && selBefore == null) return
        val committed = history.commit(frame, layer, before, bounds, selBefore, doc)
        if (committed) refreshMeta()
    }

    fun setPalmRejection(enabled: Boolean) = updateSettings { it.copy(palmRejection = enabled) }

    fun setSaveDir(uri: String) {
        val parsed = uri.takeIf { it.isNotEmpty() }?.toUri()
        if (parsed == null) {
            internalStore.treeUri = null
            updateSettings { it.copy(saveDir = "") }
            flash(R.string.msg_file_failed)
            return
        }
        internalStore.adoptTree(parsed)
        updateSettings { it.copy(saveDir = parsed.toString()) }
        flash(R.string.msg_pick_save_dir)
    }

    fun renameFile(oldName: DisplayName, newName: DisplayName) {
        val target = internalStore.safeName(newName)
        scope.launch {
            val applied = withContext(Dispatchers.IO) {
                fileLock.withLock {
                    val id = internalStore.idOf(oldName) ?: return@withLock null
                    internalStore.setDisplayName(id, target)
                }
            }
            if (applied != null) {
                rewriteFileOrder { name -> if (name == oldName) applied else name }
                if (_state.value.currentFileName == oldName) {
                    _state.update { it.copy(currentFileName = applied) }
                }
            }
            refreshFiles()
            _state.update {
                it.copy(
                    status = if (applied != null) StatusMsg(R.string.msg_file_renamed, listOf(applied.value))
                    else StatusMsg(R.string.msg_file_failed),
                )
            }
        }
    }

    fun duplicateFile(name: DisplayName) {
        scope.launch {
            val created = withContext(Dispatchers.IO) {
                fileLock.withLock {
                    val id = internalStore.idOf(name) ?: return@withLock null
                    internalStore.duplicate(id)
                }
            }
            refreshFiles()
            _state.update {
                it.copy(
                    status = if (created != null) {
                        StatusMsg(R.string.msg_file_duplicated, listOf(created.value))
                    } else {
                        StatusMsg(R.string.msg_file_failed)
                    },
                )
            }
        }
    }

    fun deleteFile(name: DisplayName) {
        scope.launch {
            val order = _state.value.internalFiles
            val index = order.indexOf(name)
            val fallback = when {
                index > 0 -> order[index - 1]
                index == 0 -> order.drop(1).firstOrNull()
                else -> null
            }
            val wasCurrent = _state.value.currentFileName == name
            val ok = withContext(Dispatchers.IO) {
                fileLock.withLock {
                    val id = internalStore.idOf(name) ?: return@withLock false
                    internalStore.delete(id)
                }
            }
            if (ok) rewriteFileOrder { existing -> existing.takeIf { it != name } }
            if (ok && wasCurrent) currentFileId = null
            refreshFiles()
            if (ok && wasCurrent) {
                if (fallback != null) switchToInternal(fallback, autoSave = false)
                else newDocument(avoidName = name)
            }
            _state.update {
                it.copy(status = if (ok) StatusMsg(R.string.msg_file_deleted, listOf(name.value))
                else StatusMsg(R.string.msg_file_failed))
            }
        }
    }

    fun saveAsName(name: DisplayName) = scope.launch { saveIntoNamedFile(name) }

    private suspend fun saveIntoNamedFile(name: DisplayName) {
        val safe = internalStore.safeName(name)
        val revisionAtSnapshot = doc.revision
        val snapshot = snapshotDocument()
        val outcome = withContext(Dispatchers.IO) {
            fileLock.withLock { internalStore.save(snapshot, safe) }
        }
        if (outcome.local) {
            currentFileId = outcome.id
            savedRevision = revisionAtSnapshot
            rememberLastFile(outcome.id)
        }
        refreshFiles()
        val display = outcome.displayName ?: safe
        _state.update {
            it.copy(
                currentFileName = if (outcome.local) display else it.currentFileName,
                isUntitled = if (outcome.local) false else it.isUntitled,
                status = if (outcome.local) StatusMsg(R.string.msg_saved, listOf(display.value))
                else StatusMsg(R.string.msg_export_failed),
            )
        }
    }

    /** Saves the internal file only; requestSave also mirrors it into the save directory. */
    fun quickSave() {
        scope.launch { saveProjectNow(_state.value.currentFileName, writeExternal = false) }
    }

    fun requestSave() {
        scope.launch { saveProjectNow(_state.value.currentFileName, writeExternal = true) }
    }

    fun saveAsProject() {
        _state.update { it.copy(showSaveNameDialog = true) }
    }

    fun submitSaveName(name: String) {
        _state.update { it.copy(showSaveNameDialog = false) }
        val typed = name.trim()
        scope.launch {
            val target = if (typed.isEmpty()) uniqueName() else DisplayName(typed)
            saveProjectNow(target, writeExternal = true)
        }
    }

    fun dismissSaveNameDialog() = _state.update { it.copy(showSaveNameDialog = false) }

    override fun palmRejectionEnabled(): Boolean = settings.palmRejection

    /** Applies the undo or redo queued while the canvas still had an open gesture. */
    override fun onStagingCanceled() {
        if (pendingUndo) {
            pendingUndo = false
            doUndo()
        } else if (pendingRedo) {
            pendingRedo = false
            doRedo()
        }
    }

    override fun onTextRequest(x: Int, y: Int) = beginTextInput(x, y)

    override fun onColorPicked(color: Int) {
        selectColor(color or (0xFF shl 24))
    }

    override fun onSelectionColorSampled(color: Int) {
        if (_state.value.selectTargetColor == color) return
        _state.update { it.copy(selectTargetColor = color) }
        flash(R.string.msg_color_target, ColorBlend.hexRgb(color))
    }

    override fun onCursorChanged(x: Int, y: Int) {
        overlay.setCursor(x, y)
    }

    override fun onZoomChanged(scale: Float) {
        overlay.updateZoom(scale)
    }


    fun selectTool(tool: ToolId) {
        stageReset++
        val size = brushSizes[tool.name] ?: DEFAULT_BRUSH_SIZE
        _state.update { it.copy(tool = tool, brushSize = size, roundBrush = roundTools.contains(tool.name)) }
        groupTools[tool.group.name] = tool.name
        updateSettings { it.copy(tool = tool.name, toolByGroup = encodeGroups()) }
    }

    fun selectColor(color: Int) {
        val hsv = ColorBlend.rgbToHsv(color)
        _state.update { prev ->
            // HSV is rebuilt from the packed colour; HSL keeps its previous hue and sat to avoid drift.
            val hsl = ColorBlend.hslFromHsvKept(
                h = hsv[0],
                s = hsv[1],
                v = hsv[2],
                prevHue = prev.colorHslHue,
                prevSat = prev.colorHslSat,
            )
            prev.copy(
                color = color,
                colorHue = hsv[0],
                colorSat = hsv[1],
                colorValue = hsv[2],
                colorHslHue = hsl[0],
                colorHslSat = hsl[1],
                colorHslLight = hsl[2],
            )
        }
    }

    fun selectColorHsv(hue: Float, sat: Float, value: Float) {
        val h = hue.coerceIn(0f, 360f)
        val s = sat.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        _state.update { prev ->
            val hsl = ColorBlend.hslFromHsvKept(h, s, v, prev.colorHslHue, prev.colorHslSat)
            prev.copy(
                color = ColorBlend.fromHsv(h, s, v, ColorBlend.alpha(prev.color)),
                colorHue = h,
                colorSat = s,
                colorValue = v,
                colorHslHue = hsl[0],
                colorHslSat = hsl[1],
                colorHslLight = hsl[2],
            )
        }
    }

    fun selectColorHsl(hue: Float, sat: Float, light: Float) {
        val h = hue.coerceIn(0f, 360f)
        val s = sat.coerceIn(0f, 1f)
        val l = light.coerceIn(0f, 1f)
        _state.update { prev ->
            val hsv = ColorBlend.hsvFromHslKept(h, s, l, prev.colorSat)
            prev.copy(
                color = ColorBlend.fromHsv(hsv[0], hsv[1], hsv[2], ColorBlend.alpha(prev.color)),
                colorHue = hsv[0],
                colorSat = hsv[1],
                colorValue = hsv[2],
                colorHslHue = h,
                colorHslSat = s,
                colorHslLight = l,
            )
        }
    }

    fun setColorAlpha(alpha: Int) {
        val a = alpha.coerceIn(0, 255)
        _state.update { prev ->
            if (ColorBlend.alpha(prev.color) == a) prev
            else prev.copy(color = ColorBlend.withAlpha(prev.color, a))
        }
    }

    fun setBrushSize(size: Int) {
        val clamped = size.coerceIn(1, 64)
        val tool = _state.value.tool
        brushSizes[tool.name] = clamped
        _state.update { it.copy(brushSize = clamped) }
        persistBrushSizes()
    }

    fun toolForGroup(group: ToolGroup): ToolId {
        val remembered = ToolId.entries.firstOrNull { it.name == groupTools[group.name] }
        if (remembered != null && remembered.group == group) return remembered
        return ToolId.entries.firstOrNull { it.group == group } ?: ToolId.PEN
    }

    private fun encodeGroups(): String = groupTools.entries.joinToString(";") { "${it.key}=${it.value}" }

    private fun persistBrushSizes() {
        val encoded = brushSizes.entries.joinToString(";") { "${it.key}=${it.value}" }
        updateSettings { it.copy(toolBrushSizes = encoded) }
    }

    fun setShapeFilled(filled: Boolean) = _state.update { it.copy(shapeFilled = filled) }

    fun setSelectBrushSubtract(subtract: Boolean) {
        _state.update { it.copy(selectBrushSubtract = subtract) }
        updateSettings { it.copy(selectBrushSubtract = subtract) }
    }

    fun setRoundBrush(round: Boolean) {
        val tool = _state.value.tool
        if (round) roundTools += tool.name else roundTools -= tool.name
        _state.update { it.copy(roundBrush = round) }
        updateSettings { it.copy(roundBrushTools = roundTools.joinToString(",")) }
    }

    fun toggleGrid() = updateSettings { it.copy(showGrid = !it.showGrid) }

    /** Queues the undo; it runs once the canvas confirms it dropped its staging state. */
    fun undo() {
        pendingUndo = true
        _state.update { it.copy(stageEpoch = it.stageEpoch + 1) }
    }

    private fun doUndo() {
        stageReset++
        if (history.undo(doc)) refreshMeta() else flash(R.string.msg_nothing_to_undo)
    }

    fun redo() {
        pendingRedo = true
        _state.update { it.copy(stageEpoch = it.stageEpoch + 1) }
    }

    private fun doRedo() {
        stageReset++
        if (history.redo(doc)) refreshMeta() else flash(R.string.msg_nothing_to_redo)
    }


    fun addLayer() {
        doc.addLayer()
        refreshMeta()
    }

    fun duplicateLayer() {
        doc.duplicateActiveLayer()
        refreshMeta()
    }

    fun deleteLayer(index: Int = doc.activeLayerIndex) {
        if (!doc.removeLayer(index)) flash(R.string.msg_keep_one_layer) else refreshMeta()
    }

    fun selectCel(frameIndex: Int, layerIndex: Int) {
        stageReset++
        stopPlayback()
        doc.selectFrame(frameIndex)
        doc.selectLayer(layerIndex)
        val state = _state.value
        if (state.multiSelect) {
            _state.update {
                it.copy(
                    selectedLayers = it.selectedLayers.toggle(layerIndex),
                    selectedFrames = it.selectedFrames.toggle(frameIndex),
                )
            }
        }
        _state.update { it.copy(selectedGroupId = doc.metaGroupId(layerIndex).takeIf { id -> id != 0 }) }
        refreshMeta()
    }

    fun selectLayer(index: Int) {
        stageReset++
        doc.selectLayer(index)
        val state = _state.value
        if (state.multiSelect) _state.update { it.copy(selectedLayers = it.selectedLayers.toggle(index)) }
        _state.update { it.copy(selectedGroupId = doc.metaGroupId(index).takeIf { id -> id != 0 }) }
        refreshMeta()
    }

    private fun Set<Int>.toggle(value: Int): Set<Int> =
        if (value in this) this - value else this + value

    fun toggleLayerVisibility(index: Int) {
        doc.setLayerVisible(index, !doc.meta(index).visible)
        refreshMeta()
    }

    fun setLayerOpacity(index: Int, opacity: Float) {
        doc.setLayerOpacity(index, opacity)
        refreshMeta()
    }

    fun mergeDown() {
        if (!doc.mergeDown()) flash(R.string.msg_merge_failed) else refreshMeta()
    }

    fun clearLayer() {
        doc.clearActiveLayer()
        refreshMeta()
    }


    fun selectFrame(index: Int) {
        stopPlayback()
        doc.selectFrame(index)
        if (_state.value.multiSelect) {
            _state.update { it.copy(selectedFrames = it.selectedFrames.toggle(index)) }
        }
        refreshMeta()
    }


    fun renameLayer(index: Int, name: String) {
        if (doc.renameLayer(index, name)) refreshMeta() else flash(R.string.msg_name_required)
    }


    fun requestLayerRename(index: Int) {
        val name = doc.layers.getOrNull(index)?.name ?: return
        _state.update { it.copy(renameTarget = RenameTarget.Layer(index, name)) }
    }

    fun requestGroupRename(id: Int) {
        val name = doc.group(id)?.name ?: return
        _state.update { it.copy(renameTarget = RenameTarget.Group(id, name)) }
    }

    fun requestFileRename(name: DisplayName) {
        if (name !in _state.value.internalFiles) return
        _state.update { it.copy(renameTarget = RenameTarget.File(name)) }
    }

    fun requestTagEdit(name: String?) {
        val tag = name?.let { doc.tag(it) }
        val from = tag?.from ?: _state.value.selectedFrames.minOrNull() ?: doc.activeFrameIndex
        val to = tag?.to ?: _state.value.selectedFrames.maxOrNull() ?: doc.activeFrameIndex
        _state.update { it.copy(tagEdit = FrameTagEdit(tag?.name, from, to)) }
    }

    fun requestPaletteDelete(name: String) {
        if (name !in _state.value.palettePresets) return
        _state.update { it.copy(pendingPaletteDelete = name) }
    }

    fun dismissRename() = _state.update { it.copy(renameTarget = null) }

    fun dismissTagEdit() = _state.update { it.copy(tagEdit = null) }

    fun dismissPaletteDelete() = _state.update { it.copy(pendingPaletteDelete = null) }

    fun openColorSettings() = _state.update { it.copy(showColorSettings = true) }

    fun closeColorSettings() = _state.update { it.copy(showColorSettings = false) }

    fun confirmRename(name: String) {
        val target = _state.value.renameTarget ?: return
        _state.update { it.copy(renameTarget = null) }
        when (target) {
            is RenameTarget.Layer -> renameLayer(target.index, name)
            is RenameTarget.Group -> renameLayerGroup(target.id, name)
            is RenameTarget.File -> {
                val next = DisplayName(name)
                if (next.value != target.name.value) renameFile(target.name, next)
            }
        }
    }

    fun confirmPaletteDelete() {
        val name = _state.value.pendingPaletteDelete ?: return
        _state.update { it.copy(pendingPaletteDelete = null) }
        deletePalette(name)
    }

    fun confirmTagEdit(name: String, from: Int, to: Int) {
        val edit = _state.value.tagEdit ?: return
        _state.update { it.copy(tagEdit = null) }
        if (edit.name == null) createFrameTag(name, from, to) else updateFrameTag(edit.name, name, from, to)
    }

    fun moveLayer(from: Int, to: Int) {
        if (doc.moveLayer(from, to)) refreshMeta()
    }

    fun moveFrame(from: Int, to: Int) {
        stopPlayback()
        if (doc.moveFrame(from, to)) refreshMeta()
    }

    fun selectGroup(id: Int) {
        val group = doc.group(id) ?: return
        stageReset++
        val first = doc.layers.indexOfFirst { it.groupId == group.id }
        if (first >= 0) doc.selectLayer(first)
        _state.update { it.copy(selectedGroupId = id) }
        refreshMeta()
    }

    fun renameLayerGroup(id: Int, name: String) {
        if (doc.renameGroup(id, name)) refreshMeta() else flash(R.string.msg_name_required)
    }

    fun setGroupVisible(id: Int, visible: Boolean) {
        if (doc.setGroupVisible(id, visible)) refreshMeta()
    }

    fun setGroupOpacity(id: Int, opacity: Float) {
        if (doc.setGroupOpacity(id, opacity)) refreshMeta()
    }

    fun toggleGroupCollapsed(id: Int) {
        val group = doc.group(id) ?: return
        doc.setGroupCollapsed(id, !group.collapsed)
        refreshMeta()
    }

    fun toggleMultiSelect() {
        val on = !_state.value.multiSelect
        _state.update {
            it.copy(
                multiSelect = on,
                selectedLayers = emptySet(),
                selectedFrames = emptySet(),
            )
        }
    }

    fun createLayerGroup() {
        val state = _state.value
        val members = if (state.multiSelect && state.selectedLayers.isNotEmpty()) {
            state.selectedLayers
        } else {
            emptySet<Int>() + doc.activeLayerIndex
        }
        val group = doc.createGroup("", members)
        if (group == null) {
            flash(R.string.msg_no_layer)
            return
        }
        _state.update {
            it.copy(
                selectedGroupId = group.id,
                selectedLayers = emptySet(),
                multiSelect = false,
            )
        }
        refreshMeta()
    }

    fun dissolveLayerGroup() {
        val id = _state.value.selectedGroupId
            ?: doc.metaGroupId(doc.activeLayerIndex).takeIf { it != 0 }
        if (id == null || id == 0 || !doc.dissolveGroup(id)) {
            flash(R.string.msg_no_group)
            return
        }
        _state.update { it.copy(selectedGroupId = null) }
        refreshMeta()
    }

    fun createFrameTag(name: String, from: Int, to: Int) {
        if (doc.addTag(name, from, to) == null) {
            flash(R.string.msg_tag_exists)
            return
        }
        refreshMeta()
    }

    fun updateFrameTag(oldName: String, newName: String, from: Int, to: Int) {
        if (doc.tag(oldName) == null) return
        if (!doc.renameTag(oldName, newName)) {
            flash(R.string.msg_tag_exists)
            return
        }
        doc.setTagRange(newName, from, to)
        refreshMeta()
    }

    fun deleteFrameTag(name: String) {
        if (!doc.removeTag(name)) {
            flash(R.string.msg_no_tag)
            return
        }
        refreshMeta()
    }

    fun addFrame(duplicate: Boolean = false) {
        stageReset++
        stopPlayback()
        doc.addFrame(duplicate)
        refreshMeta()
    }

    fun deleteFrame() {
        stageReset++
        stopPlayback()
        if (!doc.removeFrame()) flash(R.string.msg_keep_one_frame) else refreshMeta()
    }

    fun nextFrame() {
        doc.selectFrame((doc.activeFrameIndex + 1) % doc.frameCount)
        refreshMeta()
    }

    fun previousFrame() {
        doc.selectFrame((doc.activeFrameIndex - 1 + doc.frameCount) % doc.frameCount)
        refreshMeta()
    }

    fun togglePlayback() {
        if (_state.value.isPlaying) stopPlayback() else startPlayback()
    }

    private fun startPlayback() {
        if (doc.frameCount <= 1) {
            flash(R.string.msg_need_two_frames)
            return
        }
        playJob?.cancel()
        _state.update { it.copy(isPlaying = true) }
        playJob = scope.launch {
            while (isActive) {
                val next = (doc.activeFrameIndex + 1) % doc.frameCount
                doc.selectFrame(next)
                refreshMeta()
                delay(doc.frameDuration(next).toLong().coerceIn(20L, 5000L))
            }
        }
    }

    private fun stopPlayback() {
        playJob?.cancel()
        playJob = null
        if (_state.value.isPlaying) _state.update { it.copy(isPlaying = false) }
    }

    fun setDefaultFrameDuration(ms: Int) = updateSettings { it.copy(frameDurationMs = ms.coerceIn(40, 1000)) }

    fun setActiveFrameDuration(ms: Int) {
        doc.setFrameDuration(doc.activeFrameIndex, ms)
        refreshMeta()
    }

    fun applyDurationToAllFrames() {
        doc.setAllFrameDurations(doc.frameDuration(doc.activeFrameIndex))
        refreshMeta()
    }

    fun setPanelMode(mode: String) = updateSettings { it.copy(panelMode = mode) }

    fun setTopPanelTwoRows(enabled: Boolean) = updateSettings { it.copy(topPanelTwoRows = enabled) }

    fun setTopPanelOrder(order: String) = updateSettings { it.copy(topPanelOrder = order) }

    fun setImmersiveMode(enabled: Boolean) = updateSettings { it.copy(immersiveMode = enabled) }

    fun setShowColorAlphaSlider(enabled: Boolean) =
        updateSettings { it.copy(showColorAlphaSlider = enabled) }

    fun togglePickerMode() =
        updateSettings { it.copy(pickerMode = if (it.pickerMode == "WHEEL") "SV" else "WHEEL") }

    fun toggleOnionSkin() = updateSettings { it.copy(onionSkin = !it.onionSkin) }

    fun setSelectionMaskMode(mode: String) {
        val safe = when (mode) {
            "UNSELECTED", "OFF" -> mode
            else -> "SELECTED"
        }
        updateSettings { it.copy(selectionMaskMode = safe) }
    }


    fun toggleSettingsPanel() = _state.update { it.copy(showSettings = !it.showSettings) }

    fun openAbout() = _state.update { it.copy(showAbout = true) }

    fun closeAbout() = _state.update { it.copy(showAbout = false) }

    fun setZoomOverlay(enabled: Boolean) = updateSettings { it.copy(zoomOverlay = enabled) }

    fun setPointerDraw(enabled: Boolean) {
        val next = applySettings { it.copy(pointerDraw = enabled) }
        _state.update { it.copy(settings = next, pointerHint = enabled) }
    }

    fun setPointerTwoHand(twoHand: Boolean) {
        val next = applySettings { it.copy(pointerTwoHand = twoHand) }
        _state.update { it.copy(settings = next, pointerHint = true) }
    }

    fun dismissPointerHint() = _state.update { it.copy(pointerHint = false) }

    fun toggleMenu() = _state.update { it.copy(showMenu = !it.showMenu) }

    fun setLineSnap(mode: String) = _state.update { it.copy(lineSnap = mode) }

    fun setPerfectPixel(enabled: Boolean) = updateSettings { it.copy(perfectPixel = enabled) }

    fun setSelectTolerance(value: Int) =
        updateSettings { it.copy(selectTolerance = value.coerceIn(0, 255)) }


    fun selectAll() {
        doc.setSelection(doc.bounds)
        refreshMeta()
    }

    fun deselect() {
        doc.setSelection(null)
        refreshMeta()
    }

    fun invertSelection() {
        val w = doc.width
        val h = doc.height
        val rect = doc.selection
        if (rect == null) {
            doc.setSelection(doc.bounds)
            refreshMeta()
            return
        }
        val mask = doc.selectionMask
        val useMask = mask != null && mask.size == w * h && !doc.selectionIsRect
        val inverted = BooleanArray(w * h)
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE
        var maxY = Int.MIN_VALUE
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val inside = if (useMask) {
                    mask[row + x]
                } else {
                    x >= rect.left && x < rect.right && y >= rect.top && y < rect.bottom
                }
                if (!inside) {
                    inverted[row + x] = true
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (minX > maxX || minY > maxY) {
            doc.setSelection(null)
        } else {
            doc.setSelectionMask(inverted, IntRect(minX, minY, maxX + 1, maxY + 1))
        }
        refreshMeta()
    }

    /** Fills the clipboard only; no document mutation and no history entry. */
    fun copySelection() {
        val rect = doc.selection ?: return
        val clip = EditOps.copy(doc.activeCel(), rect)
        val mask = doc.selectionMask
        if (mask != null && mask.size == doc.width * doc.height) {
            val cel = doc.activeCel()
            for (y in 0 until clip.height) {
                for (x in 0 until clip.width) {
                    val docIdx = (rect.top + y) * cel.width + (rect.left + x)
                    if (docIdx !in mask.indices || !mask[docIdx]) {
                        clip.pixels[y * clip.width + x] = 0
                    }
                }
            }
        }
        clipboard = clip
        _state.update { it.copy(canPaste = true) }
        flash(R.string.msg_copied)
    }

    fun cutSelection() {
        copySelection()
        val rect = doc.selection ?: return
        withHistory(rect) { EditOps.clearRect(doc.activeCel(), rect, doc.selectionMask) }
        flash(R.string.msg_cut)
    }

    /** Pushes one history step and moves the selection onto the pasted block. */
    fun pasteClipboard() {
        val clip = clipboard ?: return
        val target = doc.selection
            ?.let { com.pixelin.editor.core.IntRect(it.left, it.top, it.left + clip.width, it.top + clip.height) }
            ?: com.pixelin.editor.core.IntRect(0, 0, clip.width, clip.height)
        val frame = doc.activeFrameIndex
        val layer = doc.activeLayerIndex
        val before = doc.cel(frame, layer).copyPixels()
        val selBefore = doc.selectionSnapshot()
        EditOps.paste(doc.activeCel(), clip, target.left, target.top)
        doc.setSelection(target)
        history.commit(frame, layer, before, target, selBefore, doc)
        doc.invalidate()
        refreshMeta()
        flash(R.string.msg_pasted)
    }

    fun replaceSelectColor() {
        val target = _state.value.selectTargetColor
        if (target == null) {
            flash(R.string.msg_replace_color_no_target)
            return
        }
        val rect = doc.selection ?: doc.bounds
        val replacement = _state.value.color
        var replaced = 0
        withHistory(rect) {
            replaced = EditOps.replaceColor(
                layer = doc.activeCel(),
                rect = rect,
                target = target,
                tolerance = settings.selectTolerance,
                replacement = replacement,
                mask = doc.selectionMask,
            )
        }
        flash(R.string.msg_color_replaced, replaced)
    }

    fun applyFilter(kind: FilterKind) {
        val rect = doc.selection ?: doc.bounds
        val mask = doc.selectionMask
        withHistory(rect) {
            val cel = doc.activeCel()
            when (kind) {
                FilterKind.GRAYSCALE -> EditOps.grayscale(cel, rect, mask)
                FilterKind.INVERT -> EditOps.invert(cel, rect, mask)
                FilterKind.POSTERIZE -> EditOps.posterize(cel, rect, 5, mask)
                FilterKind.BRIGHT_UP -> EditOps.brightness(cel, rect, 24, mask)
                FilterKind.BRIGHT_DOWN -> EditOps.brightness(cel, rect, -24, mask)
                FilterKind.HUE_PLUS -> EditOps.hueShift(cel, rect, 30f, mask)
                FilterKind.HUE_MINUS -> EditOps.hueShift(cel, rect, -30f, mask)
                FilterKind.SAT_PLUS -> EditOps.saturation(cel, rect, 1.35f, mask)
                FilterKind.SAT_MINUS -> EditOps.saturation(cel, rect, 0.6f, mask)
                FilterKind.CONTRAST_PLUS -> EditOps.contrast(cel, rect, 1.35f, mask)
                FilterKind.FLIP_H -> EditOps.flipHorizontal(cel, rect, mask)
                FilterKind.FLIP_V -> EditOps.flipVertical(cel, rect, mask)
            }
        }
    }

    /** Runs the edit and pushes a single history step covering bounds. */
    private inline fun withHistory(bounds: com.pixelin.editor.core.IntRect?, block: () -> Unit) {
        val frame = doc.activeFrameIndex
        val layer = doc.activeLayerIndex
        val before = doc.cel(frame, layer).copyPixels()
        block()
        history.commit(frame, layer, before, bounds, null, doc)
        doc.invalidate()
        refreshMeta()
    }

    fun closeSettingsPanel() = _state.update { it.copy(showSettings = false) }

    fun setLanguage(tag: String) = updateSettings { it.copy(language = tag) }

    fun setAccent(key: String) = updateSettings { it.copy(accent = key) }

    fun setDefaultCanvas(size: Int) = updateSettings { it.copy(defaultCanvas = size.coerceIn(1, 1024)) }

    fun setShowHud(enabled: Boolean) = updateSettings { it.copy(showHud = enabled) }

    fun setGridMinZoom(zoom: Float) = updateSettings { it.copy(gridMinZoom = zoom.coerceIn(1f, 24f)) }

    fun setGridSize(size: Int) = updateSettings { it.copy(gridSize = size.coerceIn(2, 64)) }

    fun toggleGridOverlay() = updateSettings { it.copy(gridOverlay = !it.gridOverlay) }

    fun setBackgroundMode(mode: String) = updateSettings { it.copy(backgroundMode = mode) }

    fun setCheckerCell(cell: Int) = updateSettings { it.copy(checkerCell = cell.coerceIn(2, 32)) }

    fun togglePerfectPixel() = updateSettings { it.copy(perfectPixel = !it.perfectPixel) }

    fun resetSettings() {
        val next = settingsRepository.reset()
        settings = next
        doc.defaultFrameDurationMs = next.frameDurationMs
        reloadToolMirrors(next)
        _state.update { current ->
            current.copy(
                settings = next,
                brushSize = brushSizes[current.tool.name] ?: DEFAULT_BRUSH_SIZE,
                roundBrush = roundTools.contains(current.tool.name),
            )
        }
    }

    fun selectPalette(name: String) {
        if (paletteList.none { it.name == name }) return
        activePresetName = name
        activePaletteColors = paletteRepository.colorsFor(name)
        paletteUndoHistory.clear()
        rememberPaletteName(name)
        _state.update {
            it.copy(
                paletteName = name,
                palette = activePaletteColors,
                palettePresets = paletteList.map { preset -> preset.name },
                userPalettes = paletteRepository.userPalettes(),
                canUndoPalette = false,
            )
        }
    }

    fun createPalette(name: String): Boolean {
        if (!paletteRepository.createUserPalette(name)) return false
        paletteList = paletteRepository.palettes()
        activePresetName = paletteList.firstOrNull { it.name == name.trim() }?.name ?: name.trim()
        activePaletteColors = paletteRepository.colorsFor(activePresetName)
        paletteUndoHistory.clear()
        rememberPaletteName(activePresetName)
        _state.update {
            it.copy(
                paletteName = activePresetName,
                palette = activePaletteColors,
                palettePresets = paletteList.map { palette -> palette.name },
                userPalettes = paletteRepository.userPalettes(),
                hiddenPalettes = paletteRepository.hiddenPresets(),
                canUndoPalette = false,
            )
        }
        return true
    }

    fun deletePalette(name: String) {
        val removed = if (paletteRepository.isUserPalette(name)) {
            paletteRepository.deleteUserPalette(name)
        } else {
            paletteRepository.hidePreset(name)
        }
        if (!removed) return
        paletteList = paletteRepository.palettes()
        val selectingDeletedPalette = activePresetName == name
        if (selectingDeletedPalette) {
            paletteUndoHistory.clear()
            activePresetName = paletteRepository.defaultPalette().name
            activePaletteColors = paletteRepository.colorsFor(activePresetName)
            rememberPaletteName(activePresetName)
        }
        _state.update {
            it.copy(
                paletteName = if (selectingDeletedPalette) activePresetName else it.paletteName,
                palette = if (selectingDeletedPalette) activePaletteColors else it.palette,
                palettePresets = paletteList.map { palette -> palette.name },
                userPalettes = paletteRepository.userPalettes(),
                hiddenPalettes = paletteRepository.hiddenPresets(),
                canUndoPalette = if (selectingDeletedPalette) false else it.canUndoPalette,
            )
        }
    }

    fun restoreHiddenPalettes() {
        if (!paletteRepository.restoreHiddenPresets()) return
        paletteList = paletteRepository.palettes()
        _state.update {
            it.copy(
                palettePresets = paletteList.map { palette -> palette.name },
                hiddenPalettes = paletteRepository.hiddenPresets(),
            )
        }
        flash(R.string.msg_palette_restored)
    }

    fun importPalette(name: String, text: String): Int? {
        if (name.isBlank()) return R.string.color_palette_name_required
        if (paletteList.any { it.name.equals(name.trim(), ignoreCase = true) }) {
            return R.string.color_palette_name_exists
        }
        if (!paletteRepository.importPalette(name, text)) return R.string.msg_palette_import_empty
        afterPaletteImported(name.trim())
        flash(R.string.msg_palette_imported, name.trim())
        return null
    }

    fun importPaletteFile(uri: android.net.Uri) {
        scope.launch {
            val text = runCatching {
                app.contentResolver.openInputStream(uri)?.use {
                    String(it.readBytes(), Charsets.ISO_8859_1)
                }
            }.getOrNull()
            if (text == null) {
                flash(R.string.msg_palette_import_empty)
                return@launch
            }
            val base = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.substringBeforeLast('.')
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: "Imported"
            val error = importPalette(uniquePaletteName(base), text)
            if (error != null) flash(error)
        }
    }

    private fun uniquePaletteName(base: String): String {
        if (paletteList.none { it.name.equals(base, ignoreCase = true) }) return base
        var index = 2
        while (paletteList.any { it.name.equals("$base $index", ignoreCase = true) }) index++
        return "$base $index"
    }

    private fun afterPaletteImported(name: String) {
        paletteList = paletteRepository.palettes()
        val resolved = paletteList.firstOrNull { it.name == name }?.name ?: name
        activePresetName = resolved
        activePaletteColors = paletteRepository.colorsFor(resolved)
        paletteUndoHistory.clear()
        rememberPaletteName(resolved)
        _state.update {
            it.copy(
                paletteName = resolved,
                palette = activePaletteColors,
                palettePresets = paletteList.map { palette -> palette.name },
                userPalettes = paletteRepository.userPalettes(),
                hiddenPalettes = paletteRepository.hiddenPresets(),
                canUndoPalette = false,
            )
        }
    }

    fun addCurrentColorToPalette() {
        val color = _state.value.color
        if (activePaletteColors.any { sameRgb(it, color) }) {
            flash(R.string.msg_palette_exists)
            return
        }
        savePaletteUndoPoint()
        activePaletteColors = activePaletteColors + color
        publishPalette()
    }

    private fun sameRgb(a: Int, b: Int): Boolean = (a and 0x00FFFFFF) == (b and 0x00FFFFFF)

    fun movePaletteColor(from: Int, to: Int) {
        if (from !in activePaletteColors.indices || to !in activePaletteColors.indices || from == to) return
        savePaletteUndoPoint()
        val list = activePaletteColors.toMutableList()
        val item = list.removeAt(from)
        list.add(to, item)
        activePaletteColors = list
        publishPalette()
    }

    fun insertPaletteColorsAfter(from: Int, to: Int, color: Int) {
        if (activePaletteColors.isEmpty()) {
            savePaletteUndoPoint()
            activePaletteColors = listOf(color)
            publishPalette()
            return
        }
        if (from !in activePaletteColors.indices || to <= from) return
        val insertCount = (to - from).coerceIn(1, MAX_PALETTE_INSERT)
        savePaletteUndoPoint()
        val list = activePaletteColors.toMutableList()
        list.addAll(from + 1, List(insertCount) { color })
        activePaletteColors = list
        publishPalette()
    }

    fun deletePaletteColors(from: Int, to: Int) {
        if (from !in activePaletteColors.indices || to !in activePaletteColors.indices) return
        savePaletteUndoPoint()
        val list = activePaletteColors.toMutableList()
        for (index in maxOf(from, to) downTo minOf(from, to)) {
            list.removeAt(index)
        }
        activePaletteColors = list
        publishPalette()
    }

    fun restoreDefaultPalette() {
        if (paletteRepository.isUserPalette(activePresetName)) return
        val defaults = paletteRepository.defaultColorsFor(activePresetName)
        if (activePaletteColors == defaults) return
        if (!paletteRepository.restoreDefaultPalette(activePresetName)) return
        savePaletteUndoPoint()
        activePaletteColors = defaults
        publishPalette()
    }

    fun undoPaletteChange() {
        val previous = paletteUndoHistory.removeLastOrNull() ?: return
        activePaletteColors = previous
        publishPalette()
    }

    private fun savePaletteUndoPoint() {
        paletteUndoHistory += activePaletteColors.toList()
        if (paletteUndoHistory.size > MAX_PALETTE_UNDO_STEPS) {
            paletteUndoHistory.removeAt(0)
        }
    }

    /** Persists the palette and publishes it; palette edits never enter EditHistory. */
    private fun publishPalette() {
        paletteRepository.savePalette(activePresetName, activePaletteColors)
        _state.update {
            it.copy(
                palette = activePaletteColors,
                canUndoPalette = paletteUndoHistory.isNotEmpty(),
            )
        }
    }

    private fun rememberPaletteName(name: String) {
        if (settings.paletteName == name) return
        updateSettings { it.copy(paletteName = name) }
    }

    fun createPaletteGradient(from: Int, to: Int) {
        val lo = minOf(from, to)
        val hi = maxOf(from, to)
        if (hi - lo < 1) return
        if (lo !in activePaletteColors.indices || hi !in activePaletteColors.indices) return
        savePaletteUndoPoint()
        val list = activePaletteColors.toMutableList()
        val a = list[lo]
        val b = list[hi]
        val span = hi - lo
        for (i in 1 until span) {
            list[lo + i] = com.pixelin.editor.core.render.ColorBlend.lerp(a, b, i.toFloat() / span)
        }
        activePaletteColors = list
        publishPalette()
        flash(R.string.msg_gradient_done)
    }

    fun selectSecondaryColor(color: Int) = _state.update { it.copy(secondaryColor = color) }

    fun swapColors() {
        val current = _state.value
        val hsv = ColorBlend.rgbToHsv(current.secondaryColor)
        val hsl = ColorBlend.hsvToHsl(hsv[0], hsv[1], hsv[2])
        _state.update {
            it.copy(
                color = current.secondaryColor,
                colorHue = hsv[0],
                colorSat = hsv[1],
                colorValue = hsv[2],
                colorHslHue = hsl[0],
                colorHslSat = hsl[1],
                colorHslLight = hsl[2],
                secondaryColor = current.color,
            )
        }
    }


    private suspend fun uniqueName(avoid: DisplayName? = null): DisplayName {
        val existing = withContext(Dispatchers.IO) {
            fileLock.withLock { internalStore.list().mapTo(HashSet()) { it.name.value } }
        }
        return DisplayName(InternalFileStore.nextFreeName(existing, avoid?.value))
    }

    /** Suspends; allocates a free file name on IO before installing the document. */
    suspend fun newDocument(
        width: Int = settings.defaultCanvas,
        height: Int = settings.defaultCanvas,
        clearLastFile: Boolean = true,
        avoidName: DisplayName? = null,
    ) {
        val name = uniqueName(avoidName)
        installNewDocument(width, height, clearLastFile, name)
    }

    private fun installNewDocument(
        width: Int,
        height: Int,
        clearLastFile: Boolean,
        name: DisplayName,
    ) {
        stopPlayback()
        doc.onChanged = null
        doc = documentRepository.newDocument(width, height)
        pendingBefore = null
        pendingSelection = null
        pendingLayer = -1
        pendingFrame = -1
        pendingUndo = false
        pendingRedo = false
        history.clear()
        savedRevision = doc.revision
        currentFileId = null
        if (clearLastFile) rememberLastFile(null)
        _state.update {
            it.copy(
                documentVersion = it.documentVersion + 1,
                currentFileName = name,
                isUntitled = true,
            )
        }
        refreshMeta()
        refreshFiles()
    }

    fun createNewDocument(
        width: Int = settings.defaultCanvas,
        height: Int = settings.defaultCanvas,
    ) {
        scope.launch {
            if (!autoSaveBeforeSwitch()) return@launch
            newDocument(width, height)
        }
    }


    private var textAnchor: IntArray? = null

    private fun beginTextInput(x: Int, y: Int) {
        textAnchor = intArrayOf(x, y)
        _state.update { it.copy(textDialog = TextDialogState(true, "", DEFAULT_TEXT_SIZE_PX)) }
    }

    fun updateTextDialog(text: String, size: Float) {
        _state.update {
            it.copy(textDialog = it.textDialog?.copy(text = text, sizePx = size))
        }
    }

    fun setTextSize(size: Float) {
        val clamped = size.coerceIn(6f, 48f)
        _state.update {
            it.copy(textDialog = it.textDialog?.copy(sizePx = clamped))
        }
    }

    fun dismissTextDialog() = _state.update { it.copy(textDialog = null) }

    /** Pushes one history step for the drawn text; skipped when nothing was painted. */
    fun commitText() {
        val dialog = _state.value.textDialog ?: return
        val anchor = textAnchor ?: return
        if (dialog.text.isNotBlank()) {
            val frame = doc.activeFrameIndex
            val layer = doc.activeLayerIndex
            val before = doc.cel(frame, layer).copyPixels()
            val dirty = TextRenderer.draw(
                doc.activeCel(), dialog.text, anchor[0], anchor[1], _state.value.color, dialog.sizePx,
            )
            if (dirty != null) {
                EditOps.restoreOutsideSelection(
                    doc.activeCel(), dirty, doc.selection, doc.selectionMask, before,
                )
                history.commit(frame, layer, before, dirty, null, doc)
                doc.invalidate()
                refreshMeta()
            }
        }
        _state.update { it.copy(textDialog = null) }
        textAnchor = null
    }


    /** Suspends; lists stored files on IO and publishes them in the remembered order. */
    fun refreshFiles() {
        val generation = ++refreshGeneration
        scope.launch {
            val all = withContext(Dispatchers.IO) {
                fileLock.withLock { internalStore.list().map { it.name } }
            }
            if (generation != refreshGeneration) return@launch
            val order = parseFileOrder(settings.fileOrder)
            val ordered = (order.filter { it in all } + all.filter { it !in order }).distinct()
            _state.update { it.copy(internalFiles = ordered) }
        }
    }

    fun setThemeMode(mode: String) = updateSettings { it.copy(themeMode = mode) }

    fun reorderFiles(newOrder: List<DisplayName>) {
        val known = _state.value.internalFiles
        val merged = (newOrder.filter { it in known } + known.filter { it !in newOrder }).distinct()
        if (merged == known) return
        updateSettings { it.copy(fileOrder = joinFileOrder(merged)) }
        _state.update { it.copy(internalFiles = merged) }
    }

    private fun parseFileOrder(raw: String): List<DisplayName> {
        if (raw.isBlank()) return emptyList()
        val parts = if (raw.contains(ORDER_SEPARATOR)) raw.split(ORDER_SEPARATOR) else raw.split(',')
        return parts.map { it.trim() }.filter { it.isNotEmpty() }.distinct().map(::DisplayName)
    }

    private fun joinFileOrder(order: List<DisplayName>): String =
        order.map { it.value }.filter { it.isNotBlank() }.distinct()
            .joinToString(ORDER_SEPARATOR.toString())

    private fun rewriteFileOrder(transform: (DisplayName) -> DisplayName?) {
        val current = parseFileOrder(settings.fileOrder)
        if (current.isEmpty()) return
        val next = current.mapNotNull(transform)
        if (next == current) return
        updateSettings { it.copy(fileOrder = joinFileOrder(next)) }
    }

    /** Suspends; every file access runs on Dispatchers.IO under fileLock. */
    private suspend fun saveProjectNow(name: DisplayName, writeExternal: Boolean): Boolean {
        val safe = internalStore.safeName(name)
        // Capture the revision before the snapshot so edits made during IO still mark the document dirty.
        val revisionAtSnapshot = doc.revision
        val snapshot = snapshotDocument()
        val existingId = currentFileId
        val outcome = withContext(Dispatchers.IO) {
            fileLock.withLock {
                if (existingId != null) {
                    internalStore.saveInto(snapshot, existingId)
                } else {
                    internalStore.save(snapshot, safe)
                }
            }
        }
        if (!outcome.local) {
            refreshFiles()
            _state.update { it.copy(status = StatusMsg(R.string.msg_export_failed)) }
            return false
        }
        val id = outcome.id
        if (id != null) currentFileId = id
        var display = outcome.displayName ?: safe
        if (id != null && display != safe) {
            val renamed = withContext(Dispatchers.IO) {
                fileLock.withLock { internalStore.setDisplayName(id, safe) }
            }
            if (renamed != null) display = renamed
        }
        val external: Boolean? = if (writeExternal) {
            withContext(Dispatchers.IO) {
                fileLock.withLock { internalStore.writeExternalCopy(snapshot, display) }
            }
        } else {
            null
        }
        savedRevision = revisionAtSnapshot
        rememberLastFile(id)
        refreshFiles()
        _state.update {
            it.copy(
                currentFileName = display,
                isUntitled = false,
                status = when {
                    !writeExternal -> StatusMsg(R.string.msg_saved, listOf(display.value))
                    external == null -> StatusMsg(R.string.msg_saved_no_dir, listOf(display.value))
                    external == false -> StatusMsg(R.string.msg_save_local_only, listOf(display.value))
                    else -> StatusMsg(R.string.msg_saved, listOf(display.value))
                },
            )
        }
        return true
    }

    private fun rememberLastFile(id: FileId?) {
        val value = id?.value.orEmpty()
        if (settings.lastFile == value) return
        updateSettings { it.copy(lastFile = value) }
    }

    /** Deep copy taken before a write so later edits cannot reach the saved bytes. */
    private fun snapshotDocument(): PixelDocument {
        val source = doc
        val copy = PixelDocument(source.width, source.height)
        while (copy.layerCount < source.layerCount) copy.addLayer()
        for (index in 0 until source.layerCount) {
            val from = source.meta(index)
            val to = copy.meta(index)
            to.name = from.name
            to.visible = from.visible
            to.opacity = from.opacity
        }
        while (copy.frameCount < source.frameCount) copy.addFrame()
        for (f in 0 until source.frameCount) {
            copy.setFrameDuration(f, source.frameDuration(f))
            for (l in 0 until minOf(source.layerCount, copy.layerCount)) {
                val src = source.cel(f, l).pixels
                val dst = copy.cel(f, l).pixels
                System.arraycopy(src, 0, dst, 0, minOf(src.size, dst.size))
            }
        }
        copy.restoreStructure(
            groups = source.groups.map {
                LayerGroup(it.id, it.name, it.visible, it.opacity, it.collapsed)
            },
            layerGroupIds = List(source.layerCount) { index -> source.meta(index).groupId },
            tags = source.tags.map { FrameTag(it.name, it.from, it.to) },
        )
        return copy
    }

    fun openInternal(name: DisplayName) {
        scope.launch {
            if (switchToInternal(name, autoSave = true)) flash(R.string.msg_file_opened, name.value)
        }
    }

    private suspend fun switchToInternal(name: DisplayName, autoSave: Boolean): Boolean {
        val opened = withContext(Dispatchers.IO) { fileLock.withLock { internalStore.open(name) } }
        if (opened == null) {
            _state.update { it.copy(status = StatusMsg(R.string.msg_file_corrupt)) }
            refreshFiles()
            return false
        }
        if (autoSave && !autoSaveBeforeSwitch()) return false
        applyImported(opened.document, saved = opened.file)
        return true
    }

    private suspend fun restoreLastFile(remembered: String) {
        val opened = withContext(Dispatchers.IO) {
            fileLock.withLock { internalStore.open(DisplayName(remembered)) }
        }
        if (opened == null) {
            rememberLastFile(null)
            refreshFiles()
            return
        }
        applyImported(opened.document, saved = opened.file)
    }

    fun importDocument(uri: android.net.Uri, formatId: String? = null) {
        scope.launch {
            val fileName = withContext(Dispatchers.IO) { displayNameOf(uri) }
            val opener = CodecRegistry.openerFor(fileName)
                ?: formatId?.let { CodecRegistry.openerForId(it) }
            if (opener == null || !opener.implemented) {
                _state.update { it.copy(status = StatusMsg(R.string.msg_file_failed)) }
                return@launch
            }
            val loaded = try {
                withContext(Dispatchers.IO) {
                    try {
                        app.contentResolver.openInputStream(uri)?.use { opener.open(it) }
                    } catch (tooBig: ImageTooLargeException) {
                        throw tooBig
                    } catch (error: Throwable) {
                        null
                    }
                }
            } catch (tooBig: ImageTooLargeException) {
                flash(R.string.msg_image_too_large, MAX_DOCUMENT_DIMENSION)
                return@launch
            }
            if (loaded == null) {
                flash(R.string.msg_file_corrupt)
                return@launch
            }
            if (!autoSaveBeforeSwitch()) return@launch
            applyImported(loaded, adoptName = baseNameOf(fileName))
            flash(R.string.msg_file_opened, fileName)
        }
    }

    fun exportPngTo(uri: android.net.Uri) {
        scope.launch {
            val frame = doc.activeFrameIndex
            val snapshot = snapshotDocument()
            val ok = withContext(Dispatchers.IO) { imageFiles.exportPngTo(snapshot, frame, uri) }
            _state.update {
                it.copy(
                    status = if (ok) StatusMsg(R.string.msg_export_ok, listOf(uri.lastPathSegment ?: "PNG"))
                    else StatusMsg(R.string.msg_export_failed),
                )
            }
        }
    }

    private suspend fun autoSaveBeforeSwitch(): Boolean {
        if (doc.revision == savedRevision) return true
        if (isBlankDocument()) return true
        return saveProjectNow(_state.value.currentFileName, writeExternal = false)
    }

    /** Best-effort save that survives ViewModel teardown through NonCancellable. */
    fun saveOnExit() {
        if (doc.revision == savedRevision) return
        scope.launch { withContext(NonCancellable) { autoSaveBeforeSwitch() } }
    }

    private fun isBlankDocument(): Boolean {
        for (f in 0 until doc.frameCount) {
            for (l in 0 until doc.layerCount) {
                for (pixel in doc.cel(f, l).pixels) if (pixel != 0) return false
            }
        }
        return true
    }

    /** Suspends; installs a decoded document and resets the saved baseline. */
    private suspend fun applyImported(
        loaded: ImportedDocument,
        saved: InternalFile? = null,
        adoptName: DisplayName? = null,
    ) {
        if (loaded.width !in 1..MAX_DOCUMENT_DIMENSION || loaded.height !in 1..MAX_DOCUMENT_DIMENSION) {
            flash(R.string.msg_image_too_large, MAX_DOCUMENT_DIMENSION)
            return
        }
        val frames = when {
            loaded.frames.isNotEmpty() -> loaded.frames
            loaded.pixels != null -> listOf(listOf(loaded.pixels))
            else -> emptyList()
        }
        if (frames.isEmpty()) {
            flash(R.string.msg_file_corrupt)
            return
        }

        newDocument(loaded.width, loaded.height, clearLastFile = false)

        val layerCount = maxOf(loaded.layerCount, frames.maxOf { it.size }, 1)
        while (doc.layerCount < layerCount) doc.addLayer()
        for (l in 0 until doc.layerCount) {
            val meta = doc.meta(l)
            meta.name = loaded.layerNames.getOrNull(l) ?: meta.name
            meta.visible = loaded.visibleAt(l)
            meta.opacity = loaded.opacityAt(l).coerceIn(0f, 1f)
        }

        while (doc.frameCount < frames.size) doc.addFrame()
        for (f in 0 until minOf(doc.frameCount, frames.size)) {
            val cels = frames[f]
            for (l in 0 until minOf(doc.layerCount, cels.size)) {
                val cel = doc.cel(f, l)
                val src = cels[l]
                System.arraycopy(src, 0, cel.pixels, 0, minOf(src.size, cel.pixels.size))
                cel.markPixelsChanged()
            }
            if (f < loaded.frameDurations.size) doc.setFrameDuration(f, loaded.frameDurations[f])
        }

        doc.restoreStructure(
            groups = loaded.groups,
            layerGroupIds = List(doc.layerCount) { index -> loaded.groupIdAt(index) },
            tags = loaded.tags,
        )

        doc.selectFrame(0)
        doc.selectLayer(0)
        doc.invalidate()
        savedRevision = doc.revision
        currentFileId = saved?.id
        rememberLastFile(saved?.id)
        val displayName = saved?.name ?: adoptName ?: _state.value.currentFileName
        _state.update {
            it.copy(
                stageEpoch = it.stageEpoch + 1,
                currentFileName = displayName,
                isUntitled = saved == null,
            )
        }
        refreshMeta()
        refreshFiles()
    }

    private fun displayNameOf(uri: android.net.Uri): String = runCatching {
        app.contentResolver
            .query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment ?: "import"

    private fun baseNameOf(fileName: String): DisplayName? {
        val base = fileName.substringBeforeLast('.', fileName).trim()
        if (base.isEmpty()) return null
        val safe = internalStore.safeName(DisplayName(base))
        return safe.takeIf { it.value.isNotEmpty() && it.value != InternalFileStore.NAME_PREFIX }
    }

    fun clearStatus() = _state.update { it.copy(status = null) }

    fun showTransientHint(@StringRes id: Int) = flash(id)


    /** Persists settings to disk; every setter above funnels through here. */
    private fun applySettings(transform: (AppSettings) -> AppSettings): AppSettings {
        val next = transform(settings)
        settings = next
        settingsRepository.save(next)
        doc.defaultFrameDurationMs = next.frameDurationMs
        return next
    }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = applySettings(transform)
        _state.update { it.copy(settings = next) }
    }

    private fun flash(@StringRes id: Int, vararg args: Any) {
        _state.update { it.copy(status = StatusMsg(id, args.toList())) }
    }

    /** Rebuilds the UI mirror from the document without touching history. */
    private fun refreshMeta() {
        val layers = doc.layers.mapIndexed { index, meta ->
            LayerUi(
                index = index,
                name = meta.name,
                visible = meta.visible,
                opacity = meta.opacity,
                active = index == doc.activeLayerIndex,
                groupId = meta.groupId,
            )
        }
        val selectedGroupId = _state.value.selectedGroupId?.takeIf { id -> doc.groups.any { it.id == id } }
        val groups = doc.groups.map { group ->
            LayerGroupUi(
                id = group.id,
                name = group.name,
                memberCount = doc.layers.count { it.groupId == group.id },
                selected = group.id == selectedGroupId,
                visible = group.visible,
                opacity = group.opacity,
                collapsed = group.collapsed,
            )
        }
        val frames = (0 until doc.frameCount).map {
            FrameUi(it, it == doc.activeFrameIndex, doc.frameDuration(it))
        }
        val tags = doc.tags.map { tag ->
            FrameTagUi(tag.name, tag.from, tag.to, tag.covers(doc.activeFrameIndex))
        }
        _state.update {
            it.copy(
                layers = layers,
                groups = groups,
                tags = tags,
                frames = frames,
                activeFrame = doc.activeFrameIndex,
                selection = doc.selection,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
                documentWidth = doc.width,
                documentHeight = doc.height,
                isPlaying = playJob != null,
                selectedLayers = it.selectedLayers.filter { index -> index in layers.indices }.toSet(),
                selectedFrames = it.selectedFrames.filter { index -> index in frames.indices }.toSet(),
                selectedGroupId = selectedGroupId,
            )
        }
    }

    override fun onCleared() {
        playJob?.cancel()
        scope.cancel()
        super.onCleared()
    }

    class Factory(private val app: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            EditorViewModel(app) as T
    }

    private companion object {
        const val DEFAULT_BRUSH_SIZE = 1
        const val DEFAULT_TEXT_SIZE_PX = 10f
        const val MAX_PALETTE_UNDO_STEPS = 50
        const val MAX_PALETTE_INSERT = 64
        const val ORDER_SEPARATOR = '\u001F'
    }
}
