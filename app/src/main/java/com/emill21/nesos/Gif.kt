package com.emill21.nesos

/**
 * Reads animated GIFs. [frames] calls back with each finished picture in turn, as width × height
 * colors in one array that is reused, along with how long it stays up in milliseconds.
 */
class Gif(private val b: ByteArray) {
    class Bad(why: String) : Exception(why)

    var width = 0
        private set
    var height = 0
        private set
    private var p = 0

    private fun u8() = b[p++].toInt() and 0xFF
    private fun u16() = u8() or (u8() shl 8)

    private fun palette(size: Int) = IntArray(size) { (0xFF shl 24) or (u8() shl 16) or (u8() shl 8) or u8() }

    private fun skipBlocks() {
        while (true) {
            val n = u8()
            if (n == 0) return
            p += n
        }
    }

    fun frames(each: (pixels: IntArray, ms: Int) -> Unit) {
        if (b.size < 13 || b[0] != 'G'.code.toByte() || b[1] != 'I'.code.toByte() || b[2] != 'F'.code.toByte()) throw Bad("not a GIF")
        p = 6
        width = u16()
        height = u16()
        if (width == 0 || height == 0 || width.toLong() * height > 6_000_000L) throw Bad("size")
        val flags = u8()
        p += 2
        val global = if (flags and 0x80 != 0) palette(2 shl (flags and 7)) else null
        val screen = IntArray(width * height)
        var before: IntArray? = null
        var clear = -1
        var wait = 0
        var disposal = 0
        try {
            while (p < b.size) {
                when (u8()) {
                    0x21 -> if (u8() == 0xF9) {
                        u8()
                        val f = u8()
                        wait = u16() * 10
                        val c = u8()
                        u8()
                        disposal = f shr 2 and 7
                        clear = if (f and 1 != 0) c else -1
                    } else skipBlocks()
                    0x2C -> {
                        val x = u16()
                        val y = u16()
                        val w = u16()
                        val h = u16()
                        val f = u8()
                        val colors = (if (f and 0x80 != 0) palette(2 shl (f and 7)) else global) ?: throw Bad("no colors")
                        if (disposal == 3) before = screen.copyOf()
                        val px = unpack(w * h)
                        var row = 0
                        var step = 0
                        for (i in 0 until h) {
                            val line = if (f and 0x40 != 0) {
                                // Interlaced: every 8th line, then the ones between.
                                val at = row
                                row += intArrayOf(8, 8, 4, 2)[step]
                                while (row >= h && step < 3) row = intArrayOf(4, 2, 1)[step++]
                                at
                            } else i
                            val sy = y + line
                            if (sy >= height) continue
                            for (j in 0 until w) {
                                if (x + j >= width) break
                                val c = px[i * w + j].toInt() and 0xFF
                                if (c != clear && c < colors.size) screen[sy * width + x + j] = colors[c]
                            }
                        }
                        // Browsers slow down GIFs that ask for no wait at all; so do we.
                        each(screen, if (wait <= 10) 100 else wait)
                        if (disposal == 2) {
                            for (sy in y until minOf(y + h, height)) screen.fill(0, sy * width + minOf(x, width), sy * width + minOf(x + w, width))
                        } else if (disposal == 3) before?.copyInto(screen)
                        clear = -1
                        wait = 0
                        disposal = 0
                    }
                    0x3B -> return
                }
            }
        } catch (_: IndexOutOfBoundsException) {
            // Cut short: keep the frames read so far.
        }
    }

    /** Undoes the LZW packing of one frame. */
    private fun unpack(count: Int): ByteArray {
        if (count > 6_000_000) throw Bad("size")
        val out = ByteArray(count)
        val min = u8()
        if (min > 11) throw Bad("code size")
        val clearCode = 1 shl min
        val end = clearCode + 1
        val prefix = IntArray(4096)
        val suffix = ByteArray(4096)
        val stack = ByteArray(4097)
        for (i in 0 until clearCode) suffix[i] = i.toByte()
        var size = min + 1
        var next = end + 1
        var old = -1
        var first = 0
        var bits = 0
        var have = 0
        var left = 0
        var at = 0
        while (at < count) {
            while (have < size) {
                if (left == 0) {
                    left = u8()
                    if (left == 0) return out // Ended early.
                }
                bits = bits or (u8() shl have)
                have += 8
                left--
            }
            var code = bits and ((1 shl size) - 1)
            bits = bits ushr size
            have -= size
            if (code == clearCode) {
                size = min + 1
                next = end + 1
                old = -1
                continue
            }
            if (code == end) break
            if (old == -1) {
                if (code >= clearCode) throw Bad("code")
                out[at++] = suffix[code]
                old = code
                first = code
                continue
            }
            val now = code
            var sp = 0
            if (code >= next) {
                if (code > next) throw Bad("code")
                stack[sp++] = first.toByte()
                code = old
            }
            while (code >= clearCode) {
                stack[sp++] = suffix[code]
                code = prefix[code]
            }
            first = suffix[code].toInt() and 0xFF
            stack[sp++] = first.toByte()
            if (next < 4096) {
                prefix[next] = old
                suffix[next] = first.toByte()
                next++
                if (next == 1 shl size && size < 12) size++
            }
            old = now
            while (sp > 0 && at < count) out[at++] = stack[--sp]
        }
        p += left
        skipBlocks()
        return out
    }
}
