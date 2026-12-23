package port.sims3.core

// What the pages about the player and the main menu draw alike

/** A bar of [part] (16.16) of the width: ends and a middle that is cut to the length. */
private fun Ui.bar(out: Frame, x: Int, y: Int, w: Int, part: Int, left: Int, right: Int, middle: Int, frame: Int) {
    val shown = Fixed.mul(w, part); val from = graphics.width(left, frame); val to = graphics.width(right, frame)
    out.columns(x, shown) { graphics.draw(out, left, frame, x, y); graphics.draw(out, right, frame, x + w - to, y) }
    out.columns(x + from, minOf(w - to - from, shown - from)) { graphics.draw(out, middle, frame, x + from, y) }
}
/** The height of a line of [wishRows]: a wish takes up to four lines of text. */
val Ui.wishRow get() = 3 * lineHeight + 6

class WishRow(val text: Int, val icon: Int, val frame: Int)
/** Wishes with a sign before each. [bottom] is where the last line ends. */
fun Ui.wishRows(out: Frame, x: Int, y: Int, w: Int, h: Int, list: ListView, bottom: Int = y + h, row: (Int) -> WishRow) {
    val tall = wishRow; val icon = graphics.height(682); val textX = x + icon + 9; val width = x + w - textX - 3
    fill(out, 46, x + icon + 6, y, 1, h)
    var top = y; var shown = 0
    for (i in list.first until list.count) {
        if (top >= bottom) break
        val r = row(i); val text = texts[r.text]
        val font = use(Ui.PLAIN); val lines = font.wrap(text, width); val count = lines.size - 1
        val more = if (count == 4) 4 else 0
        out.rows(top, if (top + tall > y + h) h - shown * tall else tall + 9) {
            font.drawLines(out, text, lines, textX, top + (tall shr 1) + more - (font.lineHeight * count shr 1), gap = 1)
        }
        graphics.draw(out, r.icon, r.frame, x + 3, top + (tall - icon shr 1))
        shown++
        top += tall + if (count == 4) 10 else 0
        fill(out, 46, x, top, w, 1)
    }
}
/** A box with numbered traits; -1 is an empty line. */
fun Ui.traitBox(out: Frame?, b: Box, title: Int, traits: List<Int>, data: GameData): Int {
    val line = lineHeight + 1; val h = 8 + (traits.size + 1) * line
    if (out == null) return h
    box(out, b.x, b.y, b.w, h)
    text(out, texts[title], Ui.PLAIN, b.x + 4, b.y + 4)
    var y = b.y + 5 + line
    for ((i, t) in traits.withIndex()) {
        text(out, "${i + 1}${texts[559]}", Ui.PLAIN, b.x + 4, y)
        if (t != -1) text(out, texts[data.traits[t].name], Ui.PLAIN, b.x + 16, y) else fill(out, 0, b.x + 16, y + line - 2, b.w - (b.w shr 1), 1)
        y += line
    }
    return h
}
/** Lines of 36 pixels about things: a picture, a name and how many of [Item.limit] there are. */
class ThingRow(val item: Int, val many: Int, val limit: Int, val always: Boolean)
fun Desk.thingRows(out: Frame, x: Int, y: Int, w: Int, h: Int, list: ListView, items: List<Item>, arrows: Boolean, allRun: Boolean, row: (Int) -> ThingRow) {
    val g = ui.graphics; val t = texts
    val arrowWidth = g.width(671); val arrowHeight = g.height(669)
    val nameX = x + 25; val right = x + w - 3 - arrowWidth; val middle = right - 35 - arrowWidth
    val nameWidth = middle - nameX - 2
    val left = right - 30 - arrowWidth; val end = right + arrowWidth
    var top = y
    for ((line, n) in (list.first until list.count).withIndex()) {
        if (top >= y + h) break
        val r = row(n); val i = items[r.item]; val chosen = n == list.selected
        if (chosen) {
            forms.highlight(out, x, top, w, THING, y + h, Forms.SELECTED, n == list.first)
            if (arrows) {
                val at = top + (THING - arrowHeight shr 1)
                ui.arrows(out, left, end, at)
                ui.zones[Zones.PREVIOUS, left - 15, at - 15, arrowWidth + 30] = arrowHeight + 30
                ui.zones[Zones.NEXT, end - arrowWidth - 5, at - 15, arrowWidth + 30] = arrowHeight + 30
            }
        }
        if (top < y + h - 1) ui.zones[Zones.ROWS + line, x, top, w] = THING
        g.draw(out, i.icon, 0, x + 11, top + 18)
        if (chosen || allRun) ui.marquee.draw(ui, out, line, t[i.name], Ui.PLAIN, nameX, top + 18, nameWidth, Align.MIDDLE)
        else out.columns(nameX, nameWidth) { ui.text(out, t[i.name], Ui.PLAIN, nameX, top + 18, Align.MIDDLE) }
        if (r.many > 0 || r.always) ui.text(out, "${r.many}${t[346]}${r.limit}", Ui.PLAIN, middle + (right - middle + arrowWidth + 3 shr 1), top + 18, Align.CENTER or Align.MIDDLE)
        top += THING
        ui.fill(out, Desk.LINE, x, top, w, 1)
    }
    ui.fill(out, Desk.LINE, x + 22, y, 1, h); ui.fill(out, Desk.LINE, middle, y, 1, h)
    ui.marquee.advance(25) // the long name runs faster here
}
const val THING = 36

