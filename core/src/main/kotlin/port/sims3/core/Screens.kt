package port.sims3.core

/** What the screens over the game share: the names of the keys under the screen, the money between them and windows with a text. */
class Desk(val ui: Ui, val forms: Forms, val game: Game, val types: ObjectTypes) {
    val texts get() = ui.texts
    private val soft = SoftKeys()
    /** While the curtain moves the keys are out of sight. */
    var curtain = false
    /** Signs behind the pictures of memories go on falling from where the last memory left them. */
    var fallTime = 0
    /** A new place shows the real money at once. */
    fun arrive() { shownMoney = game.money }
    private var rightKey = 0; private var leftKey = 0
    /** The money on the screen runs after the real one. */
    var shownMoney = game.money; private set

    fun keys(right: Int, left: Int) { rightKey = right; leftKey = left; soft.choose(right, left) }
    fun left(k: Keys) = k.pressed(Keys.LEFT_SOFT) && leftKey != 0
    fun yes(k: Keys) = k.pressed(Keys.OK) || left(k)
    fun back(k: Keys) = k.pressed(Keys.RIGHT_SOFT) && rightKey != 0 || k.pressed(Keys.BACK)

    fun begin() { ui.zones.clear(); soft.clearZones() }
    fun advance(ms: Int) {
        soft.advance(ms, curtain)
        shownMoney = nearer(shownMoney, game.money, ms, 9)
        ui.marquee.advance(ms)
    }
    fun bar(out: Frame) {
        soft.draw(ui, out, curtain = curtain)
        ui.graphics.draw(out, MONEY, 0, 120, 320)
        val p = ui.graphics.point(MONEY, 0, 0)
        ui.text(out, texts.money(shownMoney), 2, 120 + p[0], 320 + p[1], Align.RIGHT)
    }

    /** The name of a relation over a bar: a whole one for what is, one of [part] for what it may become. */
    fun relation(out: Frame, slot: Int, x: Int, y: Int, w: Int, relation: Int, part: Int, now: Boolean) {
        val r = game.data.relations[relation]
        val look = if (r.flags and Relation.ENEMY != 0) 1 else if (r.flags and Relation.LIKES != 0) 3 else 2
        ui.part(out, x, y, w + 1, Game.ONE, 743, 744, 742, if (now) look else 0)
        if (!now) ui.part(out, x, y, w + 1, part, 743, 744, 742, look + 3)
        ui.marquee.draw(ui, out, slot, texts[r.name], if (now) Ui.BOLD else Ui.PLAIN, x + 2, y + 8, w - 3, Align.CENTER or Align.MIDDLE)
    }
    /** The text of the next window. */
    fun ask(text: CharSequence, title: Int) { ui.slots[0] = title; page(text) }
    fun ask(text: Int, title: Int) = ask(texts[text], title)
    fun page(text: CharSequence) = forms.page.set(ui, text, 172, false)
    fun window(out: Frame, form: Int = QUESTION) { ui.shade(out); forms.draw(out, form) }
    /** A ready text for a phrase of a form; every text of a form needs a [place] of its own. */
    fun write(slot: Int, place: Int, text: CharSequence) { ui.written[place] = text; ui.slots[slot] = -place }
    fun prepare(content: FormContent, counted: Boolean = false) { forms.content = content; forms.tallList = false; forms.exactScroll = !counted; forms.switchArrows = !counted }

