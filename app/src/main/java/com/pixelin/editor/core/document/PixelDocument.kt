package com.pixelin.editor.core.document

import android.graphics.Bitmap
import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.render.ColorBlend

/** Frame duration plus one cel per layer, index-aligned with the document layers. */
class PixelFrame(
    var durationMs: Int = DEFAULT_DURATION_MS,
    val cels: MutableList<PixelLayer> = mutableListOf(),
) {
    constructor(celCount: Int, width: Int, height: Int, durationMs: Int = DEFAULT_DURATION_MS) :
        this(durationMs) {
        repeat(celCount) { cels += PixelLayer(width, height) }
    }

    fun copyCels(): PixelFrame {
        val frame = PixelFrame(durationMs)
        cels.forEach { src ->
            val dst = PixelLayer(src.width, src.height)
            src.pixels.copyInto(dst.pixels)
            dst.markPixelsChanged()
            frame.cels += dst
        }
        return frame
    }

    companion object {
        const val DEFAULT_DURATION_MS = 120
    }
}

/** Frozen selection state used to restore the selection on undo and redo. */
data class SelectionSnapshot(
    val rect: IntRect?,
    val mask: BooleanArray?,
    val isRect: Boolean,
) {
    fun sameAs(other: SelectionSnapshot?): Boolean {
        if (other == null) return false
        if (rect != other.rect) return false
        if (isRect != other.isRect) return false
        val a = mask
        val b = other.mask
        if (a == null || b == null) return a == null && b == null
        if (a.size != b.size) return false
        for (i in a.indices) if (a[i] != b[i]) return false
        return true
    }
}

