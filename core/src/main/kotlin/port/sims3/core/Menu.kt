package port.sims3.core

/** A list with a chosen line. Lines are numbers of phrases, or ready texts when [labels] is given. */
class Menu(val title: Int, val items: IntArray, val labels: List<CharSequence>? = null) {
    var selected = 0
    /** The first line on the screen. */
    var first = 0
    /** Lines that show "on" or "off" after their text. */
    val switches = HashMap<Int, Boolean>()
    val size get() = labels?.size ?: items.size
    fun select(item: Int) { val i = items.indexOf(item); if (i >= 0) selected = i }
    fun rewind() { first = 0 }

    /** Up and down stop at the ends. Returns true when the chosen line changed. */
    fun moveDown(keys: Keys): Boolean {
        val was = selected
        if (keys.pressed(Keys.UP) && was > 0) selected = was - 1
        if (keys.pressed(Keys.DOWN) && was < size - 1) selected = was + 1
        return selected != was
    }
    /** Left and right go around. */
    fun moveAcross(keys: Keys): Boolean {
        val was = selected
        if (keys.pressed(Keys.LEFT) && size > 0) selected = (was + size - 1) % size
        if (keys.pressed(Keys.RIGHT) && size > 0) selected = (was + 1) % size
        return selected != was
    }

    /**
     * look: bits of the LOOK constants. wide: 225, 202 or 192. For the menus beside the house, viewX and viewWidth tell where the
     * house is seen, height is the free height or 0.
     */
    fun draw(ui: Ui, out: Frame, look: Int, wide: Int = 192, viewX: Int = 0, viewWidth: Int = 240, height: Int = 0) {
        val small = ui.fonts[Ui.PLAIN].lineHeight; val big = ui.fonts[Ui.BOLD].lineHeight
        val row = big * 3
        val framed = look and FRAMED != 0; val beside = look and (LEFT or RIGHT) != 0; val dark = look and DARK != 0
        val edge = if (framed) 4 else 0
        var w = if (beside || look and NARROW != 0) 120 else wide
        val head = if (look and UNTITLED == 0) row shr 1 else 0
        val room = if (beside && height > 0) height - 2 else 293
        val fits = (room - if (head > 0) head + (edge shl 1) + 4 else 0) / row
        val shown = minOf(fits, size)
        if (selected < first) first = selected else if (selected >= first + fits) first = selected + 1 - fits
        val from = if (first == -1) 0 else first
        var h = head + shown * row + (edge shl 1) + 5
        var x = if (look and LEFT != 0) viewX + 3 else if (look and RIGHT != 0) viewX + viewWidth - w - 3 else if (look and NARROW != 0) 3 else 240 - w shr 1
        var y = (if (beside) room else 295) - h shr 1
        if (framed) {
            out.color(ui.graphics.colors[48]); out.drawRect(x, y, w, h)
            val c = if (dark) 47 else 32
            ui.fill(out, c, x + 1, y + 1, w - 1, 3); ui.fill(out, c, x + 1, y + h - 3, w - 1, 3)
            ui.fill(out, c, x + 1, y + 4, 3, h - 7); ui.fill(out, c, x + w - 3, y + 4, 3, h - 7)
            x += edge; y += edge; w -= edge shl 1; h -= edge shl 1
        }
        val long = shown != size
        val lineX = x + 3; val lineWidth = w - 6 + if (long) -28 else 1
        ui.fill(out, 47, x, y, w, h)
        out.color(ui.graphics.colors[48]); out.drawRect(x, y, w, h)
        if (head > 0) {
            out.fillRect(x, y + head, w, 1)
            ui.phrase(title)?.let { ui.marquee.draw(ui, out, 0, it, Ui.BOLD, x + 3, (head - big shr 1) + y + if (small == big) 1 else -1, w - 6, Align.CENTER) }
        }
        if (long) ui.scrollBar(out, x + w - ui.scrollBarWidth, y + head + 2, h - head - 4, from, shown, size, framed = false, exact = false)
        var top = y + head + edge + 2 - ((edge shr 1) + 1) + if (beside) 1 else 0
        for (k in 0 until shown) {
            val i = from + k
            ui.zones[Zones.ROWS + i, x, top, lineWidth] = row
            val id = if (labels == null) items[i] else -1
            var font = Ui.PLAIN; var down = (row - small shr 1) + 1
            if (i == selected && id != 44 && id != 64) {
                font = Ui.BOLD
                down = (row - big shr 1) + 1 - if (small != big) big - small + 1 else 0
                if (dark) ui.fill(out, 1, lineX, top, lineWidth, row)
                else if (beside) ui.fill(out, 48, lineX, top + 1, lineWidth, row)
                else {
                    val more = if (wide == 225) 1 else if (wide == 202) 1 else 0
                    val width = lineWidth + if (wide == 225) 3 else if (wide == 202) 2 else 0
                    ui.fill(out, 33, lineX - more, top, width, 1); ui.fill(out, 34, lineX - more, top + 1, width, row - 2); ui.fill(out, 35, lineX - more, top + row - 1, width, 1)
                }
            }
            val lineY = top + down + if (beside) 1 else 0
            val text = labels?.get(i) ?: ui.phrase(id)
            val on = switches[id]
            if (on != null && text != null) {
                val state = ui.texts[if (on) 621 else 618]
                val a = ui.width(text, font) + ui.fonts[font].blankWidth
                val start = lineX + (lineWidth shr 1) - (a + ui.width(state, font) shr 1)
                ui.text(out, text, font, start, lineY); ui.text(out, state, font, start + a, lineY)
            } else if (text != null) {
                if (i == selected) ui.marquee.draw(ui, out, k + 1, text, font, lineX, lineY, lineWidth, Align.CENTER)
                else ui.fitted(out, text, font, lineX, lineY, lineWidth)
            }
            top += row
        }
    }
    companion object { const val FRAMED = 1; const val LEFT = 2; const val RIGHT = 4; const val NARROW = 8; const val UNTITLED = 16; const val DARK = 32 }
}