    private fun zone(x: Int, y: Int) = ui.zones.find(x, y)
    private var touched = -1; private var dragY = 0
    /** Where the finger came down last, and whether it still counts as lying there. */
    var downX = 0; private set
    var downY = 0; private set
    var finger = false
    /** The field of a minigame was touched; for whoever waits for it to clear. */
    var tapped = false
    /** Arrows and the keys under the screen; [line] gets the line of the list under the finger. */
    fun press(x: Int, y: Int, line: (Int) -> Unit): Touch {
        downX = x; downY = y; dragY = y; finger = true
        touched = zone(x, y)
        var once = 0
        fun corner(from: Int, w: Int) = x > from && x < from + w && y > 295 && y < 395
        if (soft.left >= 0 && corner(0, soft.leftZone)) { touched = 10; once = Keys.LEFT_SOFT }
        if (soft.right >= 0 && corner(240 - soft.rightZone, soft.rightZone)) { touched = 11; once = once or Keys.RIGHT_SOFT }
        return when (touched) {
            Zones.PREVIOUS -> Touch(Keys.LEFT, 0); Zones.NEXT -> Touch(Keys.RIGHT, 0); Zones.UP -> Touch(Keys.UP, 0); Zones.DOWN -> Touch(Keys.DOWN, 0)
            Zones.FIELD -> { tapped = true; Touch(Keys.OK, 0) }
            10 -> Touch(Keys.LEFT_SOFT, once); 11 -> Touch(Keys.RIGHT_SOFT, once)
            else -> { if (touched >= Zones.ROWS) line(touched - Zones.ROWS); Touch(0, 0) }
        }
    }
    /** A finger that started on an empty place moves the list: a line for every 30 pixels. */
    fun drag(y: Int): Touch {
        val lines = if (zone(downX, downY) == -1) (dragY - y) / 30 else 0
        if (lines == 0) return Touch(0, 0)
        dragY = y
        val key = if (lines < 0) Keys.DOWN else Keys.UP
        return Touch(key, key)
    }
    fun release(): Touch { finger = false; return Touch(0, when (touched) { Zones.PREVIOUS -> Keys.LEFT; Zones.NEXT -> Keys.RIGHT; Zones.UP -> Keys.UP; Zones.DOWN -> Keys.DOWN; Zones.FIELD -> Keys.OK; 10 -> Keys.LEFT_SOFT; 11 -> Keys.RIGHT_SOFT; else -> 0 }) }

    companion object {
        const val QUESTION = 1
        private const val MONEY = 723
        const val LINE = 46
    }
}

/** What is shown runs after what is: fast at first, the last bit one by one. */
internal fun nearer(shown: Int, real: Int, ms: Int, slow: Int): Int {
    val rest = real - shown; val by = rest * ms shr slow
    return shown + if (by == 0) Integer.signum(rest) else if (rest > 0 && by > rest || rest < 0 && by < rest) rest else by
}

/** Something that takes the screen while the game stands. */
abstract class Screen(protected val desk: Desk) : FormContent {
    protected val ui get() = desk.ui
    protected val game get() = desk.game
    protected val list get() = desk.forms.list
    /** The player goes back to the game. */
    var closed = false; protected set

    fun step(keys: Keys, ms: Int) {
        desk.begin()
        input(keys, ms)
        desk.advance(ms)
        if (!closed) advance(ms)
    }
    /** The two halves of a step, for the game that has something to do between them. */
    abstract fun input(k: Keys, ms: Int)
    open fun advance(ms: Int) {}
    /** [scene] draws the place behind, when it is seen. */
    abstract fun draw(out: Frame, scene: () -> Unit)
    /** A line of the list was touched, counted from the first one on the screen. */
    open fun touch(line: Int) {}
}

/** Things for work and food are bought here, and things of one's own making are sold. [type] is the shop itself. */
class Shop(desk: Desk, private val type: Int, private val items: List<Item>) : Screen(desk) {
    private val flag = when (type) { 115 -> 0x2000; 131 -> 0x10000; 123 -> 0x4000; 145 -> 0x8000; else -> 0x20000 }
    private val goods = items.indices.filter { items[it].has(flag) }
    /** How many are being bought, or sold when it is less than nothing. */
    var count = 0; private set
    private val item get() = goods[list.selected]
    private val price get() = game.price(item, flag)

    /** Something was chosen that needs an explanation. */
    var rare = false; private set

    init { ui.marquee.clear(); list.set(goods.size, THING, 0); choose(0) }

