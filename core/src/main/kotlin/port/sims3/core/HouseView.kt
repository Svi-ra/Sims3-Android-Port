package port.sims3.core

/**
 * Another look at a house than that of the original: walls of any height between the things and not under them, and a roof. It only draws:
 * where people can go is told by the grid. Pictures are made when they are needed first and are kept, as drawing allocates nothing.
 */
class HouseView(val shape: HouseShape, private val ground: ByteArray, private val tiles: Sheet, private val walls: Sheet, private val styles: WallStyles, internal val surfaces: Surfaces = Surfaces.NONE,
    /** The roof until another one is chosen. */ private val firstRoof: Surface? = null) {
    /** One of the constants, see [ORIGINAL]. */
    var mode = ORIGINAL
    /** Cells of walls that are low now, as they would hide what the player looks at. */
    private val lowered = BooleanArray(SIZE * SIZE)
    private var focus = IntArray(0)

    // which walls are in the way

    /** What has to be seen: cells, x and y in turn. Nothing changes until somebody is in another cell. */
    fun look(vararg cells: Int) {
        if (cells.contentEquals(focus)) return
        focus = cells
        lowered.fill(false)
        val opened = HashSet<Int>()
        for (i in cells.indices step 2) {
            val x = cells[i]; val y = cells[i + 1]
            if (shape[x, y] == HouseShape.OPENING) for ((nx, ny) in listOf(x - 1 to y, x to y - 1, x + 1 to y, x to y + 1)) open(shape.roomAt(nx, ny), opened) else open(shape.roomAt(x, y), opened)
            // a wall nearer to the eye covers a figure that is as wide as two cells
            for (dx in 0..REACH) for (dy in 0..REACH - dx) {
                if (dx - dy !in -SPREAD..SPREAD || !stands(x + dx, y + dy)) continue
                val behind = behind(x + dx, y + dy)
                if (behind != -1) open(behind, opened) else row(x + dx, y + dy)
            }
        }
    }
    /** The room whose near side this wall is, or -1. */
    private fun behind(x: Int, y: Int): Int { shape.roomAt(x - 1, y).let { if (it != -1) return it }; shape.roomAt(x, y - 1).let { if (it != -1) return it }; return shape.roomAt(x - 1, y - 1) }
    /** Lowers all near walls of the room. */
    private fun open(room: Int, opened: HashSet<Int>) {
        if (room == -1 || !opened.add(room)) return
        for (i in lowered.indices) if (stands(i)) {
            val x = HouseShape.x(i); val y = HouseShape.y(i)
            if (shape.roomAt(x - 1, y) == room || shape.roomAt(x, y - 1) == room || shape.roomAt(x - 1, y - 1) == room) lowered[i] = true
        }
    }
    /** Lowers an outer wall with nothing but grass behind it, from corner to corner. */
    private fun row(x: Int, y: Int) {
        fun go(dx: Int, dy: Int) {
            for (side in intArrayOf(-1, 1)) {
                var cx = x; var cy = y
                while (stands(cx, cy) && shape[cx - dy, cy - dx] == HouseShape.OUTSIDE) { lowered[HouseShape.at(cx, cy)] = true; cx += dx * side; cy += dy * side }
            }
        }
        if (shape[x, y - 1] == HouseShape.OUTSIDE) go(1, 0)
        if (shape[x - 1, y] == HouseShape.OUTSIDE) go(0, 1)
    }
    /** A wall or a door in it. */
    private fun stands(i: Int) = shape.kind[i] == HouseShape.WALL || shape.kind[i] == HouseShape.OPENING && shape.fit[i] != 0
    private fun stands(x: Int, y: Int) = x in -HouseShape.HALF until HouseShape.HALF && y in -HouseShape.HALF until HouseShape.HALF && stands(HouseShape.at(x, y))
    /** A door or a window needs the wall at both sides. */
    fun isLow(x: Int, y: Int): Boolean {
        if (shape[x, y] == HouseShape.OUTSIDE || shape.fit[HouseShape.at(x, y)] == 0) return low(x, y)
        val by = shape.across(shape.kind, HouseShape.at(x, y))
        return low(x, y) || if (by == 1) low(x, y - 1) || low(x, y + 1) else low(x - 1, y) || low(x + 1, y)
    }
    private fun low(x: Int, y: Int) = mode == FLOOR || mode == WALLS && lowered[HouseShape.at(x, y)] || mode == ORIGINAL && !far(x, y)
    /** A house that was painted anew cannot be shown by the original way, so here its look is repeated: only the farthest walls are high. */
    private fun far(x: Int, y: Int) = shape[x - 1, y] == HouseShape.OUTSIDE || shape[x, y - 1] == HouseShape.OUTSIDE || shape[x - 1, y - 1] == HouseShape.OUTSIDE
    private var painted = shape.painted
    val drawn get() = mode != ORIGINAL || painted || light != null
    internal var light: Light? = null
        set(value) { if ((value == null) != (field == null)) blocks.fill(null); field = value }
    /** The [shape] has got other colours. */
    fun repaint() {
        if (!cellsNow.contentEquals(shape.kind)) { cellsNow = shape.kind.copyOf(); housed = housed(); covered = covered(); depth = depth(); highest = depth.max(); rise = rise() }
        focus = IntArray(0); lowered.fill(false); doors = doors()
        painted = shape.painted; floors = null; blocks.fill(null); lastFlat = null; roofs.fill(null) }
    /** The roof is over it. */
    fun covers(cellX: Int, cellY: Int) = mode == ROOF && shape[cellX, cellY] == HouseShape.ROOM

    // doors open for whoever comes

    /** Cells of doors, and how far each is open, in ms of the time that it takes. */
    private var doors = doors(); private val opened = IntArray(SIZE * SIZE)
    private fun doors() = shape.kind.indices.filter { shape.fit[it] != 0 && shape.kind[it] == HouseShape.OPENING }.toIntArray()
    /** [ms] of the real time have gone. The front door opens with the thing that it is. */
    fun move(ms: Int, things: List<SceneObject>) {
        for (d in doors) {
            val x = HouseShape.x(d); val y = HouseShape.y(d); var open = false
            for (k in things.indices) {
                val o = things[k]; val cx = Grid.cell(o.x); val cy = Grid.cell(o.y)
                if (d == shape.front) { if (cx == x && cy == y && o.of.kind == ObjectType.KIND_DOOR) open = o.marked(SceneObject.ON) }
                else if (o is Walker && !o.gone && cx - x in -2..2 && cy - y in -2..2) open = o.comesTo(x, y)
                if (open) break
            }
            opened[d] = (opened[d] + if (open) ms else -ms).coerceIn(0, OPENS)
        }
    }
    fun isOpen(i: Int) = opened[i] == OPENS
    private fun stage(i: Int) = if (shape.kind[i] != HouseShape.OPENING) 0 else if (opened[i] == 0) 0 else if (opened[i] < OPENS) 1 else 2
    /** The front door looks another way and is drawn here; its old frame goes too. */
    fun replaces(o: SceneObject) = (o.of.kind == ObjectType.KIND_DOOR || o.type == ObjectType.DOOR_MAT) && shape.front != -1 && shape.fit[shape.front] != 0

    // drawing

    private var cellsNow = shape.kind.copyOf()
    private var left = 0; private var top = 0
    private var next = 0
    private val done = BooleanArray(SIZE * SIZE)
    /** Everything that stands up, from the far cells to the near ones. */
    private var housed = housed()
    private fun housed() = shape.kind.indices.filter { shape.kind[it] != HouseShape.OUTSIDE }.sortedWith(compareBy({ HouseShape.x(it) + HouseShape.y(it) }, { it })).toIntArray()
    /** The roof hangs over the cells around too. */
    private var covered = covered()
    private fun covered() = shape.kind.indices.filter { shape.kind[it] != HouseShape.OUTSIDE || outer(HouseShape.x(it), HouseShape.y(it), false) }.sortedWith(compareBy({ HouseShape.x(it) + HouseShape.y(it) }, { it })).toIntArray()
    private var cells = housed

    /** The ground and the floors. [left] and [top] are the point of the map in the corner of the rectangle. */
    fun begin(out: Frame, left: Int, top: Int, x: Int, y: Int, w: Int, h: Int) {
        this.left = x - left; this.top = y - top; done.fill(false); next = 0
        cells = if (mode == ROOF) covered else housed
        out.clip(x, y, w, h)
        out.lay(floors ?: floors().also { floors = it }, this.left, this.top)
    }
    /** Draws what is farther than a thing whose nearest cell is given. */
    fun before(out: Frame, cellX: Int, cellY: Int) {
        while (next < cells.size && done[next]) next++
        for (k in next until cells.size) {
            val x = HouseShape.x(cells[k]); val y = HouseShape.y(cells[k])
            if (x + y > cellX + cellY) return
            if (!done[k] && x <= cellX && y <= cellY) { done[k] = true; draw(out, x, y) }
        }
    }
    fun end(out: Frame) { for (k in next until cells.size) if (!done[k]) draw(out, HouseShape.x(cells[k]), HouseShape.y(cells[k])) }

    private fun draw(out: Frame, x: Int, y: Int) {
        val sx = left + mapX(x, y) - 16; val sy = top + mapY(x, y)
        if (sx - 8 >= out.clipX + out.clipWidth || sx + 40 <= out.clipX || sy + 16 <= out.clipY || sy - TALL - highest * rise - 8 >= out.clipY + out.clipHeight) return
        val i = HouseShape.at(x, y)
        val over = overDoor(x, y)
        if (stands(i) || over && i == shape.front) {
            val low = mode != ROOF && isLow(x, y)
            if (low && i == shape.front) flat(shape.fit[i], true, shape.across(shape.kind, i), stage(i)).let { out.standsAt(sy + 16); out.draw(it, sx - 8, sy - TALL) } // the front door is seen always, as in the original
            else {
                val height = if (mode == ROOF) UNDER_ROOF else if (!low) TALL else if (shape.kind[i] == HouseShape.WALL) LOW else SILL
                val k = height shl 10 or if (height <= LOW) 0 else state(i, 0) or (state(i - SIZE, 1) shl 2) or (state(i + SIZE, 1) shl 4) or (state(i - 1, SIZE) shl 6) or (state(i + 1, SIZE) shl 8) or (if (over) OVER_DOOR else 0) or if (light != null && shape.kind[i] == HouseShape.WALL && glows(i)) GLOWS else 0
                if (blocks[i] == null || states[i] != k) { blocks[i] = block(x, y, height, k); states[i] = k }
                out.draw(blocks[i]!!, sx, sy - height)
            }
        }
        if (mode == ROOF) (roofs[i] ?: roof(x, y).also { roofs[i] = it }).let { out.isOpen(); out.draw(it.picture, sx, sy - it.up) }
    }
    /** A window of a room with light in it, here or in the next cell of the wall. */
    private fun glows(i: Int): Boolean { for (k in intArrayOf(i, i - 1, i + 1, i - SIZE, i + SIZE)) if (k in shape.fit.indices && shape.fit[k] != 0 && shape.kind[k] == HouseShape.WALL) { val by = shape.across(shape.kind, k); if (by != 0) for (o in intArrayOf(k - by, k + by)) if (shape.kind[o] == HouseShape.ROOM && light!!.isLit(shape.room[o])) return true }; return false }
    /** Whether what is seen [n] points from the edge of a cell belongs to a door: its panes are painted. */
    private fun door(i: Int, n: Int, light: Boolean): Boolean {
        fun at(k: Int) = k in shape.fit.indices && shape.kind[k] == HouseShape.OPENING && shape.fit[k] != 0
        val step = if (light) SIZE else 1
        return at(i) || n < OVERHANG && at(i + step) || n >= 16 - OVERHANG && at(i - step)
    }
    /** How much of the glass itself is seen, of 255: its bright stripes more than the rest. */
    private fun paneAt(c: Int) = if (maxOf(c shr 16 and 255, c shr 8 and 255) > 190) STRIPE else PANE
    /** The front door of the original is lower than the walls: there is a piece of the wall over it, that this cell has a part of. */
    private fun overDoor(x: Int, y: Int): Boolean {
        val f = shape.front; if (f == -1 || shape.fit[f] != 0) return false
        val fx = HouseShape.x(f); val fy = HouseShape.y(f)
        return kotlin.math.abs(fx - x) + kotlin.math.abs(fy - y) <= 1 && isWhole(fx, fy)
    }
    /** Whether the wall is high at both sides of an opening. */
    private fun isWhole(x: Int, y: Int) = mode == ROOF || !isLow(x, y) && if (shape.across(shape.kind, HouseShape.at(x, y)) == 1) !isLow(x, y - 1) && !isLow(x, y + 1) else !isLow(x - 1, y) && !isLow(x + 1, y)

    private var ajar: Frame? = null; private var ajarOf = 0
    /** The front door of the original opens into the house: where the wall before it is high, only what is seen through its frame is drawn. Returns false when it has to be drawn as always. */
    fun drawDoor(out: Frame, o: SceneObject, graphics: Graphics, shut: Int, sx: Int, sy: Int): Boolean {
        val x = Grid.cell(o.x); val y = Grid.cell(o.y)
        if (o.of.kind != ObjectType.KIND_DOOR || !o.marked(SceneObject.ON) || HouseShape.at(x, y) != shape.front || !isWhole(x, y)) return false
        if (shape[x + 1, y] != HouseShape.OUTSIDE && shape[x, y + 1] != HouseShape.OUTSIDE) return false // in a far wall it opens to the eye
        val k = o.player.animation * 64 + o.player.frame
        if (ajar == null || ajarOf != k) {
            val open = Frame(DOOR_WIDTH, DOOR_HEIGHT); val frame = Frame(DOOR_WIDTH, DOOR_HEIGHT)
            graphics.draw(open, o.player.animation, o.player.frame, DOOR_WIDTH / 2, DOOR_FOOT); graphics.draw(frame, shut, 0, DOOR_WIDTH / 2, DOOR_FOOT)
            for (column in 0 until DOOR_WIDTH) {
                val rows = (0 until DOOR_HEIGHT).filter { frame.pixels[column + it * DOOR_WIDTH] != 0 }
                for (row in 0 until DOOR_HEIGHT) if (rows.isEmpty() || row < rows.first() || row > rows.last()) open.pixels[column + row * DOOR_WIDTH] = 0
            }
            ajar = open; ajarOf = k
        }
        out.draw(ajar!!, sx - DOOR_WIDTH / 2, sy - DOOR_FOOT)
        return true
    }
    /** Whether a cell has the outside, or without [side] the house, beside it. */
    private fun outer(x: Int, y: Int, side: Boolean = true): Boolean { for (i in -1..1) for (j in -1..1) if ((shape[x + i, y + j] == HouseShape.OUTSIDE) == side) return true; return false }

    // pictures. A cell is a diamond of 32x16 that has 4x4 parts of 8x4; walls are two parts thick and go through the middle of their cells

    /** The last picture of every cell and what it was made for: its height, and how the things in it and in its neighbours look. */
    private val blocks = arrayOfNulls<Frame>(SIZE * SIZE); private val states = IntArray(SIZE * SIZE)
    /** How a door or a window that is seen in a wall of this direction (0 for any) looks: its stage, or [NONE]. */
    private fun state(i: Int, by: Int): Int {
        if (i !in shape.fit.indices || shape.fit[i] == 0 || by != 0 && shape.across(shape.kind, i) != by || mode != ROOF && isLow(HouseShape.x(i), HouseShape.y(i))) return NONE
        return stage(i)
    }
    private val roofs = arrayOfNulls<Piece>(SIZE * SIZE)
    /** [picture] begins [up] over the upper corner of its cell. */
    private class Piece(val picture: Frame, val up: Int)

    /** While what is over the front door is drawn. */
    private var closed = false
    private fun isWall(x: Int, y: Int) = stands(x, y) || closed && x in -HouseShape.HALF until HouseShape.HALF && y in -HouseShape.HALF until HouseShape.HALF && HouseShape.at(x, y) == shape.front
    internal fun solid(x: Int, y: Int, a: Int, b: Int): Boolean {
        val ma = a in 1..2; val mb = b in 1..2
        return ma && mb || mb && isWall(x + if (a == 0) -1 else 1, y) || ma && isWall(x, y + if (b == 0) -1 else 1)
    }
    /** The cell from which a part of a wall or of an opening is seen. Parts out of the cell are those of the neighbours. */
    internal fun owner(cellX: Int, cellY: Int, partA: Int, partB: Int): Int {
        val x = cellX + Math.floorDiv(partA, 4); val y = cellY + Math.floorDiv(partB, 4)
        when (shape[x, y]) { HouseShape.ROOM -> return HouseShape.at(x, y); HouseShape.OUTSIDE -> return HouseShape.at(x, y) }
        val i = if (Math.floorMod(partA, 4) < 2) -1 else 1; val j = if (Math.floorMod(partB, 4) < 2) -1 else 1
        fun of(nx: Int, ny: Int): Int? = when (shape[nx, ny]) { HouseShape.ROOM, HouseShape.OUTSIDE -> if (nx in -HouseShape.HALF until HouseShape.HALF && ny in -HouseShape.HALF until HouseShape.HALF) HouseShape.at(nx, ny) else -1; else -> null }
        return of(x + i, y) ?: of(x, y + j) ?: of(x + i, y + j) ?: if (shape[x, y] == HouseShape.OPENING) of(x - i, y) ?: of(x, y - j) ?: -1 else -1
    }

    private var floors: Frame? = null
    private fun floors(): Frame {
        val out = Frame(SIZE * TileMap.TILE_WIDTH, SIZE * TileMap.TILE_HEIGHT)
        // floors of the original reach under the walls, so here grass takes their place
        val grass = styles[3]; val old = styles[4].filterIndexed { i, _ -> i !in grassLike }
        for (row in 0 until SIZE) for (column in 0 until SIZE) {
            var t = ground[column + row * SIZE].toInt() and 255
            if (t in old) t = grass[(column * 7 + row * 3) % grass.size]
            tile(out, tiles, t, column * TileMap.TILE_WIDTH, row * TileMap.TILE_HEIGHT)
        }
        for (i in housed) {
            val x = HouseShape.x(i); val y = HouseShape.y(i)
            for (a in 0..3) for (b in 0..3) {
                val o = owner(x, y, a, b); if (o == -1 || shape.kind[o] == HouseShape.OUTSIDE) continue
                val style = shape.floor[o]
                val px = mapX(x, y) + (a - b) * 4 - 4; val py = mapY(x, y) + (a + b) * 2
                for (r in 0..3) for (k in WIDE_FROM[r] until 8 - WIDE_FROM[r]) if (px + k in 0 until out.width && py + r in 0 until out.height)
                    out.pixels[px + k + (py + r) * out.width] = floorColor(style, (a - b) * 4 + 12 + k, (a + b) * 2 + r)
            }
        }
        return out
    }
    /** A pixel of the picture of a cell, 32x16. */
    fun floorColor(style: Int, x: Int, y: Int): Int {
        if (style > Surfaces.FIRST) surfaces.floor(style)?.let { return it[x, y] }
        val t = styles[4][if (style in styles[4].indices) style else 0]
        return tiles.color(t % PER_ROW * 16 + (x and 15), t / PER_ROW * 8 + (y and 7))
    }
    private fun tile(out: Frame, from: Sheet, t: Int, x: Int, y: Int) = out.draw(from, t % PER_ROW * 16, t / PER_ROW * 8, 16, 8, x, y)

    /** A pixel of a side of a wall, [up] from the floor: the skirting, the body that repeats and the cap. They are cut out of the pillar of the style. */
    fun wallColor(style: Int, light: Boolean, column: Int, up: Int, height: Int): Int {
        if (style > Surfaces.FIRST) surfaces.wall(style)?.let { s -> return lit(s[column and 15, s.height - 1 - minOf(up, s.height - 1)], if (light) 256 else DARK) }
        return original(if (style in styles[21].indices) style else HouseShape.OUTER, light, column, up, height)
    }
    private fun lit(c: Int, part: Int) = 0xFF000000.toInt() or (minOf((c shr 16 and 255) * part shr 8, 255) shl 16) or (minOf((c shr 8 and 255) * part shr 8, 255) shl 8) or minOf((c and 255) * part shr 8, 255)
    private fun original(style: Int, light: Boolean, column: Int, up: Int, height: Int): Int {
        val k = if (height == LOW || up < 8) up else if (height - up <= 7) 32 - height + up else 8 + (up - 8) % 12
        val c = column and 7
        val slope = if (light) 3 - c / 2 else c / 2
        val row = 35 + slope - k
        val t = styles[if (light) 23 else 21][style] + row / 8 * PER_ROW
        return walls.color(t % PER_ROW * 16 + if (light) c else c + 8, t / PER_ROW * 8 + row % 8)
    }
    /** A pixel of a door or a window from its left edge as it is seen, [up] from the floor; [Surfaces.IS_WALL] and [Surfaces.IS_HOLE] are not painted. */
    fun fitColor(number: Int, door: Boolean, stage: Int, column: Int, up: Int): Int {
        if (up >= Surfaces.FIT_HEIGHT) return Surfaces.IS_WALL
        val s = if (door) surfaces.door(number) else surfaces.window(number)
        // without its picture: a plain board or a pane
        if (s == null) return if (door) if (up > 60) Surfaces.IS_WALL else if (stage > 0) Surfaces.IS_HOLE else 0x8A5A34 else if (up in 24..58 && column in 3..24) 0x84B2D0 else Surfaces.IS_WALL
        return s[column + stage * Surfaces.FIT_WIDTH, Surfaces.FIT_HEIGHT - 1 - up] and 0xFFFFFF
    }
    /** What would stand in a cell if this were fitted there. */
    fun sample(out: Frame, x: Int, y: Int, number: Int, door: Boolean, left: Int, top: Int) {
        val i = HouseShape.at(x, y); val by = shape.across(shape.kind, i)
        if (by != 0) out.draw(flat(number, door, by, 0), mapX(x, y) - 24 - left, mapY(x, y) - TALL - top)
    }
    private var lastFlat: Frame? = null; private var flatOf = 0
    /** Only the door or the window without its wall. The picture begins 8 points to the left of the cell and [TALL] over it. */
    private fun flat(number: Int, door: Boolean, by: Int, stage: Int): Frame {
        val k = number * 16 + stage * 4 + (if (by == 1) 2 else 0) + if (door) 1 else 0
        lastFlat?.let { if (flatOf == k) return it }
        val out = Frame(48, TALL + 24)
        for (u in 0 until Surfaces.FIT_WIDTH) for (up in 0 until Surfaces.FIT_HEIGHT) {
            val c = fitColor(number, door, stage, u, up); if (c == Surfaces.IS_HOLE || c == Surfaces.IS_WALL) continue
            val n = u - OVERHANG
            if (by == 1) out.pixels[8 + 12 + n + (TALL + 13 - Math.floorDiv(n, 2) - up) * 48] = lit(c, 256)
            else out.pixels[8 + 19 - n + (TALL + 6 + Math.floorDiv(15 - n, 2) - up) * 48] = lit(c, FIT_DARK)
        }
        flatOf = k; lastFlat = out
        return out
    }
    private fun colorOf(i: Int, stage: Int, column: Int, up: Int) = fitColor(shape.fit[i], shape.kind[i] == HouseShape.OPENING, stage, column, up)
    /** The part of the walls that is in a cell; its picture begins [height] over the upper corner of the cell. Doors and windows reach into the next cells of their wall. */
    private fun block(x: Int, y: Int, height: Int, states: Int): Frame {
        val i = HouseShape.at(x, y); val fit = shape.fit[i]; val door = shape.kind[i] == HouseShape.OPENING; val own = if (fit == 0) 0 else shape.across(shape.kind, i)
        val out = Frame(32, height + 16); val p = out.pixels; val planes = if (light != null) Planes(p.size).also { out.planes = it } else null
        // a side of a wall is as bright as the floor before it
        fun set(px: Int, py: Int, c: Int, up: Int = height - 2) { if (px in 0..31 && py in 0 until out.height) { p[px + py * 32] = c; if (planes != null) { planes.foot[px + py * 32] = (up + 3).toByte(); } } }
        fun draw(from: Int) { for (sum in 0..6) for (a in maxOf(0, sum - 3)..minOf(3, sum)) {
            val b = sum - a
            if (!solid(x, y, a, b)) continue
            val px = 16 + (a - b) * 4; val py = height + sum * 2
            for (light in arrayOf(false, true)) {
                val na = if (light) a + 1 else a; val nb = if (light) b else b + 1
                if (na < 4 && nb < 4 && solid(x, y, na, nb)) continue
                // the end of the piece goes on in the next cell; behind a wall nobody sees it, but through a window
                if ((na == 4 || nb == 4) && height > LOW) {
                    val next = if (light) i + 1 else i + SIZE; val along = if (light) SIZE else 1
                    if (!door && own == along || shape.kind[next] == HouseShape.WALL && (states shr (if (light) 8 else 4) and 3) != NONE) continue
                }
                val o = owner(x, y, na, nb); val style = if (o == -1) HouseShape.OUTER else shape.finish[if (light) 0 else 1][o]
                for (k in 0..3) {
                    val column = if (light) px + k else px - 4 + k
                    val base = py + 2 + if (light) 1 - k / 2 else k / 2
                    for (up in from until height) {
                        // the face of the wall itself and not of another that comes to it; the far end of a thing is to the right on walls along y and to the left on the others
                        if (height > LOW && (if (light) a else b) == 2) {
                            val n = if (light) column - 12 else 19 - column; val step = if (light) SIZE else 1; var c = Surfaces.IS_WALL; var far = false
                            if (own == (if (light) 1 else SIZE)) c = fitColor(fit, door, states and 3, n + OVERHANG, up)
                            else if (n < OVERHANG && (states shr (if (light) 4 else 8) and 3) != NONE) { c = colorOf(i + step, states shr (if (light) 4 else 8) and 3, n + 16 + OVERHANG, up); far = true }
                            else if (n >= 16 - OVERHANG && (states shr (if (light) 2 else 6) and 3) != NONE) c = colorOf(i - step, states shr (if (light) 2 else 6) and 3, n - 16 + OVERHANG, up)
                            // at its far end one sees the thickness of the wall
                            if (c == Surfaces.IS_HOLE) { if (far) set(column, base - up, wallColor(style, !light, column, up, height), up); continue }
                            if (c != Surfaces.IS_WALL) {
                                val whole = lit(c, if (light) 256 else FIT_DARK)
                                if (!door(i, n, light) && Planes.isGlass(c or (255 shl 24))) {
                                    out.clear = true; val warm = states and GLOWS != 0 && (o == -1 || shape.kind[o] == HouseShape.OUTSIDE)
                                    set(column, base - up, if (warm) WARM else whole and 0xFFFFFF or (paneAt(c) shl 24), up)
                                } else set(column, base - up, whole, up)
                                continue
                            }
                        }
                        set(column, base - up, wallColor(style, light, column, up, height).let { c -> if (height == UNDER_ROOF && up > height - SHADOW) lit(c, 150) else c }, up)
                    }
                }
            }
            val onTop = if (fit != 0 && height <= LOW) lit(if (door) fitColor(fit, true, 0, 2, 20).let { if (it == Surfaces.IS_HOLE || it == Surfaces.IS_WALL) 0x8A5A34 else it } else GLASS, 256) else TOP
            for (r in 0..3) for (k in TOP_FROM[r] until 8 - TOP_FROM[r]) set(px - 4 + k, py - height + r, onTop)
            if (!(if (a > 0) solid(x, y, a - 1, b) else isWall(x - 1, y))) for (k in 0..3) set(px - 4 + k, py - height + 1 - k / 2, TOP_EDGE)
            if (!(if (b > 0) solid(x, y, a, b - 1) else isWall(x, y - 1))) for (k in 0..3) set(px + k, py - height + k / 2, TOP_EDGE)
        } }
        if (i != shape.front || fit != 0) draw(0)
        if (states and OVER_DOOR != 0 && height > LOW) { closed = true; draw(LINTEL); closed = false }
        return out
    }

    // the roof rises from all sides of the house at once, so every form gets its ridges and valleys

    /** Steps from a cell to the outside, 0 there. */
    private var depth = depth()
    private fun depth() = IntArray(SIZE * SIZE) { i ->
        var k = 0
        if (shape.kind[i] != HouseShape.OUTSIDE) { val x = HouseShape.x(i); val y = HouseShape.y(i); do k++ while (!ring(x, y, k)) }
        k
    }
    private fun ring(x: Int, y: Int, k: Int): Boolean { for (j in -k..k) if (shape[x + j, y - k] == HouseShape.OUTSIDE || shape[x + j, y + k] == HouseShape.OUTSIDE || shape[x - k, y + j] == HouseShape.OUTSIDE || shape[x + k, y + j] == HouseShape.OUTSIDE) return true; return false }
    private var highest = depth.max()
    /** Pixels for every cell from the edge: steep enough to hide the far sides, but a wide house does not get a tower. */
    private var rise = rise()
    private fun rise() = minOf(9f, 88f / highest)

    /** Cells that may be the nearest edge for points of a cell: those of the outside, or for a cell of the outside those of the house. */
    private fun edges(x: Int, y: Int): IntArray {
        val inside = shape[x, y] != HouseShape.OUTSIDE; val k = if (inside) depth[HouseShape.at(x, y)] + 1 else 1
        val found = ArrayList<Int>()
        for (i in -k..k) for (j in -k..k) if ((shape[x + i, y + j] == HouseShape.OUTSIDE) == inside) { found += x + i; found += y + j }
        return found.toIntArray()
    }
    /** The last point that was asked about: how far it is from the edge of the roof, less than 0 out of it, and which way the roof looks there. */
    private var inside = 0f; private var way = 0
    private fun look(u: Float, v: Float, of: IntArray, isInside: Boolean) {
        var best = Float.MAX_VALUE; way = 0
        for (k in of.indices step 2) {
            val dx = if (u < of[k]) of[k] - u else if (u > of[k] + 1) of[k] + 1 - u else 0f
            val dy = if (v < of[k + 1]) of[k + 1] - v else if (v > of[k + 1] + 1) of[k + 1] + 1 - v else 0f
            val ax = kotlin.math.abs(dx); val ay = kotlin.math.abs(dy); val d = maxOf(ax, ay)
            if (d >= best) continue
            best = d
            // down is to the outside: from here to that cell, or from that cell to here
            way = if (ax > ay) if (dx > 0 == isInside) 0 else 2 else if (dy > 0 == isInside) 1 else 3
        }
        inside = if (isInside) best + OVER else OVER - best
    }
    private fun roof(x: Int, y: Int): Piece {
        val up = TALL + (highest * rise).toInt() + 8; val out = Frame(32, up + 32); val p = out.pixels
        val of = edges(x, y); val isInside = shape[x, y] != HouseShape.OUTSIDE; val cover = surfaces.roof(shape.roof) ?: firstRoof
        var first = out.height; var last = -1
        fun set(px: Int, py: Int, c: Int) { if (py in 0 until out.height) { p[px + py * 32] = c; first = minOf(first, py); last = maxOf(last, py) } }
        for (px in 0..31) {
            // down the screen through the cell, from the far edge to the near one; what comes later covers
            val across = (px - 15.5f) / 16; var t = kotlin.math.abs(across); val end = 2 - t
            var was = false; var row = 0
            while (t < end) {
                val u = x + (t + across) / 2; val v = y + (t - across) / 2
                look(u, v, of, isInside)
                val h = inside; val w = way
                if (h >= 0) {
                    val py = up - TALL + EAVES_DOWN + Math.round(t * 8 - h * rise)
                    val s = ((if (w and 1 == 0) v else u) * 16).toInt() and 15; val r = 15 - ((h * 16).toInt() and 15)
                    var light = LIGHT[w]
                    // folds: the next point across or down looks another way
                    for ((du, dv) in FOLDS) {
                        look(u + du, v + dv, of, isInside)
                        if (inside < 0 || way == w) continue
                        light = light * (if ((ALONG_X[way] - ALONG_X[w]) * du + (ALONG_Y[way] - ALONG_Y[w]) * dv > 0) 330 else 190) shr 8
                        break
                    }
                    val c = lit(cover?.get(s, r) ?: if (r % 4 == 3) lit(PLAIN_ROOF, 210) else PLAIN_ROOF, light)
                    if (was && py > row) for (k in row + 1..py) set(px, k, c) else set(px, py, c)
                    row = py; was = true
                } else if (was) { for (k in 1..BOARD) set(px, row + k, if (k == BOARD) BOARD_DARK else if (across > 0) BOARD_LIGHT else BOARD_LEFT); was = false }
                t += 1f / 16
            }
        }
        if (last < first) return Piece(Frame(1, 1), 0)
        val cut = Frame(32, last - first + 1); p.copyInto(cut.pixels, 0, first * 32, (last + 1) * 32)
        return Piece(cut, up - first)
    }

    companion object {
        /** The look of the original, that this class does not draw. */
        const val ORIGINAL = -1
        /** All walls are low; all are high but those in the way; the house from outside. */
        const val FLOOR = 0; const val WALLS = 1; const val ROOF = 2
        const val MODES = 3
        private const val SIZE = HouseShape.SIZE
        const val TALL = 76; private const val LOW = 6
        /** What is left of a door in a low wall. */
        private const val SILL = 2; private const val GLASS = 0x84B2D0
        /** What is over the front door begins here; the bit of it in the state of a cell. */
        /** The picture of the open front door, and where its point is in it. */
        private const val DOOR_WIDTH = 96; private const val DOOR_HEIGHT = 160; private const val DOOR_FOOT = 120
        private const val PANE = 72; private const val STRIPE = 130
        /** In the evening, from outside, when there is light in the room. */
        private const val WARM = 0x78FFD070
        private const val LINTEL = 54; private const val OVER_DOOR = 1 shl 20; private const val GLOWS = 1 shl 21
        /** How far doors and windows reach into the cells beside theirs; there is none, or it is low. */
        private const val OVERHANG = (Surfaces.FIT_WIDTH - 16) / 2; private const val NONE = 3
        /** Time in which a door opens. */
        private const val OPENS = 160; private const val FIT_DARK = 214
        /** The eaves hang a little over the walls. */
        internal const val UNDER_ROOF = TALL - 2; private const val SHADOW = 10
        private const val REACH = 10; private const val SPREAD = 2
        private const val PER_ROW = 8
        /** Columns of the table of floors that are ground. */
        private val grassLike = intArrayOf(3, 4)
        private val WIDE_FROM = intArrayOf(3, 1, 0, 0); private val TOP_FROM = intArrayOf(2, 0, 0, 2)
        private const val TOP = 0xFF888888.toInt(); private const val TOP_EDGE = 0xFFBAB0AA.toInt()
        /** Light on the right side of things, of 256. */
        private const val DARK = 184
        /** The roof hangs over by a part of a cell; its board at the edge. */
        private const val OVER = 0.3f; private const val BOARD = 3
        /** The roof looks along x, y or away from them; light of these sides. */
        private val ALONG_X = intArrayOf(1, 0, -1, 0); private val ALONG_Y = intArrayOf(0, 1, 0, -1); private val LIGHT = intArrayOf(256, 176, 200, 236)
        private val FOLDS = listOf(1f / 32 to -1f / 32, 1f / 24 to 1f / 24)
        /** The edge of the roof is a little lower than the tops of the walls. */
        private const val EAVES_DOWN = 0
        private const val BOARD_LIGHT = 0xFFE4DCCB.toInt(); private const val BOARD_LEFT = 0xFFA89F90.toInt(); private const val BOARD_DARK = 0xFF4A4038.toInt()
        private const val PLAIN_ROOF = 0xA9523F
        /** The upper corner of a cell on the map. */
        fun mapX(x: Int, y: Int) = (x - y) * 16 + 512
        fun mapY(x: Int, y: Int) = (x + y) * 8 + 264
    }
}