/** The list inside a form: several lines are seen, one may be selected. */
class ListView {
    var count = 0; private set
    var row = 0; private set
    var first = 0
    /** Lines that fit, -1 before the first drawing. */
    var visible = -1
    /** -1: nothing is selected, keys move the view. */
    var selected = -1
    private val repeat = Repeat()

    fun set(count: Int, row: Int, selected: Int) { this.count = count; this.row = row; first = 0; visible = -1; this.selected = selected }
    /** step: lines passed by one press. Returns true when the selection changed. */
    fun move(keys: Keys, ms: Int, step: Int): Boolean {
        if (visible == -1) return false
        val was = selected
        val to = (if (selected == -1) first else selected) + repeat.next(keys, ms) * step
        if (selected == -1) first = maxOf(0, minOf(to, count - visible)) else selected = maxOf(0, minOf(to, count - 1))
        return was != selected
    }
    fun keepSelected() {
        if (selected == -1) return
        if (selected < first) first = selected else if (selected >= first + visible) first = maxOf(0, selected - visible + 1)
    }
}

/** Up and down keys: a press at once, then repeats while the key is held. */
class Repeat {
    private var held = -1
    private var wait = 0
    /** -1 up, 1 down, 0 nothing. */
    fun next(keys: Keys, ms: Int): Int {
        val both = Keys.UP or Keys.DOWN
        var go = false; var up = false
        if (keys.pressed(both)) { held = 0; wait = -1; go = true; up = keys.pressed(Keys.UP) } else if (keys.released(both)) held = -1
        if (keys.held(both) && held >= 0) {
            if (held >= 750) { go = true; up = keys.held(Keys.UP); wait -= ms }
            held += ms
        }
        if (!go || wait >= 0) return 0
        wait = 375
        return if (up) -1 else 1
    }
}

/** A long text shown by parts. */
class Page {
    var text: CharSequence = ""; private set
    var lines = intArrayOf(0, 0); private set
    var top = 0
    val size get() = lines.size - 1
    private val repeat = Repeat()

    fun set(ui: Ui, text: CharSequence, width: Int, fromStart: Boolean = true) { this.text = text; lines = ui.use(Ui.PLAIN).wrap(text, width); if (fromStart) top = 0 }
    fun move(ui: Ui, keys: Keys, ms: Int) {
        val fits = lines(ui)
        if (size > fits) when (repeat.next(keys, ms)) { -1 -> top = maxOf(0, top - 3); 1 -> top = minOf(top + 3, size - fits) }
    }
    companion object {
        /** Lines that fit into the page. */
        fun lines(ui: Ui) = 192 / (ui.lineHeight + 1)
    }
}
