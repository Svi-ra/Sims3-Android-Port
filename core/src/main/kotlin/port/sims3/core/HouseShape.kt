package port.sims3.core

/**
 * A house by cells of the [Grid]: what every cell is, its floor and the finish of the walls that are seen from it. So a wall has a finish
 * of its own on each side, and a room may have any form. Cells are numbered as in the grid, see [at]. The player may [build] it anew.
 */
class HouseShape(plan: HousePlan, /** of the same plan, before anything stands there */ grid: Grid) {
    val kind = ByteArray(SIZE * SIZE)
    /** The number of the room, or -1: that in the plan, but in a house built anew they are counted again. */
    val room = IntArray(SIZE * SIZE) { -1 }
    /** Column in the tables of [WallStyles] or a number of [Surfaces], or -1 for no floor. */
    val floor = IntArray(SIZE * SIZE) { -1 }
    /** The same for walls that are seen from this cell: those to the left, that look along x, and those to the right, that look along y. */
    val finish = Array(2) { IntArray(SIZE * SIZE) { OUTER } }
    /** A number of [Surfaces], or -1 for the roof that such a house has. */
    var roof = -1
    /** What is fitted into the wall: the number of a door in an opening or of a window in a wall, 0 for nothing. Doors open by themselves; only the front door is a thing, and a number there is its other look. */
    val fit = IntArray(SIZE * SIZE)
    /** Cells with nothing but grass or the house on them, where one may build. */
    var plot = BooleanArray(SIZE * SIZE); internal set

    init {
        plan.rooms.forEachIndexed { n, r ->
            for (y in r.y - 1..r.y + r.h) for (x in r.x - 1..r.x + r.w) {
                val i = at(x, y)
                if (x == r.x - 1 || y == r.y - 1 || x == r.x + r.w || y == r.y + r.h) kind[i] = WALL
                else { kind[i] = ROOM; room[i] = n; floor[i] = r.floor; for (f in finish) f[i] = r.wall }
            }
        }
        for (d in plan.doorways) {
            val along = this[d.x - 1, d.y] == WALL
            for (k in 0 until d.length) kind[if (along) at(d.x + k, d.y) else at(d.x, d.y + k)] = OPENING
        }
        // where wide openings meet, the original leaves a piece of the wall that its plan does not tell about
        for (i in kind.indices) if (kind[i] == OPENING && !grid.free(x(i), y(i))) kind[i] = WALL
    }
    private val firstKind = kind.copyOf(); private val firstRoom = room.copyOf(); private val firstCells = grid.cells.copyOf()
    private val firstFit = IntArray(SIZE * SIZE).also { for ((x, y, n) in plan.fits) it[at(x, y)] = n; it.copyInto(fit) }
    private val firstFloor = floor.copyOf(); private val firstFinish = finish.map { it.copyOf() }
    /** What people come in by has to stay as it is. */
    private val kept = plan.furniture.filter { it.type == INSIDE || it.type == STREET || it.type == FRONT_DOOR }.map { at(it.x, it.y) }.toIntArray()
    val front = plan.furniture.firstOrNull { it.type == FRONT_DOOR }?.let { at(it.x, it.y) } ?: -1
    private val inside = plan.furniture.filter { it.type == INSIDE }.map { at(it.x, it.y) }.toIntArray()

    /** See [HousePlan.free]. */
    val free = plan.free
    /** The walls are not those of the plan, or something else is fitted into them. */
    var built = false; private set
    fun first(i: Int) = firstKind[i]
    fun firstFit(i: Int) = firstFit[i]
    fun isKept(i: Int) = i in kept

    // the finish of cells that nobody has painted

    private fun bareFloor(i: Int) = if (kind[i] != ROOM) -1 else if (firstFloor[i] != -1) firstFloor[i] else 0
    private fun bareWall(d: Int, i: Int) = if (kind[i] != ROOM) OUTER else if (firstKind[i] == ROOM) firstFinish[d][i] else INNER

