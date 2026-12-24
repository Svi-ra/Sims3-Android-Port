package port.sims3.core

import kotlin.math.abs

/** What kinds of objects do is told by their kind, see [ObjectType.kind]; a few are known by their type. */
private const val WATER = 2; private const val STEAMING = 3; private const val COOKING = 7; private const val DOOR = 9
private const val FLUSHED = 16; private const val WASHED = 18; private const val PLOT = 15
private const val SWITCHED = 14; private const val LIT = 17; private const val PLAYING = 21
internal const val PUFF = 5; internal const val AMOUNT = 6; internal const val SIGN = 4; private const val PUDDLE = 7; private const val EMPTY_PLOT = 41; private const val MAT = 54; private const val DISPLAY = 65

/**
 * An object of a scene. x and y are ground coordinates, 16.16. direction 0..3.
 * [state] says what it is doing; what the numbers mean depends on the kind. [saved] is what was kept from the last visit, see [toSave].
 */
open class SceneObject(type: Int, x: Int, y: Int, direction: Int, val scene: Scene, saved: Int = 0, /** in the [FurnitureList], or -1 */ var number: Int = -1) {
    protected val graphics = scene.graphics
    /** A plot becomes another type with what grows on it. */
    var type = type; private set
    var of = scene.types[type]; private set
    var x = x; private set
    var y = y; private set
    var direction = direction; private set
    val player = AnimationPlayer(graphics)
    /** Over the picture itself, each absent until it is needed: 1 what is attached to the object, 2 steam, or 2 and further what grows on the rows of a plot. */
    private val layers = arrayListOf<AnimationPlayer?>(player)
    fun layer(i: Int) = layers.getOrNull(i)
    val layerCount get() = layers.size
    protected fun makeLayer(i: Int): AnimationPlayer {
        while (layers.size <= i) layers += null
        return layers[i] ?: AnimationPlayer(graphics).also { layers[i] = it }
    }

    /** Those of the type at first; the course of the game changes them. */
    var flags = of.flags
    fun has(mask: Int) = flags and mask != 0
    /** What is going on with it, see the constants. */
    var marks = LOOPED
    fun marked(mask: Int) = marks and mask != 0
    /** It was within the screen when the place was drawn last. */
    var seen = false; internal set
    protected fun mark(mask: Int, on: Boolean) { marks = if (on) marks or mask else marks and mask.inv() }

    var state = 0; private set
    /** The picture that has four directions, or -1 when the animation has none. */
    private var pose = -1
    /** Puffs that come out of the points of the animation, or -1. */
    var trail = -1
    /** Milliseconds in this state. */
    var age = 0; private set
    /** How worn it is: over 300 it breaks or gets dirty. */
    var wear = 0; private set
    private var sinceWear = 0
    /** Milliseconds until it switches itself off, or -1. */
    private var timer = -1
    var gone = false; private set
    /** The money that a floating number shows. */
    var amount = 0; private set

    /** How far the front and the back of the object are from its point, in pixels of the map downwards. */
    var front = 0; private set
    var back = 0; private set
    val screenX get() = (x - y shr 15) + 512
    val screenY get() = (x + y shr 16) + 264
    fun depth(front: Int, back: Int = front) { this.front = front; this.back = back }

    init {
        val first = of.states.firstOrNull() ?: 0
        val animation = if (type == 100) 283 else of.animation
        if (animation == ObjectType.NO_ANIMATION && first != 0) pose(first) else play(animation)
        change(when { type == PUDDLE -> 1; type == DISPLAY || of.kind == PLOT -> saved and 0xFFFFFF; else -> 0 })
        if (saved and SAVED_BROKEN != 0) breakDown()
        if (saved and SAVED_DIRTY != 0) getDirty()
        if (has(ObjectType.BREAKS or ObjectType.GETS_DIRTY) && !marked(BROKEN or DIRTY)) wear = (saved and 0xFFFFFF).let { if (it == 0) scene.random.range(0, 100) else it }
        if (of.kind == DOOR) scene.put(MAT, x, y, direction)!!.depth(1)
    }

    fun play(animation: Int) = player.play(animation, loop = marked(LOOPED), restart = true)
    protected fun pose(picture: Int) { pose = picture; play(scene.types.picture(picture, direction)) }
    /** The [n]-th of the pictures of the type. */
    private fun show(n: Int) = pose(of.states.getOrElse(n) { 0 })

