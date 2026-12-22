package port.sims3.importer

import java.util.zip.Inflater
import kotlin.math.abs
import port.sims3.core.Sheet

/** Decodes a PNG with a palette. All pictures of the original are such. */
fun readSheet(id: String, png: ByteArray): Sheet {
    val r = Reader(png)
    require(r.i32() == 0x89504E47.toInt() && r.i32() == 0x0D0A1A0A) { "$id: not a PNG" }
    var width = 0; var height = 0; var depth = 0
    val palette = IntArray(256)
    val packed = Inflater()
    var raw = ByteArray(0); var filled = 0
    while (r.more) {
        val size = r.i32(); val type = r.i32()
        val data = ByteArray(size) { r.i8().toByte() }
        r.i32()
        when (type) {
            0x49484452 -> { // IHDR
                val h = Reader(data)
                width = h.i32(); height = h.i32(); depth = h.u8()
                require(h.u8() == 3 && depth <= 8 && h.u16() == 0 && h.u8() == 0) { "$id: only plain PNG with a palette" }
                raw = ByteArray(((width * depth + 7) / 8 + 1) * height)
            }
            0x504C5445 -> for (i in 0 until size / 3) palette[i] = 0xFF000000.toInt() or // PLTE
                ((data[i * 3].toInt() and 255) shl 16) or ((data[i * 3 + 1].toInt() and 255) shl 8) or (data[i * 3 + 2].toInt() and 255)
            0x74524E53 -> for (i in 0 until size) palette[i] = palette[i] and 0xFFFFFF or (data[i].toInt() shl 24) // tRNS
            0x49444154 -> { // IDAT
                packed.setInput(data)
                while (filled < raw.size) { val n = packed.inflate(raw, filled, raw.size - filled); if (n == 0) break; filled += n }
            }
        }
    }
    packed.end()
    check(filled == raw.size) { "$id: incomplete picture" }
    val stride = (width * depth + 7) / 8
    val pixels = ByteArray(width * height)
    for (y in 0 until height) {
        val row = y * (stride + 1) + 1
        val filter = raw[row - 1].toInt()
        for (i in row until row + stride) {
            val a = if (i > row) raw[i - 1].toInt() and 255 else 0
            val b = if (y > 0) raw[i - stride - 1].toInt() and 255 else 0
            val c = if (i > row && y > 0) raw[i - stride - 2].toInt() and 255 else 0
            val add = when (filter) {
                0 -> 0; 1 -> a; 2 -> b; 3 -> (a + b) / 2
                4 -> { val pa = abs(b - c); val pb = abs(a - c); val pc = abs(a + b - 2 * c); if (pa <= pb && pa <= pc) a else if (pb <= pc) b else c }
                else -> error("$id: filter $filter")
            }
            raw[i] = (raw[i] + add).toByte()
        }
        for (x in 0 until width) {
            val bit = x * depth
            pixels[y * width + x] = ((raw[row + bit / 8].toInt() and 255) shr (8 - depth - bit % 8) and (1 shl depth) - 1).toByte()
        }
    }
    return Sheet(id, width, height, pixels, palette)
}