/** The wish that has come and waits for an answer. */
fun Desk.comingWish(out: Frame?, b: Box): Int {
    val tall = ui.wishRow; val g = ui.graphics
    if (out == null) return tall + 3
    val y = b.y + 1
    val text = texts[if (game.wish == -1) NO_WISH else game.data.wishes[game.wish].text]
    val font = ui.use(Ui.PLAIN); val lines = font.wrap(text, b.w - 30)
    font.drawLines(out, text, lines, b.x + 30, y + (tall shr 1) - (font.lineHeight * (lines.size - 1) shr 1), gap = 1)
    g.draw(out, if (game.wish == -1) 359 else 709, 0, b.x + 10, y + (tall - g.height(682) shr 1))
    return tall + 3
}
private const val NO_WISH = 324

/** A window over the place: a wish has come and can be kept while there is room. */
class WishCame(desk: Desk) : Screen(desk) {
    override val overPlace get() = true
    private val room = -1 in game.keptWishes
    init { desk.forms.page.set(ui, desk.texts[if (room) 325 else 327], 192, false); desk.keys(128, 8) }
    override fun input(k: Keys, ms: Int) { if (desk.back(k)) closed = true else if (desk.yes(k)) { if (room) game.keepWish(); closed = true } }
    override fun draw(out: Frame, scene: () -> Unit) { scene(); desk.prepare(this); desk.window(out, 27); desk.bar(out) }
    override fun own(out: Frame?, element: Int, value: Int, box: Box) = if (element == 32) desk.comingWish(out, box) else 0
}
/** A window over the place: [many] of a thing have been gathered. */
class Gathered(desk: Desk, private val items: List<Item>, private val item: Int, private val many: Int) : Screen(desk) {
    override val overPlace get() = true
    init { desk.ask(if (game.bag[item].toInt() == items[item].limit) 372 else 361, 57); desk.keys(0, 8) }
    override fun input(k: Keys, ms: Int) { if (desk.yes(k)) closed = true }
    override fun draw(out: Frame, scene: () -> Unit) { scene(); desk.prepare(this); ui.slots[0] = 57; desk.window(out, 28); desk.bar(out) }
    override fun own(out: Frame?, element: Int, value: Int, box: Box): Int {
        if (element != 38) return 0
        if (out == null) return THING
        val t = desk.texts; val i = items[item]; val y = box.y + 18
        ui.graphics.draw(out, i.icon, 0, box.x + 11, y)
        ui.text(out, (if (many != 1) "$many${t[945]}" else "") + t[i.name], Ui.PLAIN, box.x + 25, y, Align.MIDDLE)
        ui.text(out, "${game.bag[item]}${t[346]}${i.limit}", Ui.PLAIN, box.x + box.w - 3, y, Align.RIGHT or Align.MIDDLE)
        return THING
    }
}

