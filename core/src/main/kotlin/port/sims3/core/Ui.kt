package port.sims3.core

/** Zones that answer to a touch. Rows of lists take the numbers from [ROWS] on. */
class Zones {
    private val at = IntArray(COUNT * 4)
    init { clear() }
    fun clear() { for (i in 0 until COUNT) at[i * 4 + 2] = -1 }
    operator fun set(zone: Int, x: Int, y: Int, w: Int, h: Int) { at[zone * 4] = x; at[zone * 4 + 1] = y; at[zone * 4 + 2] = w; at[zone * 4 + 3] = h }
    /** The first zone under the point or -1. */
    fun find(x: Int, y: Int): Int = (0 until COUNT).indexOfFirst { at[it * 4 + 2] != -1 && x > at[it * 4] && x < at[it * 4] + at[it * 4 + 2] && y > at[it * 4 + 1] && y < at[it * 4 + 1] + at[it * 4 + 3] }
    companion object { const val COUNT = 47; const val PREVIOUS = 1; const val NEXT = 2; const val UP = 3; const val DOWN = 4; /** The whole field of a minigame. */ const val FIELD = 9; const val ROWS = 12 }
}

/** Long lines that run when they do not fit. Every line on the screen has a slot of its own. */
class Marquee {
    private class Slot { var text: CharSequence? = null; var width = 0; var time = 0; var shift = 0 }
    private val slots = Array(22) { Slot() }

    fun clear() { for (s in slots) s.text = null }
    /** All lines but that of the title begin again. */
    fun restart() { for (i in 1 until slots.size) { slots[i].time = 0; slots[i].shift = 0 } }
    fun advance(ms: Int) {
        for (s in slots) {
            if (s.text == null) continue
            s.time += ms
            if (s.time <= WAIT) continue
            s.shift = (s.time - WAIT) * SPEED shr 10
            val round = s.width + GAP
            if (s.shift >= round) { s.shift -= round; s.time -= (round shl 10) / SPEED }
        }
    }
    /** A new text in the slot starts from its beginning. */
    fun draw(ui: Ui, out: Frame, slot: Int, text: CharSequence, font: Int, x: Int, y: Int, width: Int, align: Int) {
        val s = slots[slot]; val w = ui.width(text, font)
        if (s.text != text || s.width != w) { s.text = text; s.width = w; s.time = 0; s.shift = 0 }
        if (w <= width) {
            ui.text(out, text, font, x + if (align and Align.CENTER != 0) width shr 1 else if (align and Align.RIGHT != 0) width else 0, y, align)
        } else out.columns(x, width) {
            val a = align and (Align.CENTER or Align.RIGHT).inv()
            ui.text(out, text, font, x - s.shift, y, a); ui.text(out, text, font, x - s.shift + w + GAP, y, a)
        }
    }
    private companion object { const val WAIT = 1500; const val SPEED = 20; const val GAP = 20 }
}

/** Names of the two keys under the screen; a new name rises from below. */
class SoftKeys {
    /** Keys by the bits of what they mean, 0 is no key. */
    fun choose(right: Int, left: Int) = show(name(left), name(right))
    var left = Ui.NONE; private set
    var right = Ui.NONE; private set
    private var leftTime = 0; private var rightTime = 0
    /** Widths of the touch zones at the lower corners, 0 when there is no key. */
    var leftZone = 0; private set
    var rightZone = 0; private set

