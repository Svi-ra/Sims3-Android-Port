package port.sims3.core

/**
 * A game inside the game, over the whole screen: the time that is left above, the field below. Speeds, places and chance are those of the original.
 * Unlike the original it always draws the whole field; there only what moves was drawn.
 */
abstract class Minigame(desk: Desk, protected val level: Int, protected val random: Random, private val news: News, protected val fullTime: Int) : Screen(desk) {
    enum class Result { WON, LOST, LEFT }
    /** Set when the screen is closed. */
    var result: Result? = null; private set
    protected val g = desk.ui.graphics
    protected val top = g.height(PANEL); protected val tall = BOTTOM - top
    protected var full = fullTime
    var left = fullTime; protected set
    /** The field stands still, the player sees how it ended. */
    var over = false; private set
    private var rest = -1

    init { desk.keys(PAUSE, LEAVE) }

    protected abstract fun play(k: Keys)
    protected abstract fun go(ms: Int)
    protected abstract fun field(out: Frame)
    /** A touch of the field is the middle key. */
    protected open val touchable get() = left > 0 && !over

    /** After a window or a menu that lay over the game. */
    fun goOn() { desk.keys(PAUSE, if (over) 0 else LEAVE); desk.finger = false; desk.tapped = false }
    override fun input(k: Keys, ms: Int) { if (desk.left(k)) end(Result.LEFT) else play(k) }
    /** What goes on in the place meanwhile. */
    var behind: (Int) -> Unit = {}
    override fun advance(ms: Int) { behind(ms); go(ms) }

    private fun end(r: Result) { result = r; closed = true }
    protected fun win(ms: Int) {
        if (rest < 0) rest = 3000
        rest -= ms
        if (!over) { news.sound(11); over = true; desk.keys(PAUSE, 0) }
        if (rest <= 0) end(Result.WON) else rest = maxOf(rest, 0)
    }
    protected fun lose(ms: Int) {
        if (rest < 0) rest = 500
        rest -= ms
        if (rest <= 0) { over = true; end(Result.LOST) }
    }

    override fun draw(out: Frame, scene: () -> Unit) {
        out.noClip()
        g.draw(out, PANEL, 0, 0, top)
        g.draw(out, 686, 0, 0, BOTTOM)
        val icon = g.width(ICON); val high = g.height(298); val y = (top shr 1) - high
        val x = icon shl 1; val wide = WIDTH - (icon shl 2)
        out.columns(x, wide) { g.draw(out, 297, 0, x, y) }
        out.columns(x, wide * left / full) { g.draw(out, 298, 0, x, y) }
        g.draw(out, ICON, 0, icon, top - high shr 1)
        field(out)
        if (touchable) ui.zones[Zones.FIELD, 0, top, WIDTH] = tall
        out.noClip()
        desk.bar(out)
    }

    protected fun fill(out: Frame, color: Int, x: Int, y: Int, w: Int, h: Int) { out.color(color); out.fillRect(x, y, w, h) }
    protected fun frame(out: Frame, color: Int, x: Int, y: Int, w: Int, h: Int) { out.color(color); out.drawRect(x, y, w, h) }

    companion object {
        const val WIDTH = 240; const val BOTTOM = 295
        /** Numbers of keys under the screen. */
        private const val PAUSE = 1; private const val LEAVE = 64
        private const val PANEL = 685; private const val ICON = 296
        /** The titles and the texts that explain them. */
        val LESSONS = arrayOf(898 to 899, 914 to 915, 928 to 929, 935 to 936)
        const val PAINTING = 0; const val FASHION = 1; const val MUSIC = 2; const val SPORT = 3

        fun of(number: Int, desk: Desk, level: Int, random: Random, news: News): Minigame = when (number) {
            PAINTING -> Painting(desk, level, random, news)
            FASHION -> Dressing(desk, level, random, news)
            MUSIC -> Strings(desk, level, random, news)
            else -> Hoops(desk, level, random, news)
        }
    }
}

/** Cells of a canvas are painted in the order and with the colours that were shown. */
class Painting(desk: Desk, level: Int, random: Random, news: News) : Minigame(desk, level, random, news, TIMES[level]) {
    var state = SHOW; private set
    private val many = MANY[level]
    /** Colours of the cells to be remembered, and the cells in their order. */
    val pattern = IntArray(9) { -1 }; val order = IntArray(many)
    private val painted = IntArray(9) { -1 }; private val done = IntArray(many) { -1 }
    /** Cells painted so far. */
    var count = 0; private set
    private var finished = false
    /** The colour or the cell under the brush, by the state. */
    var choice = 0; private set
    var color = 0; private set
    private var stroke = AnimationPlayer(g)
    private val painting get() = stroke.playing

    private val cellX = IntArray(9) { g.point(CANVAS, 0, it)[0] }; private val cellY = IntArray(9) { g.point(CANVAS, 0, it)[1] }
    private val palette = g.point(CANVAS, 0, 9); private val above = g.point(CANVAS, 0, 10); private val below = g.point(CANVAS, 0, 11)
    private val colorX = IntArray(6) { g.point(PALETTE, 0, it)[0] }; private val colorY = IntArray(6) { g.point(PALETTE, 0, it)[1] }
    private val up = g.point(PALETTE, 0, 6); private val down = g.point(PALETTE, 0, 7)

