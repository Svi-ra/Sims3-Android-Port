package port.sims3.core

/**
 * The player shows where a thing for a hobby is to stand: on any free floor of the house or on the grass around it. It goes with the cursor until it is put down.
 * [thing] is lifted meanwhile; what happens to it afterwards is up to the caller, who gets the cell or null.
 */
class Placing(desk: Desk, val thing: SceneObject, private val rules: Construction, private val cursor: Cursor, private val scene: Scene, private val chosen: (Pair<Int, Int>?) -> Unit) : Screen(desk) {
    private val turned = thing.direction and 1 == 1
    private val wide = maxOf(if (turned) thing.of.depth else thing.of.width, 1); private val deep = maxOf(if (turned) thing.of.width else thing.of.depth, 1)
    private var x = Grid.cell(thing.x); private var y = Grid.cell(thing.y)
    private var reason = rules.stands(thing.of, x, y, thing.direction)

    init {
        ui.marquee.clear(); cursor.choose(0); cursor.place(Ground.mapX(Grid.middle(x - wide / 2), Grid.middle(y - deep / 2)), Ground.mapY(Grid.middle(x - wide / 2), Grid.middle(y - deep / 2)))
        desk.keys(4, 2048)
    }

    override fun input(k: Keys, ms: Int) {
        cursor.steer(k, false)
        if (desk.back(k)) finish(null) else if (desk.yes(k)) { follow(); if (reason == HouseShape.FINE) finish(x to y) }
    }
    private fun finish(at: Pair<Int, Int>?) { closed = true; chosen(at) }
    override fun advance(ms: Int) { cursor.advance(ms, scene); follow() }
    /** The cursor is over the middle of the thing. */
    private fun follow() {
        val nx = Grid.cell(Ground.x(cursor.x, cursor.y)) + wide / 2; val ny = Grid.cell(Ground.y(cursor.x, cursor.y)) + deep / 2
        if (nx == x && ny == y) return
        x = nx; y = ny; reason = rules.stands(thing.of, x, y, thing.direction)
        thing.move(Grid.middle(x), Grid.middle(y))
    }

    override fun draw(out: Frame, scene: () -> Unit) { desk.prepare(this); scene(); desk.bar(out) }
    /** The thing and its cells, on the screen that begins at this point of the map. */
    fun mark(out: Frame, left: Int, top: Int) {
        val fine = reason == HouseShape.FINE
        Building.outline(out, x - wide + 1, y - deep + 1, x, y, left, top, if (fine) 0xFFFFFF else 0xFF5040)
        thing.draw(out, thing.screenX - left, thing.screenY - top)
        val polish = desk.texts.languages[desk.texts.language] == "pl"
        Building.caption(ui, out, if (!fine) (if (polish) Building.PL else Building.RU)[Building.REASONS + reason] else if (polish) "GDZIE POSTAWIĆ?" else "КУДА ПОСТАВИТЬ?")
    }
}
