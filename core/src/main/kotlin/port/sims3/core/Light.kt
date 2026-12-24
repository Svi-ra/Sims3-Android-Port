package port.sims3.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * What the light has to know about every point of a [Frame] besides its colour. It is written while the place is drawn; nobody but the light reads it.
 */
class Planes(size: Int) {
    /** How far below a point the ground is on which it stands, in pixels; [OPEN] for what only the sky lights, [PLAIN] for what is always as painted: signs, menus, burning lamps. */
    val foot = ByteArray(size)
    /** Glass that shines at night: from which darkness on, 1..254; 0 for all else. */
    val glass = ByteArray(size)
    /** Where the thing that is drawn now touches the ground, in rows of the frame, or one of the constants. */
    internal var row = PLAIN_ROW
    /** The corner of the frame on the map: a window is the same one wherever the camera is. */
    internal var left = 0; internal var top = 0
    /** A building is drawn now: its glass is windows. */
    internal var building = false

    internal fun set(at: Int, y: Int) { foot[at] = value(y); glass[at] = 0 }
    internal fun value(y: Int): Byte = when (row) { PLAIN_ROW -> PLAIN; FLAT_ROW -> 0; OPEN_ROW -> OPEN; else -> min(max(row - y, 0), HIGHEST) }.toByte()

    companion object {
        const val PLAIN = 255; const val OPEN = 254; private const val HIGHEST = 253
        internal const val PLAIN_ROW = Int.MIN_VALUE; internal const val FLAT_ROW = Int.MIN_VALUE + 1; internal const val OPEN_ROW = Int.MIN_VALUE + 2
        private val SHEETS = setOf("macromap_houses", "macromap_player_house", "district_art", "district_fashion", "district_festival", "district_sport")
        /** Whether this colour of a sheet is the glass of a building. */
        fun isGlass(c: Int, faint: Boolean = false): Boolean {
            val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255; val high = maxOf(r, g, b)
            if (c ushr 24 != 255 || high < 105 || b <= r || g <= r || b * 10 < g * 9) return false
            val rich = (high - r) * 100 / high
            return rich >= 14 && g - r >= 16 && g * 100 >= b * 72 || faint && rich >= 7 && g > b && high > 150
        }
        fun glassOf(sheet: String, palette: IntArray) = if (sheet in SHEETS) BooleanArray(palette.size) { isGlass(palette[it], sheet == "district_art") || sheet == "macromap_houses" && palette[it] and 0xFFFFFF == SMALL_PANE } else null
        /** The panes of the small houses in the town are as gray as the foot of their walls, but have shutters beside them. */
        fun isPane(s: Sheet, at: Int): Boolean {
            if (!s.glass!![s.pixels[at].toInt() and 255]) return false
            val x = at % s.width; val y = at / s.width
            return s.color(x, y) and 0xFFFFFF != SMALL_PANE || (maxOf(0, x - 2)..minOf(s.width - 1, x + 2)).any { s.color(it, y) and 0xFFFFFF == SHUTTER }
        }
        private const val SMALL_PANE = 0x7A788E; private const val SHUTTER = 0xA18BBC
        /** Windows that belong together light up together. */
        fun window(seed: Int): Byte { var h = seed * -0x61c88647; h = h xor (h ushr 15); h *= -0x7a143595; h = h xor (h ushr 13); val v = h and 255
            // a third of them stays dark
            return if (v > 175) 0 else (70 + v).toByte() }
    }
}