    private var shown = 0; private var showing = 0
    private var blink = 0; private var lit = true
    private var wrong = 0; private var shakeX = 0; private var shakeY = 0
    private var x = 0; private var y = 0
    private var fromX = 0; private var fromY = 0; private var toX = 0; private var toY = 0; private var moving = 0
    /** Goes back to the colours without hurry. */
    private var slow = false
    private var textAbove: CharSequence? = null; private var textBelow: CharSequence? = null
    private var linesAbove = IntArray(0); private var linesBelow = IntArray(0)

    init {
        var n = 0
        do {
            val c = random.byte() % 9
            if (!ALLOWED[level][c] || pattern[c] != -1) continue
            pattern[c] = random.byte() % 6; order[n] = c
            // the same colour never lies side by side
            val same = c % 3 != 0 && pattern[c] == pattern[c - 1] || c / 3 > 0 && pattern[c] == pattern[c - 3] || c % 3 != 2 && pattern[c] == pattern[c + 1] || c / 3 < 2 && pattern[c] == pattern[c + 3]
            if (n == 0 || !same) n++ else pattern[c] = -1
        } while (n < many)
        become(SHOW)
    }

    private fun become(to: Int) {
        when (to) {
            SHOW -> { showing = 1250; shown = 0; say(1078, 1079) }
            REMEMBER -> { lit = true; blink = 500; say(1078, 645) }
            COLOR -> { choice = color; say(1080, -1) }
            CELL -> { color = choice; choice = 4; say(1080, -1) }
            WRONG -> { wrong = 500; say(1080, -1) }
        }
        state = to
        aim()
    }
    private fun say(above: Int, below: Int) {
        val font = ui.use(Ui.BOLD)
        textAbove = desk.texts[above].also { linesAbove = font.wrap(it, 228) }
        textBelow = if (below == -1) null else desk.texts[below].also { linesBelow = font.wrap(it, 228) }
    }
    private fun aim() {
        fromX = x; fromY = y
        if (state == COLOR) { toX = 120 + palette[0] + colorX[choice] shl 16; toY = 160 + palette[1] + colorY[choice] shl 16 }
        else if (state == CELL) { toX = 120 + cellX[choice] shl 16; toY = 160 + cellY[choice] shl 16 }
        moving = 0
    }

    override val touchable get() = false
    private fun touched(x: Int, y: Int, w: Int, h: Int) = desk.finger && desk.downX > x && desk.downX < x + w && desk.downY > y && desk.downY < y + h
    private fun touchedColors(p: IntArray, up: Int) = touched(120 + palette[0] + p[0], 160 + palette[1] + p[1] - up, 40, 40)
    override fun play(k: Keys) {
        if (finished) return // the original goes on, and one cell too many ends it
        var moved = false
        val before = state
        when (state) {
            REMEMBER -> if (touched(0, top, WIDTH, tall) || k.pressed(Keys.OK)) become(COLOR)
            COLOR ->
                if (k.pressed(Keys.OK)) { become(CELL); moved = true }
                else if (touchedColors(up, 20) || k.pressed(Keys.UP)) { choice = maxOf(0, choice - 1); moved = true }
                else if (touchedColors(down, 40) || k.pressed(Keys.DOWN)) { choice = minOf(5, choice + 1); moved = true }
        }
        if (state == CELL && touched(120 + palette[0], 160 + palette[1], g.width(PALETTE), g.height(PALETTE))) { become(COLOR); slow = true }
        if (!painting) for (i in 0 until 9) {
            if (!touched(100 + cellX[i], 140 + cellY[i], 40, 40)) continue
            if (state == COLOR) { become(CELL); choice = i; moved = true; break }
            if (state != CELL) continue
            if (choice == i) paint() else { choice = i; moved = true }
        }
        // keys for the cells: the original has touches only
        if (before == CELL && state == CELL && !painting && !moved) {
            val column = choice % 3; val row = choice / 3
            val to = when {
                k.pressed(Keys.LEFT) && column > 0 -> choice - 1; k.pressed(Keys.RIGHT) && column < 2 -> choice + 1
                k.pressed(Keys.UP) && row > 0 -> choice - 3; k.pressed(Keys.DOWN) && row < 2 -> choice + 3
                else -> choice
            }
            if (to != choice) { choice = to; moved = true } else if (k.pressed(Keys.OK)) paint()
            else if (k.pressed(Keys.STAR)) { become(COLOR); slow = true }
        }
        if (moved) { aim(); desk.finger = false }
    }
    private fun paint() { if (painted[choice] == -1) stroke.play(STROKE, false, true) }

