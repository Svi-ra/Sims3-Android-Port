package port.sims3.importer

import port.sims3.core.*

class World(val types: ObjectTypes, val styles: WallStyles, val houses: List<HousePlan>)

/** simsworld.bin up to the wall tiles, and simshouses.bin. */
fun readWorld(archive: Archive): World {
    val codes = codeTables.getValue("world"); val houseCodes = codeTables.getValue("houses")
    val r = Reader(archive.read("simsworld.bin"))
    fun code() = codes[r.i16()]
    val types = Array(r.i16()) {
        val kind = r.i8(); val name = code(); code()
        val flags = r.i32(); code()
        val price = r.i16(); val resale = r.i16()
        val width = r.i8(); val depth = r.i8(); val animation = code()
        val states = IntArray(r.i8()) { r.i16() }
        repeat(r.i8()) { r.i8(); r.i8() }
        repeat(r.i8()) { code() }
        ObjectType(kind, name, flags, price, resale, width, depth, animation, states)
    }
    val directions = IntArray(r.i16() * 4) { code() }
    repeat(r.i8()) { repeat(r.i8() * 2) { r.i16() } }
    r.i8(); r.i8()
    val styles = WallStyles(Array(r.i8()) { IntArray(r.i8()) { r.i8() } })

    val h = Reader(archive.read("simshouses.bin"))
    fun houseCode() = houseCodes[h.i16()]
    val houses = List(h.i8()) {
        val id = houseCode()
        val rooms = List(h.i8()) { Room(h.i8(), h.i8(), h.i8(), h.i8(), houseCode(), houseCode()) }
        val doorways = List(h.i8()) { Doorway(h.i8(), h.i8(), Math.abs(h.i8())) }
        val furniture = List(h.i16()) { val x = h.i8(); val y = h.i8(); Furniture(houseCode(), x, y, houseCode()) }
        HousePlan(id, rooms, doorways, furniture)
    }
    h.end()
    return World(ObjectTypes(types, directions), styles, houses)
}
