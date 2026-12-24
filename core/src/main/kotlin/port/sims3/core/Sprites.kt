package port.sims3.core

/** A picture with up to 256 colours. Pixels are shared between recoloured copies. */
class Sheet(val id: String, val width: Int, val height: Int, val pixels: ByteArray, val palette: IntArray) {
    /**
     * People are drawn with marker colours that are replaced by skin, hair and clothes. The replacements go one after
     * another over the whole palette, so a new colour that equals a later marker is replaced again, as in the original.
     */
    fun recolored(from: IntArray, to: IntArray): Sheet {
        val p = palette.copyOf()
        for (k in from.indices) {
            if (from[k] == UNUSED) continue
            for (i in p.indices) if (p[i] and 0xFFFFFF == from[k]) p[i] = p[i] and 0xFF000000.toInt() or to[k]
        }
        return Sheet(id, width, height, pixels, p)
    }
    /** The whole picture in colours, for what is drawn very often. */
    val colors by lazy(LazyThreadSafetyMode.PUBLICATION) { IntArray(width * height) { palette[pixels[it].toInt() and 255] } }
    fun color(x: Int, y: Int) = palette[pixels[x + y * width].toInt() and 255]
    /** Which colours are windows of buildings, for the light; null for most sheets. */
    val glass by lazy(LazyThreadSafetyMode.PUBLICATION) { Planes.glassOf(id, palette) }
    /** The number of the window that a point of glass belongs to, 0 if it only has the colour: panes with a thin bar between them are one. */
    val windows by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val n = IntArray(width * height); val glass = BooleanArray(n.size) { Planes.isPane(this, it) }; val todo = ArrayDeque<Int>()
        for (i in n.indices) if (n[i] == 0 && glass[i]) {
            n[i] = i + 1; todo += i
            while (todo.isNotEmpty()) { val k = todo.removeLast(); val x = k % width; val y = k / width
                for (v in maxOf(0, y - 2)..minOf(height - 1, y + 2)) for (u in maxOf(0, x - 2)..minOf(width - 1, x + 2)) { val o = u + v * width; if (n[o] == 0 && glass[o]) { n[o] = i + 1; todo += o } } }
        }
        n
    }
    private companion object { const val UNUSED = 0xFF00FF }
}

/** A rectangle of a sheet. */
class Sprite(val sheet: Int, val x: Int, val y: Int, val width: Int, val height: Int)

/** Frames made of drawing commands. Each command takes STRIDE numbers: code, then up to four arguments. */
class Animation(val durations: IntArray, private val starts: IntArray, val commands: ShortArray) {
    val frames get() = durations.size
    fun start(frame: Int) = starts[frame]
    fun end(frame: Int) = if (frame + 1 < starts.size) starts[frame + 1] else commands.size

    companion object {
        const val STRIDE = 5
        /** x, y, sprite */
        const val SPRITE = 0; const val SPRITE_MIRRORED = 11
        /** x, y, width, height. AREA is not drawn: it marks touch zones and window parts. */
        const val AREA = 2; const val RECT = 3; const val RECT_FILLED = 4; const val ELLIPSE = 5; const val ELLIPSE_FILLED = 6
        /** x, y; not drawn: where something is attached */
        const val POINT = 7
        /** x, y, x, y */
        const val LINE = 8
        /** index of the common palette */
        const val COLOR = 10
        /** Added to the number of an animation: show it mirrored. */
        const val MIRRORED = 0x4000
    }
}

/** All sprites and animations of the game. */
class Graphics(val sheets: Array<Sheet>, val sprites: Array<Sprite>, val animations: Array<Animation>, val colors: IntArray) {
    /** What everything is painted with that has no sheets of its own. During a game they have the colours of the player, so also the hands and faces on signs do. */
    var common: Array<out Sheet?> = sheets
    /** The number may have the MIRRORED bit. */
    operator fun get(animation: Int) = animations[animation and Animation.MIRRORED.inv()]

    private val shades = java.util.concurrent.ConcurrentHashMap<Int, java.util.Optional<Shade>>()
    /** The soft shadows of a frame, or null when none is painted there. */
    fun shade(animation: Int, frame: Int): Shade? { val n = animation and Animation.MIRRORED.inv(); return shades.getOrPut(n shl 16 or frame) { java.util.Optional.ofNullable(Shade.of(this, animations[n], frame)) }.orElse(null) }

