package com.pixelin.editor.core.tools.plugin

import com.pixelin.editor.core.IntRect
import com.pixelin.editor.core.document.PixelDocument
import com.pixelin.editor.core.document.PixelLayer
import com.pixelin.editor.core.edit.EditOps
import com.pixelin.editor.core.tools.StrokeEngine
import com.pixelin.editor.core.tools.ToolId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards select-by-color: mask publication, tolerance windows and press/release timing. */
class SelectColorTest {

    private val red = 0xFFFF0000.toInt()
    private val blue = 0xFF0000FF.toInt()
    private val green = 0xFF00FF00.toInt()

    private fun engineFor(doc: PixelDocument): StrokeEngine =
        StrokeEngine(doc).apply { tool = ToolId.SELECT_COLOR }

    /** Matching pixels need not be connected, so the selection is published as a mask. */
    @Test
    fun selectsAllMatchingPixelsAcrossTheWholeLayer() {
        val doc = PixelDocument(8, 8)
        val cel = doc.activeCel()
        for (y in 0 until 8) for (x in 0 until 8) cel.pixels[y * 8 + x] = blue
        for (y in 0..1) for (x in 0..1) cel.pixels[y * 8 + x] = red
        for (y in 6..7) for (x in 6..7) cel.pixels[y * 8 + x] = red

        val engine = engineFor(doc)
        engine.tolerance = 0
        assertTrue(engine.begin(0, 0))
        engine.end()

        val mask = doc.selectionMask
        assertNotNull("应以 mask 选区发布（同色像素不一定连通）", mask)
        assertEquals("两块 2×2 红都要被选中", 8, mask!!.count { it })
        assertTrue("左上红块被选中", mask[0])
        assertTrue("右下红块被选中", mask[7 * 8 + 7])
        assertFalse("蓝像素不应被选中", mask[3 * 8 + 3])
        assertEquals(IntRect(0, 0, 8, 8), doc.selection)
    }

    /** Tolerance is an inclusive per-channel difference, so a gap of exactly N still matches. */
    @Test
    fun toleranceWidensMatchLikeMagicWand() {
        val doc = PixelDocument(4, 1)
        val cel = doc.activeCel()
        cel.pixels[0] = 0xFF808080.toInt()
        cel.pixels[1] = 0xFF848484.toInt() 
        cel.pixels[2] = 0xFF909090.toInt() 
        cel.pixels[3] = 0

        val engine = engineFor(doc)

        engine.tolerance = 0
        assertTrue(engine.begin(0, 0))
        engine.end()
        assertEquals("容差 0 只选完全相同的像素", 1, doc.selectionMask!!.count { it })

        engine.tolerance = 4
        assertTrue(engine.begin(0, 0))
        engine.end()
        assertEquals("容差 4 应当把差 4 的那一格也纳入", 2, doc.selectionMask!!.count { it })

        engine.tolerance = 16
        assertTrue(engine.begin(0, 0))
        engine.end()
        assertEquals("容差 16 再把差 16 的那一格纳入", 3, doc.selectionMask!!.count { it })
    }

    @Test
    fun reportsSampledColorThroughEngineCallback() {
        val doc = PixelDocument(4, 4)
        doc.activeCel().pixels[1 * 4 + 2] = 0xFF112233.toInt()
        val engine = engineFor(doc)
        var sampled = 0
        engine.onSelectionColorSampled = { sampled = it }

        assertTrue(engine.begin(2, 1))
        engine.end()

        assertEquals(0xFF112233.toInt(), sampled)
        assertEquals(0xFF000000.toInt(), engine.color)
    }

