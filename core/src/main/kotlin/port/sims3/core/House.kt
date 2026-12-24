package port.sims3.core

/** What the ground grid knows about a cell: a cell is 8 units wide, the grid covers cells -32..31 both ways. */
class Grid {
    val cells = ByteArray(SIZE * SIZE)
    operator fun get(x: Int, y: Int): Int = if (x in -HALF until HALF && y in -HALF until HALF) cells[x + HALF + (y + HALF) * SIZE].toInt() else BLOCKED
    /** Keeps the bits of [keep], then adds [add]. Cells outside of the grid are left out. */
    fun mark(x: Int, y: Int, keep: Int, add: Int) {
        if (x !in -HALF until HALF || y !in -HALF until HALF) return
        val i = x + HALF + (y + HALF) * SIZE
        cells[i] = (cells[i].toInt() and keep or add).toByte()
    }
    /** What sticks out to the right goes on at the left edge, a row lower, as in the original: paths depend on it. */
    fun mark(x: Int, y: Int, w: Int, h: Int, keep: Int, add: Int) {
        for (i in x until x + w) for (j in y until y + h) {
            val at = i + HALF + (j + HALF) * SIZE
            if (at in cells.indices) cells[at] = (cells[at].toInt() and keep or add).toByte()
        }
    }
    fun free(x: Int, y: Int) = this[x, y] and BLOCKED == 0

    companion object {
        const val SIZE = 64; private const val HALF = 32
        const val ALL = 255
        /** Nobody can stand here. */
        const val BLOCKED = 128
        /** Blocked by the building or the map itself, not by an object. */
        const val SOLID = 64
        /** Doors of houses, in town roads. */
        const val WAY = 32
        /** A room; its number + 1 is in the low four bits. In town the edge of a road. */
        const val ROOM = 16
        fun cell(v: Int) = v shr 19
        fun middle(cell: Int) = (cell shl 19) + 0x40000
    }
}

/** Numbers of the styles of a room go to the tables of [WallStyles]. */
class Room(val x: Int, val y: Int, val w: Int, val h: Int, val floor: Int, val wall: Int)
/** An opening between two rooms or to the outside; it runs along x or along y, depending on the wall it is in. */
class Doorway(val x: Int, val y: Int, val length: Int)
class Furniture(val type: Int, val x: Int, val y: Int, val direction: Int)
class HousePlan(val id: Int, val rooms: List<Room>, val doorways: List<Doorway>, val furniture: List<Furniture>, /** furniture may stand on any free floor, there are no places for it */ val free: Boolean = false,
    /** Doors and windows by x, y and their number, see [HouseShape.fit]. */ val fits: List<Triple<Int, Int, Int>> = emptyList())

/** Tile numbers of floors and of every kind of wall piece, one column per style. */
class WallStyles(val tables: Array<IntArray>) {
    operator fun get(piece: Int) = tables[piece]
    fun has(piece: Int, tile: Int) = tile in tables[piece]
}

/** Lays the ground and the walls of a house out of its plan. */
class HouseBuilder(private val styles: WallStyles, private val random: Random) {
    val ground = ByteArray(SIZE * SIZE)
    val walls = ByteArray(SIZE * SIZE)
    val grid = Grid()

