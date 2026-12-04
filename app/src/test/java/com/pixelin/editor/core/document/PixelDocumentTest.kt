package com.pixelin.editor.core.document

import com.pixelin.editor.core.IntRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards layer, frame, tag and group index bookkeeping plus selection publication. */
class PixelDocumentTest {

    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()


    @Test
    fun removeLayerBelowActiveKeepsSameLayerActive() {
        val doc = PixelDocument(4, 4)
        doc.addLayer("B")
        doc.addLayer("C")            
        doc.selectLayer(2)

        assertTrue(doc.removeLayer(0))

        assertEquals(1, doc.activeLayerIndex)
        assertEquals("C", doc.meta(doc.activeLayerIndex).name)
    }

    @Test
    fun removeLayerAboveActiveKeepsActive() {
        val doc = PixelDocument(4, 4)
        doc.addLayer("B")
        doc.selectLayer(0)

        assertTrue(doc.removeLayer(1))

        assertEquals(0, doc.activeLayerIndex)
        assertEquals("Layer 1", doc.meta(0).name)
    }

    @Test
    fun cannotRemoveLastLayer() {
        val doc = PixelDocument(4, 4)
        assertFalse(doc.removeLayer(0))
        assertEquals(1, doc.layerCount)
    }

    @Test
    fun duplicateLayerCopiesPixelsAndGroup() {
        val doc = PixelDocument(2, 2)
        doc.addLayer("B")
        val group = doc.createGroup("G", listOf(1))!!
        doc.cel(0, 1).pixels[0] = black
        doc.selectLayer(1)

        val copy = doc.duplicateActiveLayer()

        assertEquals(group.id, copy.groupId)
        assertEquals("B copy", copy.name)
        assertEquals(black, doc.cel(0, doc.layerCount - 1).pixels[0])
        assertEquals(doc.layerCount - 1, doc.activeLayerIndex)
    }

    @Test
    fun moveLayerKeepsActiveLayerAttached() {
        val doc = PixelDocument(4, 4)
        doc.addLayer("B")            
        doc.selectLayer(0)

        assertTrue(doc.moveLayer(0, 1))   

        assertEquals(1, doc.activeLayerIndex)
        assertEquals("Layer 1", doc.meta(1).name)
        assertEquals("B", doc.meta(0).name)
    }

    @Test
    fun newLayerNameAvoidsCollision() {
        val doc = PixelDocument(4, 4)
        doc.addLayer("Layer 3")       
        doc.addLayer()                
        val names = doc.layers.map { it.name }
        assertEquals(names.size, names.distinct().size)
    }

    @Test
    fun addLayerInheritsCurrentGroup() {
        val doc = PixelDocument(4, 4)
        doc.addLayer("B")
        val group = doc.createGroup("G", listOf(1))!!
        doc.selectLayer(1)

        val added = doc.addLayer("C")

        assertEquals(group.id, added.groupId)
    }


    @Test
    fun removeFrameBelowActiveKeepsSameFrameActive() {
        val doc = PixelDocument(2, 2)
        doc.addFrame()               
        doc.addFrame()               
        doc.selectFrame(2)
        doc.setFrameDuration(2, 500)

        assertTrue(doc.removeFrame(0))

        assertEquals(1, doc.activeFrameIndex)
        assertEquals(500, doc.frameDuration(doc.activeFrameIndex))
    }

    @Test
    fun cannotRemoveLastFrame() {
        val doc = PixelDocument(2, 2)
        assertFalse(doc.removeFrame())
    }

    @Test
    fun addFrameDuplicatesPixelsAndDuration() {
        val doc = PixelDocument(2, 1)
        doc.setFrameDuration(0, 320)
        doc.cel(0, 0).pixels[0] = black

        doc.addFrame(duplicate = true)

        assertEquals(1, doc.activeFrameIndex)
        assertEquals(320, doc.frameDuration(1))
        assertEquals(black, doc.cel(1, 0).pixels[0])
    }

    @Test
    fun newFrameUsesDefaultDuration() {
        val doc = PixelDocument(2, 2)
        doc.defaultFrameDurationMs = 777
        doc.addFrame()
        assertEquals(777, doc.frameDuration(doc.activeFrameIndex))
    }