/** The light of the hour: 1 is the day of the original. */
object Daylight {
    private val HOURS = floatArrayOf(0f, 4.5f, 5.75f, 7f, 8.5f, 17f, 18.75f, 20f, 21.25f, 24f)
    private val SKY = arrayOf(floatArrayOf(.40f, .47f, .76f), floatArrayOf(.40f, .47f, .76f), floatArrayOf(.62f, .58f, .78f), floatArrayOf(.98f, .88f, .82f), floatArrayOf(1f, 1f, 1f), floatArrayOf(1f, 1f, 1f),
        floatArrayOf(1.06f, .88f, .70f), floatArrayOf(.72f, .56f, .68f), floatArrayOf(.40f, .47f, .76f), floatArrayOf(.40f, .47f, .76f))
    private val NIGHT = floatArrayOf(1f, 1f, .8f, .25f, 0f, 0f, .15f, .7f, 1f, 1f)
    private inline fun at(minute: Float, value: (Int) -> Float): Float {
        val h = minute / 60; var i = 1; while (i < HOURS.size - 1 && HOURS[i] < h) i++
        val t = ((h - HOURS[i - 1]) / (HOURS[i] - HOURS[i - 1])).coerceIn(0f, 1f); return value(i - 1) + (value(i) - value(i - 1)) * t
    }
    /** [minute] of the day. */
    fun sky(minute: Float, channel: Int) = at(minute) { SKY[it][channel] }
    fun windows(minute: Float): Float { val h = minute / 60; val late = if (h > 12) (h - 23) / 2 else if (h < 1) (h + 1) / 2 else (6 - h).coerceAtMost(1f); return night(minute) * (1 - .5f * late.coerceIn(0f, 1f)) }
    /** 0 by day, 1 when it is dark. */
    fun night(minute: Float) = at(minute) { NIGHT[it] }
}

/**
 * The light of a place: a small picture of the ground with how bright it is, the sky and halos of lamps. The core only finds out what is lit; who shows the
 * frame puts both together, on the graphics processor with a shader or with [shade].
 */
class Light(private val scene: Scene) {
    /** The light on the ground, three bytes for each point; 128 is the day. */
    val width: Int; val height: Int
    val ground: ByteArray
    /** Where a point of the map is in [ground]: u = x * ux + y * uy + u0, the same for v. In points of it. */
    val ux: Float; val uy: Float; val u0: Float; val vx: Float; val vy: Float; val v0: Float
    val sky = FloatArray(3) { 1f }
    var night = 0f; private set
    /** How many windows are lit, 0..1: late at night most people sleep. */
    var windows = 0f; private set
    /** The corner of the frame on the map when it was drawn last. */
    var left = 0; var top = 0
    /** Lamps on the screen: x, y, radius, the row where the lamp stands, red, green, blue, 0. What stands before a lamp hides its halo. */
    val halos = FloatArray(MOST * 8); var halosCount = 0; private set

    private var across0 = 0; private var down0 = 0
    private val view = scene.view
    private val sum: FloatArray
    private val map = scene.layers[0]
    private var time = 0

    init {
        if (view != null) { width = PARTS; height = PARTS; ux = 1f / 8; uy = 1f / 4; vx = -1f / 8; vy = 1f / 4
            // the upper corner of a cell is at (x - y) * 16 + 512, (x + y) * 8 + 264
            u0 = -512f / 8 - 264f / 4 + PARTS / 2; v0 = 512f / 8 - 264f / 4 + PARTS / 2
        } else { width = (map.width + FINE - 1) / FINE; height = (map.height + FINE - 1) / FINE; ux = 1f / FINE; uy = 0f; vx = 0f; vy = 1f / FINE; u0 = 0f; v0 = 0f }
        ground = ByteArray(width * height * 3); sum = FloatArray(width * height * 3)
    }

    // a house: light goes from part to part of its cells, a quarter of a cell each, and does not go through walls

    private val rooms = IntArray(if (view != null) PARTS * PARTS else 0)
    private var walls = 0; private val open = BooleanArray(if (view != null) SIZE * SIZE else 0)
    private val reach = HashMap<Long, Patch>()
    /** What a source at a point lights: how much of it comes to each part around. */
    private class Patch(val x: Int, val y: Int, val side: Int, val part: FloatArray)
    private val lit = HashMap<Int, Float>()