    /** What is not as in the plan of the original, under names for a saved life: cells and their styles in turn, for [NAMES] 4 cells and what they are, for 5 cells and what is fitted there. */
    fun changes(): Map<String, IntArray> {
        fun of(now: (Int) -> Int, first: (Int) -> Int) = kind.indices.filter { now(it) != first(it) }.flatMap { listOf(it, now(it)) }.toIntArray()
        return mapOf(NAMES[0] to of({ floor[it] }, ::bareFloor), NAMES[1] to of({ finish[0][it] }) { bareWall(0, it) }, NAMES[2] to of({ finish[1][it] }) { bareWall(1, it) },
            NAMES[3] to if (roof == -1) IntArray(0) else intArrayOf(roof), NAMES[4] to of({ kind[it].toInt() }) { firstKind[it].toInt() }, NAMES[5] to of({ fit[it] }) { firstFit[it] }).filterValues { it.isNotEmpty() }
    }
    /** Puts [changes] back. What cannot be is left out: a damaged record costs its paint, or all new walls if they do not make a house. */
    fun change(changes: Map<String, IntArray>, styles: WallStyles) {
        val cells = firstKind.copyOf(); var fine = true
        changes[NAMES[4]]?.let { v ->
            if (v.size % 2 != 0) fine = false
            for (k in 0 until v.size - 1 step 2) if (v[k] in cells.indices && v[k + 1] in OUTSIDE..OPENING) cells[v[k]] = v[k + 1].toByte() else fine = false
        }
        val fits = firstFit.copyOf()
        changes[NAMES[5]]?.let { v -> for (k in 0 until v.size - 1 step 2) if (v[k] in fits.indices && v[k + 1] in 0..999) fits[v[k]] = v[k + 1] }
        val all = fits.copyOf(); suit(cells, fits)
        if (fine && fault(cells, fits) == FINE && whole(cells)) cells.copyInto(kind) else { firstKind.copyInto(kind); all.copyInto(fits); suit(kind, fits) }
        fits.copyInto(fit)
        count()
        for (i in kind.indices) { floor[i] = bareFloor(i); for (d in 0..1) finish[d][i] = bareWall(d, i) }
        fun put(name: String, to: IntArray, columns: Int, fits: (Int) -> Boolean) {
            val v = changes[name] ?: return
            for (k in 0 until v.size - 1 step 2) if (v[k] in to.indices && fits(v[k]) && (v[k + 1] in 0 until columns || v[k + 1] > Surfaces.FIRST)) to[v[k]] = v[k + 1]
        }
        put(NAMES[0], floor, styles[4].size) { kind[it] == ROOM }
        for (d in 0..1) put(NAMES[d + 1], finish[d], styles[21].size) { kind[it] == ROOM || kind[it] == OUTSIDE }
        roof = changes[NAMES[3]]?.firstOrNull()?.takeIf { it > Surfaces.FIRST } ?: -1
    }
    /** Which cells have to be asked about [suits]: 1 for a wall along y, with rooms or the outside at both sides of it along x, [SIZE] for one along x, 0 for neither. */
    fun across(cells: ByteArray, i: Int): Int {
        val x = x(i); val y = y(i)
        fun open(k: Byte) = k == ROOM || k == OUTSIDE
        fun wall(k: Byte) = k == WALL || k == OPENING
        for ((step, dx, dy) in SIDES) {
            val a = kindOf(cells, x - dx, y - dy); val b = kindOf(cells, x + dx, y + dy)
            if (open(a) && open(b) && (a == ROOM || b == ROOM) && wall(kindOf(cells, x - dy, y - dx)) && wall(kindOf(cells, x + dy, y + dx))) return step
        }
        return 0
    }
    /** Whether what is fitted there can be: in a straight piece of a wall with nothing but wall at both sides, as it is wider than its cell. */
    fun suits(cells: ByteArray, fits: IntArray, i: Int): Boolean {
        if (cells[i] != WALL && cells[i] != OPENING) return false
        val by = across(cells, i); if (by == 0) return false
        val along = SIZE + 1 - by
        return cells[i - along] == WALL && cells[i + along] == WALL && fits[i - along] == 0 && fits[i + along] == 0
    }
    /** Takes out what has no place any more. */
    fun suit(cells: ByteArray, fits: IntArray) { do { var again = false; for (i in fits.indices) if (fits[i] != 0 && !suits(cells, fits, i)) { fits[i] = 0; again = true } } while (again) }
    val painted get() = built || fit.any { it != 0 } || roof != -1 || kind.indices.any { floor[it] != bareFloor(it) || finish[0][it] != bareWall(0, it) || finish[1][it] != bareWall(1, it) }