    private fun move() { if (items[item].has(RARE)) rare = true; choose(0) }
    private fun choose(n: Int) {
        val i = items[item]; val have = game.bag[item].toInt(); val price = price
        val most = if (price <= 0) 0 else minOf(i.limit - have, game.money / price, i.limit)
        count = Fixed.clamp(n, if (i.resale <= 0) 0 else -have, most)
        desk.keys(4, if (count > 0) 0x1000 else if (count < 0) 0x2000 else 0)
    }
    override fun input(k: Keys, ms: Int) {
        when {
            desk.back(k) -> closed = true
            list.move(k, ms, 3) -> move()
            desk.yes(k) && count != 0 -> { if (count > 0) game.buy(item, count, price) else game.sell(item, -count); choose(0) }
            else -> { if (k.pressed(Keys.LEFT)) choose(count - 1); if (k.pressed(Keys.RIGHT)) choose(count + 1) }
        }
    }
    override fun advance(ms: Int) = ui.advanceOrnament(ms)
    override fun touch(line: Int) { val to = list.first + line; if (to != list.selected) { list.selected = to; move() } }

    override fun draw(out: Frame, scene: () -> Unit) {
        val i = items[item]; val price = price; val t = desk.texts
        desk.prepare(this, counted = true)
        ui.slots[1] = desk.types[type].nameText
        if (price > 0) desk.write(2, 9, t.money(price)) else ui.slots[2] = NOT_FOR_SALE
        if (i.resale > 0) desk.write(3, 8, t.money(i.resale)) else ui.slots[3] = NOT_FOR_SALE
        desk.write(4, 7, "${game.bag[item]}${t[OF]}${i.limit}")
        desk.write(5, 6, "$count")
        desk.write(6, 5, t.money(if (count >= 0) count * price else -count * i.resale))
        desk.forms.draw(out, FORM)
        desk.bar(out)
    }
    override fun list(out: Frame, kind: Int, x: Int, y: Int, w: Int, h: Int, list: ListView) = desk.thingRows(out, x, y, w, h, list, items, arrows = true, allRun = false) { n ->
        val chosen = n == list.selected
        ThingRow(goods[n], game.bag[goods[n]] + if (chosen) count else 0, items[goods[n]].limit, chosen)
    }
    private companion object { const val FORM = 25; const val RARE = 0x800; const val NOT_FOR_SALE = 522; const val OF = 346 }
}

