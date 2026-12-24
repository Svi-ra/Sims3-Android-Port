package port.sims3.core

/**
 * What stands in a house, by numbered places. A thing keeps its number while it is there, and the number of a sold one is used again:
 * by it the state of the thing is saved. Cells are those of the grid.
 */
class FurnitureList(things: List<Furniture> = emptyList(), private val capacity: Int = 200) {
    private val places = arrayOfNulls<Furniture>(maxOf(capacity, things.size)).also { for (i in things.indices) it[i] = things[i] }
    val size get() = places.size
    operator fun get(number: Int) = places.getOrNull(number)
    /** By the places of [TOOLS]: the largest of the three for which the player has chosen the place. Without it the thing stands where the plan has room for all of them. */
    val chosen = HashMap<Int, Int>()
    /** By the places of [TOOLS]: the best of the three about which the player has been asked, or that was there from the beginning. */
    val known = HashMap<Int, Int>()
    /** The things for which the place of a tool is kept. */
    fun sizes(tool: Int) = tool + 1..(chosen[tool] ?: (tool + 3))
    val full get() = places.none { it == null }
    /** Returns the number, or -1 if there is no more room. */
    fun add(thing: Furniture): Int { val i = places.indexOf(null); if (i != -1) places[i] = thing; return i }
    fun remove(number: Int) { places[number] = null }
    fun put(number: Int, x: Int, y: Int, direction: Int) { places[number] = Furniture(places[number]!!.type, x, y, direction) }
    /** Five numbers for each thing: its own, the type, the place and the direction. */
    fun save(): IntArray { val all = ArrayList<Int>(); each { i, f -> all += listOf(i, f.type, f.x, f.y, f.direction) }; return all.toIntArray() }
    fun load(from: IntArray, types: ObjectTypes) {
        places.fill(null)
        for (i in 0 until from.size / 5) {
            val (number, type, x, y, direction) = List(5) { from[i * 5 + it] }
            require(number in places.indices && type in types.types.indices && direction in 0..3) { "thing $number $type $direction" }
            places[number] = Furniture(type, x, y, direction)
        }
    }
    /** A plot is another thing with what grows on it. */
    fun become(number: Int, type: Int) { get(number)?.let { places[number] = Furniture(type, it.x, it.y, it.direction) } }
    /** The work that stands at home turns into the famous one when the top of a career is reached. Tells about every change: the old number, the new one. */
    fun finishWork(career: Int, changed: (Int, Int) -> Unit) = each { i, f ->
        if (f.type != Memory.PLACES[career]) return@each
        val done = Furniture(Memory.TROPHIES[career], f.x, f.y, f.direction)
        val number = add(done)
        // the original falls when the house is full
        if (number != -1) remove(i) else places[i] = done
        changed(i, if (number != -1) number else i)
    }
    inline fun each(action: (Int, Furniture) -> Unit) { for (i in 0 until size) get(i)?.let { action(i, it) } }

    companion object {
        /** Where the tools of the four careers stand at home, each is followed by the three of them. */
        val TOOLS = intArrayOf(17, 21, 25, 29)
    }
}

/** What the shop with the flag [shop] sells, in the order of its list; 0 is the catalogue at home, which has all but the things of shops. */
fun ObjectTypes.forSale(shop: Int = 0) = types.indices.filter {
    types[it].price != -1 && if (shop == 0) !types[it].has(ObjectType.ANY_SHOP) else types[it].has(shop)
}

/**
 * Rules of putting furniture into the house of the player. Big things stand only on places the plan of the house has for things of their size,
 * small ones on the tables. While the player chooses, the places are shown by marks, which are objects of the scene too.
 * Money and what people were about to do with the thing are up to the caller.
 */
class Furnishing(private val scene: Scene, val list: FurnitureList) {
    private val types = scene.types
    private val grid = scene.grid