    override fun go(ms: Int) {
        moving += ms
        if (left <= 0) { lose(ms); if (closed) return }
        when (state) {
            SHOW -> { showing -= ms; if (showing <= 0) { if (shown <= many) { shown++; showing = 2500 } else become(REMEMBER) }; return }
            REMEMBER -> { left -= ms; blink -= ms; if (blink <= 0) { blink = 500; lit = !lit }; return }
        }
        if (finished) return win(ms)
        if (left <= 0) return
        val time = (if (state == CELL) 500 else 250) * if (slow) 3 else 1
        val t = if (moving <= time) Fixed.div(moving, time) else { slow = false; Fixed.ONE }
        fun way(from: Int, to: Int) = if (to < from) Motion.at(to, from, Fixed.ONE - t, Motion.SMOOTH) else Motion.at(from, to, t, Motion.SMOOTH)
        x = way(fromX, toX); y = way(fromY, toY)
        if (painting) {
            stroke.advance(ms)
            if (stroke.playing) { if (stroke.frame == 2) { done[count] = choice; painted[choice] = color } }
            else {
                val right = done.indices.all { done[it] == -1 || done[it] == order[it] && painted[done[it]] == pattern[order[it]] }
                finished = right && -1 !in done
                if (right) { count++; become(COLOR) } else become(WRONG)
            }
        } else if (state != WRONG) left -= ms
        if (state == WRONG) {
            shakeX = random.byte() % 10 - 5; shakeY = random.byte() % 10 - 5
            wrong -= ms
            if (wrong <= 0) { painted.fill(-1); done.fill(-1); count = 0; become(COLOR) }
        }
    }

    override fun field(out: Frame) {
        val high = (tall shl 16) / SKY.size; var from = 0
        for ((i, c) in SKY.withIndex()) { val to = (i + 1) * high + 32768 shr 16; fill(out, c, 0, top + from, WIDTH, to - from); from = to }
        val x0 = 120 + if (state == WRONG) shakeX else 0; val y0 = 160 + if (state == WRONG) shakeY else 0
        g.draw(out, CANVAS, 0, x0, y0)
        val inner = g.area(CANVAS, 0)
        fun cell(i: Int, color: Int) = g.draw(out, 302, color, x0 + cellX[i], y0 + cellY[i])
        out.inside(x0 + inner[0], y0 + inner[1], inner[2], inner[3]) {
            when (state) {
                SHOW -> for (i in 0 until minOf(shown, many)) cell(order[i], pattern[order[i]])
                REMEMBER -> for (c in order) cell(c, pattern[c])
                COLOR, CELL -> for (c in done) if (c != -1) cell(c, painted[c])
            }
        }
        if (state == COLOR || state == CELL) {
            val px = x0 + palette[0]; val py = y0 + palette[1]
            g.draw(out, PALETTE, 0, px, py); g.draw(out, PALETTE, 1, px + up[0], py + up[1]); g.draw(out, PALETTE, 2, px + down[0], py + down[1])
            if (!finished) { if (painting) stroke.draw(out, x shr 16, y shr 16) else g.draw(out, BRUSH, if (state == COLOR) choice else color, x shr 16, y shr 16) }
        }
        val font = ui.use(Ui.BOLD)
        if (state != WRONG) font.drawBlock(out, textAbove!!, linesAbove, x0 + above[0], y0 + above[1], Align.CENTER or Align.BOTTOM)
        if (state == SHOW || state == REMEMBER && lit) font.drawBlock(out, textBelow!!, linesBelow, x0 + below[0], y0 + below[1], Align.CENTER)
    }

    companion object {
        const val SHOW = 0; const val REMEMBER = 1; const val COLOR = 2; const val CELL = 3; const val WRONG = 4
        private const val CANVAS = 301; private const val PALETTE = 303; private const val BRUSH = 299; private const val STROKE = 300
        private val TIMES = intArrayOf(45000, 45000, 40000, 35000, 35000, 30000)
        private val MANY = intArrayOf(2, 3, 3, 3, 4, 5)
        private val ALLOWED = Array(6) { level -> BooleanArray(9) { level >= 4 || it in 3..5 || level >= 2 && it < 3 } }
        private val SKY = intArrayOf(4871748, 4674370, 4542784, 4476990, 0x434E3E, 4345405, 4279356, 4147770, 4016184, 3950134, 3818550)
    }
}

/** The doll on the right is dressed like the one on the left with clothes from a conveyor. */
class Dressing(desk: Desk, level: Int, random: Random, news: News) : Minigame(desk, level, random, news, TIMES[level]) {
    /** By the place on the body: hat, ... 0 is nothing, else 1..3. */
    val worn = IntArray(4); val wanted = IntArray(4)
    /** Kinds in the upper half, places on the body in the lower one. */
    val belt: IntArray
    /** What is in the frame. */
    var current = 0; private set
    private val beltHeight = g.height(316) + 2 * EDGE; private val beltY = BOTTOM - beltHeight
    private val length: Int; private val step = (beltHeight shl 16) / WIDTH
    private var shift = 0
    private val dollWidth = g.width(304); private val dollY = beltY - g.height(304) - (g.height(304) shl 2) / 10
    private val rightX = 120 + (dollWidth shr 2); private val leftX = 120 - (dollWidth shr 2) - dollWidth

    init {
        fun any() = random.int() % 3 + 1
        val many = Array(4) { MANY[it][level] }; val parts = PARTS[level]
        belt = IntArray(many.sum())
        length = (beltHeight * belt.size shl 16) / WIDTH
        for (i in 0..3) if (parts and (1 shl i) != 0) wanted[i] = any()
        for (i in 0..3) if (parts and (1 shl i) != 0) { worn[i] = wanted[i]; if (many[i] != 0) while (worn[i] == wanted[i]) worn[i] = any() }
        for (i in 0..3) {
            val used = ArrayList<Int>()
            for (n in 0 until many[i]) {
                var kind = wanted[i]
                if (n > 0) do kind = any() while (kind in used)
                used += kind
                var at: Int
                do at = random.int() % belt.size while (belt[at] != 0)
                belt[at] = kind shl 16 or i
            }
        }
    }