    @Test
    fun pressDoesNotTouchSelectionUntilRelease() {
        val doc = PixelDocument(6, 1)
        val cel = doc.activeCel()
        cel.pixels[0] = red
        cel.pixels[1] = red
        cel.pixels[2] = blue
        doc.setSelection(IntRect(0, 0, 1, 1))
        val engine = engineFor(doc)
        engine.tolerance = 0

        assertTrue(engine.begin(2, 0))
        assertEquals("按下时不能改选区", IntRect(0, 0, 1, 1), doc.selection)
        assertNull("按下时也不该发布 mask", doc.selectionMask)

        engine.end()
        assertEquals("松手后按取样色建立选区", IntRect(2, 0, 3, 1), doc.selection)
        assertEquals(1, doc.selectionMask!!.count { it })
    }

    @Test
    fun dragResamplesColorAndReleaseSelectsLastOne() {
        val doc = PixelDocument(6, 1)
        val cel = doc.activeCel()
        for (i in 0 until 6) cel.pixels[i] = if (i < 3) red else blue
        val engine = engineFor(doc)
        engine.tolerance = 0
        val sampled = mutableListOf<Int>()
        engine.onSelectionColorSampled = { sampled += it }

        assertTrue(engine.begin(0, 0))          
        engine.move(4, 0)                       
        assertEquals(listOf(red, blue), sampled)
        assertNull("拖动过程中不该建立选区", doc.selection)

        engine.end()
        assertEquals("松手按最后的蓝色建立选区", IntRect(3, 0, 6, 1), doc.selection)
        val mask = doc.selectionMask!!
        assertFalse(mask[0])
        assertTrue(mask[5])
    }

    @Test
    fun tappingOutsideTheCanvasClearsSelection() {
        val doc = PixelDocument(4, 4)
        doc.activeCel().pixels[0] = red
        val engine = engineFor(doc)

        assertTrue(engine.begin(0, 0))
        engine.end()
        assertNotNull(doc.selection)

        assertTrue(engine.begin(-3, 9))
        engine.end()
        assertNull("点到画布外等于取消选择（与魔棒一致）", doc.selection)
    }

    @Test
    fun selectThenReplaceOnlyTouchesSelectedPixels() {
        val doc = PixelDocument(4, 2)
        val cel = doc.activeCel()
        for (i in 0 until 4) cel.pixels[i] = red
        cel.pixels[4 + 1] = blue
        for (x in 0 until 4) if (x != 1) cel.pixels[4 + x] = red

        val engine = engineFor(doc)
        assertTrue(engine.begin(0, 0))
        engine.end()

        val replaced = EditOps.replaceColor(
            layer = cel,
            rect = doc.selection ?: doc.bounds,
            target = red,
            tolerance = 0,
            replacement = green,
            mask = doc.selectionMask,
        )

        assertEquals("7 个红像素应当全部被替换", 7, replaced)
        assertEquals(green, cel.pixels[0])
        assertEquals("蓝像素不受影响", blue, cel.pixels[4 + 1])
    }

    @Test
    fun replaceColorReportsZeroWhenNothingMatches() {
        val layer = PixelLayer(2, 1)
        layer.pixels[0] = red
        layer.pixels[1] = red

        val replaced = EditOps.replaceColor(
            layer = layer,
            rect = IntRect(0, 0, 2, 1),
            target = blue,
            tolerance = 0,
            replacement = green,
        )

        assertEquals(0, replaced)
        assertEquals(red, layer.pixels[0])
        assertEquals(red, layer.pixels[1])
    }

    /** The mask alone restricts the replace, with no rect selection involved. */
    @Test
    fun replaceColorHonoursMaskEvenWithoutColorSelection() {
        val layer = PixelLayer(4, 1)
        for (i in 0 until 4) layer.pixels[i] = red
        val mask = booleanArrayOf(true, false, true, false)
        val replaced = EditOps.replaceColor(
            layer = layer,
            rect = IntRect(0, 0, 4, 1),
            target = red,
            tolerance = 0,
            replacement = green,
            mask = mask,
        )

        assertEquals(2, replaced)
        assertEquals(green, layer.pixels[0])
        assertEquals("mask 外原样保留", red, layer.pixels[1])
        assertEquals(green, layer.pixels[2])
        assertEquals(red, layer.pixels[3])
    }
}
