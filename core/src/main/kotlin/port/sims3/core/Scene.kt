package port.sims3.core

import kotlin.math.abs

/**
 * A type of object. [animation] is shown at once, or, when it is absent, the first of [states], which have a picture for every direction.
 * [width] and [depth] are cells for direction 0.
 */
class ObjectType(
    val kind: Int, val nameText: Int, val flags: Int, val price: Int, val resale: Int,
    val width: Int, val depth: Int, val animation: Int, val states: IntArray,
    /** Cells from which people use it, x and y in turn, from the cell of the object, for direction 0. */
    val spots: IntArray = IntArray(0),
) {
    fun has(flag: Int) = flags and flag != 0
    val spotCount get() = spots.size / 2
    fun spotX(spot: Int, direction: Int): Int {
        val x = spots[spot * 2]; val y = spots[spot * 2 + 1]
        return when (direction) { 1 -> y; 2 -> 1 - x - maxOf(depth, 1); 3 -> 1 - maxOf(width, 1) - y; else -> x }
    }
    fun spotY(spot: Int, direction: Int): Int {
        val x = spots[spot * 2]; val y = spots[spot * 2 + 1]
        return when (direction) { 1 -> x; 2 -> 1 - y - maxOf(width, 1); 3 -> 1 - maxOf(depth, 1) - x; else -> y }
    }

    companion object {
        /** People are not objects of a scene in this sense: they live their own life. */
        const val PERSON = 0x4000
        const val VISIBLE = 0x2000
        /** Lies on the ground, takes no cells. */
        const val PLACEMARK = 4
        const val FLAT = 0x40000
        const val BEHIND = 0x800000
        const val NO_DEPTH = 8
        const val ALWAYS_DRAWN = 128
        /** Any number of people can use it at once, or one from every spot; others are for one person. */
        const val FOR_ALL = 0x200000; const val FOR_MANY = 0x400000
        const val BREAKS = 0x2000000; const val GETS_DIRTY = 0x4000000
        /** Has a second picture that covers the people in it. */
        const val COVER = 0x1000000
        const val NO_ANIMATION = 359
        const val KIND_DOOR = 9; const val KIND_FENCE = 11; const val KIND_PLOT = 15
        const val DECORATION = 99; const val DOOR_MAT = 54
    }
}

/** [directions] has four animations for every state of an object. */
class ObjectTypes(val types: Array<ObjectType>, private val directions: IntArray) {
    operator fun get(type: Int) = types[type]
    fun picture(state: Int, direction: Int) = directions[state * 4 + direction]
}

/** x and y are ground coordinates, 16.16. direction 0..3. */
class SceneObject(val type: Int, val x: Int, val y: Int, val direction: Int, types: ObjectTypes, graphics: Graphics) {
    val of = types[type]
    val player = AnimationPlayer(graphics)
    /** Those of the type at first; the course of the game changes them. */
    var flags = of.flags
    fun has(mask: Int) = flags and mask != 0
    private fun point(graphics: Graphics) = if (of.kind == ObjectType.KIND_PLOT) graphics.point(449, 0, 0) else if (player.animation == -1) NOWHERE else graphics.point(player.animation, player.frame, 0)
    /** Where the cursor takes hold, 16.16 pixels of the map. */
    fun pointX(graphics: Graphics) = Ground.mapX(x, y) + (point(graphics)[0] shl 16)
    fun pointY(graphics: Graphics) = Ground.mapY(x, y) + (point(graphics)[1] shl 16)
    /** How far the front and the back of the object are from its point, in pixels of the map downwards. */
    var front = 0; private set
    var back = 0; private set
    val screenX get() = (x - y shr 15) + 512
    val screenY get() = (x + y shr 16) + 264
    internal val cover = if (of.has(ObjectType.COVER)) types.picture(of.states.getOrElse(1) { 0 }, direction) else ObjectType.NO_ANIMATION

    init {
        val state = of.states.firstOrNull() ?: 0
        play(if (of.animation == ObjectType.NO_ANIMATION && state != 0) types.picture(state, direction) else of.animation)
    }