    override fun play(k: Keys) {
        if (left > 0 && !over && k.pressed(Keys.OK)) {
            val taken = belt[current]; val i = taken and 0xFFFF; val before = worn[i]
            belt[current] = before shl 16 or i
            worn[i] = taken shr 16
        }
    }
    override fun go(ms: Int) {
        val ready = worn.contentEquals(wanted)
        if (!ready && !over) left -= ms
        if (left > 0 && !ready) {
            shift -= ms * SPEED / 1000
            if (shift < -length) shift += length
            current = (-shift + (step shr 1)) / step % belt.size
        }
        if (ready) win(ms) else if (left <= 0) lose(ms)
    }
    private fun picture(i: Int, kind: Int, worn: Boolean) = FIRST[i] + 2 * (kind - 1) + if (worn) 1 else 0

    override fun field(out: Frame) {
        fill(out, WALL, 0, BOTTOM - 3, WIDTH, 3)
        out.clip(0, top, WIDTH, tall)
        g.draw(out, 789, 0, 240, 267)
        g.draw(out, 305, 0, rightX, dollY); g.draw(out, 325, 0, rightX, dollY)
        for (i in 0..3) if (worn[i] != 0) g.draw(out, picture(i, worn[i], true), 0, rightX, dollY)
        g.draw(out, 304, 0, leftX, dollY); g.draw(out, 318, 0, leftX, dollY)
        for (i in 0..3) if (wanted[i] != 0) g.draw(out, picture(i, wanted[i], false), 0, leftX, dollY)
        fill(out, 3819850, 0, beltY - 1, WIDTH, 1)
        fill(out, WALL, 0, beltY, WIDTH, beltHeight)
        var from = 32768 + shift
        while (from > 0) from -= length
        var x = WIDTH * from shr 16; var n = 0
        do {
            val thing = belt[n++ % belt.size]; val kind = thing shr 16
            if (x + beltHeight >= 0) {
                val p = picture(thing and 0xFFFF, kind, false)
                g.draw(out, p, 1, x - (g.width(p) shr 1), beltY + (beltHeight - g.height(p) shr 1))
            }
            x += beltHeight
        } while (x < WIDTH + beltHeight)
        val fx = (WIDTH - beltHeight shr 1) - EDGE; val w = beltHeight + 2 * EDGE; val h = beltHeight - 1
        for ((i, c) in FRAME.withIndex()) frame(out, c, fx + i, beltY + i, w - 2 * i, h - 2 * i)
    }

    private companion object {
        val TIMES = intArrayOf(17000, 16000, 17000, 18000, 19000, 20000)
        /** How many things of every place of the body are on the conveyor, by level. */
        val MANY = arrayOf(intArrayOf(0, 0, 2, 3, 2, 3), intArrayOf(3, 2, 3, 2, 2, 3), intArrayOf(2, 2, 2, 3, 2, 3), intArrayOf(0, 2, 0, 0, 3, 3))
        /** Bits of the places that are dressed at all. */
        val PARTS = intArrayOf(6, 14, 7, 7, 15, 15)
        /** The first picture of every place: three kinds, each hanging and worn. */
        val FIRST = intArrayOf(319, 312, 326, 306)
        const val SPEED = 22000; const val EDGE = 3
        const val WALL = 9478813
        val FRAME = intArrayOf(10399658, 12308168, 11321787)
    }
}

/** Notes run down three strings and are caught in the frame below; three missed ones are the end. */
class Strings(desk: Desk, level: Int, random: Random, news: News) : Minigame(desk, level, random, news, TIMES[level]) {
    private val half = g.width(335); private val row = g.height(335)
    private val noteWidth = g.width(332); private val noteHeight = g.height(332)
    private val stringHalf = g.width(341) shr 1; private val stringHeight = g.height(341)
    private val board = half shl 1 shl 16
    private val stringX = (half * 55 / 100).let { intArrayOf(120 - it, 120, 120 + it) }
    private val string = IntArray(3) { Fixed.div(stringX[it] shl 16, board) }
    private val size = Fixed.div(noteHeight shl 16, tall shl 16)
    private val above = -Fixed.ONE - size
    private val seconds = TIMES[level] / 1000 shl 16
    private val many = Fixed.mul(seconds, Fixed.mul(98304, DENSITY[level])) shr 16
    /** String and height of every note: from -65536 above the field to 0 at its end. */
    val lane = IntArray(many); val height = IntArray(many); val caught = BooleanArray(many)
    /** Notes on the field. */
    var first = 0; private set
    var last: Int; private set
    private var next = 0
    var missed = 0; private set
    /** After a caught note the next touch must wait. */
    private var wait = 0
    private var pressed = -1
    // the frame where notes are caught
    private val firstRow: Int; private val rows: Int
    private val frameY: Int; private val frameTall: Int
    val frameSize: Int; val frameAt: Int

    private val sparkX = IntArray(3); private val sparkY = IntArray(3); private val speedX = IntArray(3); private val speedY = IntArray(3); private val age = IntArray(3) { SPARK }

