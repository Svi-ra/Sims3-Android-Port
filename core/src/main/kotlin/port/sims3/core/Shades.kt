package port.sims3.core

import kotlin.math.min
import kotlin.math.sqrt

/**
 * Soft shadows of one frame of an animation in place of the painted ones. The original has no colours that one sees through, so its shadows
 * are dark points in a chequered order, or a plain spot, see [SPOTS]. Here such a shadow is found; it is darkest deep under the thing and
 * fades out at its edges. A shadow may be cut into several sprites, so the whole frame is looked at.
 */
class Shade private constructor(private val painted: Map<Int, BooleanArray>, private val layers: List<Layer>) {
    /** [dark] is 0..255 for every point; it is drawn before the command [before]: over the ground, under what throws it. */
    private class Layer(val before: Int, val x: Int, val y: Int, val width: Int, val height: Int, val dark: ByteArray)

    /** The points of the sprite of this command that belong to a painted shadow and are left out. */
    fun painted(command: Int) = painted[command]
    fun draw(out: Frame, command: Int, x: Int, y: Int, mirrored: Boolean) {
        for (l in layers) if (l.before == command) out.darken(l.dark, l.width, l.height, if (mirrored) x - l.x - l.width else x + l.x, y + l.y, mirrored)
    }

    companion object {
        /** How far it goes beyond the painted one. */
        private const val MARGIN = 3
        /** How dark it is deep inside, and how far from the edge that is, in points across. */
        private const val DARKEST = 120f; private const val DEEP = 9f
        private const val FEWEST = 4
        /** Sprites with a shadow of one colour. The same colours are used for other things elsewhere, so they are named one by one. */
        private val SPOTS = HashMap<Int, IntArray>().apply {
            val furniture = intArrayOf(0x5e5a55); val trees = intArrayOf(0x608730, 0x4f6d2b)
            for (n in listOf(888, 890, 911, 912, 913, 914, 982)) put(n, furniture)
            for (n in listOf(724, 727, 731)) put(n, trees)
            for (n in listOf(757, 758)) put(n, intArrayOf(0x577731))
            put(125, intArrayOf(0x585858))
            // benches and the street lamp: chequered, but in places too thin to be found
            for (n in 142..145) put(n, intArrayOf(0x7c6634, 0x7c5e54)); put(146, intArrayOf(0x7c5634))
        }
        /** Smoke, steam and what hides naked people are chequered too; of these sheets only the shadow under a person counts. */
        private val EFFECTS = setOf("effects_ui", "sims_effects_ui"); private const val UNDER_PERSON = 34
        private val CORNERS = listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1)
        private val SIDES = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
        private fun isDark(c: Int) = c ushr 24 != 0 && (c shr 16 and 255) * 3 + (c shr 8 and 255) * 6 + (c and 255) < 1400

        /** The points of a sprite that are a painted shadow, or null. */
        private fun find(g: Graphics, number: Int): BooleanArray? {
            val p = g.sprites[number]; val s = g.sheets[p.sheet]; val w = p.width; val h = p.height; if (s.id in EFFECTS && number != UNDER_PERSON) return null
            fun color(x: Int, y: Int) = if (x in 0 until w && y in 0 until h) s.color(p.x + x, p.y + y) else 0
            fun alone(x: Int, y: Int) = SIDES.all { (i, j) -> color(x + i, y + j) ushr 24 == 0 }
            val found = BooleanArray(w * h); val todo = ArrayDeque<Int>(); val used = HashSet<Int>()
            for (y in 0 until h) for (x in 0 until w) if (isDark(color(x, y)) && alone(x, y) && CORNERS.count { (i, j) -> isDark(color(x + i, y + j)) } >= 3) { found[x + y * w] = true; todo += x + y * w; used += color(x, y) }
            if (todo.size < FEWEST) { found.fill(false); todo.clear() }
            // on to the edges and to the feet of the thing
            while (todo.isNotEmpty()) {
                val k = todo.removeLast()
                for ((i, j) in CORNERS) { val x = k % w + i; val y = k / w + j; val c = color(x, y)
                    if (!isDark(c) || found[x + y * w]) continue
                    if (alone(x, y) || c in used && SIDES.none { (a, b) -> color(x + a, y + b) in used }) { found[x + y * w] = true; todo += x + y * w } }
            }
            SPOTS[number]?.let { spots -> for (k in found.indices) { val c = color(k % w, k / w); if (c ushr 24 != 0 && c and 0xFFFFFF in spots) found[k] = true } }
            return if (found.any { it }) found else null
        }