    private fun plan(view: HouseView) {
        val shape = view.shape; var h = shape.kind.contentHashCode() * 31 + shape.fit.contentHashCode(); var moved = false
        for (i in shape.kind.indices) if (shape.kind[i] == HouseShape.OPENING) { val now = shape.fit[i] == 0 && i != shape.front || view.isOpen(i); if (now != open[i]) { open[i] = now; moved = true } }
        if (h == 0) h = 1
        if (h == walls && !moved) return
        walls = h; reach.clear(); rooms.fill(OUTDOORS)
        for (i in shape.kind.indices) {
            val x = HouseShape.x(i); val y = HouseShape.y(i); val kind = shape.kind[i]
            if (kind == HouseShape.OUTSIDE) continue
            for (a in 0..3) for (b in 0..3) {
                val at = part(x, a) + part(y, b) * PARTS
                rooms[at] = if (kind == HouseShape.ROOM) shape.room[i] else if (view.solid(x, y, a, b) && !(kind == HouseShape.OPENING && open[i])) (if (kind == HouseShape.WALL && shape.fit[i] != 0) PANE else SOLID)
                    else view.owner(x, y, a, b).let { o -> if (o < 0 || shape.kind[o] == HouseShape.OUTSIDE) OUTDOORS else shape.room[o] }
            }
        }
    }
    private fun part(cell: Int, part: Int) = (cell + HouseShape.HALF) * 4 + part

    /** [x] and [y] are points of [ground]; [radius] too. */
    private fun patch(x: Float, y: Float, radius: Int): Patch {
        val key = ((x * 2).toLong() shl 40) or ((y * 2).toLong() shl 16) or radius.toLong()
        return reach.getOrPut(key) {
            val x0 = x.toInt() - radius; val y0 = y.toInt() - radius; val side = radius * 2 + 1; val raw = FloatArray(side * side)
            for (j in 0 until side) for (i in 0 until side) {
                val tx = x0 + i; val ty = y0 + j; if (tx !in 0 until PARTS || ty !in 0 until PARTS || rooms[tx + ty * PARTS] <= SOLID) continue
                val dx = tx + .5f - x; val dy = ty + .5f - y; val d = (dx * dx + dy * dy) / (radius * radius); if (d >= 1) continue
                var through = 1f; val steps = (max(abs(dx), abs(dy)) * 2).toInt(); var pane = false
                for (k in 1 until steps) {
                    when (rooms[(x + dx * k / steps).toInt() + (y + dy * k / steps).toInt() * PARTS]) { SOLID -> { through = 0f; break }; PANE -> if (!pane) { pane = true; through *= .7f } }
                }
                raw[i + j * side] = through * (1 - d) * (1 - d)
            }
            // edges of shadows are soft
            val soft = FloatArray(side * side)
            for (j in 0 until side) for (i in 0 until side) {
                val tx = x0 + i; val ty = y0 + j; if (tx !in 0 until PARTS || ty !in 0 until PARTS) continue; val own = rooms[tx + ty * PARTS]; if (own <= SOLID) continue
                var s = 0f; var n = 0
                for (dj in -1..1) for (di in -1..1) { val u = i + di; val v = j + dj; if (u in 0 until side && v in 0 until side && tx + di in 0 until PARTS && ty + dj in 0 until PARTS && rooms[tx + di + (ty + dj) * PARTS] == own) { s += raw[u + v * side]; n++ } }
                soft[i + j * side] = s / n
            }
            Patch(x0, y0, side, soft)
        }
    }
    /** [only]: the light is seen in this room and not where it comes from. */
    private fun shine(p: Patch, r: Float, g: Float, b: Float, only: Int = ANY) {
        for (j in 0 until p.side) for (i in 0 until p.side) {
            val v = p.part[i + j * p.side]; if (v == 0f) continue
            val at = p.x + i + (p.y + j) * PARTS; if (only != ANY && rooms[at] != only) continue
            sum[at * 3] += r * v; sum[at * 3 + 1] += g * v; sum[at * 3 + 2] += b * v
        }
    }

