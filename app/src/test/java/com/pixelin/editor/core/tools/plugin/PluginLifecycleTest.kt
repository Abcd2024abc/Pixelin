package com.pixelin.editor.core.tools.plugin

import com.pixelin.editor.core.document.PixelDocument
import com.pixelin.editor.core.document.PixelLayer
import com.pixelin.editor.core.tools.StrokeEngine
import com.pixelin.editor.core.tools.ToolId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression guard: a new iso plane composites over the previous one instead of erasing it. */
class PluginLifecycleTest {

    private val ink = 0xFF000000.toInt()

    private fun PixelLayer.inkPixels(): Set<Int> {
        val out = HashSet<Int>()
        pixels.forEachIndexed { i, c -> if (c != 0) out += i }
        return out
    }

    private fun PixelLayer.countInk(): Int = pixels.count { it != 0 }

    private fun context(layer: PixelLayer) = StrokeContext(
        layer = layer,
        color = ink,
        secondaryColor = 0xFFFFFFFF.toInt(),
        brushSize = 1,
        shapeFilled = false,
        perfectPixel = true,
    )

    @Test
    fun isoPlaneDoesNotErasePreviousPlane() {
        val layer = PixelLayer(64, 64)
        val ctx = context(layer)
        val plugin = IsoPlanePlugin()

        fun gesture(sx: Int, sy: Int, ex: Int, ey: Int) {
            ctx.baseSnapshot = layer.copyPixels()
            plugin.begin(ctx, sx, sy)
            plugin.move(ctx, ex, ey)
            plugin.end()
        }

        gesture(10, 10, 30, 20)
        gesture(31, 20, 35, 24)
        val plane1 = layer.inkPixels()
        assertTrue("第一块底面没画出东西", plane1.isNotEmpty())

        gesture(12, 12, 32, 22)
        gesture(33, 22, 37, 26)

        val lost = plane1.filter { layer.pixels[it] == 0 }
        assertEquals("第二块底面把第一块擦掉了 ${lost.size} 个像素", 0, lost.size)
    }

    // Spray density is bounded, so the press count is a range rather than an exact number.
    @Test
    fun sprayPressScattersInsteadOfSolidStamp() {
        val doc = PixelDocument(32, 32)
        val engine = StrokeEngine(doc)
        engine.tool = ToolId.SPRAY
        engine.brushSize = 6
        engine.color = ink

        assertTrue(engine.begin(16, 16))
        val afterPress = doc.activeCel().countInk()

        assertTrue("按下应该是散点而不是实心点，实际 $afterPress 格", afterPress in 1..12)

        engine.move(20, 16)
        val afterFirstMove = doc.activeCel().countInk()
        assertTrue("第一个 move 没有喷出新的点", afterFirstMove > afterPress)
        engine.end()
    }

    @Test
    fun penPressStillStampsFullBrush() {
        val doc = PixelDocument(32, 32)
        val engine = StrokeEngine(doc)
        engine.tool = ToolId.PEN
        engine.brushSize = 4
        engine.color = ink

        assertTrue(engine.begin(16, 16))
        assertEquals(16, doc.activeCel().countInk()) 
        engine.end()
    }
}
