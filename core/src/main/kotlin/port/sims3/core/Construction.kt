package port.sims3.core

import kotlin.math.abs

/**
 * What may be built in the house of the player, and what it costs. Everybody has to be able to come to everything he could come to before:
 * a room without a way in gets an opening by itself. Nothing is changed here, see [HouseShape.build] and [Scene.rebuilt].
 */
class Construction(private val scene: Scene, private val list: FurnitureList, /** the place of a tool that is not kept, as it is looking for another one */ private val moving: Int = -1) {
    private val shape = scene.view!!.shape
    private val surfaces = scene.view!!.surfaces
    /** [cells] and what is [fits] into them is what the house would be; with a [reason] other than [HouseShape.FINE] it cannot be. A [price] under 0 is money that comes back. */
    class Work(val cells: ByteArray, val reason: Int, val price: Int, val fits: IntArray)

    // what is there

    private fun footprint(x: Int, y: Int, w: Int, d: Int, direction: Int, action: (Int) -> Unit) {
        val turned = direction and 1 == 1
        for (i in 0 until maxOf(if (turned) d else w, 1)) for (j in 0 until maxOf(if (turned) w else d, 1)) if (inMap(x - i, y - j)) action(HouseShape.at(x - i, y - j))
    }
    /** Hidden places: where people come in and work, where bought things are left. */
    private val needed = BooleanArray(SIZE * SIZE).also { cells ->
        list.each { _, f ->
            if (f.type == moving) return@each
            val sizes = when (f.type) { in FurnitureList.TOOLS -> list.sizes(f.type).toList(); in Memory.PLACES -> Memory.TROPHIES.toList(); in HIDDEN -> listOf(f.type); else -> return@each }.map { scene.types[it] }
            footprint(f.x, f.y, sizes.maxOf { it.width }, sizes.maxOf { it.depth }, f.direction) { cells[it] = true }
        }
        for (i in cells.indices) if (shape.isKept(i)) cells[i] = true
    }
    /** Where tools of careers stand: a room may be built around them. */
    private val tools = BooleanArray(SIZE * SIZE).also { cells ->
        list.each { _, f -> if (f.type in FurnitureList.TOOLS && f.type != moving) list.sizes(f.type).map { scene.types[it] }.let { s -> footprint(f.x, f.y, s.maxOf { it.width }, s.maxOf { it.depth }, f.direction) { cells[it] = true } } }
    }
    private val real = scene.objects.filter { it !is Walker && !it.has(ObjectType.PLACEMARK) && !it.marked(SceneObject.LIFTED) && it.type !in PASSING }
    private val things = BooleanArray(SIZE * SIZE).also { cells -> for (o in real) footprint(Grid.cell(o.x), Grid.cell(o.y), o.of.width, o.of.depth, o.direction) { cells[it] = true } }
    private val people = BooleanArray(SIZE * SIZE).also { cells -> for (p in scene.people) footprint(Grid.cell(p.x), Grid.cell(p.y), 1, 1, 0) { cells[it] = true } }

    /** Cells that can be come to from the front door. */
    private fun reach(grid: Grid, into: BooleanArray = BooleanArray(SIZE * SIZE)): BooleanArray {
        into.fill(false); var count = 0
        fun visit(x: Int, y: Int) { if (inMap(x, y) && grid.free(x, y)) { val i = HouseShape.at(x, y); if (!into[i]) { into[i] = true; open[count++] = i } } }
        for (e in scene.entrances) if (e.type == HouseShape.INSIDE) visit(e.x, e.y)
        while (count > 0) { val i = open[--count]; val x = HouseShape.x(i); val y = HouseShape.y(i); visit(x - 1, y); visit(x + 1, y); visit(x, y - 1); visit(x, y + 1) }
        return into
    }
    private val open = IntArray(SIZE * SIZE)
    private val before = reach(scene.grid)
    /** Each is a thing by the cells from which it is used: one of them has to be left. */
    private fun spots(o: SceneObject) = IntArray(o.of.spotCount) { val x = Grid.cell(o.spotX(it)); val y = Grid.cell(o.spotY(it)); if (inMap(x, y)) HouseShape.at(x, y) else 0 }
    private val uses = real.map(::spots).filter { s -> s.any { before[it] } } +
        scene.entrances.filter { it.type == HouseShape.STREET }.map { intArrayOf(HouseShape.at(it.x, it.y)) }.filter { before[it[0]] } +
        scene.people.map { intArrayOf(HouseShape.at(Grid.cell(it.x), Grid.cell(it.y))) }.filter { before[it[0]] }
    /** Walls behind high things: a window there would not be seen. */
    private val hidden = BooleanArray(SIZE * SIZE).also { cells ->
        for (o in real) if (o.has(ObjectType.AT_WALL) && o.of.kind != COUNTER) for ((x, y) in backing(Grid.cell(o.x), Grid.cell(o.y), o.of.width, o.of.depth, o.direction)) if (inMap(x, y)) cells[HouseShape.at(x, y)] = true
    }
    /** Walls that things hang on or lean against. */
    private val backs = BooleanArray(SIZE * SIZE).also { cells ->
        for (o in real) if (o.has(ObjectType.AT_WALL)) backing(Grid.cell(o.x), Grid.cell(o.y), o.of.width, o.of.depth, o.direction).let { b -> if (b.all { (x, y) -> scene.grid[x, y] and Grid.SOLID != 0 }) for ((x, y) in b) if (inMap(x, y)) cells[HouseShape.at(x, y)] = true }
    }