    init {
        val gap = Fixed.div(Fixed.mul(seconds, SPEED), many shl 16)
        last = Fixed.div(Fixed.ONE + size, gap) shr 16
        var before = -1; var earlier = -1
        for (i in 0 until many) {
            var n: Int
            do n = random.int() % 3 while (n == before && n == earlier)
            lane[i] = n; height[i] = above - i * gap
            earlier = before; before = n
        }
        val more = Fixed.mul(Fixed.div(-above, SPEED), 65536000) shr 16
        left += more; full += more
        var y = BOTTOM - row / 5
        while (y > top) y -= row
        firstRow = y
        var n = 0
        do { val at = firstRow + row * n++ } while (at + row < BOTTOM)
        rows = n
        val room = row - 12; val part = room * 50 / 100
        frameSize = Fixed.div(part shl 16, tall shl 16)
        frameY = firstRow + 12 + (rows - 2) * row + (room - part shr 1)
        frameAt = -Fixed.mul(Fixed.div(Fixed.ONE, tall shl 16), tall - (frameY - top) - (part shr 1) shl 16)
        frameTall = tall * frameSize / 65536
    }

    private fun at(n: Int) = Fixed.mul(board, string[n]) shr 16
    override fun play(k: Keys) {
        pressed = -1
        val tapped = desk.tapped; desk.tapped = false
        if (wait > 0 || missed >= 3 || left <= 0) return
        if (k.pressed(Keys.OK) && tapped) {
            if (desk.downY > BOTTOM - 100 && desk.downY < BOTTOM) pressed = (0..2).firstOrNull { desk.downX > at(it) - noteWidth && desk.downX < at(it) + noteWidth } ?: -1
        } else if (k.pressed(Keys.LEFT)) pressed = 0 else if (k.pressed(Keys.OK or Keys.UP or Keys.DOWN)) pressed = 1 else if (k.pressed(Keys.RIGHT)) pressed = 2
    }

    override fun go(ms: Int) {
        wait = if (wait > 0) wait - ms else 0
        if (!over) left -= ms
        if (first < many) run(ms)
        for (i in 0..2) if (age[i] < SPARK) {
            age[i] += ms
            if (age[i] > 0) { sparkX[i] += ms * speedX[i] shr 10; sparkY[i] += ms * speedY[i] shr 10; speedY[i] += ms * 0xFFFFFF shr 10 }
        }
        if (missed >= 3) lose(ms) else if (left <= 0) win(ms)
    }
    private fun run(ms: Int) {
        val end = minOf(last, many - 1); val by = ms * SPEED / 1000
        if (first > 0) height[0] += by
        val behind = height[0] - above
        var gone = false
        for (i in first..end) {
            height[i] += by
            val y = height[i]
            if (y - (size shr 1) - 100 > 0) gone = true
            val inside = y > frameAt - (frameSize shr 1); val past = y > frameAt + (frameSize shr 1)
            if (inside && !past && pressed == lane[i]) { wait = 475; caught[i] = true; spark(at(lane[i]), placeY(i)) }
            if (past && next == i) { if (missed < 3 && left > 0 && !caught[i]) missed++; next++ }
        }
        if (gone) { first++; last++; if (end < many - 1) height[end + 1] += behind }
    }
    private fun placeY(i: Int) = tall - (Fixed.mul(tall shl 16, -height[i]) shr 16) + top
    private fun spark(x: Int, y: Int) {
        var more = 3
        for (i in 0..2) if (age[i] >= SPARK) {
            sparkX[i] = x - (g.width(340, 2) shr 1) shl 16; sparkY[i] = y - (g.height(340, 2) shr 1) shl 16
            fun speed() = 1 + random.int() % 49
            fun angle() = 90076 + (random.int() shl 2) % 25736
            speedX[i] = speed() * Fixed.cos(angle()); speedY[i] = -speed() * Fixed.sin(angle())
            age[i] = -more * 50; more--
        }
    }

