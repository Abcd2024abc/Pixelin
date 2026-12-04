package com.pixelin.editor.data.file

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins the padded default naming sequence used for stored projects. */
class InternalFileStoreNameTest {

    @Test
    fun firstDefaultNameIsPinnedToThreeDigits() {
        assertEquals("pixelin001", InternalFileStore.defaultName(1))
        assertEquals("pixelin042", InternalFileStore.defaultName(42))
        assertEquals("pixelin999", InternalFileStore.defaultName(999))
    }

    @Test
    fun emptyFolderStartsAtOne() {
        assertEquals("pixelin001", InternalFileStore.nextFreeName(emptySet()))
        assertEquals("pixelin001", InternalFileStore.defaultName(0))
        assertEquals("pixelin001", InternalFileStore.defaultName(-5))
    }

    @Test
    fun skipsExistingNumbers() {
        assertEquals("pixelin002", InternalFileStore.nextFreeName(setOf("pixelin001")))
        assertEquals("pixelin003", InternalFileStore.nextFreeName(setOf("pixelin001", "pixelin002")))
        assertEquals(
            "pixelin003",
            InternalFileStore.nextFreeName(setOf("pixelin001", "pixelin002", "pixelin004")),
        )
    }

    @Test
    fun avoidKeepsNameChangingAfterDelete() {
        assertEquals("pixelin002", InternalFileStore.nextFreeName(setOf("pixelin001"), avoid = "pixelin001"))
        assertEquals("pixelin002", InternalFileStore.nextFreeName(emptySet(), avoid = "pixelin001"))
    }

    // Padding stops at three digits; later names simply keep growing.
    @Test
    fun keepsNumberingPastNineNineNine() {
        val all = (1..999).map { InternalFileStore.defaultName(it) }.toSet()
        assertEquals("pixelin1000", InternalFileStore.nextFreeName(all))
        assertEquals("pixelin1001", InternalFileStore.nextFreeName(all + "pixelin1000"))
    }

    @Test
    fun userNamedFilesDoNotDisturbTheSequence() {
        assertEquals("pixelin001", InternalFileStore.nextFreeName(setOf("a", "b", "c")))
    }
}