    /** Spots that people have taken, by bits. */
    private var taken = 0
    val unused get() = of.has(ObjectType.FOR_ALL) || taken == 0
    val hasRoom get() = unused || taken < (1 shl of.spotCount) - 1
    fun take(spot: Int): Boolean {
        if (of.has(ObjectType.FOR_ALL)) return true
        if (of.has(ObjectType.FOR_MANY)) {
            if (taken and (1 shl spot) != 0) return false
            taken = taken or (1 shl spot)
        } else { if (taken != 0) return false; taken = -1 }
        return true
    }
    fun leave(spot: Int) { taken = if (of.has(ObjectType.FOR_MANY)) taken and (1 shl spot).inv() else 0 }
    fun spotX(spot: Int) = Grid.middle(Grid.cell(x) + of.spotX(spot, direction))
    fun spotY(spot: Int) = Grid.middle(Grid.cell(y) + of.spotY(spot, direction))
    /** The nearest spot that can be reached, or -1. [vacant]: only one that is not taken; [occupied] tells whether somebody stands in a cell. */
    fun nearestSpot(grid: Grid, fromX: Int, fromY: Int, vacant: Boolean, occupied: (Int, Int) -> Boolean = { _, _ -> false }): Int {
        var best = -1; var least = Int.MAX_VALUE
        for (i in 0 until of.spotCount) {
            if (vacant && taken and (1 shl i) != 0) continue
            val sx = spotX(i); val sy = spotY(i)
            if (!grid.free(Grid.cell(sx), Grid.cell(sy)) || vacant && !of.has(ObjectType.FOR_ALL) && occupied(Grid.cell(sx), Grid.cell(sy))) continue
            val far = abs(fromX - sx) + abs(fromY - sy)
            if (far < least) { least = far; best = i }
        }
        return best
    }

    fun play(animation: Int) = player.play(animation, loop = true, restart = true)
    private companion object { val NOWHERE = IntArray(2) }
    fun depth(front: Int, back: Int = front) { this.front = front; this.back = back }

    /** Takes its cells and finds out its depth. */
    internal fun settle(grid: Grid) {
        if (of.has(ObjectType.FLAT)) return depth(2)
        if (of.has(ObjectType.PLACEMARK)) { if (type == 9) depth(2); return }
        val turned = direction and 1 == 1
        val w = if (turned) of.depth else of.width; val d = if (turned) of.width else of.depth
        grid.mark(Grid.cell(x) - w + 1, Grid.cell(y) - d + 1, w, d, Grid.ALL, if (of.kind == ObjectType.KIND_DOOR) Grid.WAY else Grid.BLOCKED)
        when {
            of.has(ObjectType.BEHIND) -> depth(-16)
            of.has(ObjectType.NO_DEPTH) -> depth(0)
            type == 63 -> depth(-9)
            type == 52 -> depth(-4)
            w != 0 && d != 0 -> depth(w * -8 + 4, d * -8 + 4)
        }
    }
}

/** A place with its objects. The view is a rectangle of the screen; the camera gives the point of the map in its middle. */
class Scene(private val graphics: Graphics, private val types: ObjectTypes, private val random: Random, val grid: Grid, val layers: List<TileMap>, private val indoors: Boolean) {
    /** In the order they were put down. */
    val objects = ArrayList<SceneObject>()
    /** From the far ones to the near ones. */
    var order: Array<SceneObject> = emptyArray(); private set
    private var changed = true

    /** Returns null for types that only exist in other kinds of places. */
    fun put(type: Int, x: Int, y: Int, direction: Int): SceneObject? {
        val of = types[type]
        if (!of.has(ObjectType.VISIBLE) && !(indoors && (type == 2 || type == 3))) return null
        val o = SceneObject(type, x, y, direction, types, graphics)
        // when it breaks or gets dirty for the first time
        if (of.has(ObjectType.BREAKS or ObjectType.GETS_DIRTY)) random.range(0, 100)
        if (of.kind == ObjectType.KIND_DOOR) put(ObjectType.DOOR_MAT, x, y, direction)!!.depth(1)
        o.settle(grid)
        if (of.kind == ObjectType.KIND_FENCE) o.depth(-3)
        objects += o
        changed = true
        return o
    }
    fun putInCell(type: Int, x: Int, y: Int, direction: Int) = put(type, Grid.middle(x), Grid.middle(y), direction)
    fun advance(ms: Int) = objects.forEach { it.player.advance(ms) }

    /**
     * Neighbours are swapped until nothing changes. The rule is not a strict order, so the result depends on where the sorting starts:
     * it has to go on from the last one, as in the original.
     */
    fun arranged(): Array<SceneObject> {
        if (changed) { order = objects.toTypedArray(); changed = false }
        return order
    }
    private fun sort() {
        val a = arranged()
        repeat(a.size) {
            var moved = false
            for (i in 1 until a.size) {
                val o = a[i]; val before = a[i - 1]
                val farther = if (o.screenX < before.screenX) o.screenY + o.back < before.screenY + before.front else o.screenY + o.front < before.screenY + before.back
                if (farther) { a[i - 1] = o; a[i] = before; moved = true }
            }
            if (!moved) return
        }
    }