    override fun field(out: Frame) {
        fill(out, 0, 0, top, 120 - half, tall); fill(out, 0, 120 + half, top, 120 - half, tall); fill(out, 0, 0, BOTTOM - 3, WIDTH, 3)
        out.clip(0, top, WIDTH, tall)
        for (n in 0 until rows) { val y = firstRow + row * n; g.draw(out, 335, 0, 120 - half, y); g.draw(out, 336, 0, 120, y) }
        val markX = g.width(337) shr 1; val markY = g.height(337) shr 1; val lowest = rows - 3; var middle = true
        for (n in lowest downTo 0) {
            val y = firstRow + row * (n + 1) - (row - 12 shr 1) - markY
            if (n == lowest) { g.draw(out, 337, 0, at(0) - markX, y); g.draw(out, 337, 0, at(2) - markX, y) } else if (middle) g.draw(out, 337, 0, at(1) - markX, y)
            middle = !middle
        }
        var y = top
        do { for (i in 0..2) g.draw(out, 341 + i, 0, at(i) - stringHalf, y); y += stringHeight } while (y - top < tall)
        for (i in first..minOf(last, many - 1)) if (!caught[i])
            g.draw(out, 332 + lane[i], 0, at(lane[i]) - (noteWidth shr 1), (Fixed.mul(tall shl 16, height[i]) shr 16) + tall + top - (noteHeight shr 1))
        val x = 120 - half - 2; val w = (half + 3 shl 1) - 3
        if (pressed != -1) {
            val wide = if (noteWidth % 2 == 1 && g.width(341) % 2 == 1) noteWidth - 1 else noteWidth
            fill(out, LIGHT[pressed], stringX[pressed] - (wide shr 1), frameY + 3, wide, frameTall - 4)
        }
        frame(out, 1630943, x, frameY, w, frameTall); frame(out, 1630943, x + 2, frameY + 2, w - 4, frameTall - 4); frame(out, 1768185, x + 1, frameY + 1, w - 2, frameTall - 2)
        // a lamp for every missed note
        val lamp = g.height(338); val lx = WIDTH - g.width(338) - 3; var ly = top + lamp * 10 / 100
        for (n in 1..3) { g.draw(out, 338, 0, lx, ly); if (missed >= n) g.draw(out, 339, 0, lx, ly + lamp - g.height(339) - 1); ly += lamp * 85 / 100 }
        if (!over) for (i in 0..2) if (age[i] in 1 until SPARK) { val a = g[340]; g.draw(out, 340, age[i] / a.durations[0] % a.frames, sparkX[i] shr 16, sparkY[i] shr 16) }
    }

    private companion object {
        val TIMES = intArrayOf(20000, 20000, 25000, 25000, 30000, 30000)
        val DENSITY = intArrayOf(32768, 39322, 44564, 49152, 52429, 55706)
        val LIGHT = intArrayOf(1504016, 15929585, 16713229)
        const val SPEED = 16384; const val SPARK = 450
    }
}

/** A ball is thrown past moving hoops; the arrow shows where to. */
class Hoops(desk: Desk, level: Int, random: Random, news: News) : Minigame(desk, level, random, news, TIMES[level]) {
    val goals = GOALS[level]
    var hits = 0; private set
    private val ballWidth = g.width(344); private val ballHeight = g.height(344)
    private val markWidth = 2 * g.width(352); private val markHeight = g.height(352); private val goalWidth = 2 * g.width(354); private val goalHeight = g.height(354)
    private val fieldWidth: Int; private val fieldTall: Int; private val fieldX: Int; private val fieldY: Int

    // everything on the field is counted from 0 to 65536
    private val radiusX: Int; private val radiusY: Int; private val mark: Int; private val goal: Int
    private var x = 32768; private var y: Int
    private var wayX = 0; private var wayY = 0; private var speed = 0
    /** The ball waits for the player; it is over with this ball; it is not seen. */
    var aiming = true; private set
    private var ended = false; private var gone = false
    private var again = 0
    /** The arrow: 0..6 from the right to the left, 3 is straight on. */
    var arrow = 0; private set
    private var swing = 0; private var forth = true
    private var thrown = false

    private val used = (0..4).filter { WHICH[level] and (1 shl it) != 0 }
    private val hoopX = IntArray(5) { if (it in used) FROM[it * 2] else 0 }; private val hoopY = IntArray(5) { if (it in used) FROM[it * 2 + 1] else 0 }
    private val rests = IntArray(5) { 2000 }; private val moves = IntArray(5); private val onward = BooleanArray(5) { true }

    init {
        val shape = Fixed.div(WIDTH shl 16, tall shl 16)
        if (shape > 65536) { fieldWidth = tall; fieldTall = tall; fieldX = (WIDTH - tall) / 2; fieldY = top }
        else if (shape < 49152) { fieldWidth = WIDTH; fieldTall = Fixed.mul(WIDTH shl 16, 81920) shr 16; fieldX = 0; fieldY = (tall - fieldTall) / 2 + top }
        else { fieldWidth = WIDTH; fieldTall = tall; fieldX = 0; fieldY = top }
        radiusX = 65536 * ballWidth / fieldWidth; radiusY = 65536 * ballHeight / fieldTall
        mark = 65536 * markHeight / fieldTall
        goal = 65536 * (fieldTall - (goalHeight * 3 shr 2)) / fieldTall
        y = mark / 4 + 100
    }

    override fun play(k: Keys) { thrown = left > 0 && aiming && k.pressed(Keys.OK) }