    fun show(left: Int, right: Int) {
        if (left != this.left) { this.left = left; leftTime = 0 }
        if (right != this.right) { this.right = right; rightTime = 0 }
    }
    fun advance(ms: Int, curtain: Boolean) {
        if (curtain) { leftTime = 0; rightTime = 0; return }
        if (leftTime < RISE) leftTime += ms
        if (rightTime < RISE) rightTime += ms
    }
    fun clearZones() { leftZone = 0; rightZone = 0 }
    fun draw(ui: Ui, out: Frame, down: Int = 0, curtain: Boolean = false) {
        for (x in 0 until 240 step ui.graphics.width(761)) ui.graphics.draw(out, 761, 0, x, down + 320)
        if (curtain) return
        ui.phrase(left)?.let { t ->
            val w = maxOf(25, ui.width(t, Ui.BOLD)); val end = w + 7
            tab(ui, out, t, 11, end, end + 11 shr 1, 320 + down + sunk(leftTime)); leftZone = w + 19
        }
        ui.phrase(right)?.let { t ->
            val w = maxOf(25, ui.width(t, Ui.BOLD)); val start = 233 - w
            tab(ui, out, t, start, 229, start + 229 shr 1, 320 + down + sunk(rightTime)); rightZone = w + 19
        }
    }
    private fun tab(ui: Ui, out: Frame, text: CharSequence, from: Int, to: Int, middle: Int, y: Int) {
        ui.graphics.draw(out, 764, 0, to, y); ui.graphics.draw(out, 762, 0, from, y)
        out.columns(from + 2, to - from - 4) { ui.graphics.draw(out, 763, 0, from + 2, y) }
        ui.text(out, text, Ui.BOLD, middle, y - 12, Align.CENTER or Align.MIDDLE)
    }
    private fun sunk(time: Int) = if (time >= RISE) 0 else 25 + (Motion.spring(time, RISE / 2) * -25 shr 16)
    companion object {
        private const val RISE = 400
        /** Names of the keys by the number of the bit. */
        private val NAMES = intArrayOf(624, 529, 144, 619, 789, 262, 161, 364, 946, 530, 458, 644, 159, 792, 1, 2)
        fun name(key: Int) = if (key == 0) Ui.NONE else NAMES[Integer.numberOfTrailingZeros(key)]
    }
}

/** Pieces all screens are made of. Numbers of animations and colours are those of the original. */
class Ui(val graphics: Graphics, val fonts: Array<Font>, val texts: Texts) {
    /** Phrases that forms take by the numbers -13, -14 ...; [NONE] or [EMPTY] shows nothing. */
    val slots = IntArray(16) { NONE }
    /** Ready texts: the number -8 in a slot shows written[8]. */
    val written = arrayOfNulls<CharSequence>(13)
    val zones = Zones()
    val marquee = Marquee()
    private val previous = AnimationPlayer(graphics).apply { play(669, true) }
    private val next = AnimationPlayer(graphics).apply { play(671, true) }
    private val ornament = AnimationPlayer(graphics).apply { play(754, true) }
    /** The font used last: the original measures some blocks with it. */
    var font = fonts[0]; private set

    val lineHeight get() = fonts[PLAIN].lineHeight
    val scrollBarWidth = graphics.width(722) + 6

    /** Arrows beside the thing that is counted, their middles lie in these points. */
    fun arrows(out: Frame, left: Int, right: Int, y: Int) { previous.draw(out, left, y); next.draw(out, right, y) }
    fun advanceOrnament(ms: Int) { ornament.advance(ms) }
    fun advance(ms: Int) { previous.advance(ms); next.advance(ms); ornament.advance(ms); marquee.advance(ms) }

    fun phrase(id: Int): CharSequence? = when {
        id <= -13 -> slots[-13 - id].let { if (it == EMPTY || it == NONE) null else if (it < 0) written[-it] else texts[it] }
        id < 0 -> if (-id < written.size) written[-id] else null
        else -> texts[id]
    }
    fun use(index: Int): Font { font = fonts[index]; return font }
    fun width(text: CharSequence, font: Int) = use(font).width(text)
    fun text(out: Frame, text: CharSequence?, font: Int, x: Int, y: Int, align: Int = 0) {
        if (text == null) return
        val f = use(font)
        f.draw(out, text, x, if (align and Align.MIDDLE != 0) y - (f.lineHeight - f.leading shr 1) else y, align and (Align.CENTER or Align.RIGHT or Align.BOTTOM))
    }
    /** In the middle of the width, or cut with an ellipsis. */
    fun fitted(out: Frame, text: CharSequence, font: Int, x: Int, y: Int, width: Int) {
        if (width(text, font) <= width) { text(out, text, font, x + (width shr 1), y, Align.CENTER); return }
        val dots = texts[331]
        out.columns(x, width - width(dots, font)) { text(out, text, font, x, y) }
        text(out, dots, font, x + width, y, Align.RIGHT)
    }

    fun fill(out: Frame, color: Int, x: Int, y: Int, w: Int, h: Int) { out.color(graphics.colors[color]); out.fillRect(x, y, w, h) }