    /** [cameraX] and [cameraY] are 16.16 pixels of the map. */
    fun draw(out: Frame, cameraX: Int, cameraY: Int, x: Int, y: Int, w: Int, h: Int) {
        val left = (cameraX - (w shr 1 shl 16)) shr 16; val top = (cameraY - (h shr 1 shl 16)) shr 16
        for (layer in layers) layer.draw(out, left, top, x, y, w, h)
        out.clip(x, y, w, h)
        sort()
        val dx = x + (w shr 1) - (cameraX shr 16); val dy = y + (h shr 1) - (cameraY shr 16)
        for (o in order) {
            val ox = dx + o.screenX; val oy = dy + o.screenY
            if (!o.of.has(ObjectType.ALWAYS_DRAWN) && (ox < x - 50 || ox > x + w + 50 || oy < y - 20 || oy > y + h + 60)) continue
            o.player.draw(out, ox, oy)
            if (o.of.has(ObjectType.COVER)) graphics.draw(out, o.cover, 0, ox, oy)
        }
        out.noClip()
    }
}

/** Puts places together out of the content. */
class SceneBuilder(private val graphics: Graphics, private val types: ObjectTypes, private val styles: WallStyles, private val random: Random) {
    /** [resolve] tells which type stands in the house for one of the plan, or -1: some are bought step by step. */
    fun house(plan: HousePlan, groundTiles: Sheet, wallTiles: Sheet, resolve: (Int) -> Int = { it }): Scene {
        val builder = HouseBuilder(styles, random)
        builder.build(plan)
        val scene = Scene(graphics, types, random, builder.grid,
            listOf(TileMap(HouseBuilder.SIZE, HouseBuilder.SIZE, builder.ground, groundTiles), TileMap(HouseBuilder.SIZE, HouseBuilder.SIZE, builder.walls, wallTiles)), false)
        for (f in plan.furniture) { val type = resolve(f.type); if (type != -1) scene.putInCell(type, f.x, f.y, f.direction) }
        plan.furniture.firstOrNull { types[it.type].kind == ObjectType.KIND_PLOT }?.let { builder.garden(it.x, it.y) }
        val door = scene.objects.first { it.of.kind == ObjectType.KIND_DOOR }
        for ((x, y) in builder.street(Grid.cell(door.x), Grid.cell(door.y))) scene.putInCell(55, x, y, 0)
        return scene
    }

    /** A district or the street. */
    fun district(place: Place): Scene {
        val map = place.ground; val grid = Grid()
        for (column in 0 until map.columns) for (row in 0 until map.rows) {
            val solid = styles.has(34, map.tiles[column + row * map.columns].toInt())
            if (!solid && column != 0 && column != map.columns - 1 && row != 0 && row != map.rows - 1) continue
            val x = (if (!solid && column == map.columns - 1) column + 1 else column) shl 20
            grid.mark(Grid.cell(Ground.x(x, row shl 19)), Grid.cell(Ground.y(x, row shl 19)), Grid.ALL, Grid.BLOCKED)
        }
        return Scene(graphics, types, random, grid, listOf(map), true).also { fill(it, place, true) }
    }

    fun town(place: Place): Scene {
        val map = place.ground; val grid = Grid()
        grid.cells.fill(Grid.BLOCKED.toByte())
        for (column in 0 until map.columns) for (row in 0 until map.rows) {
            if (!styles.has(33, map.tiles[column + row * map.columns].toInt())) continue
            val x = Grid.cell(Ground.x(column shl 20, row shl 19)); val y = Grid.cell(Ground.y(column shl 20, row shl 19))
            grid.mark(x, y, Grid.BLOCKED.inv(), Grid.WAY)
            grid.mark(x + 1, y, Grid.ALL, Grid.ROOM); grid.mark(x - 1, y, Grid.ALL, Grid.ROOM)
            grid.mark(x, y + 1, Grid.ALL, Grid.ROOM); grid.mark(x, y - 1, Grid.ALL, Grid.ROOM)
        }
        for (i in grid.cells.indices) {
            val c = grid.cells[i].toInt()
            var keep = Grid.ALL
            if (c and Grid.WAY != 0) keep = keep and Grid.ROOM.inv()
            if (c and Grid.ROOM != 0) keep = keep and Grid.BLOCKED.inv()
            grid.cells[i] = (c and keep).toByte()
        }
        return Scene(graphics, types, random, grid, listOf(map), false).also { fill(it, place, false) }
    }

    private fun fill(scene: Scene, place: Place, toCells: Boolean) {
        fun put(type: Int, p: Placed): SceneObject? {
            val x = Ground.x(p.x shl 16, p.y shl 16); val y = Ground.y(p.x shl 16, p.y shl 16)
            return if (toCells) scene.putInCell(type, Grid.cell(x), Grid.cell(y), 0) else scene.put(type, x, y, 0)
        }
        for (p in place.objects) put(p.id, p)
        for (p in place.decorations) {
            val o = put(ObjectType.DECORATION, p)!!
            o.play(p.id)
            when (p.id) { in 242..245 -> o.depth(-18); in 249..253 -> o.depth(-25) }
        }
    }
}
