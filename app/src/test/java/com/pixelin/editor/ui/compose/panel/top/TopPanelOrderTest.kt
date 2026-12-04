package com.pixelin.editor.ui.compose.panel.top

import com.pixelin.editor.core.tools.ToolGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards top-panel parsing: defaults, dedupe and preservation of hidden slots. */
class TopPanelOrderTest {

    // Every tool group must appear exactly once so no tool becomes unreachable.
    @Test
    fun defaultOrderStartsWithMenuAndEndsWithSave() {
        val order = TopPanelOrder.parse("")
        assertEquals(TopPanelOrder.MENU, order.first())
        assertEquals(TopPanelOrder.SAVE, order.last())
        ToolGroup.entries.forEach { group ->
            assertTrue("缺少 $group", order.any { TopPanelOrder.toolGroup(it) == group })
        }
    }

    @Test
    fun unknownAndDuplicateEntriesAreDropped() {
        val order = TopPanelOrder.parse("zoom,zoom,unknown,save")
        assertEquals(order.size, order.distinct().size)
        assertTrue(order.none { it == "unknown" })
        assertEquals(TopPanelOrder.ZOOM, order[0])
        assertEquals(TopPanelOrder.SAVE, order[1])
    }

    @Test
    fun parseRestoresMissingComponents() {
        val only = TopPanelOrder.parse(TopPanelOrder.MENU)
        assertEquals(TopPanelOrder.MENU, only.first())
        assertTrue(only.contains(TopPanelOrder.HISTORY))
        assertTrue(only.contains(TopPanelOrder.FILES))
    }

    @Test
    fun encodeRoundTrips() {
        val order = TopPanelOrder.parse("${TopPanelOrder.HISTORY},${TopPanelOrder.MENU}")
        assertEquals(order, TopPanelOrder.parse(TopPanelOrder.encode(order)))
    }

    @Test
    fun toolComponentResolvesBackToGroup() {
        val component = TopPanelOrder.parse("").first { TopPanelOrder.isToolComponent(it) }
        val group = TopPanelOrder.toolGroup(component)
        assertTrue(group != null)
        assertEquals(ToolGroup.entries.first { it == group }, group)
    }

    @Test
    fun nonToolComponentIsNotAGroup() {
        assertNull(TopPanelOrder.toolGroup(TopPanelOrder.MENU))
        assertNull(TopPanelOrder.toolGroup("tool:NO_SUCH_GROUP"))
    }

    @Test
    fun reorderVisibleKeepsHiddenPositions() {
        val full = listOf("a", "hidden1", "b", "hidden2", "c")
        val reordered = listOf("c", "a", "b")
        assertEquals(listOf("c", "hidden1", "a", "hidden2", "b"), TopPanelOrder.reorderVisible(full, reordered))
    }

    @Test
    fun reorderVisibleRejectsInvalidInput() {
        val full = listOf("a", "b", "c")
        assertEquals(full, TopPanelOrder.reorderVisible(full, listOf("b")))
        assertEquals(full, TopPanelOrder.reorderVisible(full, listOf("b", "x", "a")))
        assertEquals(full, TopPanelOrder.reorderVisible(full, listOf("b", "b", "a")))
    }
}