/** Seven pages about the player that go round with the left and right keys; a page about one person and one about a recipe open from them. */
class Pages(desk: Desk, private val items: List<Item>, private val recipes: List<Recipe>, private val wardrobe: Wardrobe, private val look: Look, start: Page) : Screen(desk) {
    /** In the order in which they go round; [title] is also the line of the game menu. */
    enum class Page(val title: Int) { PEOPLE(803), JOB(796), SKILLS(804), WISHES(798), NEEDS(805), CHARACTER(801), BAG(800), PERSON(803), RECIPE(800) }
    var page = start; private set
    private val data get() = game.data
    private val g get() = ui.graphics
    private val texts get() = desk.texts
    private val round = Page.entries.take(7)
    /** The line about the person that was read last, and the thing whose recipe is shown. */
    private var person = 0; private var thing = 0
    private var recipe: Recipe? = null
    private val face = Figure(g, wardrobe)
    private var faceOf = -1

    /** Those who are something to the player. */
    private val known get() = game.relations.indices.filter { game.relations[it] != 0 }
    private val carried get() = game.bag.indices.filter { game.bag[it] > 0 }
    private val wishes = game.ownWishes
    private val relationRow = g.height(743, 1) + 6
    private val needRow get() = ui.fonts[Ui.PLAIN].lineHeight + 6
    private fun widest(names: List<Int>) = names.maxOf { ui.fonts[Ui.PLAIN].width(texts[it]) }

    init { ui.marquee.clear(); go(start) }

    private fun go(to: Page) {
        when (to) {
            Page.PEOPLE -> { if (page != Page.PERSON) person = 0; list.set(known.size, relationRow, person) }
            Page.PERSON -> { person = list.selected; meet() }
            Page.WISHES -> { page(if (game.wish == -1) 326 else if (-1 !in game.keptWishes) 327 else 325); list.set(4, ui.wishRow, -1) }
            Page.NEEDS -> list.set(data.needs.size, needRow, -1)
            Page.CHARACTER -> list.set(wishes.size, ui.wishRow, -1)
            Page.BAG -> list.set(carried.size, THING, if (page == Page.RECIPE) thing else 0)
            Page.RECIPE -> { thing = list.selected; recipe = recipes.first { it.dish == carried[thing] }; list.set(recipe!!.needs.size, THING, -1) }
            else -> {}
        }
        page = to
        keys()
    }
    private fun page(text: Int) = desk.forms.page.set(ui, texts[text], 192, false)
    private fun keys() = desk.keys(4, when (page) {
        Page.PEOPLE -> if (list.count > 0) 16 else 0
        Page.WISHES -> if (game.wish != -1 && -1 in game.keptWishes) 8 else 0
        Page.BAG -> if (cookable()) 16 else 0
        else -> 0
    })
    private fun cookable() = carried.getOrNull(list.selected)?.let { items[it].has(Item.INGREDIENT) } ?: false
    private fun meet() { val who = known[person]; if (who != faceOf) { faceOf = who; face.dress(data.people[who].look) } }

    override fun input(k: Keys, ms: Int) {
        val back = desk.back(k)
        if (page == Page.PERSON) {
            val by = if (k.pressed(Keys.LEFT)) -1 else if (k.pressed(Keys.RIGHT)) 1 else 0
            if (back) go(Page.PEOPLE) else if (by != 0) { val many = known.size; person = (person + many + by) % many; meet() }
            return
        }
        if (page == Page.RECIPE) { if (back) { ui.marquee.clear(); go(Page.BAG) } else list.move(k, ms, 1); return }
        if (back) { closed = true; return }
        when (page) {
            Page.PEOPLE -> { list.move(k, ms, 1); if (list.count > 0 && desk.yes(k)) return go(Page.PERSON) }
            Page.WISHES -> { list.move(k, ms, 1); if (game.wish != -1 && -1 in game.keptWishes && desk.yes(k)) { game.keepWish(); page(328); keys() } }
            Page.NEEDS, Page.CHARACTER -> list.move(k, ms, 1)
            Page.BAG -> { if (list.move(k, ms, 1)) keys(); if (cookable() && desk.yes(k)) return go(Page.RECIPE) }
            else -> {}
        }
        val by = if (k.pressed(Keys.LEFT)) round.size - 1 else if (k.pressed(Keys.RIGHT)) 1 else return
        go(round[(page.ordinal + by) % round.size])
    }
    override fun touch(line: Int) { if (page == Page.BAG) { list.selected = list.first + line; keys() } }

