package port.sims3.core

/**
 * The house of the player is built and painted. For floors, wallpapers, outer walls and the roof a sample is chosen from a list, then a place for it;
 * rooms and walls are drawn from one cell to another, and what is there can be taken down.
 * What has been done can be taken back with the money until the player leaves. The menu over the house is asked for with [places].
 */
class Building(desk: Desk, val tool: Tool, private val view: HouseView, private val surfaces: Surfaces, private val styles: WallStyles, private val scene: Scene, private val list0: FurnitureList, private val cursor: Cursor,
    /** The house has changed. */ private val changed: () -> Unit) : Screen(desk) {
    enum class Tool(val named: Int) { ROOM(TOOL_ROOM), PARTITION(TOOL_PARTITION), PASSAGE(TOOL_PASSAGE), DOOR(TOOL_DOOR), WINDOW(TOOL_WINDOW), DEMOLISH(TOOL_DEMOLISH), FLOOR(1), WALL(2), FRONT(3), ROOF(4) }
    enum class Page { LIST, PLACE, NO_MONEY }
    /** One of the ways to use the sample: [name] is a number in [word]. */
    class Place(val name: Int, val price: Int, val action: () -> Unit)
    /** How the house is seen here; it does not change the settings. */
    var look = when (tool) { Tool.WALL, Tool.DOOR, Tool.WINDOW -> HouseView.WALLS; Tool.FRONT, Tool.ROOF -> HouseView.ROOF; else -> HouseView.FLOOR }
    private val builds = tool <= Tool.DEMOLISH
    /** Doors and windows have samples too. */
    private val fits = tool == Tool.DOOR || tool == Tool.WINDOW
    /** From one cell to another. */
    private val drawn = tool <= Tool.PASSAGE
    var page = Page.LIST; private set
    private val shape = view.shape
    private class Sample(val style: Int, val price: Int, val name: String)
    private val language = desk.texts.language
    private val samples = when (tool) {
        Tool.ROOM, Tool.PARTITION, Tool.PASSAGE, Tool.DEMOLISH -> emptyList()
        Tool.DOOR -> surfaces.doors.map { Sample(it.number, it.price, it.names[language]) }
        Tool.WINDOW -> surfaces.windows.map { Sample(it.number, it.price, it.names[language]) }
        Tool.FLOOR -> OLD_FLOORS.map { Sample(it, 3, word(OLD_FLOOR + it)) } + surfaces.floors.map { Sample(Surfaces.FIRST + it.number, it.price, it.names[language]) }
        Tool.ROOF -> surfaces.roofs.map { Sample(Surfaces.FIRST + it.number, it.price, it.names[language]) }
        else -> styles[21].indices.map { Sample(it, 4, word(OLD_WALL + it)) } + surfaces.walls.map { Sample(Surfaces.FIRST + it.number, it.price, it.names[language]) }
    }
    private val sample get() = samples[list.selected]
    private var chosen = 0
    /** The list of the furniture with another title. */
    private val form = Form(desk.forms.forms[FORM].elements.copyOf().also { e -> for (i in e.indices step 2) if (e[i] in Element.WINDOW..Element.WINDOW_ORNAMENT) e[i + 1] = -TITLED })

    init { ui.marquee.clear(); cursor.choose(0); go(if (samples.isEmpty()) Page.PLACE else Page.LIST) }
    fun word(n: Int) = (if (desk.texts.languages[language] == "pl") PL else RU)[n]

    private fun go(to: Page) {
        if (page == Page.LIST && to != Page.LIST) { chosen = list.selected; fitFrom = -1 }
        if (to == Page.LIST) list.set(samples.size, Forms.ROW, chosen)
        if (to == Page.NO_MONEY) { ui.written[NAME] = if (samples.isEmpty()) word(tool.named) else samples[chosen].name; desk.ask(499, -NAME) }
        page = to
        if (to == Page.NO_MONEY) desk.keys(0, 8) else desk.keys(4, if (to == Page.LIST) 16 else 2048)
    }
    /** The menu over the house has been closed. */
    fun goOn() { if (page == Page.PLACE) desk.keys(4, 2048) }

    override fun input(k: Keys, ms: Int) {
        when (page) {
            Page.LIST -> if (desk.back(k)) closed = true else if (desk.yes(k)) go(Page.PLACE) else list.move(k, ms, 1)
            Page.PLACE -> { cursor.steer(k, false); if (desk.back(k)) { cursor.stop(); if (corner != -1) corner = -1 else if (samples.isEmpty()) closed = true else go(Page.LIST) } else if (k.pressed(Keys.STAR)) look = (look + 1) % HouseView.MODES }
            Page.NO_MONEY -> if (desk.yes(k) || desk.back(k)) go(Page.PLACE)
        }
    }
    override fun advance(ms: Int) { if (page == Page.PLACE) cursor.advance(ms, scene) else if (page == Page.LIST) cursor.advance(ms, scene, true) }
    override fun touch(line: Int) { if (page == Page.LIST) list.selected = list.first + line }

    // where to

    /** The cell of a room under the cursor or behind the wall under it, or -1. */
    private fun pointed(): Int {
        val x = Grid.cell(Ground.x(cursor.x, cursor.y)); val y = Grid.cell(Ground.y(cursor.x, cursor.y))
        for (k in NEAR.indices step 2) if (shape.roomAt(x + NEAR[k], y + NEAR[k + 1]) != -1) return HouseShape.at(x + NEAR[k], y + NEAR[k + 1])
        return -1
    }
    private fun wallsOf(cells: List<Int>, side: Int) = cells.sumOf { i ->
        val x = HouseShape.x(i); val y = HouseShape.y(i); val dx = 1 - side
        (if (shape[x - dx, y - side] == HouseShape.WALL) 1 else 0) + if (shape[x + dx, y + side] == HouseShape.WALL) 1 else 0
    }
    /** Corners are painted from the cells aslant of them. */
    private fun nearWall(i: Int): Boolean { for (dx in -1..1) for (dy in -1..1) if (shape[HouseShape.x(i) + dx, HouseShape.y(i) + dy] == HouseShape.WALL) return true; return false }
    /** What can be done where the cursor is. */
    fun places(): List<Place> {
        val found = if (builds) works() else samples()
        done.lastOrNull()?.let { found += Place(UNDO, 0, ::undo) }
        return found
    }
    private fun samples(): ArrayList<Place> {
        val s = samples[chosen]; val all = shape.kind.indices
        val found = ArrayList<Place>()
        fun add(name: Int, pieces: Int, to: IntArray, cells: List<Int>, more: IntArray? = null) {
            val fresh = cells.any { to[it] != s.style || more != null && more[it] != s.style }
            if (pieces > 0 && fresh) found += Place(name, pieces * s.price) { paint(pieces * s.price) { for (i in cells) { to[i] = s.style; more?.set(i, s.style) } } }
        }
        val (left, right) = shape.finish.toList()
        when (tool) {
            Tool.FLOOR, Tool.WALL -> {
                val at = pointed()
                if (at != -1) {
                    val room = all.filter { shape.room[it] == shape.room[at] }
                    if (tool == Tool.FLOOR) { add(WHOLE_ROOM, room.size, shape.floor, room); add(ONE_CELL, 1, shape.floor, listOf(at)) }
                    else { val l = wallsOf(room, 0); val r = wallsOf(room, 1); add(WHOLE_ROOM, l + r, left, room, right); add(LEFT_WALLS, l, left, room); add(RIGHT_WALLS, r, right, room) }
                }
            }
            Tool.FRONT -> {
                val out = all.filter { shape.kind[it] == HouseShape.OUTSIDE && nearWall(it) }; val l = wallsOf(out, 0); val r = wallsOf(out, 1)
                // outside the walls that look along x are the right side of the house
                add(WHOLE_FRONT, l + r, left, out, right); add(LEFT_FRONT, r, right, out); add(RIGHT_FRONT, l, left, out)
            }
            else -> if (shape.roof != s.style) found += Place(WHOLE_ROOF, s.price) { paint(s.price) { shape.roof = s.style } }
        }
        return found
    }

    // walls

    private val here: Int get() { val x = Grid.cell(Ground.x(cursor.x, cursor.y)); val y = Grid.cell(Ground.y(cursor.x, cursor.y)); return if (x in -HouseShape.HALF until HouseShape.HALF && y in -HouseShape.HALF until HouseShape.HALF) HouseShape.at(x, y) else -1 }
    /** The cell where a room or a wall begins, or -1. */
    private var corner = -1
    private var rules: Construction? = null
    private fun rules() = rules ?: Construction(scene, list0).also { rules = it }
    /** The work from the corner to the cursor. It is asked for in every picture, so the last one is kept. */
    private var work: Construction.Work? = null; private var workTo = -1
    private fun work(): Construction.Work? {
        val to = here; if (corner == -1 || to == -1) return null
        if (work == null || workTo != to) {
            val x = HouseShape.x(corner); val y = HouseShape.y(corner)
            work = rules().let { r -> if (tool == Tool.ROOM) r.room(x, y, HouseShape.x(to), HouseShape.y(to)) else r.line(x, y, HouseShape.x(to), HouseShape.y(to)).let { if (tool == Tool.PARTITION) r.wall(it) else r.openings(it) } }
            workTo = to
        }
        return work
    }
    /** The middle key was pressed: true if there is nothing to choose from. */
    fun begins(): Boolean {
        if (!drawn || corner != -1 || done.isNotEmpty() || here == -1) return false
        begin(); return true
    }
    private fun begin() { corner = here; work = null }
    /** The cell nearest to the cursor where the door or the window can be, or one that says why not, or -1. It is asked for in every picture. */
    private var fitAt = -1; private var fitFrom = -1; private var fitWork: Construction.Work? = null
    private fun fitting(): Construction.Work? {
        val from = here; if (from == -1) return null
        if (fitFrom != from) {
            fitFrom = from; fitAt = -1; fitWork = null; val number = samples[chosen].style
            for ((dx, dy) in AROUND) {
                val x = HouseShape.x(from) + dx; val y = HouseShape.y(from) + dy
                if (x !in -HouseShape.HALF until HouseShape.HALF || y !in -HouseShape.HALF until HouseShape.HALF) continue
                val i = HouseShape.at(x, y); val w = (if (tool == Tool.DOOR) rules().door(i, number) else rules().window(i, number)) ?: continue
                if (fitWork == null || w.reason == HouseShape.FINE) { fitWork = w; fitAt = i }
                if (w.reason == HouseShape.FINE) break
            }
        }
        return fitWork
    }
    private fun works(): ArrayList<Place> {
        val found = ArrayList<Place>(); var why = 0
        fun add(name: Int, w: Construction.Work?) {
            if (w == null) return
            if (w.reason != HouseShape.FINE) why = w.reason else found += Place(name, w.price) { paint(w.price) { corner = -1; shape.build(w.cells, w.fits) } }
        }
        val i = here
        if (i == -1) return found
        if (fits) add(if (tool == Tool.DOOR) PUT_DOOR else PUT_WINDOW, fitting())
        else if (tool == Tool.DEMOLISH) { AROUND.map { (x, y) -> i + x + y * HouseShape.SIZE }.firstOrNull { it in shape.fit.indices && shape.fit[it] != 0 }?.let { add(if (shape.kind[it] == HouseShape.WALL) NO_WINDOW else NO_DOOR, rules().bare(it)) }; add(OPENING, rules().opening(i)); add(NO_WALL, rules().noWall(i)); add(NO_ROOM, rules().noRoom(i)) }
        else if (corner == -1) found += Place(FROM_HERE, 0, ::begin)
        else add(BUILD_IT, work())
        if (found.isEmpty() && why != 0) found += Place(REASONS + why, 0) {}
        return found
    }

    private class Done(val changes: Map<String, IntArray>, val price: Int)
    private val done = ArrayList<Done>()
    private fun paint(price: Int, action: () -> Unit) {
        if (game.money < price) return go(Page.NO_MONEY)
        done += Done(shape.changes(), price); if (price >= 0) game.pay(-price) else game.payBack(-price); action()
        show()
    }
    private fun show() { if (builds) scene.rebuilt() else view.repaint(); rules = null; work = null; fitFrom = -1; changed() }
    private fun undo() { val d = done.removeAt(done.size - 1); shape.change(d.changes, styles); game.payBack(d.price); corner = -1; show() }

    // pictures

    override fun draw(out: Frame, scene: () -> Unit) {
        desk.prepare(this)
        if (page == Page.LIST) { desk.write(1, 9, desk.texts.money(sample.price)); ui.written[TITLED] = word(tool.named); desk.forms.draw(out, form) }
        else { scene(); if (page == Page.NO_MONEY) desk.window(out) }
        desk.bar(out)
    }
    /** The cell that is meant, on the screen that begins at this point of the map. */
    fun mark(out: Frame, left: Int, top: Int) {
        if (page != Page.PLACE || tool == Tool.FRONT || tool == Tool.ROOF) return
        val i = if (builds) here else pointed(); if (i == -1) return
        if (fits) {
            // the thing itself where it would be
            val w = fitting() ?: return outline(out, HouseShape.x(i), HouseShape.y(i), HouseShape.x(i), HouseShape.y(i), left, top, 0xFF5040)
            val x = HouseShape.x(fitAt); val y = HouseShape.y(fitAt); val fine = w.reason == HouseShape.FINE
            if (fine) view.sample(out, x, y, samples[chosen].style, tool == Tool.DOOR, left, top)
            outline(out, x, y, x, y, left, top, if (fine) 0xFFFFFF else 0xFF5040)
            if (w.reason != HouseShape.SAME) caption(out, if (fine) desk.texts.money(w.price) else word(REASONS + w.reason))
            return
        }
        val x = HouseShape.x(i); val y = HouseShape.y(i)
        if (corner == -1) return outline(out, x, y, x, y, left, top, 0xFFFFFF)
        val w = work() ?: return; val fine = w.reason == HouseShape.FINE
        var x0 = HouseShape.x(corner); var y0 = HouseShape.y(corner); var x1 = x; var y1 = y
        if (tool != Tool.ROOM) rules().line(x0, y0, x1, y1).let { x0 = HouseShape.x(it.first()); y0 = HouseShape.y(it.first()); x1 = HouseShape.x(it.last()); y1 = HouseShape.y(it.last()) }
        val a = minOf(x0, x1); val b = maxOf(x0, x1); val c = minOf(y0, y1); val d = maxOf(y0, y1); val color = if (fine) 0xFFFFFF else 0xFF5040
        outline(out, a, c, b, d, left, top, color)
        if (tool == Tool.ROOM && b - a > 1 && d - c > 1) outline(out, a + 1, c + 1, b - 1, d - 1, left, top, color)
        // how large and how much, or why not
        caption(out, (if (tool == Tool.ROOM) "${maxOf(b - a - 1, 0)}X${maxOf(d - c - 1, 0)} " else "") + if (fine) desk.texts.money(w.price) else word(REASONS + w.reason))
    }
    private fun caption(out: Frame, text: String) = caption(ui, out, text)
    override fun list(out: Frame, kind: Int, x: Int, y: Int, w: Int, h: Int, list: ListView) {
        var top = y; val wide = w - 12
        for ((line, n) in (list.first until list.count).withIndex()) {
            if (top >= y + h) break
            ui.zones[Zones.ROWS + line, x, top, w] = Forms.ROW
            if (n == list.selected) {
                desk.forms.highlight(out, x, top, w, Forms.ROW, y + h, Forms.SELECTED, n == list.first)
                ui.marquee.draw(ui, out, line + 1, samples[n].name, Ui.BOLD, x + 3, top + 16, wide, Align.MIDDLE)
            } else ui.text(out, samples[n].name, Ui.PLAIN, x + 3, top + 16, Align.MIDDLE)
            top += Forms.ROW
        }
    }
    /** The sample itself. */
    override fun own(out: Frame?, element: Int, value: Int, box: Box): Int {
        val w = box.w * 3 / 5
        if (out != null) {
            val x = box.x + box.w - w; ui.box(out, x, box.y, w, box.h)
            val l = x + 2; val t = box.y + 2; val r = x + w - 2; val b = box.y + box.h - 2; val style = sample.style
            for (py in t until b) for (px in l until r) {
                val dx = px - l; val dy = py - t
                out.pixels[px + py * out.width] = when (tool) {
                    // cells of the floor as they lie in a room
                    Tool.FLOOR -> { val a = Math.floorDiv(dx + 2 * dy, 32); val c = Math.floorDiv(2 * dy - dx, 32); view.floorColor(style, (dx - (a - c) * 16 + 16).coerceIn(0, 31), (dy - (a + c) * 8).coerceIn(0, 15)) }
                    // the door or the window in the middle of a wall
                    Tool.DOOR, Tool.WINDOW -> {
                        val up = t + (b - t + HouseView.TALL) / 2 - 1 - py; val column = dx - (r - l - Surfaces.FIT_WIDTH) / 2
                        val c = if (up >= 0 && column in 0 until Surfaces.FIT_WIDTH) view.fitColor(style, tool == Tool.DOOR, 0, column, up) else Surfaces.IS_WALL
                        if (up !in 0 until HouseView.TALL) out.pixels[px + py * out.width] else if (c == Surfaces.IS_HOLE) 0xFF303840.toInt() else if (c == Surfaces.IS_WALL) view.wallColor(HouseShape.OUTER + 1, true, dx, up, HouseView.TALL) else c or (255 shl 24)
                    }
                    Tool.ROOF -> surfaces.roof(style)!![dx and 15, dy and 15] or (255 shl 24)
                    // a straight piece of the wall in its middle
                    else -> { val from = t + maxOf(0, (b - t - HouseView.TALL) / 2); val up = from + HouseView.TALL - 1 - py; if (up in 0 until HouseView.TALL) view.wallColor(style, true, dx, up, HouseView.TALL) else out.pixels[px + py * out.width] }
                }
            }
        }
        box.w -= w + 3
        return box.h
    }

    companion object {
        internal fun caption(ui: Ui, out: Frame, text: String) {
            val wide = minOf(ui.width(text, Ui.BOLD) + 24, out.width)
            ui.frame(out, out.width - wide shr 1, 44, wide, 22, 699, 52); ui.text(out, text, Ui.BOLD, out.width / 2, 55, Align.CENTER or Align.MIDDLE)
        }
        /** Around the cells between these two. */
        internal fun outline(out: Frame, x0: Int, y0: Int, x1: Int, y1: Int, left: Int, top: Int, color: Int) {
            val w = (x1 - x0 + 1) * 16; val h = (y1 - y0 + 1) * 16
            val x = HouseView.mapX(x0, y0) - left; val y = HouseView.mapY(x0, y0) - top
            out.color(color)
            out.line(x, y, x + w - 1, y + w / 2 - 1); out.line(x - 1, y, x - h, y + h / 2 - 1)
            out.line(x - h, y + h / 2, x - h + w - 1, y + (w + h) / 2 - 1); out.line(x + w - 1, y + w / 2, x + w - h, y + (w + h) / 2 - 1)
        }
        private const val FORM = 26; private const val NAME = 8; private const val TITLED = 7
        private val NEAR = intArrayOf(0, 0, 1, 0, 0, 1, 1, 1, -1, 0, 0, -1, -1, -1)
        /** The cell itself, then those around it. */
        private val AROUND = (-1..1).flatMap { x -> (-1..1).map { x to it } }.sortedBy { (x, y) -> kotlin.math.abs(x) + kotlin.math.abs(y) }
        private val OLD_FLOORS = listOf(0, 1, 2)
        /** The line of the menu for the furniture, the last of the words. */
        val ARRANGE get() = RU.lastIndex
        const val TITLE = 0; private const val WHOLE_ROOM = 5; private const val ONE_CELL = 6; private const val LEFT_WALLS = 7; private const val RIGHT_WALLS = 8; private const val WHOLE_FRONT = 9; private const val LEFT_FRONT = 10
        private const val RIGHT_FRONT = 11; private const val WHOLE_ROOF = 12; private const val UNDO = 13; const val NOTHING = 14; private const val OLD_FLOOR = 15; private const val OLD_WALL = 18
        private const val TOOL_ROOM = 22; private const val TOOL_PARTITION = 23; private const val TOOL_DEMOLISH = 24; private const val FROM_HERE = 25; private const val BUILD_IT = 26; private const val OPENING = 27; private const val NO_WALL = 28; private const val NO_ROOM = 29
        /** Followed by [HouseShape.NOT_HERE] and the others. */
        internal const val REASONS = 29
        private const val TOOL_PASSAGE = 40; private const val TOOL_DOOR = 41; private const val TOOL_WINDOW = 42; private const val PUT_DOOR = 43; private const val PUT_WINDOW = 44; private const val NO_DOOR = 45; private const val NO_WINDOW = 46
        val RU = listOf("СТРОИТЬ", "ПОЛ", "ОБОИ", "ФАСАД", "КРЫША", "ВСЯ КОМНАТА", "ОДНА КЛЕТКА", "СТЕНЫ СЛЕВА", "СТЕНЫ СПРАВА", "ВЕСЬ ФАСАД", "ЛЕВАЯ СТОРОНА", "ПРАВАЯ СТОРОНА", "ВСЯ КРЫША", "ВЕРНУТЬ КАК БЫЛО", "НАВЕДИТЕ НА КОМНАТУ",
            "СИНЕЕ ПОКРЫТИЕ", "СЕРАЯ ПЛИТКА", "КРАСНОЕ ПОКРЫТИЕ", "КИРПИЧ", "БЕЖЕВЫЙ УЗОР", "ГОЛУБАЯ ПОЛОСКА", "СИРЕНЕВАЯ ПОЛОСКА",
            "КОМНАТА", "СТЕНА", "СНОС", "НАЧАТЬ ОТСЮДА", "ПОСТРОИТЬ", "СДЕЛАТЬ ПРОХОД", "УБРАТЬ СТЕНУ", "СНЕСТИ КОМНАТУ",
            "ЗДЕСЬ НЕЛЬЗЯ", "МЕСТО ЗАНЯТО ИГРОЙ", "МЕШАЮТ ВЕЩИ", "МЕШАЮТ ЛЮДИ", "НЕТ ПРОХОДА", "К ВЕЩИ НЕ ПОДОЙТИ", "НА СТЕНЕ ВЕЩЬ", "МНОГО КОМНАТ", "МАЛО МЕСТА", "НЕЧЕГО СТРОИТЬ",
            "ШИРОКИЙ ПРОХОД", "ДВЕРЬ", "ОКНО", "ПОСТАВИТЬ ДВЕРЬ", "ПОСТАВИТЬ ОКНО", "УБРАТЬ ДВЕРЬ", "УБРАТЬ ОКНО", "РАССТАВИТЬ ВЕЩИ")
        val PL = listOf("BUDOWA", "PODŁOGA", "TAPETA", "FASADA", "DACH", "CAŁY POKÓJ", "JEDNO POLE", "ŚCIANY Z LEWEJ", "ŚCIANY Z PRAWEJ", "CAŁA FASADA", "LEWA STRONA", "PRAWA STRONA", "CAŁY DACH", "COFNIJ", "WSKAŻ POKÓJ",
            "NIEBIESKA WYKŁADZINA", "SZARE PŁYTKI", "CZERWONA WYKŁADZINA", "CEGŁA", "BEŻOWY WZÓR", "BŁĘKITNE PASKI", "LILIOWE PASKI",
            "POKÓJ", "ŚCIANA", "ROZBIÓRKA", "ZACZNIJ TUTAJ", "ZBUDUJ", "ZRÓB PRZEJŚCIE", "USUŃ ŚCIANĘ", "ZBURZ POKÓJ",
            "TU NIE MOŻNA", "MIEJSCE ZAJĘTE", "RZECZY STOJĄ", "LUDZIE STOJĄ", "BRAK PRZEJŚCIA", "BRAK DOJŚCIA", "RZECZ NA ŚCIANIE", "ZA DUŻO POKOI", "ZA MAŁO MIEJSCA", "NIC DO BUDOWY",
            "SZEROKIE PRZEJŚCIE", "DRZWI", "OKNO", "WSTAW DRZWI", "WSTAW OKNO", "USUŃ DRZWI", "USUŃ OKNO", "USTAW RZECZY")
    }
}