    fun move(x: Int, y: Int) { this.x = x; this.y = y }
    fun turn(direction: Int) { if (this.direction != direction) { this.direction = direction; if (pose != -1) pose(pose) } }
    /** Looks to where the step goes. */
    fun face(dx: Int, dy: Int) = turn(if (abs(dx) > abs(dy)) { if (dx < 0) 2 else 0 } else if (dy < 0) 3 else 1)
    /** Looks to the middle of another object. */
    fun face(o: SceneObject) = face(o.x - (maxOf(o.cellsX - 1, 0) shl 18) - x, o.y - (maxOf(o.cellsY - 1, 0) shl 18) - y)

    /** Cells it takes on the grid, known after it was put there. */
    private var cellsX = 0; private var cellsY = 0
    /** Takes its cells and finds out its depth. */
    internal fun settle(taken: Boolean = true) {
        if (has(ObjectType.SMALL)) return depth(2)
        if (has(ObjectType.PLACEMARK)) { if (type == 9) depth(2); return }
        val turned = direction and 1 == 1
        val w = if (turned) of.depth else of.width; val d = if (turned) of.width else of.depth
        cover(scene.grid, taken)
        cellsX = w; cellsY = d
        when {
            has(ObjectType.BEHIND) -> depth(-16)
            has(ObjectType.NO_DEPTH) -> depth(0)
            type == 63 -> depth(-9)
            type == 52 -> depth(-4)
            w != 0 && d != 0 -> depth(w * -8 + 4, d * -8 + 4)
        }
    }
    /** Marks its cells on a [grid], or frees them. */
    internal fun cover(grid: Grid, taken: Boolean = true) {
        if (has(ObjectType.SMALL or ObjectType.PLACEMARK)) return
        val turned = direction and 1 == 1
        val w = if (turned) of.depth else of.width; val d = if (turned) of.width else of.depth
        grid.mark(Grid.cell(x) - w + 1, Grid.cell(y) - d + 1, w, d, if (taken) Grid.ALL else (Grid.BLOCKED or Grid.WAY).inv(), if (!taken) 0 else if (of.kind == DOOR) Grid.WAY else Grid.BLOCKED)
    }
    fun remove() { if (!gone) { gone = true; settle(false); scene.forget(this) } }

    /** Where the cursor takes hold, 16.16 pixels of the map. */
    fun pointX() = Ground.mapX(x, y) + (hold()[0] shl 16)
    fun pointY() = Ground.mapY(x, y) + (hold()[1] shl 16)
    protected open fun hold() = if (of.kind == PLOT) graphics.point(449, 0, 0) else if (player.animation == -1) NOWHERE else graphics.point(player.animation, player.frame, 0)

    /** People in it, between its back and its front. */
    private val guests = arrayOfNulls<Walker>(2)
    fun receive(who: Walker) { if (guests[0] == null) guests[0] = who else if (guests[1] == null) guests[1] = who }
    fun dismiss(who: Walker) { for (i in 0..1) if (guests[i] === who) guests[i] = null }
    /** There is no wall behind its back. */
    val roomBehind: Boolean get() { val by = if (direction < 2) 1 else -1; val along = direction and 1 == 0
        return scene.grid[Grid.cell(x) - if (along) by else 0, Grid.cell(y) - if (along) 0 else by] and Grid.SOLID == 0 }

    /** Spots that people have taken, by bits. */
    private var taken = 0
    val isTaken get() = taken != 0
    val unused get() = has(ObjectType.FOR_ALL) || taken == 0
    val hasRoom get() = unused || taken < (1 shl of.spotCount) - 1
    fun take(spot: Int): Boolean {
        if (has(ObjectType.FOR_ALL)) return true
        if (has(ObjectType.FOR_MANY)) {
            if (taken and (1 shl spot) != 0) return false
            taken = taken or (1 shl spot)
        } else { if (taken != 0) return false; taken = -1 }
        return true
    }
    fun leave(spot: Int) { taken = if (has(ObjectType.FOR_MANY)) taken and (1 shl spot).inv() else 0 }
    fun spotX(spot: Int) = Grid.middle(Grid.cell(x) + of.spotX(spot, direction))
    fun spotY(spot: Int) = Grid.middle(Grid.cell(y) + of.spotY(spot, direction))
    /**
     * Where somebody who has just come stands: the first spot that is free. When there is none the original reads on in its table, that has a count
     * and four spots for every type, and takes what is there for a spot. This happens often in districts, so it is kept. Null if the table ends.
     */
    fun standing(grid: Grid): Pair<Int, Int>? {
        for (n in type * TABLE_ROW + 1 until scene.types.original * TABLE_ROW) {
            val row = scene.types[n / TABLE_ROW]; val i = n % TABLE_ROW - 1
            val sx: Int; val sy: Int
            if (i < 0) { sx = row.spotCount; sy = row.spotCount } else { sx = row.spots.getOrElse(i * 2) { 0 }; sy = row.spots.getOrElse(i * 2 + 1) { 0 } }
            val cx = Grid.cell(x) + of.turnedX(sx, sy, direction); val cy = Grid.cell(y) + of.turnedY(sx, sy, direction)
            if (grid.free(cx, cy)) return Grid.middle(cx) to Grid.middle(cy)
        }
        return null
    }
    /** The nearest spot that can be reached, or -1. [vacant]: only one that is not taken; [occupied] tells whether somebody stands in a cell. */
    fun nearestSpot(grid: Grid, fromX: Int, fromY: Int, vacant: Boolean, occupied: (Int, Int) -> Boolean = { _, _ -> false }): Int {
        var best = -1; var least = Int.MAX_VALUE
        for (i in 0 until of.spotCount) {
            if (vacant && taken and (1 shl i) != 0) continue
            val sx = spotX(i); val sy = spotY(i)
            if (!grid.free(Grid.cell(sx), Grid.cell(sy)) || vacant && !has(ObjectType.FOR_ALL) && occupied(Grid.cell(sx), Grid.cell(sy))) continue
            val far = abs(fromX - sx) + abs(fromY - sy)
            if (far < least) { least = far; best = i }
        }
        return best
    }