    // works

    /** A room with its walls between two corners. Walls that are there already are shared. */
    fun room(x0: Int, y0: Int, x1: Int, y1: Int): Work {
        val left = minOf(x0, x1); val right = maxOf(x0, x1); val top = minOf(y0, y1); val bottom = maxOf(y0, y1)
        val next = shape.kind.copyOf()
        if (right - left < 3 || bottom - top < 3) return Work(next, HouseShape.SMALL, 0, shape.fit)
        for (x in left..right) for (y in top..bottom) {
            if (!inMap(x, y)) return Work(next, HouseShape.NOT_HERE, 0, shape.fit)
            val i = HouseShape.at(x, y)
            if (x == left || x == right || y == top || y == bottom) { if (next[i] == HouseShape.OUTSIDE || next[i] == HouseShape.ROOM) next[i] = HouseShape.WALL }
            else if (next[i] == HouseShape.OUTSIDE) next[i] = HouseShape.ROOM
        }
        return judge(next)
    }
    /** The cells of a straight line, along the longer way. */
    fun line(x0: Int, y0: Int, x1: Int, y1: Int): List<Int> =
        (if (abs(x1 - x0) >= abs(y1 - y0)) (minOf(x0, x1)..maxOf(x0, x1)).map { it to y0 } else (minOf(y0, y1)..maxOf(y0, y1)).map { x0 to it }).filter { (x, y) -> inMap(x, y) }.map { (x, y) -> HouseShape.at(x, y) }
    /** A wall inside of the house; it closes openings too. */
    fun wall(cells: List<Int>): Work {
        val next = shape.kind.copyOf()
        for (i in cells) if (next[i] == HouseShape.ROOM || next[i] == HouseShape.OPENING) next[i] = HouseShape.WALL
        // who closes an opening does not want another one instead of it
        return judge(next, cells.any { shape.kind[it] == HouseShape.ROOM })
    }
    /** An opening of one cell, or null if there is no wall between two rooms. */
    fun opening(i: Int): Work? {
        if (shape.kind[i] != HouseShape.WALL || !across(i, 1) && !across(i, SIZE)) return null
        return judge(shape.kind.copyOf().also { it[i] = if (across(i, 1) && across(i, SIZE)) HouseShape.ROOM else HouseShape.OPENING })
    }
    /** An opening as wide as the line: where it goes along a wall between two rooms. */
    fun openings(cells: List<Int>): Work {
        val next = shape.kind.copyOf()
        for (i in cells) if (next[i] == HouseShape.WALL && (across(i, 1) || across(i, SIZE))) next[i] = HouseShape.OPENING
        return judge(next)
    }
    /** A door in a straight wall or an opening, what is left of a wide one is closed. At the front door it is only its look. Null if there is no place. */
    fun door(i: Int, number: Int): Work? {
        val next = shape.kind.copyOf(); val fits = shape.fit.copyOf(); fits[i] = number
        if (i != shape.front) {
            if (next[i] != HouseShape.WALL && next[i] != HouseShape.OPENING || shape.isKept(i)) return null
            val by = shape.across(next, i); if (by == 0) return null
            next[i] = HouseShape.OPENING
            for (step in intArrayOf(by - SIZE - 1, SIZE + 1 - by)) { var j = i + step; while (j in next.indices && next[j] == HouseShape.OPENING && fits[j] == 0 && !shape.isKept(j)) { next[j] = HouseShape.WALL; j += step } }
        }
        return if (shape.suits(next, fits, i)) judge(next, fits = fits) else null
    }
    /** A window, in outer walls only. */
    fun window(i: Int, number: Int): Work? {
        if (shape.kind[i] != HouseShape.WALL || !shape.suits(shape.kind, shape.fit, i)) return null
        val by = shape.across(shape.kind, i); if (shape.kind[i - by] == HouseShape.ROOM && shape.kind[i + by] == HouseShape.ROOM) return null
        return judge(shape.kind.copyOf(), fits = shape.fit.copyOf().also { it[i] = number })
    }
    /** Takes the door or the window out. A wall closes what led to the garden. */
    fun bare(i: Int): Work? {
        if (shape.fit[i] == 0) return null
        val next = shape.kind.copyOf(); val by = shape.across(next, i)
        if (next[i] == HouseShape.OPENING && !shape.isKept(i) && by != 0 && (next[i - by] == HouseShape.OUTSIDE || next[i + by] == HouseShape.OUTSIDE)) next[i] = HouseShape.WALL
        return judge(next, fits = shape.fit.copyOf().also { it[i] = 0 })
    }
    /** The straight wall between two rooms with its openings goes, and they are one. Null if there is none. */
    fun noWall(i: Int): Work? {
        if (shape.kind[i] != HouseShape.WALL && shape.kind[i] != HouseShape.OPENING) return null
        val side = if (across(i, 1)) 1 else if (across(i, SIZE)) SIZE else return null; val along = SIZE + 1 - side
        val next = shape.kind.copyOf()
        fun goes(j: Int) = j in next.indices && (shape.kind[j] == HouseShape.WALL || shape.kind[j] == HouseShape.OPENING) && across(j, side)
        var j = i; while (goes(j)) { next[j] = HouseShape.ROOM; j += along }
        j = i - along; while (goes(j)) { next[j] = HouseShape.ROOM; j -= along }
        return judge(next)
    }
    /** The room goes with all walls that no other one needs. */
    fun noRoom(i: Int): Work? {
        val room = shape.room[i]; if (room == -1) return null
        val next = shape.kind.copyOf()
        for (j in next.indices) if (shape.room[j] == room) next[j] = HouseShape.OUTSIDE
        fun beside(j: Int, what: Byte): Boolean { for (dx in -1..1) for (dy in -1..1) if (HouseShape.kindOf(next, HouseShape.x(j) + dx, HouseShape.y(j) + dy) == what) return true; return false }
        for (j in next.indices) if ((next[j] == HouseShape.WALL || next[j] == HouseShape.OPENING) && !beside(j, HouseShape.ROOM)) next[j] = HouseShape.OUTSIDE
        for (j in next.indices) if (next[j] == HouseShape.OPENING && shape.fit[j] == 0 && !shape.isKept(j) && intArrayOf(j - 1, j + 1, j - SIZE, j + SIZE).any { next[it] == HouseShape.OUTSIDE }) next[j] = HouseShape.WALL
        return judge(next)
    }
    private fun across(i: Int, by: Int) = i - by >= 0 && i + by < SIZE * SIZE && shape.kind[i - by] == HouseShape.ROOM && shape.kind[i + by] == HouseShape.ROOM

