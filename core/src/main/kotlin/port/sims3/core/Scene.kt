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
    /** Bits of the needs and wishes for which people look for such a thing by themselves. */
    val uses: Int = 0,
    /** Actions that can be done with it. */
    val actions: IntArray = IntArray(0),
    /** For the list of what the player is going to do. */
    val icon: Int = NO_ANIMATION,
    /** Directions, by bits, that the original does not have for this thing. */
    val sides: Int = 0,
    /** The state whose picture is drawn over people in it, 0 is none. */
    val cover: Int = states.getOrElse(1) { 0 },
    /** The original has one picture for it and no states. */
    val single: Boolean = states.isEmpty(),
) {
    /** The same with more directions, with another picture over people, or with the state [only] in place of its one picture. */
    fun sided(sides: Int = this.sides, cover: Int = this.cover, only: Int = 0) = ObjectType(kind, nameText, flags or (sides * FACES), price, resale, width, depth, if (only != 0) NO_ANIMATION else animation, if (only != 0) intArrayOf(only) else states,
        spots, uses, actions, icon, sides, cover, single)

    fun has(flag: Int) = flags and flag != 0
    val spotCount get() = spots.size / 2
    fun spotX(spot: Int, direction: Int) = turnedX(spots[spot * 2], spots[spot * 2 + 1], direction)
    fun spotY(spot: Int, direction: Int) = turnedY(spots[spot * 2], spots[spot * 2 + 1], direction)
    /** The original has no rule for sides it does not have, and its own one is right only for square things: there it is the opposite side turned round the middle. */
    private fun round(direction: Int) = sides and (1 shl direction) != 0 && (direction >= 2 || sides and (4 shl direction) == 0)
    fun turnedX(x: Int, y: Int, direction: Int): Int = if (round(direction)) 1 - maxOf(if (direction and 1 == 1) depth else width, 1) - turnedX(x, y, direction xor 2) else when (direction) { 1 -> y; 2 -> 1 - x - maxOf(depth, 1); 3 -> 1 - maxOf(width, 1) - y; else -> x }
    fun turnedY(x: Int, y: Int, direction: Int): Int = if (round(direction)) 1 - maxOf(if (direction and 1 == 1) width else depth, 1) - turnedY(x, y, direction xor 2) else when (direction) { 1 -> x; 2 -> 1 - y - maxOf(width, 1); 3 -> 1 - maxOf(depth, 1) - x; else -> y }

    companion object {
        /** People are not objects of a scene in this sense: they live their own life. */
        const val PERSON = 0x4000
        const val VISIBLE = 0x2000
        /** A place where furniture can be put, takes no cells. */
        const val PLACEMARK = 4
        /** Can be moved and sold. */
        const val FURNITURE = 2
        /** The game remembers whether the player has ever used such a thing. */
        const val VISITED = 32
        /** Stands on a table. */
        const val SMALL = 0x40000
        const val TABLE = 0x20000
        /** Can have direction 0; the next bits are for 1, 2 and 3. */
        const val FACES = 256
        const val AT_WALL = 0x80000; const val NOT_AT_WALL = 0x100000
        /** Sold only in the shop of one of the four districts, a bit for each. */
        const val ANY_SHOP = 0x78000000
        const val BEHIND = 0x800000
        /** People go there only to be there. */
        const val GO_TO = 4096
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
class ObjectTypes(val types: Array<ObjectType>, private val directions: IntArray, /** for every figure: pictures of its poses, each with the part that is drawn over others */ val poses: List<IntArray>,
    /** How many types the original has; those of add-ons come after them. */ val original: Int = types.size) {
    /** The same with other types and with more states, four pictures for each. */
    fun with(types: Array<ObjectType>, pictures: List<Int>) = ObjectTypes(types, directions + pictures, poses, original)
    /** The same with other types, other pictures for some of state * 4 + direction, new states and other poses. */
    fun with(types: Array<ObjectType>, pictures: List<Int>, changes: Map<Int, Int>, poses: List<IntArray>) = ObjectTypes(types, directions.copyOf().also { for ((at, to) in changes) it[at] = to } + pictures, poses, original)
    val states get() = directions.size / 4
    operator fun get(type: Int) = types[type]
    fun picture(state: Int, direction: Int) = directions[state * 4 + direction]
    /** What the thing looks like in the catalogue. */
    fun portrait(type: Int): Int {
        val of = types[type]; val first = of.states.firstOrNull() ?: 0
        if (of.animation != ObjectType.NO_ANIMATION || first == 0) return of.animation
        return picture(first, if (of.single) 0 else 1).let { if (it == ObjectType.NO_ANIMATION) picture(first, 2) else it }
    }
    fun person(figure: Int, pose: Int, over: Boolean): Int { val p = poses[figure]; val i = pose * 2 + if (over) 1 else 0; return if (i < p.size) p[i] else if (over) 0 else p[0] }
}

/** Remembers the state of numbered things while the player is somewhere else, see [SceneObject.toSave]. */
interface Keeper {
    fun load(type: Int, number: Int): Int
    fun save(o: SceneObject)
    /** Something has got broken or dirty. */
    fun spoilt(o: SceneObject, broken: Boolean) {}
}

/** A place with its objects. The view is a rectangle of the screen; the camera gives the point of the map in its middle. */
class Scene(internal val graphics: Graphics, internal val types: ObjectTypes, internal val random: Random, val grid: Grid, val layers: List<TileMap>, private val indoors: Boolean, val town: Boolean = false) {
    /** In the order they were put down. */
    val objects = ArrayList<SceneObject>()
    /** From the far ones to the near ones. */
    var order: Array<SceneObject> = emptyArray(); private set
    private var changed = true
    /** The house of the player: only here things wear out. */
    var home = false
    /** Off while the time runs fast. */
    var wearing = true
    var hero: Walker? = null
    /** Nothing breaks while the player is in the middle of something. */
    var playerBusy = false
        get() = hero?.let { it.activity != Walker.REST && it.activity != Walker.WALKING } ?: field
    var keeper: Keeper? = null
    /** In a house: hidden things (types 2 inside and 3 in the street) that show where people stand when they appear. */
    val entrances = ArrayList<Furniture>()
    /** Only in houses: the look with whole walls or a roof. */
    var view: HouseView? = null; internal set
    /** The light of the hour and of lamps, or null for the look of the original. */
    var light: Light? = null
        set(value) { field = value; view?.light = value }
    /** Cells closed by the street. */
    internal var fences = IntArray(0)
    /** The walls of the house are others now: so are the ways, and whoever is going somewhere looks for a new one. */
    fun rebuilt() {
        val view = view!!
        view.shape.lay(grid)
        for (i in fences) grid.cells[i] = (grid.cells[i].toInt() or Grid.BLOCKED).toByte()
        for (o in objects) if (!o.marked(SceneObject.LIFTED)) o.cover(grid)
        view.repaint()
    }
    internal fun keep(o: SceneObject) { keeper?.save(o) }
    /** Something has just broken or got dirty. */
    var troubled: (SceneObject) -> Unit = {}
    /** Writes the money of floating numbers, the middle of its top is given. */
    var drawAmount: (Frame, Int, Int, Int) -> Unit = { _, _, _, _ -> }

    /** Returns null for types that only exist in other kinds of places. [saved] is [SceneObject.toSave] of the last visit. */
    fun put(type: Int, x: Int, y: Int, direction: Int, saved: Int = 0, number: Int = -1): SceneObject? {
        val of = types[type]
        if (!of.has(ObjectType.VISIBLE) && !(indoors && (type == 2 || type == 3))) return null
        val o = SceneObject(type, x, y, direction, this, if (number != -1) keeper?.load(type, number) ?: saved else saved, number)
        o.settle()
        if (of.kind == ObjectType.KIND_FENCE) o.depth(-3)
        objects += o
        changed = true
        return o
    }
    private var crowd = emptyArray<Walker>(); private var crowdChanged = true; private var came = false
    /** All people in the order in which they were painted when somebody came or went last. */
    val people: List<Walker> get() {
        if (crowdChanged) {
            crowdChanged = false; came = false
            val now = arranged().filterIsInstance<Walker>()
            if (crowd.size == now.size) now.forEachIndexed { i, w -> crowd[i] = w } else crowd = now.toTypedArray()
        }
        return crowd.asList()
    }
    internal val paths = PathFinder(grid)
    /** [type] is 0 for the player and 1 for others. */
    fun putPerson(id: Int, look: Look, type: Int, x: Int, y: Int, direction: Int) = Walker(id, look, type, x, y, direction, this).also { it.settle(); objects += it; changed = true; crowdChanged = true; came = !town }
    /** One of the objects of a kind, by chance. */
    fun any(kind: Int): SceneObject? {
        val all = arranged(); val start = random.range(0, all.size - 1)
        for (i in all.indices) all[(start + i) % all.size].let { if (it.of.kind == kind) return it }
        return null
    }
    fun anyOfType(type: Int): SceneObject? {
        val all = arranged(); val start = random.range(0, all.size - 1)
        for (i in all.indices) all[(start + i) % all.size].let { if (it.type == type) return it }
        return null
    }
    /** A place to go to without a reason. */
    fun somewhere(): SceneObject? {
        val all = arranged(); var i = random.range(0, all.size - 1)
        repeat(all.size) {
            if (all[i].has(ObjectType.GO_TO)) return all[i]
            do i = (i * 1543 + 3571) % 257 while (i >= all.size)
        }
        return null
    }
    /** By chance too, one that people use for [use], in order and with nobody at it, or [shared]: with a free place. */
    fun useful(use: Int, shared: Boolean = false): SceneObject? {
        val all = arranged(); val start = random.range(0, all.size - 1)
        for (i in all.indices) all[(start + i) % all.size].let { if (it.of.uses and use != 0 && !it.marked(SceneObject.BROKEN or SceneObject.DIRTY) && if (shared) it.hasRoom else it.unused) return it }
        return null
    }
    /**
     * One of a kind. The original looks for the nearest to a cell, but compares numbers of cells with coordinates,
     * so it always finds the one nearest to the middle of the map.
     */
    fun nearest(kind: Int, cellX: Int, cellY: Int) = arranged().filter { it.of.kind == kind }.minByOrNull { abs(cellX - it.x) + abs(cellY - it.y) }
    fun somethingAt(x: Int, y: Int, kind: Int) = objects.any { it.of.kind == kind && Grid.cell(it.x) == Grid.cell(x) && Grid.cell(it.y) == Grid.cell(y) }
    fun putInCell(type: Int, x: Int, y: Int, direction: Int, number: Int = -1) = put(type, Grid.middle(x), Grid.middle(y), direction, number = number)
    /** Takes it away, its cells stay as they are. */
    fun forget(o: SceneObject) { objects -= o; changed = true; if (o is Walker) crowdChanged = true }
    fun puff(x: Int, y: Int, animation: Int, height: Int) = put(5, x, y, 3)?.puff(animation, height)
    fun showAmount(x: Int, y: Int, money: Int) = put(6, x, y, 3)?.showAmount(money)
    fun advance(ms: Int, real: Int = ms) { for (o in arranged()) if (!o.gone) o.advance(ms, real); view?.move(real, objects) }

    /**
     * Neighbours are swapped until nothing changes. The rule is not a strict order, so the result depends on where the sorting starts:
     * it has to go on from the last one, as in the original.
     */
    fun arranged(): Array<SceneObject> {
        // As in the original, the same array is filled again when the number of things has not changed. Whoever walks over it at
        // that time, see [advance], may miss a thing for one step when something goes and something comes.
        if (changed) { if (order.size == objects.size) objects.forEachIndexed { i, o -> order[i] = o } else order = objects.toTypedArray(); changed = false }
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
        val view = view?.takeIf { it.drawn }
        out.planes?.let { it.left = left - x; it.top = top - y }
        out.isGround()
        if (view != null) view.begin(out, left, top, x, y, w, h) else for (layer in layers) layer.draw(out, left, top, x, y, w, h)
        out.clip(x, y, w, h)
        if (came) people // who has come is looked for before anything is painted, to load the pictures; not in the town, where all look the same
        sort()
        val dx = x + (w shr 1) - (cameraX shr 16); val dy = y + (h shr 1) - (cameraY shr 16)
        for (o in order) {
            if (o.marked(SceneObject.LIFTED)) continue
            val ox = dx + o.screenX; val oy = dy + o.screenY
            if (!o.has(ObjectType.ALWAYS_DRAWN) && (ox < x - 50 || ox > x + w + 50 || oy < y - 20 || oy > y + h + 60)) { o.seen = false; continue }
            o.seen = true; var covered = false
            if (view != null) {
                val cx = Grid.cell(o.x); val cy = Grid.cell(o.y)
                // under the roof things are seen through the windows only; what is over their heads would stick out of it
                covered = view.covers(cx, cy)
                if (covered && (o.type == AMOUNT || o.type == SIGN)) continue
                // a door is wider than its cell and stands before the wall it is in
                val by = if (o.of.kind == ObjectType.KIND_DOOR) 1 else 0
                view.before(out, cx + by, cy + by)
                out.standsAt(oy)
                if (view.replaces(o) || by == 1 && view.drawDoor(out, o, graphics, types.picture(o.of.states[0], o.direction), ox, oy)) continue
            }
            if (o.type == AMOUNT || o.type == SIGN || light?.shines(o) == true) out.isPlain() else out.standsAt(if (o.of.kind == ObjectType.KIND_DOOR) oy + 12 else oy)
            val light = light; out.planes?.building = light != null && light.isBuilding(o)
            if (covered) { val from = maxOf(y, oy - HouseView.UNDER_ROOF); out.clip(x, from, w, y + h - from) }
            o.draw(out, ox, oy)
            if (covered) out.clip(x, y, w, h)
            out.planes?.building = false
        }
        view?.end(out)
        out.isPlain()
        out.noClip()
    }
}

/** Puts places together out of the content. */
class SceneBuilder(private val graphics: Graphics, private val types: ObjectTypes, private val styles: WallStyles, private val random: Random, private val surfaces: Surfaces = Surfaces.NONE) {
    /**
     * [furniture] is what stands in the house now, at first that of the plan.
     * [resolve] tells which type is shown for one of the list, or -1: some are bought step by step.
     */
    fun house(plan: HousePlan, groundTiles: Sheet, wallTiles: Sheet, furniture: FurnitureList = FurnitureList(plan.furniture), keeper: Keeper? = null, home: Boolean = false, /** see [HouseShape.changes] */ changes: Map<String, IntArray> = emptyMap(), resolve: (Int) -> Int = { it }): Scene {
        val builder = HouseBuilder(styles, random)
        builder.build(plan)
        val shape = HouseShape(plan, builder.grid); if (changes.isNotEmpty()) { shape.change(changes, styles); if (shape.built) shape.lay(builder.grid) }
        val scene = Scene(graphics, types, random, builder.grid,
            listOf(TileMap(HouseBuilder.SIZE, HouseBuilder.SIZE, builder.ground, groundTiles), TileMap(HouseBuilder.SIZE, HouseBuilder.SIZE, builder.walls, wallTiles)), false)
        scene.keeper = keeper; scene.home = home
        scene.view = HouseView(shape, builder.ground, groundTiles, wallTiles, styles, surfaces, surfaces.roofs.let { if (it.isEmpty()) null else it[(plan.id + 3) % minOf(it.size, 6)] })
        var garden: Furniture? = null
        furniture.each { i, f ->
            val type = resolve(f.type)
            if (type != -1) scene.putInCell(type, f.x, f.y, f.direction, i)
            if (type == 2 || type == 3) scene.entrances += f
            if (garden == null && types[f.type].kind == ObjectType.KIND_PLOT) garden = f
        }
        garden?.let { builder.garden(it.x, it.y) }
        val door = scene.any(ObjectType.KIND_DOOR)!!
        for ((x, y) in builder.street(Grid.cell(door.x), Grid.cell(door.y))) scene.putInCell(55, x, y, 0)
        scene.fences = builder.fences.toIntArray()
        shape.plot = BooleanArray(shape.kind.size) { HouseShape.fits(HouseShape.x(it), HouseShape.y(it)) && builder.isGrass(HouseShape.x(it), HouseShape.y(it)) }
        return scene
    }

    /** A district or the street. */
    fun district(place: Place, keeper: Keeper? = null): Scene {
        val map = place.ground; val grid = Grid()
        for (column in 0 until map.columns) for (row in 0 until map.rows) {
            val solid = styles.has(34, map.tiles[column + row * map.columns].toInt())
            if (!solid && column != 0 && column != map.columns - 1 && row != 0 && row != map.rows - 1) continue
            val x = (if (!solid && column == map.columns - 1) column + 1 else column) shl 20
            grid.mark(Grid.cell(Ground.x(x, row shl 19)), Grid.cell(Ground.y(x, row shl 19)), Grid.ALL, Grid.BLOCKED)
        }
        return Scene(graphics, types, random, grid, listOf(map), true).also { it.keeper = keeper; fill(it, place, true) }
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
        return Scene(graphics, types, random, grid, listOf(map), false, true).also { fill(it, place, false) }
    }

    private fun fill(scene: Scene, place: Place, toCells: Boolean) {
        fun put(type: Int, p: Placed, number: Int = -1): SceneObject? {
            val x = Ground.x(p.x shl 16, p.y shl 16); val y = Ground.y(p.x shl 16, p.y shl 16)
            return if (toCells) scene.putInCell(type, Grid.cell(x), Grid.cell(y), 0, number) else scene.put(type, x, y, 0, number = number)
        }
        for ((i, p) in place.objects.withIndex()) put(p.id, p, if (p.id == 65) i else -1)
        for (p in place.decorations) {
            val o = put(ObjectType.DECORATION, p)!!
            o.play(p.id)
            when (p.id) { in 242..245 -> o.depth(-18); in 249..253 -> o.depth(-25) }
        }
    }
}