        /** Null when nothing in the frame has a painted shadow. */
        fun of(g: Graphics, a: Animation, frame: Int): Shade? {
            val c = a.commands
            val sprites = (a.start(frame) until a.end(frame) step Animation.STRIDE).filter { c[it].toInt() == Animation.SPRITE || c[it].toInt() == Animation.SPRITE_MIRRORED }
            val painted = HashMap<Int, BooleanArray>(); for (i in sprites) find(g, c[i + 3].toInt())?.let { painted[i] = it }
            if (painted.isEmpty()) return null
            val m = MARGIN; val x0 = sprites.minOf { c[it + 1].toInt() } - m; val y0 = sprites.minOf { c[it + 2].toInt() } - m
            val w = sprites.maxOf { c[it + 1] + g.sprites[c[it + 3].toInt()].width } + m - x0; val h = sprites.maxOf { c[it + 2] + g.sprites[c[it + 3].toInt()].height } + m - y0
            // the command that a point of a shadow, and the last one that a point of a thing comes from
            val shadow = IntArray(w * h) { -1 }; val thing = IntArray(w * h) { -1 }
            for (i in sprites) {
                val p = g.sprites[c[i + 3].toInt()]; val s = g.sheets[p.sheet]; val mask = painted[i]; val turned = c[i].toInt() == Animation.SPRITE_MIRRORED
                fun at(x: Int, y: Int) = x in 0 until p.width && y in 0 until p.height && mask!![x + y * p.width]
                for (y in 0 until p.height) for (x in 0 until p.width) {
                    val o = c[i + 1] - x0 + (if (turned) p.width - 1 - x else x) + (c[i + 2] - y0 + y) * w; val full = s.color(p.x + x, p.y + y) ushr 24 != 0
                    if (mask != null && (at(x, y) || !full && SIDES.count { (u, v) -> at(x + u, y + v) } >= 2)) { if (shadow[o] < 0) shadow[o] = i } else if (full) thing[o] = i
                }
            }
            val part = IntArray(w * h) { -1 }; val layers = ArrayList<Layer>()
            for (k in shadow.indices) if (shadow[k] >= 0 && part[k] < 0) {
                val points = ArrayList<Int>(); points += k; part[k] = k; var next = 0
                while (next < points.size) { val e = points[next++]
                    for (v in maxOf(0, e / w - 2)..min(h - 1, e / w + 2)) for (u in maxOf(0, e % w - 2)..min(w - 1, e % w + 2)) { val o = u + v * w; if (shadow[o] >= 0 && part[o] < 0) { part[o] = k; points += o } } }
                layers += layer(points, points.minOf { shadow[it] }, part, k, thing, w, h, x0, y0)
            }
            return Shade(painted, layers)
        }

        private fun layer(points: List<Int>, first: Int, part: IntArray, own: Int, thing: IntArray, w: Int, h: Int, x0: Int, y0: Int): Layer {
            val m = MARGIN; val left = points.minOf { it % w } - m; val top = points.minOf { it / w } - m
            val wide = points.maxOf { it % w } + m + 1 - left; val high = points.maxOf { it / w } + m + 1 - top
            val dark = ByteArray(wide * high); val reach = DEEP.toInt() + m
            for (y in 0 until high) for (x in 0 until wide) {
                // the ground is seen from aside: a step down is as long as two across. Under the thing the shadow goes on
                var out = Float.MAX_VALUE; var shape = Float.MAX_VALUE
                for (j in -reach / 2..reach / 2) for (i in -reach..reach) {
                    val u = left + x + i; val v = top + y + j; val d = i * i + 4f * j * j; val o = if (u in 0 until w && v in 0 until h) u + v * w else -1
                    if (o >= 0 && part[o] == own) { if (d < shape) shape = d } else if (o < 0 || thing[o] < first) { if (d < out) out = d }
                }
                val from = if (shape == 0f) sqrt(out) else 1 - sqrt(shape); if (from <= -m) continue
                val t = min(1f, (from + m) / (DEEP + m)); dark[x + y * wide] = (DARKEST * t * t * (3 - 2 * t)).toInt().toByte()
            }
            return Layer(first, x0 + left, y0 + top, wide, high, dark)
        }
    }
}