/** Layer/frame grid with selection, groups and tags; mutations bump revision and fire onChanged. */
class PixelDocument(
    val width: Int,
    val height: Int,
) {
    private val _layers = mutableListOf(LayerMeta("Layer 1"))
    private val _frames = mutableListOf(PixelFrame(1, width, height))
    private val _groups = mutableListOf<LayerGroup>()
    private val _tags = mutableListOf<FrameTag>()
    private var nextGroupId = 1
    var activeLayerIndex: Int = 0
        private set
    var activeFrameIndex: Int = 0
        private set

    var selection: IntRect? = null
        private set

    var selectionMask: BooleanArray? = null
        private set

    var selectionIsRect: Boolean = true
        private set

    var selectionDirty: IntRect? = null
        private set
    var selectionDirtyRevision: Int = -1
        private set

    var selectionRevision: Int = 0
        private set

    var revision: Int = 0
        private set

    var onChanged: ((IntRect) -> Unit)? = null
    var defaultFrameDurationMs: Int = PixelFrame.DEFAULT_DURATION_MS
    val layers: List<LayerMeta> get() = _layers
    val frames: List<PixelFrame> get() = _frames
    val groups: List<LayerGroup> get() = _groups
    val tags: List<FrameTag> get() = _tags
    val frameCount: Int get() = _frames.size
    val layerCount: Int get() = _layers.size
    val bounds: IntRect get() = IntRect(0, 0, width, height)


    fun setSelection(rect: IntRect?) {
        val clamped = rect?.clampTo(width, height)?.takeUnless { it.isEmpty }
        selection = clamped
        selectionMask = null
        selectionIsRect = true
        selectionDirty = null
        notifySelectionChanged(clamped ?: bounds)
    }

    /** Applies a per-pixel mask; a mask whose length is not width*height clears the selection. */
    fun setSelectionMask(mask: BooleanArray?, bounds: IntRect?, dirty: IntRect? = null) {
        val clamped = bounds?.clampTo(width, height)?.takeUnless { it.isEmpty }
        val safeMask = mask?.takeIf { it.size == width * height }
        if (mask != null && safeMask == null) {
            selection = null
            selectionMask = null
            selectionIsRect = true
            selectionDirty = null
            notifySelectionChanged(clamped ?: this.bounds)
            return
        }
        selection = clamped
        selectionMask = if (clamped == null) null else safeMask
        selectionIsRect = selectionMask == null
        selectionDirty = if (clamped == null) null else dirty?.clampTo(width, height)
        notifySelectionChanged(clamped ?: this.bounds)
    }

    fun selectionSnapshot(): SelectionSnapshot =
        SelectionSnapshot(selection, selectionMask?.copyOf(), selectionIsRect)

    fun restoreSelection(snapshot: SelectionSnapshot) {
        val rect = snapshot.rect
        if (rect == null) {
            setSelection(null)
        } else if (snapshot.isRect || snapshot.mask == null) {
            setSelection(rect)
        } else {
            setSelectionMask(snapshot.mask.copyOf(), rect)
        }
    }

    private fun notifySelectionChanged(rect: IntRect) {
        selectionRevision += 1
        selectionDirtyRevision = selectionRevision
        onChanged?.invoke(rect)
    }


    fun meta(index: Int): LayerMeta = _layers[index.coerceIn(0, _layers.lastIndex)]

    fun cel(frame: Int, layer: Int): PixelLayer {
        val f = _frames[frame.coerceIn(0, _frames.lastIndex)]
        return f.cels[layer.coerceIn(0, f.cels.lastIndex)]
    }

    fun activeCel(): PixelLayer = cel(activeFrameIndex, activeLayerIndex)

    fun selectLayer(index: Int) {
        activeLayerIndex = index.coerceIn(0, _layers.lastIndex)
        notifyViewChanged()
    }

    fun selectFrame(index: Int) {
        activeFrameIndex = index.coerceIn(0, _frames.lastIndex)
        notifyViewChanged()
    }


    fun addLayer(name: String = defaultLayerName()): LayerMeta {
        val groupId = _layers.getOrNull(activeLayerIndex)?.groupId ?: 0
        _layers += LayerMeta(name, groupId = groupId)
        _frames.forEach { it.cels += PixelLayer(width, height) }
        activeLayerIndex = _layers.lastIndex
        invalidate()
        return _layers.last()
    }

    fun duplicateActiveLayer(): LayerMeta {
        val sourceIndex = activeLayerIndex
        val src = _layers[sourceIndex]
        val copy = LayerMeta("${src.name} copy", src.visible, src.opacity, src.groupId)
        _layers.add(copy)
        _frames.forEach { frame ->
            val srcCel = frame.cels[sourceIndex]
            val dst = PixelLayer(width, height)
            srcCel.pixels.copyInto(dst.pixels)
            dst.markPixelsChanged()
            frame.cels += dst
        }
        activeLayerIndex = _layers.lastIndex
        invalidate()
        return copy
    }

    fun removeLayer(index: Int): Boolean {
        if (_layers.size <= 1) return false
        val safe = index.coerceIn(0, _layers.lastIndex)
        val groupId = _layers[safe].groupId
        _layers.removeAt(safe)
        _frames.forEach { it.cels.removeAt(safe.coerceAtMost(it.cels.lastIndex)) }
        activeLayerIndex = when {
            safe < activeLayerIndex -> activeLayerIndex - 1
            else -> activeLayerIndex.coerceAtMost(_layers.lastIndex)
        }
        dropGroupIfEmpty(groupId)
        invalidate()
        return true
    }

    fun renameLayer(index: Int, name: String): Boolean {
        val safe = index.coerceIn(0, _layers.lastIndex)
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        _layers[safe].name = trimmed
        invalidate()
        return true
    }

    fun moveLayer(from: Int, to: Int): Boolean {
        val safeFrom = from.coerceIn(0, _layers.lastIndex)
        val safeTo = to.coerceIn(0, _layers.lastIndex)
        if (safeFrom == safeTo) return false
        val movedActive = activeLayerIndex == safeFrom
        _layers.add(safeTo, _layers.removeAt(safeFrom))
        _frames.forEach { frame ->
            val cel = frame.cels.removeAt(safeFrom.coerceAtMost(frame.cels.lastIndex))
            frame.cels.add(safeTo.coerceAtMost(frame.cels.size), cel)
        }
        activeLayerIndex = when {
            movedActive -> safeTo
            safeFrom < activeLayerIndex && safeTo >= activeLayerIndex -> activeLayerIndex - 1
            safeFrom > activeLayerIndex && safeTo <= activeLayerIndex -> activeLayerIndex + 1
            else -> activeLayerIndex
        }
        invalidate()
        return true
    }


    fun metaGroupId(index: Int): Int = meta(index).groupId

    fun group(id: Int): LayerGroup? = _groups.firstOrNull { it.id == id }

    /** Groups the valid layer indices and moves them together; null when no index is valid. */
    fun createGroup(name: String, members: Collection<Int>): LayerGroup? {
        val valid = members.filter { it in _layers.indices }.distinct().sorted()
        if (valid.isEmpty()) return null
        val fallback = "Group $nextGroupId"
        val group = LayerGroup(nextGroupId++, name.trim().ifEmpty { fallback })
        _groups += group

        val memberSet = valid.toSet()
        val anchor = valid.last()
        val others = _layers.indices.filter { it !in memberSet }
        val order = others.filter { it < anchor } + valid + others.filter { it > anchor }
        reorderLayers(order)

        val start = others.count { it < anchor }
        for (offset in valid.indices) _layers[start + offset].groupId = group.id
        invalidate()
        return group
    }

    private fun reorderLayers(order: List<Int>) {
        if (order.size != _layers.size) return
        val oldMetas = _layers.toList()
        val activeMeta = oldMetas.getOrNull(activeLayerIndex)
        _layers.clear()
        _layers += order.map { oldMetas[it] }
        _frames.forEach { frame ->
            val oldCels = frame.cels.toList()
            frame.cels.clear()
            frame.cels += order.mapNotNull { oldCels.getOrNull(it) }
        }
        activeLayerIndex = activeMeta?.let { meta -> _layers.indexOfFirst { it === meta } }
            ?.takeIf { it >= 0 } ?: 0
    }

    fun dissolveGroup(id: Int): Boolean {
        if (id == 0 || _groups.none { it.id == id }) return false
        _layers.forEach { if (it.groupId == id) it.groupId = 0 }
        _groups.removeAll { it.id == id }
        invalidate()
        return true
    }

    fun renameGroup(id: Int, name: String): Boolean {
        val group = group(id) ?: return false
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        group.name = trimmed
        invalidate()
        return true
    }

    fun setGroupVisible(id: Int, visible: Boolean): Boolean {
        val group = group(id) ?: return false
        group.visible = visible
        invalidate()
        return true
    }

    fun setGroupOpacity(id: Int, opacity: Float): Boolean {
        val group = group(id) ?: return false
        group.opacity = opacity.coerceIn(0f, 1f)
        invalidate()
        return true
    }

    fun setGroupCollapsed(id: Int, collapsed: Boolean): Boolean {
        val group = group(id) ?: return false
        if (group.collapsed == collapsed) return false
        group.collapsed = collapsed
        notifyViewChanged()
        return true
    }

    /** False when the layer or its group is hidden or fully transparent. */
    fun effectiveVisible(index: Int): Boolean {
        val meta = meta(index)
        if (!meta.visible || meta.opacity <= 0f) return false
        val group = group(meta.groupId) ?: return true
        return group.visible && group.opacity > 0f
    }

    fun effectiveOpacity(index: Int): Float {
        val meta = meta(index)
        val group = group(meta.groupId) ?: return meta.opacity.coerceIn(0f, 1f)
        return (meta.opacity * group.opacity).coerceIn(0f, 1f)
    }

    private fun dropGroupIfEmpty(groupId: Int) {
        if (groupId == 0) return
        if (_layers.any { it.groupId == groupId }) return
        _groups.removeAll { it.id == groupId }
    }

    fun setLayerVisible(index: Int, visible: Boolean) {
        meta(index).visible = visible
        invalidate()
    }

    fun setLayerOpacity(index: Int, opacity: Float) {
        meta(index).opacity = opacity.coerceIn(0f, 1f)
        invalidate()
    }

    /** Flattens the active layer into the one below at its opacity; false on the bottom layer. */
    fun mergeDown(): Boolean {
        if (activeLayerIndex == 0) return false
        val upper = activeLayerIndex
        val lower = upper - 1
        val upperMeta = meta(upper)
        val factor = (upperMeta.opacity.coerceIn(0f, 1f) * 255).toInt()
        _frames.forEach { frame ->
            val dst = frame.cels[lower].pixels
            val src = frame.cels[upper].pixels
            for (i in dst.indices) {
                val s = src[i]
                if ((s ushr 24) == 0) continue
                dst[i] = ColorBlend.sourceOver(dst[i], scaleAlpha(s, factor))
            }
            frame.cels[lower].markPixelsChanged()
            frame.cels.removeAt(upper)
        }
        _layers.removeAt(upper)
        dropGroupIfEmpty(upperMeta.groupId)
        activeLayerIndex = lower
        invalidate()
        return true
    }

    fun clearActiveLayer() {
        activeCel().clear(0)
        invalidate()
    }


    fun addFrame(duplicate: Boolean = false, durationMs: Int = defaultFrameDurationMs): Int {
        val frame = if (duplicate) {
            _frames[activeFrameIndex].copyCels()
        } else {
            PixelFrame(_layers.size, width, height, durationMs)
        }
        val insertAt = (activeFrameIndex + 1).coerceIn(0, _frames.size)
        _frames.add(insertAt, frame)
        shiftTagsForInsert(insertAt)
        activeFrameIndex = insertAt
        invalidate()
        return activeFrameIndex
    }

    fun moveFrame(from: Int, to: Int): Boolean {
        val safeFrom = from.coerceIn(0, _frames.lastIndex)
        val safeTo = to.coerceIn(0, _frames.lastIndex)
        if (safeFrom == safeTo) return false
        val movedActive = activeFrameIndex == safeFrom
        _frames.add(safeTo, _frames.removeAt(safeFrom))
        shiftTagsForRemove(safeFrom)
        shiftTagsForInsert(safeTo)
        activeFrameIndex = when {
            movedActive -> safeTo
            safeFrom < activeFrameIndex && safeTo >= activeFrameIndex -> activeFrameIndex - 1
            safeFrom > activeFrameIndex && safeTo <= activeFrameIndex -> activeFrameIndex + 1
            else -> activeFrameIndex
        }
        invalidate()
        return true
    }

    fun removeFrame(index: Int = activeFrameIndex): Boolean {
        if (_frames.size <= 1) return false
        val safe = index.coerceIn(0, _frames.lastIndex)
        _frames.removeAt(safe)
        shiftTagsForRemove(safe)
        activeFrameIndex = when {
            safe < activeFrameIndex -> activeFrameIndex - 1
            else -> activeFrameIndex.coerceAtMost(_frames.lastIndex)
        }
        invalidate()
        return true
    }


    fun tagAt(frame: Int): FrameTag? = _tags.firstOrNull { it.covers(frame) }

    fun tag(name: String): FrameTag? = _tags.firstOrNull { it.name == name }

    fun addTag(name: String, from: Int, to: Int): FrameTag? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        if (_tags.any { it.name == trimmed }) return null
        val a = from.coerceIn(0, _frames.lastIndex)
        val b = to.coerceIn(0, _frames.lastIndex)
        val tag = FrameTag(trimmed, minOf(a, b), maxOf(a, b))
        _tags += tag
        _tags.sortBy { it.from }
        invalidate()
        return tag
    }

    fun renameTag(oldName: String, newName: String): Boolean {
        val tag = tag(oldName) ?: return false
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed != oldName && _tags.any { it.name == trimmed }) return false
        tag.name = trimmed
        invalidate()
        return true
    }

    fun setTagRange(name: String, from: Int, to: Int): Boolean {
        val tag = tag(name) ?: return false
        val a = from.coerceIn(0, _frames.lastIndex)
        val b = to.coerceIn(0, _frames.lastIndex)
        val lo = minOf(a, b)
        val hi = maxOf(a, b)
        if (tag.from == lo && tag.to == hi) return false
        tag.from = lo
        tag.to = hi
        _tags.sortWith(compareBy<FrameTag> { it.from }.thenBy { if (it === tag) 0 else 1 })
        invalidate()
        return true
    }

    fun removeTag(name: String): Boolean {
        val removed = _tags.removeAll { it.name == name }
        if (removed) invalidate()
        return removed
    }

    private fun shiftTagsForInsert(at: Int) {
        _tags.forEach { tag ->
            if (tag.from >= at) tag.from += 1
            if (tag.to >= at) tag.to += 1
        }
    }

    /** Shifts tag ranges after a frame removal and drops tags left with an empty range. */
    private fun shiftTagsForRemove(at: Int) {
        _tags.forEach { tag ->
            if (tag.from > at) tag.from -= 1
            if (tag.to >= at) tag.to -= 1
        }
        _tags.removeAll { it.to < it.from }
        _tags.forEach { if (it.from < 0) it.from = 0 }
    }

    fun restoreStructure(
        groups: List<LayerGroup>,
        layerGroupIds: List<Int>,
        tags: List<FrameTag>,
    ) {
        _groups.clear()
        groups.forEach { group -> if (_groups.none { it.id == group.id }) _groups += group }
        nextGroupId = (_groups.maxOfOrNull { it.id } ?: 0) + 1
        _layers.forEachIndexed { index, meta ->
            val id = layerGroupIds.getOrNull(index) ?: 0
            meta.groupId = if (_groups.any { it.id == id }) id else 0
        }
        _tags.clear()
        tags.forEach { tag ->
            val name = tag.name.trim()
            if (name.isEmpty()) return@forEach
            val from = tag.from.coerceIn(0, _frames.lastIndex)
            val to = tag.to.coerceIn(0, _frames.lastIndex)
            if (_tags.any { it.name == name }) return@forEach
            _tags += FrameTag(name, minOf(from, to), maxOf(from, to))
        }
        _tags.sortBy { it.from }
    }

    fun frameDuration(index: Int): Int = _frames[index.coerceIn(0, _frames.lastIndex)].durationMs

    fun setFrameDuration(index: Int, ms: Int) {
        val safe = index.coerceIn(0, _frames.lastIndex)
        _frames[safe].durationMs = ms.coerceIn(MIN_FRAME_DURATION_MS, MAX_FRAME_DURATION_MS)
        invalidate()
    }

    fun setAllFrameDurations(ms: Int) {
        val value = ms.coerceIn(MIN_FRAME_DURATION_MS, MAX_FRAME_DURATION_MS)
        _frames.forEach { it.durationMs = value }
        invalidate()
    }

    fun totalDurationMs(): Int = _frames.sumOf { it.durationMs }


    private fun scaleAlpha(color: Int, factor: Int): Int {
        val a = ((color ushr 24) * factor) / 255
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    /** Flattens visible layers bottom-to-top into one width*height ARGB buffer. */
    fun compositePixels(frameIndex: Int = activeFrameIndex): IntArray {
        val out = IntArray(width * height)
        val frame = _frames[frameIndex.coerceIn(0, _frames.lastIndex)]
        frame.cels.forEachIndexed { index, cel ->
            if (_layers.getOrNull(index) == null) return@forEachIndexed
            if (!effectiveVisible(index)) return@forEachIndexed
            val factor = (effectiveOpacity(index) * 255).toInt()
            val src = cel.pixels
            for (i in out.indices) {
                val s = src[i]
                if ((s ushr 24) == 0) continue
                out[i] = ColorBlend.sourceOver(out[i], scaleAlpha(s, factor))
            }
        }
        return out
    }

    fun compositeColorAt(x: Int, y: Int, frameIndex: Int = activeFrameIndex): Int {
        if (x !in 0 until width || y !in 0 until height) return 0
        var result = 0
        val frame = _frames[frameIndex.coerceIn(0, _frames.lastIndex)]
        frame.cels.forEachIndexed { index, cel ->
            if (_layers.getOrNull(index) == null) return@forEachIndexed
            if (!effectiveVisible(index)) return@forEachIndexed
            val s = cel.pixels[y * width + x]
            if ((s ushr 24) == 0) return@forEachIndexed
            val factor = (effectiveOpacity(index) * 255).toInt()
            result = ColorBlend.sourceOver(result, scaleAlpha(s, factor))
        }
        return result
    }

    fun exportBitmap(frameIndex: Int = activeFrameIndex): Bitmap =
        Bitmap.createBitmap(compositePixels(frameIndex), width, height, Bitmap.Config.ARGB_8888)


    fun invalidate(rect: IntRect = bounds) {
        revision += 1
        onChanged?.invoke(rect)
    }

    private fun notifyViewChanged() {
        onChanged?.invoke(bounds)
    }

    private fun defaultLayerName(): String {
        val used = _layers.mapTo(HashSet()) { it.name }
        var n = _layers.size + 1
        while (used.contains("Layer $n")) n++
        return "Layer $n"
    }

    private companion object {
        const val MIN_FRAME_DURATION_MS = 20
        const val MAX_FRAME_DURATION_MS = 5000
    }
}