/** Furniture for the house of the player: chosen from a list, then put to one of the marks. In a district it is delivered home. */
class Catalogue(desk: Desk, private val furnishing: Furnishing, private val scene: Scene, private val cursor: Cursor,
    /** 0 at home, else the flag of the district, see [forSale]. */ private val shop: Int = 0,
    /** A thing goes away: whoever was about to use it has to forget it. */ private val sold: (SceneObject) -> Unit = {},
    /** Types that are no furniture but can be moved too: things of the careers. */ private val also: Set<Int> = emptySet()) : Screen(desk) {
    enum class Page { LOOK, LIST, NO_PLACE, PLACE, BUY, DONE, NO_MONEY, SELL, MOVE, DELIVERED, NO_ROOM, FULL }
    var page = Page.LIST; private set
    private val goods = desk.types.forSale(shop)
    /** The type that is being bought or moved. */
    private var type = -1
    private var moved: SceneObject? = null
    private var time = 0

    init { ui.marquee.clear(); go(Page.LIST) }

    /** From the list of the furniture to the house itself and back, for the menu of a thing. */
    fun look() = go(Page.LOOK)
    fun sell() = go(Page.SELL)
    fun turn() = furnishing.turn(cursor.target!!)
    fun move() = go(Page.MOVE)

    private fun go(to: Page) {
        val of = if (type == -1) null else desk.types[type]
        when (to) {
            Page.LOOK -> cursor.choose(ObjectType.FURNITURE, also)
            Page.LIST -> if (page !in KEEP_LIST || list.row != Forms.ROW) list.set(goods.size, Forms.ROW, 0)
            Page.NO_ROOM -> desk.ask(505, 506)
            Page.DELIVERED -> desk.ask(504, 506)
            Page.NO_PLACE -> desk.ask(510, 531)
            Page.PLACE -> if (page != Page.BUY) { cursor.choose(ObjectType.PLACEMARK); cursor.attachNearest(scene) }
            Page.BUY -> desk.ask(500, of!!.nameText)
            Page.DONE -> time = 0
            Page.NO_MONEY -> desk.ask(499, of!!.nameText)
            Page.SELL -> desk.ask(516, cursor.target!!.of.nameText)
            Page.MOVE -> { moved = cursor.target!!; type = moved!!.type; furnishing.lift(moved!!); cursor.choose(ObjectType.PLACEMARK); cursor.attachNearest(scene) }
            Page.FULL -> desk.ask(1082, 794)
        }
        page = to
        when (to) {
            Page.LOOK, Page.LIST -> desk.keys(4, 16)
            Page.PLACE, Page.MOVE -> desk.keys(4, 2048)
            Page.BUY, Page.SELL -> desk.keys(512, 256)
            Page.DONE -> desk.keys(0, 0)
            else -> desk.keys(0, 8)
        }
    }

    override fun input(k: Keys, ms: Int) {
        when (page) {
            Page.LOOK -> { if (desk.back(k)) closed = true; cursor.steer(k, false) }
            Page.LIST -> {
                if (desk.back(k)) { closed = true; return }
                if (desk.yes(k)) choose()
                if (page != Page.FULL) list.move(k, ms, 1)
            }
            Page.PLACE, Page.MOVE -> {
                cursor.steer(k, page == Page.MOVE)
                val mark = cursor.target
                if (desk.back(k)) { if (page == Page.MOVE) drop(null) else { furnishing.endOffer(); cursor.attach(null); go(Page.LIST) } }
                else if (desk.yes(k) && mark != null) if (page == Page.MOVE) drop(mark) else go(Page.BUY)
            }
            Page.BUY -> if (desk.yes(k)) cursor.target?.let { put(it) } else if (desk.back(k)) go(Page.PLACE)
            Page.SELL -> if (desk.yes(k)) sell(cursor.target!!) else if (desk.back(k)) go(Page.LOOK)
            Page.DONE -> {}
            Page.FULL -> if (desk.yes(k) || k.pressed(Keys.BACK)) { ui.marquee.clear(); go(Page.LIST) }
            else -> if (desk.yes(k) || desk.back(k)) go(Page.LIST)
        }
    }
    private fun choose() {
        type = goods[list.selected]
        val price = desk.types[type].price
        when {
            game.money < price -> go(Page.NO_MONEY)
            shop != 0 -> if (furnishing.deliver(type)) { go(Page.DELIVERED); game.boughtFurniture(price, type) } else go(Page.NO_ROOM)
            furnishing.list.full -> go(Page.FULL)
            furnishing.offer(type) > 0 -> go(Page.PLACE)
            else -> go(Page.NO_PLACE)
        }
    }
    private fun put(mark: SceneObject) {
        val price = desk.types[type].price
        scene.showAmount(mark.x, mark.y, price)
        cursor.attach(furnishing.buy(type, mark))
        game.boughtFurniture(price, type)
        go(Page.DONE)
    }
    private fun drop(mark: SceneObject?) { val o = moved!!; furnishing.drop(o, mark); if (mark != null) cursor.attach(o); moved = null; go(Page.LOOK) }
    private fun sell(o: SceneObject) {
        val x = o.pointX(); val y = o.pointY()
        sold(o)
        furnishing.sell(o)
        cursor.glideTo(x, y)
        game.pay(o.of.resale)
        go(Page.LOOK)
    }
    override fun advance(ms: Int) {
        if (page == Page.LIST) return cursor.advance(ms, scene, true) // on its way behind the list
        if (page != Page.LOOK && page != Page.PLACE && page != Page.DONE && page != Page.MOVE) return
        cursor.advance(ms, scene)
        for (o in scene.arranged()) if (o.type == AMOUNT) o.advance(ms)
        time += ms
        if (page == Page.DONE && time > 1500) go(Page.LIST)
    }
    override fun touch(line: Int) { if (page == Page.LIST) list.selected = list.first + line }

    override fun draw(out: Frame, scene: () -> Unit) {
        desk.prepare(this)
        when (page) {
            Page.LOOK, Page.PLACE, Page.DONE, Page.MOVE -> scene()
            Page.LIST -> goods(out)
            Page.FULL -> { scene(); desk.window(out) }
            Page.BUY, Page.SELL -> {
                val of = if (page == Page.BUY) desk.types[type] else cursor.target!!.of
                ui.slots[1] = of.nameText; ui.slots[2] = if (page == Page.BUY) 160 else 793
                desk.write(3, 9, desk.texts.money(if (page == Page.BUY) of.price else of.resale))
                scene(); desk.window(out, PRICE)
            }
            else -> { goods(out); desk.window(out) }
        }
        desk.bar(out)
    }
    private fun goods(out: Frame) { desk.write(1, 9, desk.texts.money(desk.types[goods[list.selected]].price)); desk.forms.draw(out, FORM) }
    override fun list(out: Frame, kind: Int, x: Int, y: Int, w: Int, h: Int, list: ListView) {
        var top = y; val wide = w - 12
        for ((line, n) in (list.first until list.count).withIndex()) {
            if (top >= y + h) break
            ui.zones[Zones.ROWS + line, x, top, w] = Forms.ROW
            val name = desk.texts[desk.types[goods[n]].nameText]
            if (n == list.selected) {
                desk.forms.highlight(out, x, top, w, Forms.ROW, y + h, Forms.SELECTED, n == list.first)
                ui.marquee.draw(ui, out, line + 1, name, Ui.BOLD, x + 3, top + 16, wide, Align.MIDDLE)
            } else ui.text(out, name, Ui.PLAIN, x + 3, top + 16, Align.MIDDLE)
            top += Forms.ROW
            ui.fill(out, Desk.LINE, x, top, w, 1)
        }
    }
    /** The thing itself, in the middle of its box. */
    override fun own(out: Frame?, element: Int, value: Int, box: Box): Int {
        val w = box.w * 3 / 5
        if (out != null) {
            val x = box.x + box.w - w
            ui.box(out, x, box.y, w, box.h)
            val picture = desk.types.portrait(goods[list.selected])
            val g = ui.graphics
            g.draw(out, picture, 0, x + (w shr 1) - g.left(picture) - (g.width(picture) shr 1), box.y + (box.h shr 1) - g.top(picture) - (g.height(picture) shr 1))
        }
        box.w -= w + 3
        return box.h
    }
    private companion object {
        const val FORM = 26; const val PRICE = 22
        val KEEP_LIST = setOf(Page.NO_MONEY, Page.NO_PLACE, Page.PLACE, Page.DONE, Page.DELIVERED, Page.NO_ROOM)
    }
}

