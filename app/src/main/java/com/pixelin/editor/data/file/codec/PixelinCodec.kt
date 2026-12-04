package com.pixelin.editor.data.file.codec

import com.pixelin.editor.core.document.FrameTag
import com.pixelin.editor.core.document.LayerGroup
import com.pixelin.editor.core.document.PixelDocument
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

/** Binary project format: 128-byte header, then frame metadata blocks, then raw ARGB cels; writes VERSION 3, reads 1..3. */
object PixelinCodec : DocumentOpener, DocumentExporter {
    override val implemented: Boolean = true
    override val id: String = "pixelin"
    override val extensions: List<String> = listOf(".pixelin")
    override val extension: String = ".pixelin"
    private const val MAGIC = "PIXELIN\u0000"
    private const val FRAME_MAGIC = "FRM\u0000"
    private const val HEADER_SIZE = 128
    private const val VERSION = 3
    private const val FLAG_VISIBLE = 1
    private const val MAX_DIM = MAX_DOCUMENT_DIMENSION
    private const val MAX_FRAMES = 512
    private const val MAX_LAYERS = 256
    private const val MAX_FRAME_BODY = 1 shl 22          
    private const val MAX_ENTRIES = 4096                 
    private const val MAX_TOTAL_PIXELS = 64L * 1024 * 1024 


    override fun export(document: PixelDocument, frame: Int, out: OutputStream): Boolean = runCatching {
        val data = DataOutputStream(out.buffered())
        writeHeader(data, document)
        for (f in 0 until document.frameCount) writeFrame(data, document, f)
        writeDataHeader(data, document)
        for (f in 0 until document.frameCount) {
            for (l in document.layers.indices) {
                val px = document.cel(f, l).pixels
                data.writeInt(px.size)
                px.forEach { data.writeInt(it) }
            }
        }
        data.flush()
        true
    }.getOrDefault(false)

    private fun writeHeader(out: DataOutputStream, document: PixelDocument) {
        val start = ByteArray(HEADER_SIZE)
        MAGIC.toByteArray(Charsets.US_ASCII).copyInto(start, 0)
        var pos = MAGIC.length
        pos = putInt(start, pos, VERSION)
        pos = putInt(start, pos, document.width)
        pos = putInt(start, pos, document.height)
        pos = putInt(start, pos, 0)                       
        pos = putInt(start, pos, 0)                       
        pos = putInt(start, pos, document.frameCount)
        out.write(start)
    }

    private fun putInt(target: ByteArray, offset: Int, value: Int): Int {
        target[offset] = (value ushr 24).toByte()
        target[offset + 1] = (value ushr 16).toByte()
        target[offset + 2] = (value ushr 8).toByte()
        target[offset + 3] = value.toByte()
        return offset + 4
    }

    private fun writeFrame(out: DataOutputStream, document: PixelDocument, frame: Int) {
        val buffer = java.io.ByteArrayOutputStream()
        val body = DataOutputStream(buffer)
        body.writeBytes(FRAME_MAGIC)
        body.writeInt(document.frameDuration(frame))
        body.writeInt(document.layers.size)
        document.layers.forEachIndexed { index, meta ->
            var flags = 0
            if (meta.visible) flags = flags or FLAG_VISIBLE
            body.writeInt(flags)
            body.writeInt(0)                              
            body.writeInt(meta.groupId)                   
            body.writeInt(((meta.opacity.coerceIn(0f, 1f)) * 255).toInt())
            val name = (meta.name).toByteArray(Charsets.UTF_8)
            body.writeInt(name.size)
            body.write(name)
            if (index < 0) Unit                          
        }
        body.flush()
        val payload = buffer.toByteArray()
        out.writeInt(payload.size)
        out.write(payload)
    }

    private fun writeDataHeader(out: DataOutputStream, document: PixelDocument) {
        out.writeInt(0)
        out.writeInt(document.groups.size)
        document.groups.forEach { group ->
            out.writeInt(group.id)
            out.writeInt(if (group.visible) FLAG_VISIBLE else 0)
            out.writeInt((group.opacity.coerceIn(0f, 1f) * 255).toInt())
            val name = group.name.toByteArray(Charsets.UTF_8)
            out.writeInt(name.size)
            out.write(name)
        }
        out.writeInt(document.tags.size)
        document.tags.forEach { tag ->
            out.writeInt(tag.from)
            out.writeInt(tag.to)
            val name = tag.name.toByteArray(Charsets.UTF_8)
            out.writeInt(name.size)
            out.write(name)
        }
    }


