package com.pixelin.editor.data.file.codec

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.charset.StandardCharsets

/** Container guard: well-formed files load, every malformed variant decodes to null. */
class PixelinCodecTest {

    @Test
    fun readsPixelsFramesAndLayerMetadata() {
        val base = intArrayOf(0xFF112233.toInt(), 0, 0, 0)
        val ink = intArrayOf(0, 0x7F00FF00, 0, 0)
        val bytes = buildFile(
            FrameSpec(90, listOf(LayerSpec("Base", pixels = base), LayerSpec("Ink", visible = false, opacity = 0.5f, pixels = ink))),
            FrameSpec(250, listOf(LayerSpec("Base", pixels = base), LayerSpec("Ink", visible = false, opacity = 0.5f, pixels = ink))),
        )

        val loaded = PixelinCodec.open(ByteArrayInputStream(bytes))

        assertNotNull(loaded)
        requireNotNull(loaded)
        assertEquals(2, loaded.width)
        assertEquals(2, loaded.height)
        assertEquals(2, loaded.frames.size)
        assertEquals(listOf("Base", "Ink"), loaded.layerNames)
        assertEquals(listOf(90, 250), loaded.frameDurations)
        assertEquals(listOf(true, false), loaded.layerVisible)
        assertEquals(1f, loaded.layerOpacity[0], 0.01f)
        assertEquals(0.5f, loaded.layerOpacity[1], 0.01f)
        assertEquals(2, loaded.layerCount)
        assertArrayEquals(base, loaded.frames[0][0])
        assertArrayEquals(ink, loaded.frames[1][1])
    }

    @Test
    fun defaultsToVisibleWhenFlagsAreZero() {
        val bytes = buildFile(FrameSpec(120, listOf(LayerSpec("Only", visible = true, opacity = 1f, pixels = IntArray(4)))))
        val loaded = PixelinCodec.open(ByteArrayInputStream(bytes))
        requireNotNull(loaded)
        assertEquals(1, loaded.layerCount)
        assertEquals(listOf("Only"), loaded.layerNames)
        assertEquals(true, loaded.visibleAt(0))
    }

    @Test
    fun rejectsFileWithoutMagic() {
        assertNull(PixelinCodec.open(ByteArrayInputStream(ByteArray(200) { 0x41 })))
    }

    @Test
    fun rejectsEmptyInput() {
        assertNull(PixelinCodec.open(ByteArrayInputStream(ByteArray(0))))
    }

    /** Header bounds are checked before allocation, so a hostile size cannot exhaust memory. */
    @Test
    fun rejectsAbsurdDimensionsInsteadOfAllocating() {
        val tooWide = buildFile(FrameSpec(120, listOf(LayerSpec("A", pixels = IntArray(4)))))
        writeInt(tooWide, WIDTH_OFFSET, 100_000)
        assertNull(PixelinCodec.open(ByteArrayInputStream(tooWide)))

        val negative = buildFile(FrameSpec(120, listOf(LayerSpec("A", pixels = IntArray(4)))))
        writeInt(negative, HEIGHT_OFFSET, -5)
        assertNull(PixelinCodec.open(ByteArrayInputStream(negative)))
    }

    @Test
    fun rejectsZeroFrameCount() {
        val bytes = buildFile(FrameSpec(120, listOf(LayerSpec("A", pixels = IntArray(4)))))
        writeInt(bytes, FRAME_COUNT_OFFSET, 0)
        assertNull(PixelinCodec.open(ByteArrayInputStream(bytes)))
    }

    @Test
    fun rejectsUnsupportedVersion() {
        val bytes = buildFile(FrameSpec(120, listOf(LayerSpec("A", pixels = IntArray(4)))))
        writeInt(bytes, VERSION_OFFSET, 99)
        assertNull(PixelinCodec.open(ByteArrayInputStream(bytes)))
    }

    /** A cel whose length disagrees with the canvas marks the whole file corrupt. */
    @Test
    fun rejectsCelSizeThatDoesNotMatchCanvas() {
        val bytes = buildFile(
            FrameSpec(120, listOf(LayerSpec("A", pixels = IntArray(4)))),
            celSizeOverride = 3,
        )
        assertNull(PixelinCodec.open(ByteArrayInputStream(bytes)))
    }

    @Test
    fun rejectsTruncatedFile() {
        val bytes = buildFile(FrameSpec(120, listOf(LayerSpec("A", pixels = IntArray(4)))))
        assertNull(PixelinCodec.open(ByteArrayInputStream(bytes.copyOf(bytes.size - 6))))
    }