    @Test
    fun tagShiftsWhenFrameInsertedBeforeIt() {
        val doc = PixelDocument(2, 2)
        doc.addFrame()
        doc.addFrame()                       
        doc.addTag("walk", 1, 2)
        doc.selectFrame(0)

        doc.addFrame()                       

        val tag = doc.tag("walk")!!
        assertEquals(2, tag.from)
        assertEquals(3, tag.to)
    }

    @Test
    fun tagShrinksWhenFrameRemovedInsideIt() {
        val doc = PixelDocument(2, 2)
        doc.addFrame()
        doc.addFrame()
        doc.addTag("walk", 1, 2)

        doc.removeFrame(1)

        val tag = doc.tag("walk")!!
        assertEquals(1, tag.from)
        assertEquals(1, tag.to)
    }

    @Test
    fun tagDroppedWhenItsWholeRangeDisappears() {
        val doc = PixelDocument(2, 2)
        doc.addFrame()
        doc.addTag("single", 1, 1)

        doc.removeFrame(1)

        assertNull(doc.tag("single"))
        assertTrue(doc.tags.isEmpty())
    }

    @Test
    fun tagsStaySortedByFromAfterRangeEdit() {
        val doc = PixelDocument(2, 2)
        doc.addFrame()
        doc.addFrame()                       
        doc.addTag("a", 0, 0)
        doc.addTag("b", 2, 2)

        assertTrue(doc.setTagRange("b", 0, 0))
        assertEquals(listOf("b", "a"), doc.tags.map { it.name })
    }

    @Test
    fun setTagRangeClampsAndSwapsBounds() {
        val doc = PixelDocument(2, 2)
        doc.addFrame()
        doc.addFrame()                       
        doc.addTag("t", 0, 1)

        assertTrue(doc.setTagRange("t", 99, -5))

        val tag = doc.tag("t")!!
        assertEquals(0, tag.from)
        assertEquals(2, tag.to)
        assertFalse(doc.setTagRange("t", -1, 99))
    }

    @Test
    fun duplicateTagNamesAreRejected() {
        val doc = PixelDocument(2, 2)
        assertTrue(doc.addTag("a", 0, 0) != null)
        assertNull(doc.addTag("a", 0, 0))
        assertNull(doc.addTag("   ", 0, 0))
    }


    @Test
    fun groupVisibilityAndOpacityMultiply() {
        val doc = PixelDocument(2, 2)
        doc.addLayer("B")
        val group = doc.createGroup("G", listOf(0, 1))!!
        doc.setLayerOpacity(0, 0.5f)
        doc.setGroupOpacity(group.id, 0.5f)

        assertEquals(0.25f, doc.effectiveOpacity(0), 0.0001f)
        assertTrue(doc.effectiveVisible(0))

        doc.setGroupVisible(group.id, false)
        assertFalse(doc.effectiveVisible(0))
        doc.setGroupVisible(group.id, true)
        assertTrue(doc.effectiveVisible(0))
        assertEquals(0.5f, doc.meta(0).opacity, 0.0001f)
    }

    @Test
    fun dissolvingGroupReturnsMembersToRoot() {
        val doc = PixelDocument(2, 2)
        val group = doc.createGroup("G", listOf(0))!!
        assertTrue(doc.dissolveGroup(group.id))
        assertEquals(0, doc.meta(0).groupId)
        assertNull(doc.group(group.id))
        assertFalse(doc.dissolveGroup(0))
    }

    @Test
    fun removingLastMemberDropsGroup() {
        val doc = PixelDocument(2, 2)
        doc.addLayer("B")
        val group = doc.createGroup("G", listOf(1))!!
        doc.removeLayer(1)
        assertNull(doc.group(group.id))
    }