    // rules

    private val scratch = Grid(); private val after = BooleanArray(SIZE * SIZE); private val numbers = IntArray(SIZE * SIZE)
    private fun lay(cells: ByteArray) { shape.lay(scratch, cells); for (i in scene.fences) scratch.cells[i] = (scratch.cells[i].toInt() or Grid.BLOCKED).toByte(); for (o in real) o.cover(scratch) }

    private fun judge(next: ByteArray, mayOpen: Boolean = true, fits: IntArray = IntArray(next.size) { if (next[it] == shape.kind[it]) shape.fit[it] else 0 }): Work {
        val now = shape.kind; var reason = HouseShape.FINE; var same = true
        fun no(why: Int) = Work(next, why, 0, fits)
        shape.suit(next, fits)
        for (i in next.indices) {
            if (fits[i] != shape.fit[i]) { same = false; if (fits[i] != 0 && hidden[i]) return no(HouseShape.AT_WALL); if (fits[i] != 0 && needed[i] && !shape.isKept(i)) return no(HouseShape.NEEDED) }
            if (next[i] == now[i]) continue
            same = false
            if (now[i] == HouseShape.OUTSIDE && !shape.plot[i]) return no(HouseShape.NOT_HERE)
            if (backs[i] && next[i] != HouseShape.WALL) reason = HouseShape.AT_WALL else if (needed[i] && now[i] == HouseShape.WALL) reason = HouseShape.NEEDED
            if ((next[i] == HouseShape.WALL || next[i] == HouseShape.OUTSIDE || now[i] == HouseShape.OUTSIDE) && !(tools[i] && next[i] == HouseShape.ROOM)) { if (needed[i]) reason = HouseShape.NEEDED else if (things[i]) reason = HouseShape.THINGS else if (people[i]) reason = HouseShape.PEOPLE }
            if (reason != HouseShape.FINE) return no(reason)
        }
        if (same) return no(HouseShape.SAME)
        shape.fault(next, fits).let { if (it != HouseShape.FINE) return no(it) }
        lay(next); reach(scratch, after)
        while (true) {
            val count = shape.rooms(next, numbers)
            val come = BooleanArray(count); val had = BooleanArray(count); val fresh = BooleanArray(count)
            for (i in next.indices) { val n = numbers[i]; if (n == -1) continue; if (after[i]) come[n] = true; if (before[i]) had[n] = true; if (now[i] != HouseShape.ROOM) fresh[n] = true }
            val lost = (0 until count).firstOrNull { !come[it] && (had[it] || fresh[it]) } ?: break
            if (!mayOpen) return no(HouseShape.NO_WAY)
            val made = open(next, now, lost); if (made == -1) return no(HouseShape.NO_WAY)
            fits[made] = 0
            lay(next); reach(scratch, after)
        }
        // a new door leads from somewhere to somewhere
        for (i in next.indices) if (fits[i] != 0 && next[i] == HouseShape.OPENING && now[i] != HouseShape.OPENING) {
            val by = shape.across(next, i); for (j in intArrayOf(i - by, i + by)) if (!after[j]) return no(if (things[j]) HouseShape.THINGS else HouseShape.NO_WAY)
        }
        shape.suit(next, fits)
        // a corner full of furniture may have been closed
        if (!shape.whole(next)) return no(HouseShape.NO_WAY)
        for (u in uses) if (u.none { after[it] }) return no(HouseShape.CUT_OFF)
        return Work(next, shape.fault(next, fits), price(next, fits), fits)
    }
    /** Makes an opening to the room and returns its cell or -1: in the middle of a new wall if there is one, else of an old one. */
    private fun open(next: ByteArray, now: ByteArray, room: Int): Int {
        val can = ArrayList<Int>()
        for (i in next.indices) {
            if (next[i] != HouseShape.WALL || backs[i] || shape.isKept(i)) continue
            for (side in intArrayOf(1, SIZE)) {
                val a = i - side; val b = i + side; val along = SIZE + 1 - side
                if (a < 0 || b >= next.size || next[a] != HouseShape.ROOM || next[b] != HouseShape.ROOM || i - along < 0 || i + along >= next.size || next[i - along] != HouseShape.WALL || next[i + along] != HouseShape.WALL) continue
                val from = if (numbers[a] == room) b else if (numbers[b] == room) a else continue; val to = a + b - from
                if (after[from] && !after[to] && scratch.free(HouseShape.x(to), HouseShape.y(to))) can += i
            }
        }
        val best = can.filter { now[it] != HouseShape.WALL }.ifEmpty { can }
        if (best.isEmpty()) return -1
        val x = best.sumOf { HouseShape.x(it) } / best.size; val y = best.sumOf { HouseShape.y(it) } / best.size
        return best.minByOrNull { abs(HouseShape.x(it) - x) + abs(HouseShape.y(it) - y) }!!.also { next[it] = HouseShape.OPENING }
    }
    /** Half of the money comes back for what the player has built, nothing for what was there at first. */
    private fun price(next: ByteArray, fits: IntArray): Int {
        fun wall(k: Byte) = k == HouseShape.WALL || k == HouseShape.OPENING
        var sum = 0
        fun fitted(cells: ByteArray, i: Int, n: Int) = if (n == 0) 0 else (if (cells[i] == HouseShape.WALL) surfaces.window(n) else surfaces.door(n))?.price ?: 0
        for (i in next.indices) {
            if (fits[i] != shape.fit[i] || fits[i] != 0 && (next[i] == HouseShape.WALL) != (shape.kind[i] == HouseShape.WALL)) sum += fitted(next, i, fits[i]) - (if (shape.fit[i] == shape.firstFit(i)) 0 else fitted(shape.kind, i, shape.fit[i]) / 2)
            val a = shape.kind[i]; val b = next[i]; if (a == b) continue
            val first = shape.first(i)
            if (b == HouseShape.WALL || wall(b) && !wall(a)) sum += WALL_PRICE else if (a == HouseShape.WALL && b != HouseShape.OPENING && !wall(first)) sum -= WALL_PRICE / 2
            if (a == HouseShape.OUTSIDE && b == HouseShape.ROOM) sum += FLOOR_PRICE else if (a == HouseShape.ROOM && b == HouseShape.OUTSIDE && first == HouseShape.OUTSIDE) sum -= FLOOR_PRICE / 2
        }
        return sum
    }