    /** Everything that depends on the plan alone. Furniture, the garden and the street come later, in this order: they share the random numbers. */
    fun build(plan: HousePlan) {
        grid.cells.fill(0); ground.fill(GRASS.toByte()); walls.fill(NONE.toByte())
        plan.rooms.forEachIndexed { i, r ->
            grid.mark(r.x, r.y, r.w, r.h, Grid.ALL, i + 1 or Grid.ROOM)
            grid.mark(r.x - 1, r.y - 1, r.w + 2, 1, Grid.ALL, Grid.BLOCKED)
            grid.mark(r.x - 1, r.y + r.h, r.w + 2, 1, Grid.ALL, Grid.BLOCKED)
            grid.mark(r.x - 1, r.y, 1, r.h, Grid.ALL, Grid.BLOCKED)
            grid.mark(r.x + r.w, r.y, 1, r.h, Grid.ALL, Grid.BLOCKED)
        }
        // checked one after another: an opening can change the direction of the next one
        val alongX = plan.doorways.map { d ->
            (grid[d.x - 1, d.y] and Grid.BLOCKED != 0).also { along -> if (along) grid.mark(d.x, d.y, d.length, 1, OPEN, 0) else grid.mark(d.x, d.y, 1, d.length, OPEN, 0) }
        }
        plan.rooms.forEach(::room)
        plan.doorways.forEachIndexed { i, d -> doorway(plan, d, alongX[i]) }
        join()
        for (i in grid.cells.indices) if (grid.cells[i].toInt() and Grid.BLOCKED != 0) grid.cells[i] = (grid.cells[i].toInt() or Grid.SOLID).toByte()
        for (column in 0 until SIZE) for (row in 0 until SIZE) {
            val wall = walls[column + row * SIZE].toInt()
            if (column == 0 || column == SIZE - 1 || row == 0 || row == SIZE - 1 || BLOCKING.any { styles.has(it, wall) })
                grid.mark(Grid.cell(Ground.x(column shl 20, row shl 19)), Grid.cell(Ground.y(column shl 20, row shl 19)), Grid.ALL, Grid.BLOCKED)
        }
    }

    private fun wall(i: Int, tile: Int) { walls[i] = tile.toByte() }

    /** The floor and the low walls around it. A room is a diamond on the screen: columns go from its left corner to the right one. */
    private fun room(r: Room) {
        val floor = styles[4][r.floor]
        var column = r.x + CENTER - r.y - r.h
        var top = r.x + CENTER + r.y + r.h; var bottom = top + 1
        for (i in 0 until r.w + r.h) {
            val up = i < r.h; val down = i < r.w
            wall(column + top * SIZE, styles[if (up) 11 else 17][r.wall])
            wall(column + (top - 1) * SIZE, styles[if (up) 7 else 13][r.wall])
            wall(column + bottom * SIZE, if (down) EDGE_LEFT else EDGE_RIGHT)
            for (row in top..bottom + 1) ground[column + row * SIZE] = floor.toByte()
            if (i == 0) wall(column - 1 + top * SIZE, styles[19][r.wall])
            else if (i == r.w + r.h - 1) wall(column + 1 + top * SIZE, styles[20][r.wall])
            column++
            if (i != r.w - 1) bottom += if (down) 1 else -1
            if (i != r.h - 1) top += if (up) -1 else 1
        }
    }

    private fun doorway(plan: HousePlan, d: Doorway, alongX: Boolean) {
        val before = (if (alongX) grid[d.x, d.y - 1] else grid[d.x - 1, d.y]) and 15
        val after = (if (alongX) grid[d.x, d.y + 1] else grid[d.x + 1, d.y]) and 15
        val floor = if (before == 0) 3 else plan.rooms[before - 1].floor
        val style = if (after == 0) 0 else plan.rooms[after - 1].wall
        var column = d.x + CENTER - d.y; var row = d.x + CENTER + d.y
        fun set(vararg tiles: Int) = tiles.forEachIndexed { i, t -> wall(column + (row + i) * SIZE, t) }
        if (alongX) {
            val sill = styles[6][floor]
            column--; set(styles[23][style], styles[24][style], sill)
            repeat(d.length) { column++; row++; set(NONE, NONE, sill) }
            column++; row++
            wall(column + row * SIZE, CORNER)
            if (walls[column + (row + 1) * SIZE].toInt() == NONE) { row++; set(styles[13][style], styles[17][style]) }
        } else {
            val sill = styles[5][floor]
            column -= 2; row += 2
            wall(column + row * SIZE, CORNER)
            if (walls[column + (row + 1) * SIZE].toInt() == NONE) { row++; set(styles[7][style], styles[11][style]); row-- }
            repeat(d.length) { column++; row--; set(NONE, NONE, sill) }
            column++; row--; set(styles[21][style], styles[22][style], sill)
        }
    }