    private fun house(view: HouseView, real: Int) {
        plan(view)
        val shape = view.shape
        // somebody who is awake has light, unless a lamp is burning there
        val wanted = HashSet<Int>(); val lamps = HashSet<Int>()
        for (o in scene.objects) {
            if (o.gone) continue
            val room = shape.roomAt(Grid.cell(o.x), Grid.cell(o.y)); if (room == -1) continue
            if (o is Walker) { if (!o.sleeps) wanted += room } else if (burns(o)) lamps += room
        }
        for (n in 0..shape.room.max()) {
            val was = lit[n] ?: if (n in wanted && n !in lamps) 1f else 0f; val step = real / 350f
            lit[n] = if (n in wanted && n !in lamps) min(1f, was + step) else max(0f, was - step)
        }
        shining = if (night > .3f) lamps + lit.filterValues { it > .5f }.keys else emptySet()
        val dark = night * DIM + (1 - night)
        for (i in rooms.indices) {
            val room = rooms[i]; val k = i * 3
            if (room < 0) { for (c in 0..2) sum[k + c] = sky[c]; continue }
            // rooms are never as dark as the garden, and at sunset they keep more of the day
            val on = (lit[room] ?: 0f) * night
            for (c in 0..2) sum[k + c] = max((sky[c] + 1) / 2 * dark, on * CEILING[c])
        }
        if (night > 0) {
            // light falls out of windows and through open doors
            for (i in shape.kind.indices) {
                val kind = shape.kind[i]; if (kind != HouseShape.OPENING && !(kind == HouseShape.WALL && shape.fit[i] != 0)) continue
                if (kind == HouseShape.OPENING && !open[i]) continue
                val by = shape.across(shape.kind, i); if (by == 0) continue
                val a = if (shape.kind[i - by] == HouseShape.ROOM) shape.room[i - by] else OUTDOORS; val b = if (shape.kind[i + by] == HouseShape.ROOM) shape.room[i + by] else OUTDOORS
                val la = lit[a] ?: 0f; val lb = lit[b] ?: 0f; val more = abs(la - lb) * night * SPILL; if (more <= .01f) continue
                shine(patch((HouseShape.x(i) + HouseShape.HALF) * 4 + 2f, (HouseShape.y(i) + HouseShape.HALF) * 4 + 2f, 14), CEILING[0] * more, CEILING[1] * more, CEILING[2] * more * .8f, if (la > lb) b else a)
            }
            // the lamp over the front door
            if (shape.front != -1) { val f = shape.front; val x = HouseShape.x(f); val y = HouseShape.y(f)
                for ((dx, dy) in AROUND) if (shape[x + dx, y + dy] == HouseShape.OUTSIDE) { shine(patch((x + dx + HouseShape.HALF) * 4 + 2f, (y + dy + HouseShape.HALF) * 4 + 2f, 16), night * .62f, night * .5f, night * .28f, OUTDOORS); break } }
        }
        for (o in scene.objects) {
            if (o.gone) continue
            val x = o.x / 524288f * 4 + PARTS / 2; val y = o.y / 524288f * 4 + PARTS / 2
            if (x < 1 || y < 1 || x >= PARTS - 1 || y >= PARTS - 1) continue
            when {
                burns(o) -> { val k = .25f + .75f * night; shine(patch(x, y, 26), 1.0f * k, .78f * k, .46f * k); halo(o, o.player.let { scene.graphics.top(it.animation) } + 8, 30f, .34f * night, .24f * night, .10f * night) }
                watched(o) -> { val f = night * (.42f + .12f * sin(time / 130f) * sin(time / 47f + 1)); shine(patch(x, y, 16), .45f * f, .7f * f, 1.25f * f) }
                o.of.kind == COOKER && o.state == 1 -> { val f = night * (.5f + .06f * sin(time / 90f)); shine(patch(x, y, 10), f, .5f * f, .2f * f) }
            }
        }
    }
    /** Things that are drawn in their own colours in the dark. */
    internal fun shines(o: SceneObject) = burns(o) || night > .5f && (o.type == STREET_LAMP || o.type == ObjectType.DECORATION && o.player.animation == TOWN_LAMP)
    internal fun isBuilding(o: SceneObject) = if (o.type == ObjectType.DECORATION) o.player.animation in HOUSES_OF_TOWN else o.type in 100..115 || o.type in BUILDINGS || o.type in WALLS_OF_DISTRICTS
    /** A lamp that is on. */
    internal fun burns(o: SceneObject) = o.of.kind == LAMP && o.marked(SceneObject.ON)
    private fun watched(o: SceneObject) = o.of.kind == SCREEN && o.marked(SceneObject.ON)

    // under the sky: nothing is in the way