    // other walls

    /** Puts other cells, that have been found right with [fault]. New rooms and new outer walls get the finish that is beside them. */
    fun build(cells: ByteArray, fits: IntArray = fit) {
        val was = kind.copyOf()
        val front = (0..1).map { d -> kind.indices.filter { was[it] == OUTSIDE && near(was, it, WALL) }.groupingBy { finish[d][it] }.eachCount().maxByOrNull { it.value }?.key ?: OUTER }
        cells.copyInto(kind); if (fits !== fit) fits.copyInto(fit); count()
        for (i in kind.indices) when (kind[i]) {
            ROOM -> if (was[i] != ROOM) {
                // where a wall was between two rooms the first of them goes on
                val beside = if (was[i] == OUTSIDE) null else intArrayOf(i - 1, i - SIZE, i + 1, i + SIZE).firstOrNull { was[it] == ROOM && kind[it] == ROOM }
                floor[i] = if (beside != null) floor[beside] else bareFloor(i); for (d in 0..1) finish[d][i] = if (beside != null) finish[d][beside] else bareWall(d, i)
            }
            OUTSIDE -> { floor[i] = -1; val now = near(kind, i, WALL); if (!now || was[i] != OUTSIDE || !near(was, i, WALL)) for (d in 0..1) finish[d][i] = if (now) front[d] else OUTER }
            else -> { floor[i] = -1; for (f in finish) f[i] = OUTER }
        }
    }
    /** Counts the rooms. */
    private fun count() {
        val walls = !kind.contentEquals(firstKind); built = walls || !fit.contentEquals(firstFit)
        if (walls) rooms(kind, room) else firstRoom.copyInto(room)
    }
    /** Numbers the cells of every room in [to], from wall to wall. Returns how many rooms there are. */
    fun rooms(cells: ByteArray, to: IntArray): Int {
        to.fill(-1); var n = 0; val open = IntArray(SIZE * SIZE)
        for (start in cells.indices) {
            if (cells[start] != ROOM || to[start] != -1) continue
            var count = 1; open[0] = start; to[start] = n
            while (count > 0) {
                val i = open[--count]
                for (s in STEPS) { val j = i + s; if (j in cells.indices && cells[j] == ROOM && to[j] == -1) { to[j] = n; open[count++] = j } }
            }
            n++
        }
        return n
    }
    private fun near(cells: ByteArray, i: Int, what: Byte): Boolean { for (dx in -1..1) for (dy in -1..1) if (kindOf(cells, x(i) + dx, y(i) + dy) == what) return true; return false }
    /** Whether such cells can be a house: [FINE] or what is wrong. Things and people are not looked at. */
    fun fault(cells: ByteArray, fits: IntArray = fit): Int {
        for (i in kept) if (cells[i] != firstKind[i]) return NEEDED
        for (i in cells.indices) {
            if (cells[i] == firstKind[i] && cells[i] != ROOM && cells[i] != OPENING) continue
            val x = x(i); val y = y(i)
            if (cells[i] != OUTSIDE && firstKind[i] == OUTSIDE && !fits(x, y)) return NOT_HERE
            if (cells[i] == ROOM && near(cells, i, OUTSIDE)) return NOT_HERE
            val toGarden = cells[i] == OPENING && i !in kept && (kindOf(cells, x - 1, y) == OUTSIDE || kindOf(cells, x + 1, y) == OUTSIDE || kindOf(cells, x, y - 1) == OUTSIDE || kindOf(cells, x, y + 1) == OUTSIDE)
            // an opening to the garden needs a door
            if (toGarden && (fits[i] == 0 || !suits(cells, fits, i))) return NO_WAY
            if (cells[i] == OPENING && !toGarden && firstKind[i] != OPENING && !(walks(cells, x - 1, y) && walks(cells, x + 1, y) || walks(cells, x, y - 1) && walks(cells, x, y + 1))) return NO_WAY
        }
        return if (rooms(cells, IntArray(SIZE * SIZE)) > ROOMS) MANY else FINE
    }
    private fun walks(cells: ByteArray, x: Int, y: Int) = kindOf(cells, x, y).let { it == ROOM || it == OPENING }
    /** Every room can be come to from the front door. */
    fun whole(cells: ByteArray): Boolean {
        val seen = BooleanArray(SIZE * SIZE); val open = ArrayList<Int>()
        for (i in inside) if (!seen[i]) { seen[i] = true; open += i }
        while (open.isNotEmpty()) {
            val i = open.removeAt(open.size - 1)
            for (s in STEPS) { val j = i + s; if (j in cells.indices && !seen[j] && (cells[j] == ROOM || cells[j] == OPENING)) { seen[j] = true; open += j } }
        }
        return inside.isEmpty() || cells.indices.all { cells[it] != ROOM || seen[it] }
    }