    /** Goes over to another state and shows it. */
    fun change(to: Int) {
        fun trail(animation: Int, picture: Int) { trail = animation; show(picture) }
        when (of.kind) {
            WATER -> if (to == 1) trail(119, 1) else trail(-1, 0)
            STEAMING -> {
                val steam = makeLayer(2)
                val animation = when (to) { 2 -> 141; 1 -> 142; 3 -> 143; else -> -1 }
                if (animation == -1) steam.stop() else steam.play(scene.types.picture(animation, direction), loop = to == 1, restart = true)
            }
            COOKING -> { mark(LOOPED, to != 1); if (to == 1) trail(117, 1) else trail(-1, 0) }
            DOOR -> {
                if (to == 0) mark(ON, false) else if (to == 1) mark(ON, true)
                show(if (to == 0) 0 else if (to == 1) 1 else -1)
                settle(!marked(ON)); depth(if (to == 1) -15 else 0)
            }
            FLUSHED, WASHED -> if (to == 1) trail(117, 1) else trail(-1, 0)
            PLOT -> {
                state = to
                val animation = when (to) {
                    2 -> if (shortPlants) { grow(false); makeLayer(1).run { play(446, false, true); finish() }; 450 } else 451
                    3 -> 452
                    1 -> { grow(true); makeLayer(1).run { play(if (shortPlants) 446 else 454, false, true); finish() }; if (shortPlants) 450 else 453 }
                    else -> 449
                }
                mark(LOOPED, false); play(animation); player.finish()
            }
            else -> if (type == DISPLAY) {
                when (to) { 2 -> makeLayer(1).play(116, true, true); 1 -> makeLayer(1).play(116, true); else -> layer(1)?.stop() }
                mark(LOOPED, to != 2); show(when (to) { 2 -> 1; 1 -> 2; else -> 0 })
            }
        }
        state = to
        age = 0
        if (type == DISPLAY) keep()
    }

    // things that happen to it

    private fun keep() { if (number != -1) scene.keep(this) }
    fun breakDown() {
        mark(BROKEN, true)
        if (of.kind == SWITCHED || of.kind == PLAYING) switch(false)
        keep()
        makeLayer(1).play(107, true, true)
        scene.keeper?.spoilt(this, true)
    }
    fun repair() { mark(BROKEN, false); keep(); layer(1)?.stop() }
    fun getDirty() { mark(DIRTY, true); keep(); makeLayer(1).play(116, true, true); scene.keeper?.spoilt(this, false) }
    fun clean() { mark(DIRTY, false); keep(); layer(1)?.stop() }
    /** Using it wears it out. */
    fun wearOut(by: Int) {
        if (!scene.home) return
        if (scene.wearing) wear = (wear + by).toShort().toInt()
        if (wear > 300 && !scene.playerBusy) {
            wear = 0
            if (has(ObjectType.BREAKS)) breakDown() else getDirty()
            scene.troubled(this)
        }
        keep()
    }
    fun switch(on: Boolean) {
        val kind = of.kind
        if (kind == SWITCHED || kind == PLAYING || kind == LIT) show(if (on) 1 else 0)
        if (on && kind == PLAYING && !marked(MUSIC_1 or MUSIC_2)) mark(MUSIC_2, true)
        mark(ON, on)
        wearOut(15)
    }
    fun chooseMusic(first: Boolean) { mark(MUSIC_1, first); mark(MUSIC_2, !first); keep() }
    /** Flies around somebody. */
    fun smell(yes: Boolean) { mark(SMELLS, yes); if (scene.town) return; trail = if (yes) 118 else -1; if (yes) makeLayer(1).play(115, true, true) else layer(1)?.stop() }
    internal fun noSign() { layer(1)?.stop() }
    /** The second picture of the type while somebody is busy with it. */
    fun busy(yes: Boolean) = show(if (yes) 1 else 0)
    /** The same, but it ends by itself. */
    fun busyFor(ms: Int) { timer = ms; show(1) }
    val timed get() = timer != -1
    fun startSteam() { if (state == 0 || state == 3) change(2) }
    fun endSteam() { if (state == 1 || state == 2) change(3) }