/** Offers a job, or tells that the player is not ready for it. [career] -1: there is nothing better than what the player has. */
class JobOffer(desk: Desk, private val career: Int, private val position: Int) : Screen(desk) {
    private val careers get() = game.data.careers
    val refused = career != -1 && !game.fits(career, position)

    init {
        ui.marquee.clear()
        if (career == -1) desk.ask(534, 533)
        else if (refused) desk.page(desk.texts[careers[career].let { if (position == it.positions.size - 1) it.praiseAtTop else it.praise }])
        else desk.page(desk.texts[if (game.careers[0] == -1) 10 else if (game.careers[0] == career) 12 else 11])
        if (career == -1 || refused) desk.keys(0, 8) else desk.keys(512, 256)
    }
    override fun input(k: Keys, ms: Int) {
        if (career == -1 || refused) { if (desk.yes(k) || k.pressed(Keys.BACK)) closed = true }
        else if (desk.yes(k)) { game.acceptJob(career, position); closed = true }
        else if (desk.back(k)) closed = true
    }
    override fun draw(out: Frame, scene: () -> Unit) {
        desk.prepare(this)
        if (career == -1) { scene(); desk.window(out) }
        else if (refused) { scene(); ui.shade(out); wanted(out) }
        else { ui.slots[1] = if (career == game.careers[0]) 647 else 419; describe(desk, career, position); desk.forms.draw(out, OFFER) }
        desk.bar(out)
    }
    /** What the player has and what is wanted. */
    private fun wanted(out: Frame) {
        val boss = game.data.people[careers[career].boss].name
        ui.slots[0] = boss; ui.slots[1] = boss
        val wanted = careers[career].positions[position].requirements.takeWhile { it.kind != -1 }.take(3)
        for ((i, r) in wanted.withIndex()) {
            ui.slots[2 + i * 2] = name(r.kind)
            desk.write(3 + i * 2, 9 - i, "${game.has(r.kind, career)}${desk.texts[346]}${r.amount}")
        }
        desk.forms.draw(out, if (wanted.isEmpty()) Desk.QUESTION else WANTED + wanted.size - 1)
    }
    private fun name(requirement: Int) = when (requirement) {
        0 -> 819; 1 -> 826; 2 -> 833; 3 -> 840; 4 -> 347
        5 -> intArrayOf(186, 185, 184, 187)[career]
        6 -> intArrayOf(182, 180, 181, 183)[career]
        7 -> 179
        else -> Ui.EMPTY
    }
    companion object {
        private const val OFFER = 8; private const val WANTED = 22
        /** Fills the phrases of the pages about a position. */
        fun describe(desk: Desk, career: Int, position: Int) {
            val c = desk.game.data.careers[career]; val p = c.positions[position]; val ui = desk.ui; val t = desk.texts
            ui.slots[2] = c.name; ui.slots[3] = p.name
            desk.write(4, 9, t.money(p.pay))
            ui.slots[5] = desk.types[c.place].nameText
            ui.slots[6] = desk.game.data.people[c.boss].name
            desk.write(7, 8, (0..6).filter { p.flags and (Game.SUNDAY shl it) != 0 }.joinToString(t[346]) { t[Game.DAY_NAMES[it]] })
            desk.write(8, 7, Texts.clock(p.from) + t[855] + Texts.clock(p.to))
        }
    }
}