    override fun draw(out: Frame, scene: () -> Unit) {
        desk.prepare(this, counted = page == Page.PEOPLE || page == Page.BAG)
        val forms = desk.forms
        when (page) {
            Page.PEOPLE -> forms.draw(out, 14)
            Page.JOB -> job(out)
            Page.SKILLS -> { ui.fill(out, 48, 0, 0, 240, 320); forms.draw(out, 19) }
            Page.WISHES -> forms.draw(out, 11)
            Page.NEEDS -> { ui.slots[1] = game.feeling; desk.write(2, 9, "${game.daysPlayed}"); desk.write(3, 8, texts.money(game.spent)); forms.draw(out, 10) }
            Page.CHARACTER -> { desk.write(1, 9, game.playerName); ui.slots[2] = data.characters[game.character].name; forms.draw(out, 18) }
            Page.BAG -> forms.draw(out, 12)
            Page.PERSON -> person(out)
            Page.RECIPE -> under(out) { ui.slots[1] = items[recipe!!.dish].name; forms.draw(out, 13, it) }
        }
        desk.bar(out)
    }
    /** A page that hangs under the title of the one it was opened from. */
    private fun under(out: Frame, page: (Int) -> Unit) {
        ui.fill(out, 48, 0, 0, 240, 320)
        page(ui.tab(out, 4, 232, texts[this.page.title]))
    }
    private fun job(out: Frame) {
        val career = game.careers[0]
        if (career != -1) {
            JobOffer.describe(desk, career, game.positions[0])
            ui.slots[9] = 632; ui.slots[10] = Ui.EMPTY; ui.slots[11] = Ui.EMPTY
            val flags = data.careers[career].positions[game.positions[0]].flags
            // what comes with the position: at most three things
            for ((i, a) in EXTRAS.filter { flags and it.first != 0 }.take(3).withIndex()) ui.slots[9 + i] = a.second
        }
        ui.slots[1] = 796
        desk.forms.draw(out, if (career == -1) 5 else 6)
    }
    private fun person(out: Frame) = under(out) {
        val who = known[person]; val of = data.people[who]
        ui.slots[1] = of.name
        val married = game.relations[who] == Game.MARRIED; val other = of.partner
        // whoever has married the player has left the one before
        if (married) { ui.slots[2] = 623; desk.write(3, 9, game.playerName) }
        else if (other == -1 || game.relations[other] == Game.MARRIED) { ui.slots[2] = Ui.EMPTY; ui.slots[3] = Ui.EMPTY }
        else { ui.slots[2] = 623; ui.slots[3] = data.people[other].name }
        ui.slots[4] = game.careers[who].let { c -> if (c == -1) 204 else data.careers[c].name }
        desk.forms.draw(out, 15, it)
        ui.tab(out, 4, 232, texts[page.title])
    }