    /** A puff of a trail, or a sign over something: goes away when its animation ends. */
    internal fun puff(animation: Int, height: Int) { mark(LOOPED, false); play(animation); if (animation == 110 || animation == 111) mark(REAL_TIME, true); depth(height) }
    internal fun showAmount(money: Int) { amount = money; play(ObjectType.NO_ANIMATION); depth(30) }

    // a plot in the garden

    /** Flowers and the like, in five rows; others are tall and have eight. */
    private val shortPlants get() = of.has(0x10000)
    private val rows get() = if (shortPlants) 5 else 8
    private fun crop(ripe: Boolean) = when (type) { 42 -> 443; 45 -> if (ripe) 448 else 447; 43 -> 444; 44 -> 445; 46 -> if (ripe) 442 else 441; else -> -1 }
    private fun grow(ripe: Boolean) { for (i in rows + 1 downTo 2) makeLayer(i).run { play(crop(ripe), false, true); finish() } }
    private fun become(type: Int) { this.type = type; of = scene.types[type] }
    private fun clear() { makeLayer(1).play(ObjectType.NO_ANIMATION, false, true); for (i in 2..9) layer(i)?.play(ObjectType.NO_ANIMATION, false, true) }
    /** [seeds] is the number of the bought thing. */
    fun plant(seeds: Int) {
        become(when (seeds) { 30 -> 42; 31 -> 45; 32 -> 43; 33 -> 46; 34 -> 44; else -> throw IllegalArgumentException("$seeds are no seeds") })
        state = 2; mark(LOOPED, false)
        play(if (shortPlants) 450 else 451)
        if (shortPlants) { makeLayer(1).play(446, false, true); trail = crop(false) }
        keep()
    }
    /** Watering and feeding: the plants grow, tall ones in two steps. */
    fun tend() {
        mark(LOOPED, false)
        when {
            state == 3 -> { state = 1; play(453); makeLayer(1).play(454, false, true); trail = crop(false) }
            shortPlants -> { state = 1; play(450); makeLayer(1).play(446, false, true); trail = crop(true) }
            else -> { state = 3; play(452) }
        }
        keep()
    }
    /** Returns how many were gathered. */
    fun gather(): Int {
        val many = rows + if (marked(RICH)) 2 else 0
        mark(RICH, false)
        if (shortPlants) uproot() else change(3)
        clear()
        keep()
        return many
    }
    fun uproot() { become(EMPTY_PLOT); state = 0; clear(); mark(LOOPED, false); play(449); keep() }
    /** For the plot: nothing grows, or something does and all of it is up. */
    val plotEmpty get() = if (of.kind == PLOT) !player.playing && layer(1)?.playing != true && state != 1 else state == 0
    val plotRipe get() = !(of.kind == PLOT && (player.playing || layer(1)?.playing == true)) && state == 1

    /** What has to be kept until the next visit. */
    val toSave: Int get() {
        var v = if (of.kind == PLOT || type == DISPLAY) state else 0
        if (has(ObjectType.BREAKS) && marked(BROKEN)) v = v or SAVED_BROKEN
        if (has(ObjectType.GETS_DIRTY) && marked(DIRTY)) v = v or SAVED_DIRTY
        if (scene.home && has(ObjectType.BREAKS or ObjectType.GETS_DIRTY)) v = v or wear
        if (marked(MUSIC_2)) v = v or 0x8000000
        if (marked(MUSIC_1)) v = v or 0x4000000
        return v
    }