    // furniture

    /** Whether a big thing may stand in a house built anew: indoors, not on a hidden place, and nobody is cut off by it. */
    fun allows(of: ObjectType, x: Int, y: Int, direction: Int): Boolean {
        var fine = true
        footprint(x, y, of.width, of.depth, direction) { i -> if (shape.kind[i] != HouseShape.ROOM || needed[i] || people[i]) fine = false }
        // a high thing does not hide a window
        if (!fine || of.has(ObjectType.AT_WALL) && of.kind != COUNTER && backing(x, y, of.width, of.depth, direction).any { (bx, by) -> inMap(bx, by) && shape.fit[HouseShape.at(bx, by)] != 0 }) return false
        return leaves(of, x, y, direction) && used(of, x, y, direction)
    }
    /** Whether everybody can still come to everything when it stands there; [after] is what can be come to then. */
    private fun leaves(of: ObjectType, x: Int, y: Int, direction: Int): Boolean {
        scene.grid.cells.copyInto(scratch.cells)
        footprint(x, y, of.width, of.depth, direction) { i -> scratch.cells[i] = (scratch.cells[i].toInt() or Grid.BLOCKED).toByte() }
        reach(scratch, after)
        for (i in ways) if (!after[i]) return false
        // an empty room is not closed either
        for (cells in halls) if (cells.none { after[it] }) return false
        for (u in uses) if (u.none { after[it] }) return false
        return true
    }
    private fun used(of: ObjectType, x: Int, y: Int, direction: Int) = of.spotCount == 0 || (0 until of.spotCount).any { val sx = x + of.spotX(it, direction); val sy = y + of.spotY(it, direction); inMap(sx, sy) && after[HouseShape.at(sx, sy)] }
    /** Whether a thing for a hobby may stand there, in the house or on the grass: [HouseShape.FINE] or why not. */
    fun stands(of: ObjectType, x: Int, y: Int, direction: Int): Int {
        var reason = HouseShape.FINE; var cells = 0
        footprint(x, y, of.width, of.depth, direction) { i ->
            cells++
            if (shape.kind[i] != HouseShape.ROOM && !(shape.kind[i] == HouseShape.OUTSIDE && shape.plot[i])) reason = HouseShape.NOT_HERE
            else if (reason == HouseShape.FINE) reason = if (needed[i]) HouseShape.NEEDED else if (people[i]) HouseShape.PEOPLE else if (things[i] || !scene.grid.free(HouseShape.x(i), HouseShape.y(i))) HouseShape.THINGS else reason
        }
        return if (reason != HouseShape.FINE) reason else if (cells != maxOf(of.width, 1) * maxOf(of.depth, 1)) HouseShape.NOT_HERE
            else if (!leaves(of, x, y, direction)) HouseShape.CUT_OFF else if (!used(of, x, y, direction)) HouseShape.NO_WAY else HouseShape.FINE
    }
    /** The cells of every room that can be come to. */
    private val halls = shape.kind.indices.filter { shape.kind[it] == HouseShape.ROOM && before[it] }.groupBy { shape.room[it] }.values.map { it.toIntArray() }
    /** Openings, and both sides of doors. */
    private val ways = shape.kind.indices.filter { shape.kind[it] == HouseShape.OPENING }.flatMap { i -> val by = if (shape.fit[i] == 0) 0 else shape.across(shape.kind, i); listOf(i - by, i, i + by) }.filter { before[it] }.distinct().toIntArray()

    companion object {
        private const val SIZE = HouseShape.SIZE
        /** Counters are low enough for a window over them. */
        private const val COUNTER = 13
        const val WALL_PRICE = 50; const val FLOOR_PRICE = 20
        private val HIDDEN = intArrayOf(HouseShape.INSIDE, HouseShape.STREET, 16)
        /** Puffs and numbers over things. */
        private val PASSING = intArrayOf(5, 6, HouseShape.INSIDE, HouseShape.STREET)
        private fun inMap(x: Int, y: Int) = x in -HouseShape.HALF until HouseShape.HALF && y in -HouseShape.HALF until HouseShape.HALF
        /** The cells behind the back of a thing. */
        fun backing(x: Int, y: Int, width: Int, depth: Int, direction: Int): List<Pair<Int, Int>> {
            val by = if (direction < 2) 1 else -1
            return (0 until depth).map { if (direction and 1 == 0) (if (by > 0) x - width else x + 1) to y - it else x - it to (if (by > 0) y - width else y + 1) }
        }
    }
}