    override fun list(out: Frame, kind: Int, x: Int, y: Int, w: Int, h: Int, list: ListView) = when (kind) {
        3 -> needs(out, x, y, w, h)
        4 -> ui.wishRows(out, x, y, w, h, list) { WishRow(data.wishes[wishes[it]].text, 682, if (game.wishesDone shr it and 1 != 0) 1 else 0) }
        5 -> desk.thingRows(out, x, y, w, h, list, items, arrows = false, allRun = false) { n -> carried[n].let { ThingRow(it, game.bag[it].toInt(), items[it].limit, false) } }
        6 -> desk.thingRows(out, x, y, w, h, list, items, arrows = false, allRun = true) { n -> recipe!!.needs[n].let { ThingRow(it, game.bag[it].toInt(), 1, true) } }
        7 -> people(out, x, y, w, h)
        8 -> ui.wishRows(out, x, y, w, h, list) { n -> game.keptWishes[n].let { if (it == -1) WishRow(NO_WISH, 359, 0) else WishRow(data.wishes[it].text, 709, 0) } }
        else -> {}
    }
    private fun needs(out: Frame, x: Int, y: Int, w: Int, h: Int) {
        val row = needRow; val name = widest(data.needs.map { it.name }); val wide = w - name - 9; val up = g.height(752) shr 1
        var top = y
        for (i in list.first until list.count) {
            if (top >= y + h) break
            ui.text(out, texts[data.needs[i].name], Ui.PLAIN, x + 3, top + (row shr 1), Align.MIDDLE)
            val v = game.needs[i]; val barX = x + name + 6; val barY = top + (row shr 1) - up
            ui.bar(out, barX, barY, wide, Game.ONE, 752, 753, 751, 0)
            ui.bar(out, barX, barY, wide, Fixed.div(v, Game.FULL), 752, 753, 751, if (v < 0x230000) 2 else 1)
            top += row
            ui.fill(out, Desk.LINE, x, top, w, 1)
        }
    }
    private fun people(out: Frame, x: Int, y: Int, w: Int, h: Int) {
        val who = known
        if (who.isEmpty()) return ui.text(out, texts[632], Ui.PLAIN, x + (w shr 1), y + 3, Align.CENTER)
        val wide = w - widest(data.people.drop(1).map { it.name }) - 9
        var top = y
        for ((line, n) in (list.first until list.count).withIndex()) {
            if (top >= y + h) break
            if (n == list.selected) desk.forms.highlight(out, x, top, w, relationRow, y + h, Forms.SELECTED, n == list.first)
            ui.text(out, texts[data.people[who[n]].name], Ui.PLAIN, x + 3, top + (relationRow shr 1), Align.MIDDLE)
            relation(out, line + 1, x + w - wide - 3, top + 3, wide, game.relations[who[n]], Game.ONE, true)
            top += relationRow
            ui.fill(out, Desk.LINE, x, top, w, 1)
        }
    }
    /** The name of a relation over a bar: a whole one for what is, one of [part] for what it may become. */
    private fun relation(out: Frame, slot: Int, x: Int, y: Int, w: Int, relation: Int, part: Int, now: Boolean) {
        val r = data.relations[relation]
        val look = if (r.flags and Relation.ENEMY != 0) 1 else if (r.flags and Relation.LIKES != 0) 3 else 2
        ui.bar(out, x, y, w + 1, Game.ONE, 743, 744, 742, if (now) look else 0)
        if (!now) ui.bar(out, x, y, w + 1, part, 743, 744, 742, look + 3)
        ui.marquee.draw(ui, out, slot, texts[r.name], if (now) Ui.BOLD else Ui.PLAIN, x + 2, y + 8, w - 3, Align.CENTER or Align.MIDDLE)
    }

    override fun own(out: Frame?, element: Int, value: Int, box: Box): Int = when (element) {
        32 -> desk.comingWish(out, box)
        33 -> ui.traitBox(out, box, 897, game.traits.toList(), data).also { if (out != null) face(out, box, it, null) }
        34 -> { if (out != null) skill(out, box, value); 2 * (ui.lineHeight + 2) }
        35 -> relations(out, box)
        36 -> {
            val who = known[person]
            ui.traitBox(out, box, 897, data.people[who].traits.map { if (game.knows(who, it)) it else -1 }, data).also { if (out != null) face(out, box, it, who) }
        }
        else -> 0
    }
    private val own = Figure(g, wardrobe).also { it.dress(look) }
    /** The face stands in the lower right corner of a box. */
    private fun face(out: Frame, b: Box, h: Int, who: Int?) = (if (who == null) own else face).drawFace(out, if (who == null) look else data.people[who].look, b.x + b.w - 20, b.y + h - 1, big = true)
    /** The name, a bar of five parts and the name of the level under it. */
    private fun skill(out: Frame, b: Box, n: Int) {
        val s = data.skills[n]; val x = b.x; val y = b.y
        val name = widest(data.skills.map { it.name })
        ui.text(out, texts[s.name], Ui.PLAIN, x, y)
        val barX = x + name + 23; val wide = b.w - name - 23; val h = g.height(745)
        fun parts(color: Int) { for (k in 1..4) ui.fill(out, color, barX + wide * k / 5, y + 1, 1, h) }
        out.color(g.colors[48]); out.drawRect(barX, y, wide - 1, h + 1)
        out.columns(barX + 1, wide - 2) { g.draw(out, 745, 0, barX + 1, y + 1) }
        parts(48)
        out.columns(barX + 1, (wide - 2) * (game.skills[n] shr 10) / 320) { g.draw(out, 746, 0, barX + 1, y + 1); parts(47) }
        ui.text(out, texts[s.levels[game.level(n)]], Ui.PLAIN, x + 6, y + ui.lineHeight + 3)
    }
    /** What the person is to the player, and how near are two things it may turn into. */
    private fun relations(out: Frame?, b: Box): Int {
        val tall = g.height(742)
        if (out != null) {
            val who = known[person]; val now = game.relations[who]
            relation(out, 0, b.x, b.y + 2, b.w, now, Game.ONE, true)
            var y = b.y + 2 + tall
            val near = data.relations[now].turns.map { it to (game.scales[who][it.scale] shr 16) }.filter { (t, v) -> t.limit > 0 && v > 0 || t.limit < 0 && v < 0 }
            for ((i, n) in near.take(2).withIndex()) {
                relation(out, 2 * i + 1, b.x, y + 2, b.w, n.first.to, Fixed.div(n.second shl 16, n.first.limit shl 16), false)
                y += 2 + tall
            }
        }
        return tall * 3 + 4
    }
    private companion object {
        val EXTRAS = listOf(16 to 627, 32 to 633, 1 to 628, 2 to 629, 4 to 630, 8 to 631)
    }
}