    /** Directions in which a thing can stand with its corner in the cell, by bits. Its own cells have to be free, see [SceneObject.settle]. */
    fun directions(type: Int, x: Int, y: Int): Int {
        val of = types[type]
        var found = 0
        for (d in 0..3) {
            if (!of.has(ObjectType.FACES shl d)) continue
            val w = if (d and 1 == 1) of.depth else of.width; val h = if (d and 1 == 1) of.width else of.depth
            if (!of.has(ObjectType.SMALL) && !(0 until w).all { i -> (0 until h).all { j -> grid.free(x - i, y - j) } }) continue
            if (!of.has(ObjectType.SMALL) && kept(x, y, w, h)) continue
            // somebody has to be able to come to it
            if (of.spotCount > 0 && (0 until of.spotCount).none { grid.free(x + of.spotX(it, d), y + of.spotY(it, d)) }) continue
            val wall = of.has(ObjectType.AT_WALL or ObjectType.NOT_AT_WALL) && wallBehind(x, y, of.width, of.depth, d)
            if (of.has(ObjectType.AT_WALL) && !wall || of.has(ObjectType.NOT_AT_WALL) && wall) continue
            found = found or (1 shl d)
        }
        return found
    }
    /** The player has chosen this place for a tool, that may be used up now. */
    private fun kept(x: Int, y: Int, w: Int, h: Int): Boolean {
        if (!scene.home || list.chosen.isEmpty()) return false
        list.each { _, f ->
            if (f.type !in list.chosen) return@each
            val turned = f.direction and 1 == 1; val all = list.sizes(f.type).map { types[it] }
            val wide = all.maxOf { if (turned) it.depth else it.width }; val deep = all.maxOf { if (turned) it.width else it.depth }
            if (x > f.x - wide && f.x > x - w && y > f.y - deep && f.y > y - h) return true
        }
        return false
    }
    private fun wallBehind(x: Int, y: Int, width: Int, depth: Int, direction: Int): Boolean {
        return Construction.backing(x, y, width, depth, direction).all { (bx, by) -> grid[bx, by] and Grid.SOLID != 0 }
    }
    private fun first(directions: Int) = if (directions == 0) -1 else Integer.numberOfTrailingZeros(directions)

    private fun smallThingAt(x: Int, y: Int): Boolean { list.each { _, f -> if (f.x == x && f.y == y && types[f.type].has(ObjectType.SMALL)) return true }; return false }

    /** Only in a house built anew and in the small one: there big things may stand wherever they are in nobody's way. */
    private fun rules() = if (scene.home && scene.view?.shape?.let { it.built || it.free } == true) Construction(scene, list) else null
    private fun allowed(rules: Construction?, type: Int, x: Int, y: Int): Int { val can = directions(type, x, y); return if (rules == null) can else can and (0..3).filter { can and (1 shl it) != 0 && rules.allows(types[type], x, y, it) }.sumOf { 1 shl it } }

    /** Shows where such a thing can be put. Returns how many places there are. */
    fun offer(type: Int): Int {
        val of = types[type]
        var count = 0
        val rules = if (of.has(ObjectType.SMALL)) null else rules()
        if (rules != null) {
            val shape = scene.view!!.shape
            for (i in shape.kind.indices) {
                if (shape.kind[i] != HouseShape.ROOM) continue
                val x = HouseShape.x(i); val y = HouseShape.y(i); val d = first(allowed(rules, type, x, y))
                if (d != -1) { scene.putInCell(MARK, x, y, d)?.depth(-18); count++ }
            }
            return count
        }
        list.each { _, f ->
            val place = types[f.type]
            if (of.has(ObjectType.SMALL)) {
                if (!place.has(ObjectType.TABLE)) return@each
                val turned = f.direction and 1 == 1
                for (i in 0 until if (turned) place.depth else place.width) for (j in 0 until if (turned) place.width else place.depth) {
                    if (smallThingAt(f.x - i, f.y - j)) continue
                    val d = first(directions(type, f.x - i, f.y - j))
                    if (d != -1) { scene.putInCell(MARK_ON_TABLE, f.x - i, f.y - j, d); count++ }
                }
            } else {
                if (!place.has(ObjectType.PLACEMARK) || place.width != of.width || place.depth != of.depth || (of.kind in OF_BATHROOM) != (f.type == BATHROOM_PLACE)) return@each
                val d = first(directions(type, f.x, f.y))
                if (d == -1 || scene.people.any { Grid.cell(it.x) == f.x && Grid.cell(it.y) == f.y }) return@each
                scene.putInCell(MARK, f.x, f.y, d)?.depth(-18)
                count++
            }
        }
        return count
    }
    fun endOffer() { for (o in scene.objects.toTypedArray()) if (o.has(ObjectType.PLACEMARK)) o.remove() }