    /** Merging is a blend, so the result is asserted as a tolerance range, not a byte. */
    @Test
    fun mergeDownComposesUpperOpacityIntoLower() {
        val doc = PixelDocument(1, 1)
        doc.addLayer("B")
        doc.selectLayer(1)
        doc.setLayerOpacity(1, 0.5f)
        doc.cel(0, 0).pixels[0] = black          
        doc.cel(0, 1).pixels[0] = white          

        assertTrue(doc.mergeDown())

        assertEquals(1, doc.layerCount)
        val merged = doc.cel(0, 0).pixels[0]
        val r = (merged shr 16) and 0xFF
        assertTrue("合并结果应介于黑白之间，实际 r=$r", r in 120..135)
        assertFalse(doc.mergeDown())             
    }


    @Test
    fun rectSelectionHasNoMask() {
        val doc = PixelDocument(10, 10)
        doc.setSelection(IntRect(1, 1, 5, 5))

        assertEquals(IntRect(1, 1, 5, 5), doc.selection)
        assertNull(doc.selectionMask)
        assertTrue(doc.selectionIsRect)
    }

    @Test
    fun rectSelectionIsClampedAndEmptyBecomesNull() {
        val doc = PixelDocument(10, 10)
        doc.setSelection(IntRect(-5, -5, 100, 100))
        assertEquals(IntRect(0, 0, 10, 10), doc.selection)

        doc.setSelection(IntRect(20, 20, 30, 30))
        assertNull(doc.selection)
    }

    /** A mask that does not match the area size is dropped whole, never partially applied. */
    @Test
    fun maskSelectionWithWrongSizeIsIgnored() {
        val doc = PixelDocument(4, 4)
        doc.setSelectionMask(BooleanArray(3), IntRect(0, 0, 2, 2))
        assertNull(doc.selection)
        assertNull(doc.selectionMask)
    }

    /** Selection edits bump only selectionRevision, so rendered content and undo stay clean. */
    @Test
    fun selectionChangesDoNotTouchContentRevision() {
        val doc = PixelDocument(4, 4)
        val revision = doc.revision

        doc.setSelection(IntRect(0, 0, 2, 2))

        assertEquals(revision, doc.revision)
        assertTrue(doc.selectionRevision > 0)
    }

    /** Selection undo depends on this: restore must reproduce the mask bit for bit. */
    @Test
    fun selectionSnapshotRoundTripsMask() {
        val doc = PixelDocument(4, 4)
        val mask = BooleanArray(16) { it % 2 == 0 }
        doc.setSelectionMask(mask, IntRect(0, 0, 4, 4))
        val snapshot = doc.selectionSnapshot()

        doc.setSelection(null)
        doc.restoreSelection(snapshot)

        assertEquals(IntRect(0, 0, 4, 4), doc.selection)
        assertFalse(doc.selectionIsRect)
        assertEquals(mask.toList(), doc.selectionMask!!.toList())
    }


    /** Restore filters duplicate groups, dangling ids and blank tag names. */
    @Test
    fun restoreStructureDropsInvalidGroupIdsAndTags() {
        val doc = PixelDocument(2, 2)
        doc.addLayer("B")
        doc.addFrame()

        doc.restoreStructure(
            groups = listOf(LayerGroup(5, "G"), LayerGroup(5, "dup")),
            layerGroupIds = listOf(5, 999),
            tags = listOf(FrameTag("ok", 0, 1), FrameTag("ok", 0, 0), FrameTag("  ", 0, 0)),
        )

        assertEquals(1, doc.groups.size)
        assertEquals(5, doc.meta(0).groupId)
        assertEquals(0, doc.meta(1).groupId)
        assertEquals(listOf("ok"), doc.tags.map { it.name })
    }


    @Test
    fun compositeSkipsHiddenLayers() {
        val doc = PixelDocument(1, 1)
        doc.addLayer("B")
        doc.cel(0, 0).pixels[0] = black
        doc.cel(0, 1).pixels[0] = white
        doc.setLayerVisible(1, false)

        assertEquals(black, doc.compositePixels(0)[0])
        doc.setLayerVisible(1, true)
        assertEquals(white, doc.compositeColorAt(0, 0))
    }

    @Test
    fun totalDurationSumsFrames() {
        val doc = PixelDocument(2, 2)
        doc.setFrameDuration(0, 100)
        doc.addFrame(durationMs = 250)
        assertEquals(350, doc.totalDurationMs())
    }
}