    /** Goes over the columns from top to bottom, closes the gaps between the rooms and raises the far walls. Order matters: later tiles look at changed ones. */
    private fun join() {
        for (x in 1 until SIZE - 1) {
            var raised = false
            for (y in 0 until SIZE - 1) {
                val at = x + y * SIZE; val under = at + SIZE
                var ground = this.ground[at].toInt(); val groundUnder = this.ground[under].toInt()
                var here = walls[at].toInt(); var below = walls[under].toInt()
                fun up(rows: Int) = x + (y - rows) * SIZE

                if (here == EDGE_LEFT && below == NONE) below = styles[13][0]
                if (here == EDGE_RIGHT && below == NONE) below = styles[7][0]
                if (below == NONE && (styles.has(26, here) || styles.has(19, here))) {
                    below = styles[13][0]
                    if (walls[under].toInt() == NONE) wall(under, styles[17][0])
                }
                if (below == NONE && (styles.has(25, here) || styles.has(20, here))) {
                    below = styles[7][0]
                    if (walls[under].toInt() == NONE) wall(under, styles[11][0])
                }
                var style = styles[13].indexOf(here)
                if (style >= 0) {
                    if (styles.has(7, below) || styles.has(19, below)) here = styles[20][style]
                    else if (styles.has(4, groundUnder) && below == NONE) below = styles[17][style]
                }
                style = styles[7].indexOf(here)
                if (style >= 0) {
                    if (styles.has(13, below) || styles.has(20, below)) here = styles[19][style]
                    else if (styles.has(4, groundUnder) && below == NONE) below = styles[11][style]
                }
                val floor = styles[4].indexOf(ground)
                if (floor >= 0) {
                    val left = styles[7].indexOf(below).let { if (it >= 0) it else styles[19].indexOf(below) }
                    val right = styles[13].indexOf(below).let { if (it >= 0) it else styles[20].indexOf(below) }
                    if (left >= 0) {
                        if (!raised) {
                            for (i in 0..4) wall(up(i), styles[if (i == 4) 9 else 10][left])
                            here = styles[10][left]
                            wall(up(6), CORNER)
                            wall(up(5), styles[8][left])
                            if (walls[up(5) - 1].toInt() == CORNER) wall(up(5) - 1, EDGE_RIGHT)
                            val plain = styles[7].indexOf(below)
                            below = if (plain >= 0) styles[12][plain] else styles[26][styles[19].indexOf(below)]
                            raised = true
                        } else if (here == NONE) here = EDGE_RIGHT
                    } else if (right >= 0) {
                        if (!raised) {
                            for (i in 0..4) wall(up(i + 1), styles[if (i == 3) 15 else 16][right])
                            here = styles[16][right]
                            val beside = walls[up(6) - 1].toInt()
                            wall(up(6), if (beside == CORNER || styles.has(14, beside)) EDGE_LEFT else CORNER)
                            wall(up(5), styles[14][right])
                            if (walls[up(6) - 1].toInt() == CORNER) wall(up(6) - 1, EDGE_RIGHT)
                            val plain = styles[13].indexOf(below)
                            below = if (plain >= 0) styles[18][plain] else styles[25][styles[20].indexOf(below)]
                            raised = true
                        } else if (here == NONE) here = EDGE_LEFT
                    } else {
                        if (floor == 3 || floor == 4) ground = styles[3][random.range(0, styles[3].size - 1)]
                        if (styles.has(19, walls[at + 1].toInt())) {
                            if (!raised) {
                                for (i in 0..4) wall(up(i + 1), styles[if (i == 4) 29 else 28][0])
                                here = styles[27][0]
                                wall(up(6), styles[21][0])
                                raised = true
                            } else if (here == NONE) here = styles[21][0]
                            if (below == NONE) below = styles[22][0]
                        }
                        val beside = walls[at - 1].toInt()
                        if (styles.has(20, beside)) {
                            if (here == NONE) {
                                val s = styles[7].indexOf(walls[under - 1].toInt())
                                here = styles[23][s]; below = styles[24][s]
                            }
                        } else {
                            var s = styles[25].indexOf(beside)
                            if (s >= 0) {
                                if (!raised) {
                                    for (i in 0..4) wall(up(i + 1), styles[if (i == 4) 32 else 31][0])
                                    here = styles[30][0]
                                    wall(up(6), styles[23][0])
                                    if (walls[up(7) - 1].toInt() == CORNER) wall(up(7) - 1, EDGE_LEFT)
                                    s = 0 // the original forgets the style here
                                    raised = true
                                } else if (here == NONE) here = styles[23][s]
                                if (below == NONE) below = styles[24][s]
                            }
                        }
                    }
                }
                this.ground[at] = ground.toByte(); this.ground[under] = groundUnder.toByte()
                wall(at, here); wall(under, below)
            }
        }
    }