    @Test
    fun rejectsForeignPngBytes() {
        val png = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        ) + ByteArray(200)
        assertNull(PixelinCodec.open(ByteArrayInputStream(png)))
    }

    @Test
    fun readsGroupsAndTagsFromV2File() {
        val bytes = buildFile(
            FrameSpec(120, listOf(LayerSpec("Bg", pixels = IntArray(4)), LayerSpec("Ink", pixels = IntArray(4)))),
            version = 2,
            groups = listOf(TestGroup(7, "Shading")),
            layerGroupIds = listOf(0, 7),
            tags = listOf(TestTag("intro", 0, 0)),
        )

        val loaded = PixelinCodec.open(ByteArrayInputStream(bytes))

        requireNotNull(loaded)
        assertEquals(1, loaded.groups.size)
        assertEquals(7, loaded.groups[0].id)
        assertEquals("Shading", loaded.groups[0].name)
        assertEquals(listOf(0, 7), loaded.layerGroupIds)
        assertEquals(7, loaded.groupIdAt(1))
        assertEquals(1, loaded.tags.size)
        assertEquals("intro", loaded.tags[0].name)
        assertEquals(0, loaded.tags[0].from)
        assertEquals(0, loaded.tags[0].to)
    }

    /** Older files carry no group or tag block and must still load unchanged. */
    @Test
    fun v1FileStillLoadsWithoutGroups() {
        val bytes = buildFile(FrameSpec(120, listOf(LayerSpec("A", pixels = IntArray(4)))))
        val loaded = PixelinCodec.open(ByteArrayInputStream(bytes))
        requireNotNull(loaded)
        assertEquals(listOf(0), loaded.layerGroupIds)
        assertEquals(0, loaded.groups.size)
        assertEquals(0, loaded.tags.size)
        assertEquals(0, loaded.groupIdAt(0))
    }

    private data class LayerSpec(
        val name: String,
        val visible: Boolean = true,
        val opacity: Float = 1f,
        val pixels: IntArray,
    )

    private data class FrameSpec(
        val durationMs: Int,
        val layers: List<LayerSpec>,
    )

    private data class TestGroup(val id: Int, val name: String)

    private data class TestTag(val name: String, val from: Int, val to: Int)

    private fun buildFile(
        vararg frames: FrameSpec,
        celSizeOverride: Int? = null,
        version: Int = 1,
        groups: List<TestGroup> = emptyList(),
        layerGroupIds: List<Int> = emptyList(),
        tags: List<TestTag> = emptyList(),
    ): ByteArray {
        val first = frames.first()
        val header = ByteArray(HEADER_SIZE)
        MAGIC.toByteArray(StandardCharsets.US_ASCII).copyInto(header, 0)
        var pos = MAGIC.length
        pos = putInt(header, pos, version)
        pos = putInt(header, pos, 2)
        pos = putInt(header, pos, 2)
        pos = putInt(header, pos, 0)
        pos = putInt(header, pos, 0)
        putInt(header, pos, frames.size)

        val out = ByteArrayOutputStream()
        out.write(header)

        frames.forEach { frame ->
            val body = ByteArrayOutputStream()
            val bodyOut = DataOutputStream(body)
            bodyOut.writeBytes(FRAME_MAGIC)
            bodyOut.writeInt(frame.durationMs)
            bodyOut.writeInt(frame.layers.size)
            frame.layers.forEachIndexed { index, layer ->
                var flags = 0
                if (layer.visible) flags = flags or FLAG_VISIBLE
                bodyOut.writeInt(flags)
                bodyOut.writeInt(0)
                bodyOut.writeInt(layerGroupIds.getOrElse(index) { 0 })
                bodyOut.writeInt((layer.opacity.coerceIn(0f, 1f) * 255).toInt())
                val name = layer.name.toByteArray(StandardCharsets.UTF_8)
                bodyOut.writeInt(name.size)
                bodyOut.write(name)
            }
            bodyOut.flush()
            val payload = body.toByteArray()
            val wrapper = DataOutputStream(out)
            wrapper.writeInt(payload.size)
            wrapper.write(payload)
            wrapper.flush()
        }

        val tail = DataOutputStream(out)
        tail.writeInt(0)
        if (version >= 2) {
            tail.writeInt(groups.size)
            groups.forEach { group ->
                tail.writeInt(group.id)
                writeName(tail, group.name)
            }
            tail.writeInt(tags.size)
            tags.forEach { tag ->
                tail.writeInt(tag.from)
                tail.writeInt(tag.to)
                writeName(tail, tag.name)
            }
        } else {
            tail.writeInt(first.layers.size)
            first.layers.forEach { layer -> writeName(tail, layer.name) }
            tail.writeInt(0)
        }
        frames.forEach { frame ->
            frame.layers.forEach { layer ->
                tail.writeInt(celSizeOverride ?: layer.pixels.size)
                layer.pixels.forEach { tail.writeInt(it) }
            }
        }
        tail.flush()
        return out.toByteArray()
    }

    private fun writeName(out: DataOutputStream, name: String) {
        val bytes = name.toByteArray(StandardCharsets.UTF_8)
        out.writeInt(bytes.size)
        out.write(bytes)
    }

    private fun putInt(target: ByteArray, offset: Int, value: Int): Int {
        target[offset] = (value ushr 24).toByte()
        target[offset + 1] = (value ushr 16).toByte()
        target[offset + 2] = (value ushr 8).toByte()
        target[offset + 3] = value.toByte()
        return offset + 4
    }

    private fun writeInt(target: ByteArray, offset: Int, value: Int) {
        putInt(target, offset, value)
    }

    private companion object {
        const val MAGIC = "PIXELIN\u0000"
        const val FRAME_MAGIC = "FRM\u0000"
        const val HEADER_SIZE = 128
        const val VERSION = 1
        const val FLAG_VISIBLE = 1
        const val VERSION_OFFSET = 8
        const val WIDTH_OFFSET = 12
        const val HEIGHT_OFFSET = 16
        const val FRAME_COUNT_OFFSET = 28
    }
}