    fun width(animation: Int, frame: Int = 0) = extent(animation, frame, 0)
    fun height(animation: Int, frame: Int = 0) = extent(animation, frame, 1)
    /** Where the frame begins, seen from its own zero point. */
    fun left(animation: Int, frame: Int = 0) = extent(animation, frame, 0, true)
    fun top(animation: Int, frame: Int = 0) = extent(animation, frame, 1, true)
    /** side: 0 across, 1 down. Points count too. */
    private fun extent(animation: Int, frame: Int, side: Int, start: Boolean = false): Int {
        val a = this[animation]; val c = a.commands
        if (a.start(frame) == a.end(frame)) return 0
        var low = Int.MAX_VALUE; var high = Int.MIN_VALUE
        for (i in a.start(frame) until a.end(frame) step Animation.STRIDE) {
            val code = c[i].toInt()
            if (code == Animation.COLOR) continue
            var from = c[i + 1 + side].toInt(); val value = c[i + 3 + side].toInt()
            val size = when (code) {
                Animation.SPRITE, Animation.SPRITE_MIRRORED -> sprites[c[i + 3].toInt()].let { if (side == 0) it.width else it.height }
                Animation.LINE -> { val d = Math.abs(from - value); from = minOf(from, value); d }
                1, Animation.AREA, Animation.RECT, Animation.RECT_FILLED, Animation.ELLIPSE, Animation.ELLIPSE_FILLED -> value
                else -> 0
            }
            low = minOf(low, from); high = maxOf(high, from + size)
        }
        return if (start) low else high - low
    }
    /** The [index]-th AREA of the first frame: x, y, width, height. */
    fun area(animation: Int, index: Int): IntArray {
        val a = this[animation]; var left = index
        for (i in a.start(0) until a.end(0) step Animation.STRIDE)
            if (a.commands[i].toInt() == Animation.AREA && left-- == 0) return IntArray(4) { a.commands[i + 1 + it].toInt() }
        return IntArray(4)
    }

    /** The [index]-th POINT of a frame, mirrored together with the animation. */
    fun point(animation: Int, frame: Int, index: Int): IntArray {
        val a = this[animation]; var left = index
        for (i in a.start(frame) until a.end(frame) step Animation.STRIDE)
            if (a.commands[i].toInt() == Animation.POINT && left-- == 0) return intArrayOf(a.commands[i + 1].let { if (animation and Animation.MIRRORED != 0) -it else it.toInt() }, a.commands[i + 2].toInt())
        return IntArray(2)
    }

    /** How many POINTs a frame has. */
    fun points(animation: Int, frame: Int): Int { val a = this[animation]; return (a.start(frame) until a.end(frame) step Animation.STRIDE).count { a.commands[it].toInt() == Animation.POINT } }

    /** use replaces the sheets, e.g. by recoloured ones; an absent sheet is not drawn. */
    fun draw(out: Frame, animation: Int, frame: Int, x: Int, y: Int, mirrored: Boolean = false, use: Array<out Sheet?> = common) {
        val a = this[animation]
        if (animation and Animation.MIRRORED != 0) return draw(out, animation and Animation.MIRRORED.inv(), frame, x, y, !mirrored, use)
        val shade = if (out.soft) shade(animation, frame) else null
        for (i in a.start(frame) until a.end(frame) step Animation.STRIDE) { shade?.draw(out, i, x, y, mirrored); drawCommand(out, a.commands, i, x, y, if (mirrored) -1 else 1, use, shade?.painted(i)) }
    }
    /** [side] is -1 for a mirrored picture, [without] are points of the sprite that are not drawn. */
    internal fun drawCommand(out: Frame, c: ShortArray, i: Int, x: Int, y: Int, side: Int, use: Array<out Sheet?> = common, without: BooleanArray? = null) {
        val code = c[i].toInt(); val mirrored = side < 0
        val ax = x + side * c[i + 1]; val ay = y + c[i + 2]
        val p = c[i + 3].toInt(); val q = c[i + 4].toInt()
        when (code) {
            Animation.SPRITE, Animation.SPRITE_MIRRORED -> {
                val s = sprites[p]
                val sheet = use[s.sheet] ?: return
                out.draw(sheet, s.x, s.y, s.width, s.height, if (mirrored) ax - s.width else ax, ay, mirrored != (code == Animation.SPRITE_MIRRORED), without)
            }
            Animation.RECT -> out.drawRect(if (mirrored) ax - p else ax, ay, p, q)
            Animation.RECT_FILLED -> out.fillRect(if (mirrored) ax - p else ax, ay, p, q)
            Animation.ELLIPSE -> out.drawEllipse(if (mirrored) ax - p else ax, ay, p, q)
            Animation.ELLIPSE_FILLED -> out.fillEllipse(if (mirrored) ax - p else ax, ay, p, q)
            Animation.LINE -> out.line(ax, ay, x + side * p, y + q)
            Animation.COLOR -> out.color(colors[c[i + 1].toInt()])
        }
    }
}