    /** A frame of 8 pieces: corners in the frames 0, 2, 4, 6, sides in 1, 3, 5, 7. */
    fun frame(out: Frame, x: Int, y: Int, w: Int, h: Int, animation: Int, /** -1 leaves the middle as it is */ color: Int) {
        val g = graphics
        val cw = g.width(animation); val ch = g.height(animation)
        val left = x + cw; val right = x + w - cw; val top = y + ch; val bottom = y + h - ch
        g.draw(out, animation, 0, x, y); g.draw(out, animation, 2, right, y); g.draw(out, animation, 6, x, bottom); g.draw(out, animation, 4, right, bottom)
        out.rows(top, bottom - top) { g.draw(out, animation, 7, x, top); g.draw(out, animation, 3, right, top) }
        out.columns(left, right - left) { g.draw(out, animation, 1, left, y); g.draw(out, animation, 5, left, bottom) }
        if (color != -1) fill(out, color, left, top, right - left, bottom - top)
    }
    fun panel(out: Frame, x: Int, y: Int, w: Int, h: Int) = frame(out, x, y, w, h, 693, 1)
    fun sheet(out: Frame, x: Int, y: Int, w: Int, h: Int) = frame(out, x, y, w, h, 694, 47)
    /** A flat box with a light upper left edge. */
    fun box(out: Frame, x: Int, y: Int, w: Int, h: Int, border: Int = 48) {
        out.color(graphics.colors[border]); out.drawRect(x, y, w - 1, h - 1)
        fill(out, 44, x + 1, y + 1, w - 2, 1); fill(out, 44, x + 1, y + 2, 1, h - 3)
        fill(out, 45, x + 2, y + 2, w - 3, h - 3)
    }
    fun button(out: Frame, x: Int, y: Int, w: Int, h: Int, selected: Boolean, title: CharSequence?, special: Boolean = false) {
        if (selected) frame(out, x - 1, y - 1, w + 2, h + 2, if (special) 696 else 695, if (special) 73 else 69)
        else frame(out, x, y, w, h, if (special) 697 else 698, if (special) 65 else 61)
        val up = if (selected && fonts[BOLD].lineHeight != lineHeight) 1 else 0
        text(out, title, if (selected) BOLD else PLAIN, x + (w shr 1), y - up + (h shr 1) + 2, Align.CENTER or Align.MIDDLE)
    }

    /** kind: one of the WINDOW constants. */
    fun window(out: Frame, x: Int, y: Int, w: Int, h: Int, title: CharSequence?, kind: Int) {
        val g = graphics
        val bare = kind == WINDOW_BARE
        if (kind == WINDOW_MESSAGE || bare) sheet(out, x, y, w, h)
        val cw = g.width(701); val ch = g.height(701)
        if (!bare) {
            g.draw(out, 701, 0, x, y); g.draw(out, 701, 2, x + w - cw, y)
            out.columns(x + cw, w - (cw shl 1)) { g.draw(out, 701, 1, x + cw, y) }
            if (kind != WINDOW_MESSAGE) {
                fill(out, 0, x, y + ch, 1, h - ch); fill(out, 0, x + w - 1, y + ch, 1, h - ch); fill(out, 0, x, y + h - 1, w, 1)
                fill(out, 47, x + 1, y + ch, w - 2, h - ch - 1)
            }
        }
        text(out, title, BOLD, x + (w shr 1), y + 3, Align.CENTER)
        if (kind == WINDOW_PAGES) {
            val left = x + 4; val right = x + w - 4
            previous.draw(out, left, y + 3); next.draw(out, right, y + 3)
            zones[Zones.PREVIOUS, left - 5, y - 2, g.width(669) + 10] = g.height(669) + 10
            zones[Zones.NEXT, right - 15, y - 2, g.width(671) + 10] = g.height(671) + 10
        }
        if (kind == WINDOW_ORNAMENT) {
            val a = g.area(754, 0)
            out.inside(x + a[0], y + a[1], a[2], a[3]) { ornament.draw(out, x, y) }
            out.inside(x + w - a[2] + a[0], y + a[1], a[2], a[3]) { ornament.draw(out, x + w - a[2], y) }
        }
    }