    /** An ellipse on the ground, [x] and [y] in pixels of the map. */
    private fun pool(x: Float, y: Float, radius: Float, r: Float, g: Float, b: Float) {
        for (j in max(0, ((y - radius / 2) / FINE).toInt())..min(height - 1, ((y + radius / 2) / FINE).toInt())) for (i in max(0, ((x - radius) / FINE).toInt())..min(width - 1, ((x + radius) / FINE).toInt())) {
            val dx = (i * FINE + FINE / 2 - x) / radius; val dy = (j * FINE + FINE / 2 - y) * 2 / radius; val d = dx * dx + dy * dy; if (d >= 1) continue
            val v = (1 - d) * (1 - d); val k = (i + j * width) * 3; sum[k] += r * v; sum[k + 1] += g * v; sum[k + 2] += b * v
        }
    }
    private fun outdoors() {
        for (i in 0 until width * height) for (c in 0..2) sum[i * 3 + c] = sky[c]
        if (night == 0f) return
        for (o in scene.objects) {
            if (o.gone) continue
            val x = o.screenX.toFloat(); val y = o.screenY.toFloat()
            if (o is Walker) { if (scene.town && o.figure != Walker.ON_FOOT) { val (dx, dy) = AHEAD[o.direction]; pool(x + dx * 14, y + dy * 7 - 2, 20f, .75f * night, .68f * night, .42f * night) }; continue }
            when {
                o.type == STREET_LAMP -> { pool(x, y, 120f, 1.0f * night, .74f * night, .38f * night)
                    for (dx in LANTERNS) halo(o, if (dx == 0) -126 else -112, 22f, .42f * night, .30f * night, .12f * night, dx) }
                o.type == ObjectType.DECORATION && o.player.animation == TOWN_LAMP -> { val top = scene.graphics.top(TOWN_LAMP); pool(x, y, 34f, .85f * night, .66f * night, .38f * night); halo(o, top + 3, 9f, .45f * night, .34f * night, .16f * night, scene.graphics.left(TOWN_LAMP) + 3) }
                o.type in STALLS -> { pool(x, y, 90f, .85f * night, .6f * night, .3f * night); halo(o, -40, 46f, .16f * night, .11f * night, .04f * night) }
                o.type == STAGE -> { val f = time / 900f; pool(x, y, 190f, (.55f + .4f * sin(f)) * night, .25f * night, (.6f + .4f * sin(f + 2)) * night) }
                o.type in BUILDINGS -> pool(x, y, 130f, .42f * night, .33f * night, .20f * night)
            }
        }
    }

    private fun halo(o: SceneObject, up: Int, radius: Float, r: Float, g: Float, b: Float, across: Int = 0) {
        val x = (o.screenX + across - left).toFloat(); val y = (o.screenY + up - top).toFloat()
        if (r + g + b <= .01f || halosCount == MOST || x < -radius || y < -radius || x > across0 + radius || y > down0 + radius) return
        val k = halosCount++ * 8; halos[k] = x; halos[k + 1] = y; halos[k + 2] = radius; halos[k + 3] = (o.screenY - top).toFloat(); halos[k + 4] = r; halos[k + 5] = g; halos[k + 6] = b
    }

    /** Before a frame of this size is drawn, which will begin at this point of the map. [minute] of the day. */
    fun move(real: Int, minute: Float, left: Int, top: Int, width: Int, height: Int) {
        across0 = width; down0 = height
        time += real; this.left = left; this.top = top; halosCount = 0
        for (c in 0..2) sky[c] = Daylight.sky(minute, c); night = Daylight.night(minute); windows = Daylight.windows(minute)
        if (view != null) house(view, real) else outdoors()
        for (i in sum.indices) ground[i] = min(255, (sum[i] * 128 + .5f).toInt()).toByte()
    }

    /** Whether there is light in a room and darkness outside. */
    fun isLit(room: Int) = room in shining
    private var shining: Set<Int> = emptySet()

    // the same as the shader does, for tests, pictures and phones that cannot