/**
 * Draws a person. Bodies are painted with heads of their own; every frame of [heads] starts with one of them, then come the ways to
 * wear hair for it, and then the point of the top of the head. Returns this point on the screen.
 */
fun Graphics.drawPerson(out: Frame, animation: Int, frame: Int, x: Int, y: Int, heads: Int, hair: Int, use: Array<out Sheet?>): IntArray? {
    val a = this[animation]; val h = this[heads]; val c = a.commands; val d = h.commands
    val side = if (animation and Animation.MIRRORED != 0) -1 else 1
    var top: IntArray? = null; val shade = if (out.soft) shade(animation, frame) else null
    for (i in a.start(frame) until a.end(frame) step Animation.STRIDE) {
        shade?.draw(out, i, x, y, side < 0)
        val code = c[i].toInt(); val mirrored = (side < 0) != (code == Animation.SPRITE_MIRRORED)
        if (code != Animation.SPRITE && code != Animation.SPRITE_MIRRORED) { drawCommand(out, c, i, x, y, side); continue }
        val s = sprites[c[i + 3].toInt()]
        val px = x + side * c[i + 1] - if (side < 0) s.width else 0; val py = y + c[i + 2]
        val sheet = use[s.sheet]
        if (sheet != null) out.draw(sheet, s.x, s.y, s.width, s.height, px, py, mirrored, shade?.painted(i))
        val at = (0 until h.frames).firstOrNull { d[h.start(it) + 3] == c[i + 3] } ?: continue
        val start = h.start(at); val end = h.end(at); val last = end - Animation.STRIDE
        top = intArrayOf(px + d[last + 1] - d[start + 1], py + d[last + 2] - d[start + 2])
        val k = (start + Animation.STRIDE until end step Animation.STRIDE).filter { d[it].toInt() == Animation.SPRITE }.getOrNull(hair) ?: continue
        val t = sprites[d[k + 3].toInt()]; val hs = use[t.sheet]
        val dx = d[k + 1] - d[start + 1]
        if (sheet != null && hs != null) out.draw(hs, t.x, t.y, t.width, t.height, px + if (mirrored) -dx - (t.width - s.width) else dx, py + d[k + 2] - d[start + 2], mirrored)
    }
    return top
}

/** Plays one animation. */
class AnimationPlayer(private val graphics: Graphics) {
    var animation = -1; private set
    var frame = 0; private set
    var playing = false; private set
    var time = 0; private set
    var looped = false; private set

    /** The same animation goes on from its current frame unless restart is set. */
    fun play(id: Int, loop: Boolean, restart: Boolean = false) {
        if (restart || animation != id) { animation = id; frame = 0; time = 0 }
        else if (frame >= graphics[id].frames) frame = 0
        looped = loop
        playing = true
    }
    fun stop() { playing = false }
    /** Goes to the last frame at once. */
    fun finish() { frame = maxOf(0, graphics[animation].frames - 1); if (!looped) stop() }
    /** At most one frame per call, however long it took. Returns true when the frame changed or the animation ended. */
    fun advance(ms: Int): Boolean {
        if (!playing) return false
        val a = graphics[animation]
        time += ms
        if (time <= a.durations[frame]) return false
        time -= a.durations[frame]
        if (time < 0) time = 0
        if (++frame >= a.frames) {
            if (looped) frame = 0 else { frame = a.frames - 1; playing = false }
        }
        return true
    }
    fun draw(out: Frame, x: Int, y: Int, use: Array<out Sheet?> = graphics.common) { if (animation >= 0) graphics.draw(out, animation, frame, x, y, use = use) }
}