    /** Checks every length and count against the caps before allocating, so a corrupt file cannot exhaust memory. */
    override fun open(input: InputStream): ImportedDocument? = runCatching {
        val data = DataInputStream(input.buffered())
        val header = ByteArray(HEADER_SIZE)
        data.readFully(header)
        val magic = String(header, 0, MAGIC.length, Charsets.US_ASCII)
        require(magic == MAGIC) { "not a .pixelin file" }

        var pos = MAGIC.length
        val version = readInt(header, pos).also { pos += 4 }
        require(version in 1..VERSION) { "unsupported version $version" }
        val width = readInt(header, pos).also { pos += 4 }
        val height = readInt(header, pos).also { pos += 4 }
        require(width in 1..MAX_DIM && height in 1..MAX_DIM) { "bad size ${width}x$height" }
        pos += 4                                          
        pos += 4                                          
        val frameCount = readInt(header, pos)
        require(frameCount in 1..MAX_FRAMES) { "bad frame count $frameCount" }

        val expectedPixels = width * height
        val frames = ArrayList<List<IntArray>>(frameCount)
        val durations = ArrayList<Int>(frameCount)
        var layerNames = emptyList<String>()
        var layerVisible = emptyList<Boolean>()
        var layerOpacity = emptyList<Float>()
        var layerGroupIds = emptyList<Int>()

        repeat(frameCount) { frameIndex ->
            val size = data.readInt()
            require(size in FRAME_MAGIC.length + 8..MAX_FRAME_BODY) { "bad frame size $size" }
            val body = ByteArray(size)
            data.readFully(body)
            var p = 0
            val fmagic = String(body, p, FRAME_MAGIC.length, Charsets.US_ASCII)
            require(fmagic == FRAME_MAGIC) { "bad frame magic" }
            p += FRAME_MAGIC.length
            val duration = readInt(body, p).also { p += 4 }
            val layerCount = readInt(body, p).also { p += 4 }
            require(layerCount in 1..MAX_LAYERS) { "bad layer count $layerCount" }
            require(expectedPixels.toLong() * layerCount * frameCount <= MAX_TOTAL_PIXELS) {
                "too many pixels"
            }

            val names = ArrayList<String>(layerCount)
            val visible = ArrayList<Boolean>(layerCount)
            val opacity = ArrayList<Float>(layerCount)
            val groupIds = ArrayList<Int>(layerCount)
            repeat(layerCount) {
                require(p + 16 <= body.size) { "truncated layer meta" }
                val flags = readInt(body, p).also { p += 4 }
                p += 4                                    
                val nesting = readInt(body, p).also { p += 4 }
                val alpha = readInt(body, p).also { p += 4 }
                val nameLen = readInt(body, p).also { p += 4 }
                require(nameLen >= 0 && p + nameLen <= body.size) { "bad layer name length" }
                names += String(body, p, nameLen, Charsets.UTF_8)
                visible += (flags and FLAG_VISIBLE) != 0
                opacity += (alpha.coerceIn(0, 255) / 255f)
                groupIds += if (version >= 2) nesting.coerceAtLeast(0) else 0
                p += nameLen
            }
            durations += duration
            if (frameIndex == 0) {
                layerNames = names
                layerVisible = visible
                layerOpacity = opacity
                layerGroupIds = groupIds
            }
            frames += List(names.size) { IntArray(0) }
        }

        val paletteCount = data.readInt()
        require(paletteCount in 0..MAX_ENTRIES) { "bad palette count" }
        repeat(paletteCount) { data.readInt() }
        val groupCount = data.readInt()
        require(groupCount in 0..MAX_ENTRIES) { "bad layer group count" }
        val groups = ArrayList<LayerGroup>(groupCount)
        repeat(groupCount) {
            val id = if (version >= 2) data.readInt() else 0
            // v3 added group visibility and opacity; older files fall back to visible and opaque.
            val flags = if (version >= 3) data.readInt() else FLAG_VISIBLE
            val alpha = if (version >= 3) data.readInt() else 255
            val len = data.readInt()
            require(len in 0..MAX_FRAME_BODY) { "bad group name length" }
            val bytes = ByteArray(len)
            data.readFully(bytes)
            if (version >= 2) {
                groups += LayerGroup(
                    id = id,
                    name = String(bytes, Charsets.UTF_8),
                    visible = (flags and FLAG_VISIBLE) != 0,
                    opacity = (alpha.coerceIn(0, 255) / 255f),
                )
            }
        }
        val tagCount = data.readInt()
        require(tagCount in 0..MAX_ENTRIES) { "bad tag count" }
        val tags = ArrayList<FrameTag>(tagCount)
        repeat(tagCount) {
            val from = data.readInt()
            val to = if (version >= 2) data.readInt() else 0
            val len = data.readInt()
            require(len in 0..MAX_FRAME_BODY) { "bad tag name length" }
            val bytes = ByteArray(len)
            data.readFully(bytes)
            if (version >= 2) tags += FrameTag(String(bytes, Charsets.UTF_8), from, to)
        }

        val filled = ArrayList<List<IntArray>>(frameCount)
        for (f in 0 until frameCount) {
            val cels = ArrayList<IntArray>()
            for (l in frames[f].indices) {
                val n = data.readInt()
                require(n == expectedPixels) { "bad cel size $n != $expectedPixels" }
                val px = IntArray(n)
                for (i in 0 until n) px[i] = data.readInt()
                cels += px
            }
            filled += cels
        }

        ImportedDocument(
            width = width,
            height = height,
            name = "",
            frames = filled,
            frameDurations = durations,
            layerNames = layerNames,
            layerVisible = layerVisible,
            layerOpacity = layerOpacity,
            layerGroupIds = layerGroupIds,
            groups = groups,
            tags = tags,
        )
    }.getOrNull()

    private fun readInt(src: ByteArray, offset: Int): Int =
        ((src[offset].toInt() and 0xFF) shl 24) or
            ((src[offset + 1].toInt() and 0xFF) shl 16) or
            ((src[offset + 2].toInt() and 0xFF) shl 8) or
            (src[offset + 3].toInt() and 0xFF)
}