/** After a day of work: the pay, and now and then something has happened and the player is asked what to do. */
class PayDay(desk: Desk, private val random: Random) : Screen(desk) {
    private enum class Page { PAY, QUESTION, ENDING }
    private var page = Page.PAY
    private val pay = game.finishDay()
    private var event = -1; private var ending = -1

    init { ui.marquee.clear(); desk.ask(352, 626); desk.keys(0, 8) }
    override fun input(k: Keys, ms: Int) {
        val yes = desk.yes(k); val no = desk.back(k)
        when (page) {
            Page.PAY -> if (yes || no) {
                if (random.range(0, 99) < 15) {
                    ui.marquee.clear()
                    event = game.workEvent(); page = Page.QUESTION
                    desk.ask(game.data.events[event].question, 226); desk.keys(512, 256)
                } else { closed = true; game.bringHome() }
            }
            Page.QUESTION -> if (yes || no) {
                ending = game.workEnding(event, yes); page = Page.ENDING
                desk.ask(game.data.events[event].endings[ending].text, 226); desk.keys(0, 8)
            }
            Page.ENDING -> if (yes || no) { closed = true; game.applyWorkEnding(event, ending) }
        }
    }
    override fun draw(out: Frame, scene: () -> Unit) {
        desk.prepare(this)
        scene()
        if (page == Page.PAY) { ui.slots[1] = 626; ui.slots[2] = 365; desk.write(3, 9, desk.texts.money(pay)); desk.window(out, 22) } else desk.window(out)
        desk.bar(out)
    }
}

/** Asks whether the player really leaves the job. [offended] shows how the boss takes it. */
class QuitJob(desk: Desk, private val offended: (Int) -> Unit = {}) : Screen(desk) {
    private var done = false
    init { ui.marquee.clear(); desk.ask(758, game.data.careers[game.careers[0]].positions[game.positions[0]].name); desk.keys(512, 256) }
    override fun input(k: Keys, ms: Int) {
        if (desk.back(k) || done && desk.yes(k)) closed = true
        else if (desk.yes(k)) { done = true; desk.keys(0, 8); offended(game.quitJob()); desk.ask(759, 93) }
    }
    override fun draw(out: Frame, scene: () -> Unit) { desk.prepare(this); scene(); desk.window(out); desk.bar(out) }
}
