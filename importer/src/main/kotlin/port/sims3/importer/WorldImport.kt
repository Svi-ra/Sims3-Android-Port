package port.sims3.importer

import port.sims3.core.*

class World(val types: ObjectTypes, val styles: WallStyles, val houses: List<HousePlan>, val items: List<Item>, val recipes: List<Recipe>)

/** simsworld.bin and simshouses.bin. */
fun readWorld(archive: Archive): World {
    val codes = codeTables.getValue("world"); val houseCodes = codeTables.getValue("houses")
    val r = Reader(archive.read("simsworld.bin"))
    fun code() = codes[r.i16()]
    val types = Array(r.i16()) {
        val kind = r.i8(); val name = code(); val icon = code()
        val flags = r.i32(); val uses = maxOf(code(), 0)
        val price = r.i16(); val resale = r.i16()
        val width = r.i8(); val depth = r.i8(); val animation = code()
        val states = IntArray(r.i8()) { r.i16() }
        val spots = IntArray(r.i8() * 2) { r.i8() }
        val actions = IntArray(r.i8()) { code() }
        ObjectType(kind, name, flags, price, resale, width, depth, animation, states, spots, uses, actions, icon)
    }
    // the original keeps five pairs for a type, the count first: the fifth and the sixth spot are overwritten by the next type, and people go by that
    for (i in 0 until types.size - 1) {
        val spots = types[i].spots; val next = types[i + 1].spots
        if (spots.size > 8) { spots[8] = next.size / 2; spots[9] = next.size / 2 }
        if (spots.size > 10 && next.isNotEmpty()) { spots[10] = next[0]; spots[11] = next[1] }
    }
    val directions = IntArray(r.i16() * 4) { code() }
    val poses = List(r.i8()) { IntArray(r.i8() * 2) { r.i16() } }
    r.i8(); r.i8()
    val styles = WallStyles(Array(r.i8()) { IntArray(r.i8()) { r.i8() } })
    val items = List(r.i8()) { Item(code(), code(), r.i32(), r.i16(), r.i16(), r.i8()) }
    val recipes = List(r.i8()) { Recipe(r.i8(), r.i8(), IntArray(r.i8()) { r.i8() }) }
    r.end()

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
    return World(ObjectTypes(types, directions, poses), styles, houses, items, recipes)
}