/**
 * A picture to remember: the camera comes to the player, then the picture is shown over falling signs until a key is pressed.
 * [person] is who it is about, for [SKILL] the number of the skill, for [WORK] whose work, 0 the career of the player. [above] and [below] are texts.
 */
class Memory(desk: Desk, val kind: Int, private val person: Int = -1, private val above: CharSequence? = null, private val below: CharSequence? = null,
    private val look: Look, private val figure: Figure, wardrobe: Wardrobe, /** moves the camera, tells when it has come */ private val arrive: (Int) -> Boolean) : Screen(desk) {
    private val g get() = ui.graphics; private val texts get() = desk.texts; private val data get() = game.data
    var coming = true; private set
    /** The long text was left before its end. */
    var skipped = false; private set
    override val overPlace get() = true
    private var time = 0
    /** The top of the own career was reached; else an old work at home is looked at. */
    val own get() = kind == WORK && person == 0
    private val career = if (kind != WORK) game.careers[0] else if (person == 0) game.careers[0] else intArrayOf(0, 2, 1, 3)[person - 1]
    private val numbers = if (kind == SUMMARY) numbers() else emptyList()
    /** They begin to turn when they were seen once. */
    private var signs: Array<AnimationPlayer>? = null
    /** Two hands: of the player and of the boss. */
    private val sheets: Array<Sheet?> = Array(g.sheets.size) { i ->
        val s = g.sheets[i]; val whose = if (kind != JOB && kind != PROMOTION) null else if (s.id == OWN_HAND) look else if (s.id == HAND_OF_BOSS) data.people[data.careers[career].boss].look else null
        if (whose == null) s else wardrobe.dress(whose, s)
    }
    private val up = AnimationPlayer(g).apply { play(760, true) }; private val down = AnimationPlayer(g).apply { play(759, true) }
    private val picture = AnimationPlayer(g).apply { if (kind == SUMMARY) play(intArrayOf(136, 139, 137, 140)[game.character], false) else if (kind == WORK) play(WORKS[career], false) }
    private val area = g.area(if (kind == SUMMARY) 138 else 142, 0)
    // the summary: its page, the first line on the screen and all lines
    private var page = 0; private var first = 0; private var lines: IntArray? = null; private var higher = false; private var lower = false
    private val arrowHeight = g.height(760) * 3 / 2
    private val fits = (area[3] - ui.fonts[Ui.BOLD].lineHeight - (arrowHeight shl 1)) / ui.fonts[Ui.PLAIN].lineHeight
    // the text about the work runs up
    private val story = if (kind == WORK) texts[STORIES[career]] else ""
    private val storyLines = ui.use(Ui.BOLD).wrap(story, area[2])
    private var run = 0
    private val runsTo = ui.font.lineHeight.let { it * (storyLines.size - 1) + it / 2 shl 16 }
    private var told = false

    init { desk.keys(if (kind == WORK) 64 else 0, 0); if (kind == SUMMARY) game.pay(2000) }

    private fun numbers(): List<List<Int>> {
        val flags = (1 until game.relations.size).map { data.relations[game.relations[it]].flags }
        return listOf(emptyList(), game.sums.toList(), listOf(flags.count { it and Relation.LIKES != 0 }, flags.count { it and Relation.LIKES == 0 && it and Relation.ENEMY != 0 }, game.kisses, game.fights),
            listOf(game.gifts, game.gamesWon, game.promotions, game.dismissals), listOf(game.daysPlayed, game.timesFainted, game.postersRead, game.timesWashed))
    }

    override fun input(k: Keys, ms: Int) {
        if (coming) return
        if (k.pressed(Keys.OK) || desk.left(k) || k.pressed(Keys.BACK)) {
            block = null
            when (kind) {
                SUMMARY -> { higher = false; lower = false; first = 0; lines = null; if (++page > 4) { page = 4; closed = true } }
                WORK -> if (told) closed = true
                else -> closed = true
            }
        }
        if (desk.back(k)) { skipped = true; closed = true }
        val all = (lines ?: return).size - 1
        if (kind != SUMMARY || all <= fits) return
        if (k.pressed(Keys.UP)) first = maxOf(0, first - 2)
        if (k.pressed(Keys.DOWN)) first = minOf(all - fits, first + 2)
    }
    override fun advance(ms: Int) {
        time += ms
        signs?.forEach { it.advance(ms) }
        up.advance(ms); down.advance(ms)
        if (coming) { if (arrive(ms)) { coming = false; if (kind != WORK) desk.keys(0, 8) }; return }
        if (kind == SUMMARY) {
            picture.advance(ms)
            val all = (lines ?: return).size - 1
            if (all > fits) { higher = first > 0; lower = first < all - fits }
        } else if (kind == WORK) {
            picture.advance(ms)
            if (run < runsTo) { run += ms * 196; if (run > runsTo) { run = runsTo; told = true; desk.keys(0, 8) } }
        }
    }

    override fun draw(out: Frame, scene: () -> Unit) {
        if (coming) { scene(); return desk.bar(out) }
        out.noClip()
        g.draw(out, 120, 0, 120, 160)
        val name = if (kind == SKILL || kind == WORK || person == -1) null else texts[data.people[person].name]
        val icon = if (game.careers[0] == -1) -1 else data.careers[game.careers[0]].icon
        when (kind) {
            END -> frame(out, 133, game.playerName, texts[369])
            WEDDING -> { fall(out, 128, 125); frame(out, 148, game.playerName, name) }
            KISS -> {
                fall(out, 125, 359); frame(out, 146, game.playerName, name)
                val other = data.people[person].look.male
                g.draw(out, 147, if (look.male) if (other) 3 else 0 else if (other) 1 else 2, 120, 160)
            }
            NIGHT -> { fall(out, 125, 132); frame(out, 154, game.playerName, name) }
            SKILL -> { val p = data.skills[person].pictures; fall(out, p[0], p[1]); frame(out, p[2]) }
            JOB -> { fall(out, 129, icon); frame(out, 134) }
            PROMOTION -> { fall(out, 129, icon); frame(out, 135) }
            DREAM -> { fall(out, 156, data.characters[game.character].picture); frame(out, 149) }
            SUMMARY -> summary(out)
            WORK -> {
                g.draw(out, 142, 0, 120, 147)
                val x = 120 + area[0]; val bottom = 147 + area[1] + area[3]
                out.inside(x, 147 + area[1], area[2], area[3]) { picture.draw(out, 120, 147) }
                out.inside(x, bottom - 30, area[2], 30) { ui.use(Ui.BOLD).drawBlock(out, story, storyLines, 120, bottom - (run shr 16), Align.CENTER) }
            }
        }
        desk.bar(out)
    }
    /** Signs of two kinds fall and sway in two columns. */
    private fun fall(out: Frame, one: Int, two: Int) {
        if (kind == SUMMARY && signs == null) signs = Array(2) { AnimationPlayer(g).apply { play(704, true) } }
        val signs = signs
        val bottom = maxOf(g.height(one), g.height(two)) + 295
        var y = -(time * 850 % 0x5A0000)
        var first = true
        if (y < -0x2D0000) { y += 0x2D0000; first = false }
        var angle = time * 125 % 411775 - Fixed.div(Fixed.mul(164709, -y), 0x2D0000)
        y = y shr 16
        fun sign(column: Int, x: Int, y: Int) {
            if (!first && kind == PROMOTION) g.draw(out, 160, 0, x, y - 15)
            if (signs != null) signs[column].draw(out, x, y) else g.draw(out, if (first) one else two, 0, x, y)
        }
        while (y < bottom) {
            sign(0, Fixed.mul(36, Fixed.cos(angle)) + 40, y)
            sign(1, Fixed.mul(36, Fixed.cos(angle + 82354)) + 200, y + 22)
            y += 45; angle += 164709; first = !first
        }
    }
    /** The picture itself with two names on it and the texts over and under it. */
    private fun frame(out: Frame, picture: Int, one: CharSequence? = null, two: CharSequence? = null) {
        val y = if (kind == END) 192 else 160
        g.draw(out, picture, 0, 120, y, use = sheets)
        for ((i, name) in listOf(one, two).withIndex()) if (name != null) g.point(picture, 0, i).let { ui.text(out, name, Ui.PLAIN, 120 + it[0], y + it[1] - 4, Align.CENTER) }
        if (kind == DREAM) g.point(picture, 0, 0).let { figure.drawFace(out, look, 120 + it[0], y + it[1], big = true) }
        val half = g.height(picture) shr 1
        if (above != null) if (kind == NIGHT || kind == PROMOTION) wave(out, above, y - half shr 1) else block(out, above, y - half shr 1)
        if (below != null) block(out, below, 295 - (295 - (y + half) shr 1))
    }
    private var block: CharSequence? = null; private var blockLines = IntArray(0)
    private fun block(out: Frame, text: CharSequence, y: Int) {
        // as in the original, the height is measured with the font used last when the text is not new
        if (text != block) { block = text; blockLines = ui.use(Ui.BOLD).wrap(text, 172) }
        val top = y - (ui.font.lineHeight * (blockLines.size - 1) shr 1)
        ui.use(Ui.BOLD).drawLines(out, text, blockLines, 120, top, Align.CENTER, gap = 1)
    }
    /** A hump runs along the line. */
    private fun wave(out: Frame, text: CharSequence, y: Int) {
        val wide = ui.width(text, Ui.BOLD)
        var at = (maxOf(0, time - waveFrom) * 20 shr 10) shl 1
        if (waveFrom < 0) { waveFrom = time; at = 0 }
        if (at > wide + 20) { waveFrom = time; at = 0 }
        var x = 120 - (wide shr 1); val from = at - 30; val to = at - 10; var gone = 0
        for (c in text) {
            val letter = c.toString()
            val lift = if (gone < from || gone > to) 0 else (Fixed.cos(Fixed.mul(411775, Fixed.div(gone - from shl 16, 0x140000)) - 205887) * 6 shr 16) + 6
            ui.text(out, letter, Ui.BOLD, x, y - lift, Align.MIDDLE)
            val w = ui.width(letter, Ui.BOLD); gone += w; x += w
        }
    }
    private var waveFrom = -1

    private fun summary(out: Frame) {
        fall(out, 704, 704)
        g.draw(out, 138, 0, 120, 147); picture.draw(out, 120, 147)
        val top = 147 + area[1]; val under = top + ui.fonts[Ui.BOLD].lineHeight
        out.inside(120 + area[0], top, area[2], area[3]) {
            ui.text(out, texts[337 + page], Ui.BOLD, 120, under, Align.CENTER or Align.BOTTOM)
            val text = Texts.fill(texts[332 + page], *numbers[page].map { "$it" }.toTypedArray())
            val font = ui.use(Ui.PLAIN); val l = font.wrap(text, area[2]).also { lines = it }
            font.drawLines(out, text, l, 120, under + arrowHeight, Align.CENTER, first, minOf(fits, l.size - 1 - first), 1)
        }
        val w = g.width(760)
        if (higher) { up.draw(out, 120, under); ui.zones[Zones.UP, 120 - (w shr 1) - 10, under - 10, w + 20] = arrowHeight + 20 }
        if (lower) { val y = top + area[3]; down.draw(out, 120, y); ui.zones[Zones.DOWN, 120 - (w shr 1) - 10, y - 10, w + 20] = arrowHeight + 20 }
    }

    companion object {
        const val END = 0; const val WEDDING = 1; const val KISS = 2; const val NIGHT = 3; const val SKILL = 4; const val JOB = 5; const val PROMOTION = 6
        const val DREAM = 7; const val SUMMARY = 8; const val WORK = 9
        private const val OWN_HAND = "event_handshake"; private const val HAND_OF_BOSS = "event_handshake_employer"
        /** By careers. */
        private val STORIES = intArrayOf(1043, 1045, 1044, 1046); private val WORKS = intArrayOf(143, 144, 141, 145)
        /** The work that stands at home, and its picture after the highest position was reached, by careers. */
        val PLACES = intArrayOf(37, 39, 38, 40); val TROPHIES = intArrayOf(33, 35, 34, 36)
    }
}