    /** What the [grid] is before anything stands in the house, for these cells. */
    fun lay(grid: Grid, cells: ByteArray = kind) {
        if (cells.contentEquals(firstKind)) return firstCells.copyInto(grid.cells).let {}
        for (i in cells.indices) grid.cells[i] = when (cells[i]) { WALL -> Grid.BLOCKED or Grid.SOLID; ROOM -> Grid.ROOM or if (cells === kind) room[i] + 1 else 0; else -> 0 }.toByte()
        for (k in 0 until SIZE) for ((column, row) in arrayOf(0 to k, SIZE - 1 to k, k to 0, k to SIZE - 1))
            grid.mark(Grid.cell(Ground.x(column shl 20, row shl 19)), Grid.cell(Ground.y(column shl 20, row shl 19)), Grid.ALL, Grid.BLOCKED)
    }

    operator fun get(x: Int, y: Int): Byte = kindOf(kind, x, y)
    fun roomAt(x: Int, y: Int) = if (x in -HALF until HALF && y in -HALF until HALF) room[at(x, y)] else -1

    companion object {
        const val SIZE = Grid.SIZE; const val HALF = SIZE / 2
        const val OUTSIDE: Byte = 0; const val ROOM: Byte = 1; const val WALL: Byte = 2; const val OPENING: Byte = 3
        /** Outer walls of the original are always of this style. */
        const val OUTER = 0
        /** The wallpaper of new rooms. */
        private const val INNER = 1
        /** The grid has four bits for their numbers. */
        const val ROOMS = 15
        const val INSIDE = 2; const val STREET = 3; const val FRONT_DOOR = 53
        /** Why something cannot be built. */
        const val FINE = 0; const val NOT_HERE = 1; const val NEEDED = 2; const val THINGS = 3; const val PEOPLE = 4; const val NO_WAY = 5; const val CUT_OFF = 6; const val AT_WALL = 7; const val MANY = 8; const val SMALL = 9; const val SAME = 10
        val NAMES = listOf("paint.floor", "paint.left", "paint.right", "paint.roof", "build.cells", "build.fits")
        /** The step to the next cell across a wall and the same by x and y. */
        private val SIDES = listOf(Triple(1, 1, 0), Triple(SIZE, 0, 1))
        private val STEPS = intArrayOf(-1, 1, -SIZE, SIZE)
        fun at(x: Int, y: Int) = x + HALF + (y + HALF) * SIZE
        fun x(i: Int) = i % SIZE - HALF
        fun y(i: Int) = i / SIZE - HALF
        fun kindOf(cells: ByteArray, x: Int, y: Int): Byte = if (x in -HALF until HALF && y in -HALF until HALF) cells[at(x, y)] else OUTSIDE
        /** The walls and the roof are within the map, the street is not touched, and [PathFinder] sees the whole house at once. */
        fun fits(x: Int, y: Int) = x in -23..18 && y in -20..22 && x + y in -23..27 && x - y in -30..30
    }
}