    /** [real] is the time without the speeding up of the game. */
    open fun advance(ms: Int, real: Int = ms) {
        age += ms
        if (has(ObjectType.BREAKS or ObjectType.GETS_DIRTY) && !marked(BROKEN or DIRTY)) {
            sinceWear += ms
            if (sinceWear > 4000) { sinceWear -= 4000; wearOut(1) }
        }
        val time = if (marked(REAL_TIME)) real else ms
        when (of.kind) {
            STEAMING -> {
                animate(time)
                val steam = makeLayer(2); steam.advance(time)
                if (!steam.playing) { if (state == 2) change(1) else if (state == 3) change(0) }
            }
            PLOT -> { for (i in 0 until rows) layer(i + 2)?.advance(time); animate(time) }
            else -> {
                animate(time)
                if (!player.playing) {
                    if (of.kind == COOKING) change(2)
                    if (type == DISPLAY && state == 2) change(1)
                }
            }
        }
        if (type == PUFF && !player.playing || type == AMOUNT && age > 1500) remove()
    }

    protected fun animate(ms: Int) {
        if (timer > -1 && type in SWITCH_THEMSELVES_OFF) { timer -= ms; if (timer < 0) { timer = -1; busy(false) } }
        val time = if (marked(SLOW)) Fixed.mul(ms shl 16, 49152) shr 16 else if (marked(QUICK)) Fixed.mul(ms shl 16, 81920) shr 16 else ms
        val moved = player.advance(time)
        val over = layer(1)
        if (!(over?.advance(time) ?: false) && !moved || trail == -1) return
        var source = player; var first = 1; var dx = 0; var dy = 0
        if (over != null && over.playing) {
            source = over; first = 0
            if (graphics.points(player.animation, player.frame) > 1) graphics.point(player.animation, player.frame, 1).let { dx = it[0]; dy = it[1] }
            else if (marked(SMELLS)) dy = -30
        }
        val points = graphics.points(source.animation, source.frame)
        if (points <= first) return
        if (of.kind == PLOT) return makeLayer(rows + 2 - source.frame).play(trail, false, true)
        for (i in first until points) {
            val p = graphics.point(source.animation, source.frame, i)
            val mx = Ground.mapX(x, y) + (p[0] + dx shl 16); val my = Ground.mapY(x, y) + (p[1] + dy shl 16)
            scene.puff(Ground.x(mx, my), Ground.y(mx, my), trail, -(p[1] + dy) + if (has(ObjectType.SMALL)) 2 else 0)
        }
    }

    /** The point is that of the object on the screen. */
    open fun draw(out: Frame, sx: Int, sy: Int) {
        if (type == AMOUNT) return scene.drawAmount(out, amount, sx, sy - 40 + Fixed.mul(Fixed.smoothStep(0, 1500, age), -30))
        player.draw(out, sx, sy)
        val over = layer(1)
        var ox = sx; var oy = sy
        if (over != null && over.playing) {
            val at = graphics.point(player.animation, player.frame, if (graphics.points(player.animation, player.frame) > 1) 1 else 0)
            ox += at[0]; oy += at[1]
            over.draw(out, ox, oy)
        }
        if (of.kind == PLOT && over != null && over.animation != ObjectType.NO_ANIMATION) for (i in rows - 1 downTo 0) {
            val row = layer(i + 2) ?: continue
            // where there is no such frame, the original takes the first one
            val at = graphics.point(over.animation, (rows - i).let { if (it < graphics[over.animation].frames) it else 0 }, 0)
            row.draw(out, ox + at[0], oy + at[1])
        }
        if (of.kind == STEAMING) layer(2)?.let { if (it.playing) it.draw(out, sx, sy) }
        if (has(ObjectType.COVER)) {
            for (i in guests) i?.drawOver(out, sx - screenX, sy - screenY)
            graphics.draw(out, scene.types.picture(of.cover, direction), 0, sx, sy)
        }
    }

    companion object {
        private const val TABLE_ROW = 5
        private val NOWHERE = IntArray(2)
        private val SWITCH_THEMSELVES_OFF = intArrayOf(120, 127, 151, 149, 136, 134, 142, 164, 163)
        /** Marks. This one: goes on as usual when the game is speeded up. */
        const val REAL_TIME = 1
        const val ON = 64; const val LOOPED = 128; const val BROKEN = 256; const val DIRTY = 512; const val SMELLS = 1024
        /** Is being moved and not seen. */
        const val LIFTED = 8192
        const val QUICK = 2048; const val SLOW = 4096; const val MUSIC_1 = 0x4000; const val MUSIC_2 = 0x8000
        /** The crop will be better. */
        const val RICH = 0x10000
        const val SAVED_BROKEN = 0x1000000; const val SAVED_DIRTY = 0x2000000
    }
}