    /** Tabs that hang from the upper edge of the screen. Return their height. */
    fun tab(out: Frame, x: Int, w: Int, title: CharSequence?, height: Int = 25): Int {
        val inner = height - 6; val iw = w - 6; val ix = x + (w - iw shr 1)
        sheet(out, x, -3, w, height + 3)
        frame(out, ix, 3, iw, inner, 699, 52)
        text(out, title, BOLD, ix + (iw shr 1), 5 + (inner shr 1), Align.CENTER or Align.MIDDLE)
        return height
    }
    fun tab(out: Frame, x: Int, w: Int, title: CharSequence?, second: CharSequence?): Int {
        val iw = w - 6; val ix = x + (w - iw shr 1)
        sheet(out, x, -3, w, 47)
        frame(out, ix, 3, iw, 19, 699, 52)
        text(out, title, BOLD, ix + (iw shr 1), 14, Align.CENTER or Align.MIDDLE)
        panel(out, ix, 25, iw, 16)
        text(out, second, PLAIN, ix + (iw shr 1), 34, Align.CENTER or Align.MIDDLE)
        return 44
    }

    /** exact: arrows show whether there is something above and below; otherwise the bar only tells that the list is long. */
    fun scrollBar(out: Frame, x: Int, y: Int, h: Int, first: Int, visible: Int, count: Int, framed: Boolean, exact: Boolean) {
        val g = graphics; val at = x + 3
        val arrow = g.height(719); val top = y + arrow + 3; val way = h - (arrow + 3 shl 1)
        val up: Boolean; val down: Boolean; var size = way; var from = top; val long = visible < count
        if (long) {
            up = !exact || first > 0; down = !exact || first + visible < count
            size = maxOf(18, way * visible / count)
            if (way - 18 <= count / (visible + 1) + 1) size /= 2
            from = top + (way - size) * first / (count - visible)
        } else { up = !exact && count >= 2; down = up }
        g.draw(out, 719, if (up) 1 else 0, at, y + 2); g.draw(out, 718, if (down) 1 else 0, at, y + h - 2 - arrow)
        if (long) bar(out, at, top, way, 1)
        bar(out, at, from, size, if (long) 2 else 0)
        if (framed) {
            val w = g.width(722) + 4
            fill(out, 48, at - 2, y, w, 1); fill(out, 48, at - 2, y + h - 1, w, 1); fill(out, 48, at - 2 + w, y, 1, h)
        }
    }
    private fun bar(out: Frame, x: Int, y: Int, h: Int, look: Int) {
        val g = graphics
        val upper = g.height(721, look); val lower = g.height(720, look)
        if (h < upper + lower && look != 2) {
            val part = h - (upper + lower - h shr 1)
            out.rows(y, part) { g.draw(out, 721, look, x, y) }
            out.rows(y + part, h - part) { g.draw(out, 720, look, x, y + h - lower) }
        } else {
            out.rows(y, h) { g.draw(out, 721, look, x, y); g.draw(out, 720, look, x, y + h - lower) }
            out.rows(y + upper, h - upper - lower) { g.draw(out, 722, look, x, y + upper) }
        }
    }
    /** The height is shared between the colours. */
    fun bands(out: Frame, colors: IntArray, x: Int, y: Int, w: Int, h: Int) {
        val each = (h shl 16) / colors.size; var from = 0
        for ((i, c) in colors.withIndex()) { val to = (i + 1) * each + 32768 shr 16; out.color(c); out.fillRect(x, y + from, w, to - from); from = to }
    }
    /** The wall and the floor behind a person in the menus. */
    fun studio(out: Frame, x: Int, y: Int, w: Int, h: Int) {
        val floor = h * 27 / 100
        bands(out, WALL, x, y, w, h); bands(out, FLOOR, x, y + h - floor, w, floor)
    }
    /** Dims the picture behind a window with lines. */
    fun shade(out: Frame) { out.color(graphics.colors[31]); for (y in 0 until 295 step 2) out.line(0, y, 240, y) }

    companion object {
        private val WALL = intArrayOf(3223605, 3486777, 0x39393D, 4013378, 0x424247, 0x47474B, 5000272, 5197908, 5461080, 0x55565A, 5790045, 5855838, 5987424, 6119010, 6250596)
        private val FLOOR = intArrayOf(0x70707C, 7763586, 0x7B7B87, 8618639, 9079190, 9605533, 10066084, 10460586, 10789552)
        const val BOLD = 0; const val PLAIN = 1
        const val NONE = -1; const val EMPTY = 558
        const val WINDOW = 1; const val WINDOW_PAGES = 2; const val WINDOW_ORNAMENT = 3; const val WINDOW_MESSAGE = 4; const val WINDOW_BARE = 39
    }
}
