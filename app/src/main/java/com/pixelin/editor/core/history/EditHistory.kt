package com.pixelin.editor.core.history

import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.document.PixelDocument
import com.pixelin.editor.core.document.SelectionSnapshot

/** Bounded undo/redo stacks of pixel and selection steps. */
class EditHistory(maxSteps: Int = DEFAULT_MAX_STEPS) {

    private val maxSteps: Int = maxSteps.coerceAtLeast(1)

    /** One undo record; pixel and selection payloads are null when that part did not change. */
    class Step(
        val frameIndex: Int,
        val layerIndex: Int,
        val rect: IntRect? = null,
        val before: IntArray? = null,
        val after: IntArray? = null,
        val selBefore: SelectionSnapshot? = null,
        val selAfter: SelectionSnapshot? = null,
    )

    private val undoStack = ArrayDeque<Step>()
    private val redoStack = ArrayDeque<Step>()
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** Records the change; false (and nothing pushed) when pixels and selection are both unchanged. */
    fun commit(
        frameIndex: Int,
        layerIndex: Int,
        before: IntArray?,
        bounds: IntRect?,
        selBefore: SelectionSnapshot?,
        document: PixelDocument,
    ): Boolean {
        val cel = document.cel(frameIndex, layerIndex)
        val w = cel.width
        val h = cel.height
        val usable = before != null && before.size == cel.pixels.size
        val rect = (bounds ?: IntRect(0, 0, w, h)).clampTo(w, h)
        val pixelsChanged = usable && !rect.isEmpty && !regionEquals(before, cel.pixels, w, rect)
        val selAfter = document.selectionSnapshot()
        val selChanged = selBefore != null && !selBefore.sameAs(selAfter)
        if (!pixelsChanged && !selChanged) return false

        val beforeSlice = if (pixelsChanged) slice(before, w, rect) else null
        val afterSlice = if (pixelsChanged) cel.readRect(rect) else null
        undoStack.addLast(
            Step(
                frameIndex = frameIndex,
                layerIndex = layerIndex,
                rect = if (pixelsChanged) rect else null,
                before = beforeSlice,
                after = afterSlice,
                selBefore = if (selChanged) selBefore else null,
                selAfter = if (selChanged) selAfter else null,
            ),
        )
        while (undoStack.size > maxSteps) undoStack.removeFirst()
        redoStack.clear()
        return true
    }

    fun undo(document: PixelDocument): Boolean {
        val step = undoStack.removeLastOrNull() ?: return false
        document.selectFrame(step.frameIndex)
        document.selectLayer(step.layerIndex)
        applyPixels(document, step, step.before)
        step.selBefore?.let { document.restoreSelection(it) }
        redoStack.addLast(step)
        document.invalidate()
        return true
    }

    fun redo(document: PixelDocument): Boolean {
        val step = redoStack.removeLastOrNull() ?: return false
        document.selectFrame(step.frameIndex)
        document.selectLayer(step.layerIndex)
        applyPixels(document, step, step.after)
        step.selAfter?.let { document.restoreSelection(it) }
        undoStack.addLast(step)
        document.invalidate()
        return true
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }


    private fun slice(src: IntArray, w: Int, r: IntRect): IntArray {
        val out = IntArray(r.width * r.height)
        for (y in 0 until r.height) {
            System.arraycopy(src, (r.top + y) * w + r.left, out, y * r.width, r.width)
        }
        return out
    }

    private fun applyPixels(document: PixelDocument, step: Step, data: IntArray?) {
        val rect = step.rect ?: return
        val payload = data ?: return
        if (payload.size != rect.width * rect.height) return
        document.cel(step.frameIndex, step.layerIndex).writeRect(rect, payload)
    }

    private fun regionEquals(a: IntArray, b: IntArray, w: Int, r: IntRect): Boolean {
        for (y in r.top until r.bottom) {
            val row = y * w
            for (x in r.left until r.right) {
                val i = row + x
                if (a[i] != b[i]) return false
            }
        }
        return true
    }

    companion object {
        const val DEFAULT_MAX_STEPS = 24
    }
}