    override fun go(ms: Int) {
        if (!over) { again -= ms; left -= ms }
        if (left > 0) {
            if (gone && again <= 0) {
                again = 1000; wayX = 0; wayY = 0; speed = 0
                x = 32760; y = mark / 4 + 100
                arrow = 0; swing = 0; forth = true; gone = false; ended = false; aiming = true
            }
            if (aiming) {
                swing += if (forth) ms else -ms
                if (swing < 0) forth = true else if (swing > 4000) forth = false
                arrow = when { swing < 620 -> 0; swing < 1220 -> 1; swing < 1760 -> 2; swing < 2120 -> 3; swing < 2780 -> 4; swing < 3380 -> 5; else -> 6 }
            }
            for (i in used) moveHoop(i, ms)
            if (!gone && !ended && (!aiming || thrown)) { if (aiming) start(); fly(ms) }
        }
        if (left <= 0 && hits < goals) lose(ms) else if (hits == goals) win(ms)
    }
    private fun moveHoop(i: Int, ms: Int) {
        if (rests[i] > 0) { rests[i] -= ms; return }
        moves[i] = minOf(moves[i] + ms, 1500)
        val a = if (onward[i]) FROM else TO; val b = if (onward[i]) TO else FROM
        val wave = Fixed.sin(Fixed.mul(0x5A0000 + Fixed.div(Fixed.mul(0xB40000, moves[i]), 1500), 1144))
        val part = Fixed.mul(1500, 32768 - (wave shr 1))
        fun way(from: Int, to: Int) = from + Fixed.div(Fixed.mul(to - from, part), 1500)
        hoopX[i] = way(a[i * 2], b[i * 2]); hoopY[i] = way(a[i * 2 + 1], b[i * 2 + 1])
        if (moves[i] == 1500) { rests[i] = 2000; moves[i] = 0; onward[i] = !onward[i] }
    }
    private fun start() {
        aiming = false; speed = 45000
        val side = 32768 - (radiusX shr 1)
        when (arrow) {
            0 -> { wayX = -1000; wayY = 0 }
            1 -> { wayX = -side; wayY = goal - y shr 2 }
            2 -> { wayX = -side; wayY = goal - y shr 1 }
            3 -> { wayX = 0; wayY = 1000 }
            4 -> { wayX = side; wayY = goal - y shr 1 }
            5 -> { wayX = side; wayY = goal - y shr 2 }
            6 -> { wayX = 1000; wayY = 0 }
        }
        straighten()
    }
    /** Makes the way 65536 long. */
    private fun straighten() {
        val l = Fixed.length(wayX, wayY); val by = if (l > 0) Fixed.div(65536, l) else 0
        var a = Fixed.mul(wayX, by); var b = Fixed.mul(wayY, by)
        if (a == 0 && kotlin.math.abs(b) != 65536) b = if (b < 0) -65536 else 65536
        else if (b == 0 && kotlin.math.abs(a) != 65536) a = if (a < 0) -65536 else 65536
        wayX = Fixed.clamp(a, -65536, 65536); wayY = Fixed.clamp(b, -65536, 65536)
    }
    private fun fly(ms: Int) {
        if (arrow == 0 || arrow == 6) speed -= speed * ms / 1000
        val by = speed * ms / 1000; val dx = Fixed.mul(by, wayX); val dy = Fixed.mul(by, wayY); val r = radiusX shr 1
        x += dx; y += dy
        if (x - r <= 0) { x = r; wayX = -wayX } else if (x + r >= 65536) { x = 65536 - r; wayX = -wayX }
        straighten()
        var hit = false
        if (arrow in 1..5) {
            val shape = Fixed.div(fieldTall, fieldWidth); val reach = Fixed.mul(radiusX, shape) shr 1; val bx = Fixed.mul(x, shape)
            hit = used.any { val hx = (Fixed.mul(hoopX[it], shape) - bx).toLong(); val hy = (hoopY[it] - y).toLong(); hx * hx + hy * hy <= reach * reach shl 1 }
            if (y >= goal + 500) { hits++; gone = true; again = 1000; wayX = 0; wayY = 0; speed = 0 }
        }
        if (kotlin.math.abs(dx) < 200 && kotlin.math.abs(dy) < 200 || y - (radiusY shr 1) > 65536 || hit) { ended = true; gone = true }
    }