    /** Puts a bought thing where the mark is; null if the house is full. */
    fun buy(type: Int, mark: SceneObject): SceneObject? {
        val number = list.add(Furniture(type, Grid.cell(mark.x), Grid.cell(mark.y), mark.direction))
        if (number == -1) return null
        endOffer()
        return scene.put(type, mark.x, mark.y, mark.direction, number = number)
    }
    /** For a thing bought in a shop while the player is away: it goes to the first empty place for things of one cell. */
    fun deliver(type: Int): Boolean {
        if (list.full) return false
        list.each { i, f ->
            var empty = f.type == DELIVERY_PLACE
            list.each { j, other -> if (i != j && other.x == f.x && other.y == f.y) empty = false }
            if (!empty) return@each
            val d = (0..3).firstOrNull { types[type].has(ObjectType.FACES shl it) } ?: return@each
            list.add(Furniture(type, f.x, f.y, d))
            return true
        }
        return false
    }
    fun sell(o: SceneObject) { list.remove(o.number); o.remove() }

    /** Somebody uses it or something stands on it: it has to stay. */
    fun inUse(o: SceneObject): Boolean {
        if (o.isTaken) return true
        if (o.has(ObjectType.TABLE)) {
            val turned = o.direction and 1 == 1
            for (i in 0 until if (turned) o.of.depth else o.of.width) for (j in 0 until if (turned) o.of.width else o.of.depth)
                if (smallThingAt(Grid.cell(o.x) - i, Grid.cell(o.y) - j)) return true
        }
        return scene.people.any { it.seat === o }
    }

    /** A trophy stands by the rules of the things of careers, on the grass too. */
    private fun sides(o: SceneObject): Int { val x = Grid.cell(o.x); val y = Grid.cell(o.y)
        if (o.type !in Memory.TROPHIES || scene.view == null) return allowed(rules(), o.type, x, y)
        val rules = Construction(scene, list); return (0..3).filter { o.has(ObjectType.FACES shl it) && rules.stands(o.of, x, y, it) == HouseShape.FINE }.sumOf { 1 shl it }
    }
    /** The next direction it can have here, or the one it has. */
    private fun nextDirection(o: SceneObject): Int {
        if (!o.has(ObjectType.SMALL)) o.settle(false)
        val can = if (o.has(ObjectType.SMALL)) directions(o.type, Grid.cell(o.x), Grid.cell(o.y)) else { val m = o.marks; o.marks = m or SceneObject.LIFTED; sides(o).also { o.marks = m } }
        if (!o.has(ObjectType.SMALL)) o.settle()
        return (1..4).map { (o.direction + it) % 4 }.firstOrNull { can and (1 shl it) != 0 } ?: o.direction
    }
    fun canTurn(o: SceneObject) = nextDirection(o) != o.direction
    fun canMove(o: SceneObject): Boolean { val m = o.marks; o.settle(false); o.marks = m or SceneObject.LIFTED; val places = offer(o.type); endOffer(); o.marks = m; o.settle(); return places > 0 }
    fun canSell(o: SceneObject) = o.of.resale > 0

    fun turn(o: SceneObject) {
        val d = nextDirection(o)
        o.settle(false); o.turn(d); o.settle()
        list.put(o.number, Grid.cell(o.x), Grid.cell(o.y), d)
    }
    /** Takes it up and shows where it can go; [drop] has to follow. */
    fun lift(o: SceneObject): Int { o.settle(false); o.marks = o.marks or SceneObject.LIFTED; return offer(o.type) }
    /** Puts it to the [mark], or back without one. */
    fun drop(o: SceneObject, mark: SceneObject?) {
        o.marks = o.marks and SceneObject.LIFTED.inv()
        if (mark != null) {
            o.settle(false); o.move(mark.x, mark.y); o.turn(mark.direction)
            list.put(o.number, Grid.cell(o.x), Grid.cell(o.y), o.direction)
        }
        o.settle()
        endOffer()
    }

    private companion object {
        const val MARK = 8; const val MARK_ON_TABLE = 9
        const val BATHROOM_PLACE = 15; const val DELIVERY_PLACE = 16
        val OF_BATHROOM = intArrayOf(12, 13, 18)
    }
}
