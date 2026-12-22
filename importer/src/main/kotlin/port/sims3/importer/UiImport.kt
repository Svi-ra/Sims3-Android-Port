package port.sims3.importer

import port.sims3.core.*

/** simsui.bin: forms, then groups of pictures needed by each part of the game (not used: all pictures are loaded at once). */
fun readForms(archive: Archive): List<Form> {
    val codes = codeTables.getValue("ui")
    val r = Reader(archive.read("simsui.bin"))
    val forms = List(r.u8()) { Form(IntArray(r.u8() * 2) { if (it % 2 == 0) r.i8() else codes[r.i16()] }) }
    repeat(r.u8()) { r.i16(); r.i32() }
    r.end()
    return forms
}

/** simscolors.bin */
fun readWardrobe(archive: Archive): Wardrobe {
    val r = Reader(archive.read("simscolors.bin"))
    val palettes = List(r.u8()) { IntArray(r.u8()) { r.i32() } }
    val choices = List(r.u8()) { IntArray(r.u8()) { r.i8() } }
    r.end()
    return Wardrobe(palettes, choices)
}