    override fun field(out: Frame) {
        fill(out, 0, 0, top, WIDTH, tall)
        out.clip(fieldX, fieldY, fieldWidth, fieldTall)
        val tileWidth = g.width(351); val tileHeight = g.height(351)
        var ty = fieldY
        while (true) { for (tx in fieldX until fieldX + fieldWidth step tileWidth) g.draw(out, 351, 0, tx, ty); if (ty + tileHeight >= BOTTOM) break; ty += tileHeight }
        frame(out, 0xFFFFFF, fieldX, fieldY, fieldWidth - 1, fieldTall - 1); frame(out, 0xFFFFFF, fieldX + 1, fieldY + 1, fieldWidth - 3, fieldTall - 3)
        lines(out)
        out.clip(0, top, WIDTH, tall)
        if (left > 0 && !over) {
            if (aiming) pointer(out)
            for (i in used) g.draw(out, 358, 0, (part(fieldWidth, hoopX[i])) + fieldX - (g.width(358) shr 1), fieldTall - part(fieldTall, hoopY[i]) + fieldY - (g.height(358) shr 1))
            if (!gone) g.draw(out, 344, 0, part(fieldWidth, x) - (ballWidth shr 1) + fieldX, fieldTall - part(fieldTall, y) - (ballHeight shr 1) + fieldY)
        }
        val wide = 2 * g.width(356) shr 1
        g.draw(out, 356, 0, 2, top + 2); g.draw(out, 357, 0, 2 + wide, top + 2)
        ui.text(out, "$hits / $goals", Ui.BOLD, 2 + wide, top + 2 + (g.height(356) shr 1), Align.CENTER or Align.MIDDLE)
    }
    private fun part(size: Int, at: Int) = Fixed.div(Fixed.mul(size shl 16, at), 65536) shr 16
    private fun lines(out: Frame) {
        val x = 120 - (markWidth shr 1); val high = markHeight shr 1; val low = BOTTOM - high - (tall - fieldTall shr 1)
        g.draw(out, 352, 0, x, low); g.draw(out, 353, 0, 120, low)
        val room = (fieldTall shr 1) - goalHeight - markHeight; val y = fieldY + goalHeight + room * 70 / 100; val right = x + markWidth - 1
        for (at in intArrayOf(x, x + 1, right, right - 1)) out.line(at, fieldY, at, y + high)
        g.draw(out, 352, 0, x, y); g.draw(out, 353, 0, 120, y)
        // the arc is of three pieces on every side
        val x1 = 120 - g.width(349); val y1 = y + markHeight - g.height(349) + room - room * 70 / 100
        val x2 = x1 + 1 - g.width(347); val y2 = y1 + 3 - g.height(347)
        val x3 = x2 + 3 - g.width(345); val y3 = y2 + 1 - g.height(345)
        g.draw(out, 349, 0, x1, y1); g.draw(out, 350, 0, 120, y1)
        val from = 120 + g.width(349) - 1
        g.draw(out, 347, 0, x2, y2); g.draw(out, 348, 0, from, y2)
        g.draw(out, 345, 0, x3, y3); g.draw(out, 346, 0, from + g.width(347) - 3, y3)
        for (at in intArrayOf(x3 - 1, x3, 239 - x3, 240 - x3)) out.line(at, fieldY, at, y3 + 1)
        g.draw(out, 354, 0, 120 - (goalWidth shr 1), fieldY); g.draw(out, 355, 0, 120, fieldY)
    }
    private fun pointer(out: Frame) {
        val size = (mark shr 1) * 140 / 100; val angle = ANGLES[arrow]
        fun px(length: Int, a: Int) = (Fixed.mul(length, Fixed.cos(a)) * fieldWidth shr 16) + fieldX + (fieldWidth shr 1)
        fun py(length: Int, a: Int) = ((65536 - Fixed.mul(length, Fixed.sin(a))) * fieldTall shr 16) + fieldY
        val ax = px(size + 1400, angle); val ay = py(size + 1400, angle); val bx = px(size, angle + size); val by = py(size, angle + size); val cx = px(size, angle - size); val cy = py(size, angle - size)
        out.color(COLORS[arrow])
        // every direction was put in its place by hand
        when (arrow) {
            0, 6 -> {
                val up = (tall * y / 65536 shr 1) + ay - minOf(by, cy)
                triangle(out, ax, ay - up, bx, by - up, cx, cy - up)
                out.color(0); out.line(ax, ay - up, bx, by - up); out.line(bx, by - up, cx, cy - up); out.line(ax, ay - up, cx, cy - up)
            }
            1, 5 -> {
                val one = if (arrow == 1) -1 else 1
                val dx = if (arrow == 1) (cx - ax shr 2) - 1 else -(ax - bx shr 2) + 1
                val dy = if (arrow == 1) -(by - ay shr 1) - 1 else -(cy - ay shr 1) - 1
                triangle(out, ax + dx, ay + dy, bx + dx, by + dy, cx + dx, cy + dy)
                out.color(0); out.line(ax + dx + one, ay + dy - 1, bx + dx, by + dy); out.line(bx + dx, by + dy, cx + dx, cy + dy); out.line(ax + dx + one, ay + dy - 1, cx + dx, cy + dy)
            }
            2, 4 -> {
                val one = if (arrow == 2) 1 else -1
                triangle(out, ax, ay, bx, by, cx + one, cy + one)
                out.color(0); out.line(ax, ay - 1, bx, by - 1); out.line(bx, by - 1, cx + one, cy - 1); out.line(ax, ay - 1, cx + one, cy - 1)
            }
            else -> {
                val dy = -(ay - by shr 2)
                triangle(out, ax, ay + dy, bx, by + dy, cx, cy + dy)
                out.color(0); out.line(ax, ay + dy - 1, bx - 1, by + dy); out.line(bx - 1, by + dy, cx + 1, cy + dy); out.line(ax, ay + dy - 1, cx + 1, cy + dy)
            }
        }
    }
    private fun triangle(out: Frame, ax: Int, ay: Int, bx: Int, by: Int, cx: Int, cy: Int) =
        if ((bx - ax) * (cy - ay) < (cx - ax) * (by - ay)) out.fillTriangle(cx, cy, bx, by, ax, ay) else out.fillTriangle(ax, ay, bx, by, cx, cy)

    private companion object {
        val TIMES = intArrayOf(25000, 26000, 27000, 30000, 35000, 38000)
        val GOALS = intArrayOf(2, 3, 3, 3, 4, 5)
        /** Bits of the hoops. */
        val WHICH = intArrayOf(2, 3, 13, 21, 23, 31)
        /** Every hoop goes from one place to the other and back: x and y. */
        val FROM = intArrayOf(46694, 17411, 25941, 40386, 18842, 17411, 39595, 40386, 32768, 22490)
        val TO = intArrayOf(56798, 11124, 10923, 54000, 8738, 11124, 54613, 54000, 32768, 33614)
        val ANGLES = intArrayOf(205887, 175887, 145887, 102944, 60000, 30000, 0)
        val COLORS = intArrayOf(0xFF1E00, 0xFFB400, 0x96A528, 0x8CFF00, 0x96A528, 0xFFB400, 0xFF1E00)
    }
}
