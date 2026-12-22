package port.sims3.importer

import port.sims3.core.Font
import port.sims3.core.Glyph
import port.sims3.core.Texts

const val FONTS = 6

/**
 * Phrases: "hdr" describes the blocks and holds the few phrases common to the language menu, "t_pl", "t_ru" hold the rest.
 * Numbers go through the common phrases first and then through all blocks.
 */
fun readTexts(file: (String) -> ByteArray): Texts {
    val h = Reader(file("hdr"))
    check(h.u8() == 1 && h.u8() == 0) { "hdr: unknown version" }
    val pages = h.u24() // code pages present in charmap, a bit for each
    val common = h.u16(); val count = h.u8()
    h.u8()
    val blocks = h.u8()
    class Language(val name: String, val page: Int, val common: IntArray)
    val languages = List(count) {
        val name = String(ByteArray(5) { h.i8().toByte() }, Charsets.US_ASCII).trim()
        val page = h.u8(); h.u8()
        Language(name, page, if (common > 0) IntArray(common + 1) { h.u16() } else IntArray(1))
    }
    val shared = ByteArray(languages.last().common.last()) { h.i8().toByte() }
    class Block(val flags: Int, val phrases: Int, val sizes: IntArray)
    val list = List(blocks) { Block(h.u8(), h.u16(), IntArray(count) { h.u16() }) }
    h.end()
    check(list.none { it.flags and 0x40 != 0 }) { "hdr: blocks for all languages are not supported" }

    val map = Reader(file("charmap"))
    val chars = HashMap<Int, CharArray>()
    for (page in 0 until 24) if (pages shr page and 1 == 1) chars[page] = CharArray(128) { map.u16().toChar() }
    map.end()

    return Texts(languages.map { it.name }, languages.mapIndexed { n, l ->
        val out = ArrayList<String>()
        for (i in 0 until common) out += String(shared, l.common[i], l.common[i + 1] - l.common[i], Charsets.UTF_16BE)
        val r = Reader(file("t_" + l.name))
        for (b in list) {
            val offsets = IntArray(b.phrases + 1) { r.u16() }
            val data = ByteArray(b.sizes[n]) { r.i8().toByte() }
            for (i in 0 until b.phrases) {
                val from = offsets[i]; val to = offsets[i + 1]
                out += if (b.flags and 0x80 != 0 || l.page == 0) String(data, from, to - from, Charsets.UTF_16BE)
                else String(CharArray(to - from) { val c = data[from + it].toInt() and 255; if (c < 128) c.toChar() else chars.getValue(l.page)[c - 128] })
            }
        }
        r.end()
        out.toTypedArray()
    })
}

fun readFonts(archive: Archive) = Array(FONTS) { n ->
    val r = Reader(archive.read("fnt$n.rff"))
    check(r.u8() == 0x21 && r.u8() == 1 && r.u8() == 2) { "fnt$n: unknown kind" } // letters from left to right
    val leading = r.i8(); val ascent = r.u8(); val descent = r.u8(); val blank = r.u8(); val spacing = r.u8()
    val count = r.u16(); val parts = r.u16()
    val codes = CharArray(count) { r.u16().toChar() }
    var at = 0
    val offsets = IntArray(count) { r.u16() }
    val glyphs = Array(count) { i ->
        check(offsets[i] == at) { "fnt$n: letter $i is not where expected" }
        val width = r.u8(); val pieces = r.u8()
        at += 2 + pieces * Glyph.STRIDE
        Glyph(width, IntArray(pieces * Glyph.STRIDE) { if (it % Glyph.STRIDE in 2..3) r.i8() else r.u8() })
    }
    r.end()
    check(glyphs.sumOf { it.parts.size } == parts * Glyph.STRIDE)
    for (i in 1 until count) check(codes[i - 1] < codes[i]) { "fnt$n: codes are not sorted" }
    Font(readSheet("fnt$n", archive.read("fnt$n.png")), ascent, descent, leading, blank, spacing, codes, glyphs)
}