    private fun lay(column: Int, row: Int, tile: Int) { ground[column + row * SIZE] = tile.toByte() }

    /** The dug bed around the first plot for plants; x and y are its cell. */
    fun garden(x: Int, y: Int) {
        var column = x + CENTER - y - 4
        var top = x + CENTER + y + 4; var bottom = top
        lay(column - 1, top - 2, 4); lay(column - 1, top - 1, 12); lay(column - 1, top, 13); lay(column - 1, top + 1, 21)
        lay(column - 2, top - 1, 4); lay(column - 2, top, 21)
        for (i in 0 until 8) {
            val left = i < 4
            for (row in top until bottom) lay(column, row, if (random.range(0, 99) < 50) 6 else 7)
            lay(column, top - 1, if (left) 22 else 23)
            lay(column, top - 3, if (left) 4 else 5)
            lay(column, bottom, if (left) 15 else 14)
            lay(column, bottom + 2, if (left) 21 else 20)
            val stones = if (random.range(0, 99) < 50) 12 else 13
            lay(column, top - 2, stones); lay(column, bottom + 1, stones)
            if (i != 3) { bottom += if (left) 1 else -1; top += if (left) -1 else 1 }
            column++
        }
        lay(column, top - 3, 5); lay(column, top - 2, 12); lay(column, top - 1, 13); lay(column, top, 20)
        lay(column + 1, top - 2, 5); lay(column + 1, top - 1, 20)
    }

    /** Nothing but grass is on a cell, or a floor of the plan. */
    fun isGrass(x: Int, y: Int): Boolean {
        val column = x - y + CENTER; val row = x + y + CENTER
        for (c in column - 1..column) for (r in row..row + 1) { if (c !in 0 until SIZE || r !in 0 until SIZE) return false; val t = ground[c + r * SIZE].toInt(); if (!styles.has(3, t) && !styles.has(4, t)) return false }
        return true
    }
    /** Cells closed by [street]. */
    val fences = ArrayList<Int>()
    /** The path from the front door, whose cell is given, and the street. Returns the cells where the fence along the street stands. */
    fun street(doorX: Int, doorY: Int): List<Pair<Int, Int>> {
        var column = doorX + CENTER - doorY
        var row = doorX + 2 + CENTER + doorY + 2
        lay(column - 1, row - 1, 11); lay(column - 1, row, 19)
        while (column < SIZE && row < SIZE - 1) {
            lay(column, row, 11); lay(column, row - 1, 11); lay(column, row - 2, 3); lay(column, row + 1, 19)
            column++; row++
        }
        val strip = styles[0]
        column = SIZE - (strip.size - 1); row = SIZE - 1
        while (column in 0 until SIZE) {
            for (i in strip.indices) if (row + i < SIZE) {
                val other = if (column and 1 == 0) styles[1].indexOf(strip[i]) else -1
                lay(column, row + i, if (other >= 0) styles[2][other] else strip[i])
            }
            column++; row--
        }
        val fence = ArrayList<Pair<Int, Int>>()
        fun block(x: Int, y: Int) { grid.mark(x, y, Grid.ALL, Grid.BLOCKED); if (x in -32..31 && y in -32..31) fences += x + 32 + (y + 32) * SIZE }
        block(21, doorY)
        var y = doorY + 2
        while (y < 15) { block(21, y); block(21, y + 1); fence += 21 to y + 2; block(20, y + 3); block(21, y + 3); y += 4 }
        y = doorY - 1
        while (y > -14) { block(20, y); block(21, y); fence += 21 to y - 1; block(21, y - 2); block(21, y - 3); y -= 4 }
        return fence
    }

    companion object {
        const val SIZE = 64
        private const val CENTER = 32
        private const val OPEN = Grid.BLOCKED.inv()
        private const val GRASS = 16
        private const val NONE = -1
        /** Tops of walls. */
        private const val EDGE_RIGHT = 48; private const val CORNER = 52; private const val EDGE_LEFT = 56
        /** Pieces of walls nobody can stand on. */
        private val BLOCKING = intArrayOf(7, 8, 9, 10, 13, 14, 15, 16, 30, 31, 32)
    }
}