    /** Puts the light on a frame. */
    fun shade(frame: Frame, out: IntArray) {
        val p = frame.planes!!; val c = FloatArray(3); val l = FloatArray(3); val dull = night * DULL
        for (y in 0 until frame.height) for (x in 0 until frame.width) {
            val at = x + y * frame.width; val color = frame.pixels[at]; val foot = p.foot[at].toInt() and 255
            if (foot == Planes.PLAIN) { out[at] = color; continue }
            if (foot == Planes.OPEN) sky.copyInto(l) else {
                val mx = x + left + .5f; val my = y + top + foot + .5f
                sample(mx * ux + my * uy + u0, mx * vx + my * vy + v0, l)
            }
            for (k in 0..2) c[k] = (color shr 16 - k * 8 and 255) / 255f
            val gray = c[0] * .3f + c[1] * .59f + c[2] * .11f
            for (k in 0..2) c[k] = (c[k] + (gray - c[k]) * dull) * l[k]
            val g = p.glass[at].toInt() and 255
            if (g != 0) { val on = ((windows * 255 - g) / 24).coerceIn(0f, 1f) * (.75f + .25f * night); for (k in 0..2) c[k] += (min(1f, PANE_LIGHT[k] * (.45f + .75f * gray)) - c[k]) * on }
            if (foot != Planes.OPEN) for (h in 0 until halosCount) {
                if (foot > 0 && y + foot > halos[h * 8 + 3] + BEFORE) continue
                val dx = x + .5f - halos[h * 8]; val dy = y + .5f - halos[h * 8 + 1]; val r = halos[h * 8 + 2]; val d = 1 - (dx * dx + dy * dy) / (r * r)
                if (d > 0) for (k in 0..2) c[k] += halos[h * 8 + 4 + k] * d * d
            }
            var v = 0; for (k in 0..2) v = v shl 8 or (min(1f, c[k]) * 255 + .5f).toInt(); out[at] = 0xFF000000.toInt() or v
        }
    }
    private fun sample(u: Float, v: Float, to: FloatArray) {
        val a = u - .5f; val b = v - .5f; val i = Math.floor(a.toDouble()).toInt(); val j = Math.floor(b.toDouble()).toInt(); val fx = a - i; val fy = b - j
        fun one(i: Int, j: Int, k: Int) = (ground[(i.coerceIn(0, width - 1) + j.coerceIn(0, height - 1) * width) * 3 + k].toInt() and 255) / 128f
        for (k in 0..2) to[k] = (one(i, j, k) * (1 - fx) + one(i + 1, j, k) * fx) * (1 - fy) + (one(i, j + 1, k) * (1 - fx) + one(i + 1, j + 1, k) * fx) * fy
    }

    companion object {
        /** Halos at once. */
        const val MOST = 24
        /** Colours fade in the dark; the light behind glass. The shader has the same numbers. */
        const val DULL = .22f; const val BEFORE = 10
        val PANE_LIGHT = floatArrayOf(1f, .84f, .50f)
        private const val SIZE = HouseShape.SIZE; private const val PARTS = SIZE * 4
        /** Pixels of the map for a point of the light under the sky. */
        private const val FINE = 4
        private const val SOLID = -3; private const val PANE = -4; private const val OUTDOORS = -1; private const val ANY = Int.MIN_VALUE
        private const val DIM = .66f; private const val SPILL = .5f
        private val CEILING = floatArrayOf(1f, .93f, .80f)
        private const val LAMP = 14; private const val SCREEN = 21; private const val COOKER = 7
        private const val STREET_LAMP = 118; private const val TOWN_LAMP = 238; private const val STAGE = 143
        private val LANTERNS = intArrayOf(-22, 0, 22)
        private val STALLS = setOf(124, 137, 152, 159); private val BUILDINGS = setOf(121, 123, 131, 132, 144, 145, 157, 158)
        private val HOUSES_OF_TOWN = setOf(258, 259, 260, 262, 263, 265, 271, 272); private val WALLS_OF_DISTRICTS = setOf(125, 126, 146, 147, 148, 156)
        private val AROUND = listOf(1 to 0, 0 to 1, -1 to 0, 0 to -1)
        /** On the screen, by directions. */
        private val AHEAD = arrayOf(1 to 1, -1 to 1, -1 to -1, 1 to -1)
    }
}
