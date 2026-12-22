package port.sims3.importer

import port.sims3.core.Place
import port.sims3.core.Placed
import port.sims3.core.Sheet
import port.sims3.core.TileMap

/** Maps of the original with their tile sheets. */
val placeNames = linkedMapOf(
    "macromap" to "tileset_macromap", "streetside" to "tileset_streetside",
    "district_art" to "tileset_streetside", "district_fashion" to "tileset_streetside",
    "district_festival" to "tileset_streetside", "district_sports" to "tileset_streetside",
)

/** Numbers in the data files are short; the original replaces them through tables kept in its code. */
internal val codeTables: Map<String, IntArray> by lazy {
    checkNotNull(Archive::class.java.getResourceAsStream("codes.txt")).bufferedReader().readLines().filter { it.isNotEmpty() }
        .associate { line -> line.substringBefore(' ') to line.substringAfter(' ').split(' ').map { it.toInt() }.toIntArray() }
}

fun readPlaces(archive: Archive): List<Place> {
    val tilesets = HashMap<String, Sheet>()
    return placeNames.map { (name, tileset) ->
        val r = Reader(archive.read("map_$name.bin"))
        check(r.u8() == 1) { "$name: unknown version" }
        val columns = r.u8(); val rows = r.u8()
        check(r.u8() == 1 && r.u8() == rows) { "$name: unknown header" }
        val tiles = ByteArray(columns * rows) { r.i8().toByte() }
        fun placed(table: String) = List(r.u8()) { Placed(codeTables.getValue(table)[r.i16()], r.i16(), r.i16()) }
        val objects = placed("objects"); val decorations = placed("animations")
        r.end()
        Place(name, TileMap(columns, rows, tiles, tilesets.getOrPut(tileset) { readSheet(tileset, archive.read("$tileset.png")) }), objects, decorations)
    }
}
