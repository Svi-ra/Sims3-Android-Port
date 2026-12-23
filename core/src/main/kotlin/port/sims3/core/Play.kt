package port.sims3.core

/** All that is read from the files once and never changes. */
class Content(val ui: Ui, val forms: Forms, val data: GameData, val wardrobe: Wardrobe, val types: ObjectTypes, val styles: WallStyles, val items: List<Item>, val recipes: List<Recipe>,
    val houses: List<HousePlan>, /** by names of the original */ val places: Map<String, Place>, val streetTiles: Sheet, val wallTiles: Sheet)

/**
 * A life while it is played: the place on the screen, the cursor, what the player is going to do, the panel and the menus over the place.
 * [slot] is the person. A [life] goes on at home, as in the original, wherever it was left; without it a new one begins.
 */
class Play(private val content: Content, slot: Slot, private val settings: Settings, private val random: Random, life: Saved? = null) : News, Errands {
    private val ui = content.ui; private val g = ui.graphics; private val texts = ui.texts; private val data = content.data; private val types = content.types
    val game = Game(data, types, content.items, texts, random, this).apply {
        playerName = slot.name; character = slot.character; slot.traits.copyInto(traits); wishesSeen = settings.wishesGiven; wishesEver = settings.wishesDone
        if (life != null) load(life) else begin()
    }
    private val desk = Desk(ui, content.forms, game, types)
    private val look = slot.look.copy()
    private val figure = Figure(g, content.wardrobe).also { it.dress(look) }
    private val clothes = Array<Sheet?>(g.sheets.size) { i -> val s = g.sheets[i]; if (OF_PEOPLE.matches(s.id)) content.wardrobe.dress(look, s) else s }
    val home = FurnitureList(content.houses[0].furniture).also { list -> life?.get("home")?.let { list.load(it, types) } }
    /** Clothes of others, made when they are seen for the first time. */
    private val wardrobes = HashMap<Int, Array<Sheet?>>()
    override fun dress(who: Walker) {
        if (game.place == Game.Place.TOWN) return // small figures and cars there
        who.sheets = wardrobes.getOrPut(who.id) {
            val of = data.people[who.id].look
            Array(g.sheets.size) { i -> val s = g.sheets[i]; if (OF_PEOPLE.matches(s.id) && (s.id[5] == 'm') == of.male) content.wardrobe.dress(of, s) else s }
        }
    }
    /** The player goes back to the main menu. */
    var over = false; private set
    /** The player is dead, and this life is not to be saved. */
    var died = false; private set
    fun save() = Saved().also { game.save(it); it["look"] = look.values.copyOf(); it["lessons"] = lessons.sorted().toIntArray(); it["home"] = home.save() }

    // the place

    lateinit var scene: Scene; private set
    private var deeds: Deeds? = null
    lateinit var hero: Walker; private set
    private val camera = Camera(WIDTH, HEIGHT)
    private val cursor = Cursor(g)
    /** The camera shows this and not the cursor. */
    private var watched: SceneObject? = null
    /** The number of the house where the player is or was last. */
    var house = 0; private set
    /** To be done before the next step, when nobody goes through the lists of the scene. */
    private var next: (() -> Unit)? = null

    private fun builder() = SceneBuilder(g, types, content.styles, random)
    private fun show(scene: Scene, x: Int, y: Int, direction: Int, list: FurnitureList = home) {
        this.scene = scene
        scene.drawAmount = { out, money, ax, ay -> ui.text(out, texts.money(money), Ui.BOLD, ax, ay, Align.CENTER) }
        deeds = null
        val now = Deeds(game, scene, house, list, content.items, content.recipes, texts, random, this, this)
        if (list !== home) now.listOf = house
        now.host = if (game.place == Game.Place.HOUSE && house > 0) house else -1
        now.company.houseType = { content.houses[it].id }
        game.arrive()
        deeds = now
        hero = scene.putPerson(0, look, 0, x, y, direction).also { it.life = now; it.sheets = clothes; it.crystal = { out, hx, hy -> if (!died) crystal.draw(out, hx, hy) } }
        now.enter(hero)
        queue.clear(); closeMenus(); watched = null; ticker = null
        cursor.place(Ground.mapX(x, y), Ground.mapY(x, y)); cursor.stop(); cursor.choose(ANYTHING)
        camera.jump(scene.layers[0], cursor.x, cursor.y)
    }
    private fun openHouse(number: Int, fromHouse: Boolean) {
        game.place = Game.Place.HOUSE; house = number
        val plan = content.houses[number]; val list = if (number == 0) home else FurnitureList(plan.furniture)
        // puddles made there on the last visit are gone
        if (number != 0) for (i in plan.furniture.size until list.size) game.forgetThing(number, i)
        val built = builder().house(plan, content.streetTiles, content.wallTiles, list, KeptThings(game, number, this), number == 0) { game.bought(it) }
        // hidden things show where people come in: at home inside, else from the street
        val from = plan.furniture.first { it.type == if (number == 0 || fromHouse) INSIDE else STREET }
        show(built, Grid.middle(from.x), Grid.middle(from.y), from.direction, list)
        company.fillHouse(number == 0 || fromHouse)
    }
    private val company get() = deeds!!.company
    /** The street, where the player is with somebody met in the town: the places of both there, x and y, and who it is. */
    private var met: IntArray? = null
    private fun openStreet(person: Walker) {
        met = intArrayOf(hero.x, hero.y, person.x, person.y, person.id)
        openDistrict(STREETSIDE)
    }
    private fun openDistrict(map: Int, at: Int = STREET) {
        game.place = Game.Place.BUILDING; game.map = map
        val built = builder().district(content.places.getValue(DISTRICTS.getValue(map)), KeptThings(game, 0, this))
        val from = built.objects.first { it.type == at }
        val (x, y) = if (at == STREET) from.x to from.y else spotOf(built, from)
        show(built, x, y, 3)
        if (map == STREETSIDE) return company.meetInStreet(met!![4])?.let(::ask) ?: Unit
        company.fillDistrict()
        if (settings.switches[TEACHING] == true) WELCOME[map]?.let { lesson(it[0], it[1], it[2]) }
    }
    private fun openTown() {
        val back = met.takeIf { game.place == Game.Place.BUILDING && game.map == STREETSIDE }
        val at = if (back != null) -1 else if (game.place == Game.Place.BUILDING) ENTRANCES.entries.first { it.value == game.map }.key else content.houses[house].id
        game.place = Game.Place.TOWN
        val built = builder().town(content.places.getValue("macromap"))
        if (back != null) { show(built, back[0], back[1], 0); company.back(back[4], back[2], back[3]) }
        else { val (x, y) = spotOf(built, built.objects.first { it.type == at }); show(built, x, y, 0) }
        lesson(2, 926, 927)
    }
    private fun spotOf(scene: Scene, o: SceneObject) = o.standing(scene.grid) ?: (o.x to o.y)

    // the screen goes dark, something happens, and it is light again

    private var fading = LIGHT; private var dark = 0; private var pauseInDark = 0
    private var inDark: () -> Unit = {}; private var afterDark: () -> Unit = {}
    private fun darken(after: () -> Unit = {}, action: () -> Unit) { closeMenus(); fading = CLOSING; dark = 0; inDark = action; afterDark = after }
    private fun fade(keys: Keys, ms: Int) {
        val hurry = keys.pressed(Keys.BACK)
        when (fading) {
            CLOSING -> if (dark == 1000) { fading = DARK; pauseInDark = 0; inDark() } else dark = if (hurry) 1000 else minOf(dark + ms * 2, 1000)
            DARK -> { pauseInDark += ms; if (pauseInDark >= 250) fading = OPENING }
            OPENING -> if (dark == 0) { fading = LIGHT; afterDark() } else dark = if (hurry) 0 else maxOf(dark - ms * 2, 0)
        }
    }
    private fun pass(minutes: Int) = game.advance(minutes * 1000)
    private fun travel(minutes: Int, open: () -> Unit) = darken { open(); if (minutes > 0) pass(minutes) }
    private fun goHome() = travel(25) { openHouse(0, false) }
    private fun goToTown(minutes: Int) = travel(minutes) { openTown() }
    private fun goToWork() = darken {
        val career = game.careers[0]
        openDistrict(CAREERS[career], data.careers[career].place)
        deeds!!.begin(hero, Walker.WORK, scene.objects.first { it.type == data.careers[career].place })
    }

    /** Set when the hours can go by; waits until the screen is light. */
    private var skipping = false
    private fun skip() {
        skipping = false
        val action = hero.task.action
        val paid = action == Walker.WORK
        darken({ if (paid) open(PayDay(desk, random)) }) {
            when (action) {
                Walker.WORK -> { game.atWork = true; game.work(); game.atWork = false; hero.next() }
                SLEEP -> deeds!!.sleepUntil(hero.left - 15)
                FALL_ASLEEP -> {
                    // in a district the player is left to sleep where he or she is, from other places somebody brings the player home
                    if (game.place != Game.Place.BUILDING || game.map == STREETSIDE) if (game.place != Game.Place.HOUSE || house != 0) openHouse(0, false)
                    pass(120)
                    company.goToBed(hero); company.afterFaint()
                }
            }
        }
    }

    // what the player is going to do: the first is being done now

    private class Plan(val action: Int, val target: SceneObject?, val p: Int, val q: Int)
    private val queue = ArrayList<Plan>()
    private fun idle() = data.actions[hero.task.action].flags and Action.CAN_BE_LEFT != 0
    private fun hidden(action: Int) = data.actions[action].flags and NOT_LISTED != 0
    private fun start(plan: Plan) = deeds!!.act( plan.action, plan.target, plan.p, plan.q)
    private fun plan(action: Int, target: SceneObject?, p: Int = 0, q: Int = 0) {
        company.told()
        val plan = Plan(action, target, p, q)
        if (idle()) return start(plan)
        if (queue.size == 3) queue[2] = plan else queue += plan
    }
    private fun advanceQueue() {
        if (queue.isNotEmpty()) {
            if (idle()) { queue.removeAt(0); queue.firstOrNull()?.let { start(it) } }
            else if (queue[0].action != hero.task.action && !hidden(hero.task.action)) queue[0] = Plan(hero.task.action, hero.target, 0, 0)
        } else if (!hidden(hero.task.action)) queue += Plan(hero.task.action, hero.target, 0, 0)
    }
    /** It may have begun or ended while the menu was open. */
    private fun cancel(plan: Plan) { company.told(); val at = queue.indexOf(plan); if (at == 0) hero.interrupt() else if (at > 0) queue.removeAt(at) }

    // what can be done with a thing

    private class Choice(val name: Int, val action: () -> Unit)
    private class Choices(val title: Int, val list: List<Choice>, val look: Int, val wide: Int = 192) { val menu = Menu(title, IntArray(list.size) { list[it].name }) }
    /** Menus one over another: "back" closes the last. */
    private val menus = ArrayList<Choices>()
    private var pressedRow = -1
    private fun closeMenus() { deeds?.company?.asked = null; if (menus.isNotEmpty()) { menus.clear(); ui.marquee.clear() } }
    private fun openMenu(of: Choices) { ui.marquee.clear(); menus += of }

    private fun allowed(o: SceneObject, action: Int): Boolean {
        val f = data.actions[action].flags; val careers = game.careers
        val mine = careers[0] != -1 && data.careers[careers[0]].place == o.type
        fun level(skill: Int) = game.level(skill) >= 1
        return !(f and 1 != 0 || f and 0xF000000 != 0 ||
            f and 32 != 0 && !o.marked(SceneObject.ON) || f and 64 != 0 && o.marked(SceneObject.ON) ||
            f and 128 != 0 && !o.plotEmpty || f and 256 != 0 && !o.plotRipe ||
            f and 512 != 0 && o.marked(SceneObject.BROKEN) || f and 1024 != 0 && o.marked(SceneObject.DIRTY) ||
            f and 4096 != 0 && !mine || f and 8192 != 0 && !game.canGoToWork(o.type) || f and 2048 != 0 && mine ||
            f and 0x20000 != 0 && house != 0 || f and 0x10000 != 0 && house == 0) && when (action) {
            137 -> !o.marked(SceneObject.MUSIC_1); 138 -> !o.marked(SceneObject.MUSIC_2)
            159 -> level(0); 160 -> level(2); 161 -> level(1); 162 -> level(3)
            Deeds.ENTER -> !game.marked(0, Game.INVITED) && house != 0
            Deeds.KNOCK -> scene.grid[Grid.cell(hero.x), Grid.cell(hero.y)] and Grid.ROOM == 0
            else -> true
        }
    }
    private fun choices(o: SceneObject): Choices {
        val title = o.of.nameText
        val planned = queue.firstOrNull { it.target === o }
        if (planned != null && planned.action != Company.LISTEN) return Choices(title, listOf(Choice(CANCEL) { cancel(planned); closeMenus() }), Menu.RIGHT)
        if (o is Walker) return talk(o)
        val list = ArrayList<Choice>()
        fun add(action: Int) { list += Choice(data.actions[action].name) { choose(action, o) } }
        if (o.has(ObjectType.BREAKS) && o.marked(SceneObject.BROKEN)) add(118)
        if (o.has(ObjectType.GETS_DIRTY) && o.marked(SceneObject.DIRTY)) add(117)
        if (!o.timed) for (a in o.of.actions) if (allowed(o, a)) add(a)
        if (o.has(GO_TO) && (hero.seat !== o || game.place == Game.Place.TOWN)) add(Deeds.GO)
        if (list.isEmpty()) list += Choice(NOTHING) { closeMenus() }
        return Choices(title, list, Menu.RIGHT)
    }
    /** What can be said to somebody: things of one kind have a menu of their own when there are several. */
    private fun talk(who: Walker): Choices {
        val can = company.choices(who)
        fun choice(action: Int) = Choice(data.actions[action].name) { closeMenus(); plan(action, who) }
        val list = ArrayList<Choice>(); val kinds = HashSet<Int>()
        for (action in can) {
            val kind = data.actions[action].label; val same = can.filter { data.actions[it].label == kind }
            if (kind == Ui.EMPTY || same.size < 2) list += choice(action)
            else if (kinds.add(kind)) list += Choice(kind) { openMenu(Choices(kind, same.map(::choice), Menu.LEFT)) }
        }
        if (list.isEmpty()) list += Choice(NOTHING) { closeMenus() }
        return Choices(data.people[who.id].name, list, Menu.LEFT)
    }
    /** The menu of a thing or a person, who waits for what is chosen. */
    private fun ask(o: SceneObject) { cursor.stop(); game.talkTo(-1); openMenu(choices(o)); company.asked = o }
    private fun choose(action: Int, o: SceneObject) {
        /** Asks once more: what to plant, to cook or whom to call. */
        fun more(numbers: List<Pair<Int, Int>>, none: Int, title: Int) {
            if (numbers.isEmpty()) { closeMenus(); tell(none, title) }
            else openMenu(Choices(data.actions[action].name, numbers.map { (name, p) -> Choice(name) { closeMenus(); plan(action, o, p) } }, Menu.RIGHT))
        }
        when (action) {
            119 -> more(content.items.indices.filter { game.bag[it] > 0 && content.items[it].has(SEEDS) }.map { content.items[it].name to it }, 514, 536)
            Deeds.DINE -> more(content.recipes.indices.filter { game.bag[content.recipes[it].dish] > 0 }.map { content.items[content.recipes[it].dish].name to it }, 513, 535)
            Company.CHAT, Company.INVITE -> more(company.known().map { data.people[it].name to it }, 511, 532)
            else -> { closeMenus(); plan(action, o) }
        }
    }

    private fun gameMenu(): Choices {
        val list = ArrayList<Choice>()
        fun add(name: Int, action: () -> Unit) { list += Choice(name) { closeMenus(); action() } }
        queue.lastOrNull()?.let { last -> add(CANCEL) { cancel(last) } }
        when (game.place) {
            Game.Place.HOUSE -> {
                if (game.canGoToWork()) add(53) { goToWork() }
                add(52) { goToTown(25) }
                if (house == 0) add(794) { open(Catalogue(desk, Furnishing(scene, home), scene, cursor, 0, ::sold).also { it.look() }) }
            }
            Game.Place.BUILDING -> { if (game.canGoToWork()) add(53) { goToWork() }; add(52) { goToTown(25) } }
            Game.Place.TOWN -> { if (game.canGoToWork()) add(53) { goToWork() }; add(50) { goHome() }; add(802) { openGuide() } }
        }
        for (page in Pages.Page.entries.take(7).sortedBy { ORDER.indexOf(it.title) }) add(page.title) { open(Pages(desk, content.items, content.recipes, content.wardrobe, look, page)) }
        return Choices(458, list, Menu.FRAMED, 225)
    }
    private fun pauseMenu() = Choices(625, listOf(Choice(779) { closeMenus() }, Choice(760) { closeMenus(); messages.add(0, Message(texts[761], 760, true) { over = true }) }), Menu.FRAMED, 225)
    private val stopped get() = menus.isNotEmpty() && menus.last().look == Menu.FRAMED

    // the way to the places that were visited, shown over the map of the town

    private class Guide(val places: List<SceneObject>) { var at = 0 }
    private var guide: Guide? = null
    private val back = AnimationPlayer(g).apply { play(674, true) }; private val forth = AnimationPlayer(g).apply { play(676, true) }
    private fun openGuide() {
        val places = types.types.indices.filter(game::hasVisited).mapNotNull { type -> scene.objects.firstOrNull { it.type == type } }
        if (places.isEmpty()) return
        watched = null; cursor.stop(); cursor.attach(places[0]); guide = Guide(places)
    }
    private fun stepGuide(of: Guide, k: Keys) {
        desk.keys(4, 16)
        if (desk.back(k)) { guide = null; return }
        if (desk.yes(k)) { guide = null; return act() }
        val by = if (k.pressed(Keys.LEFT)) -1 else if (k.pressed(Keys.RIGHT)) 1 else return
        of.at = (of.at + by + of.places.size) % of.places.size
        cursor.attach(of.places[of.at])
        if (by < 0) back.play(675, false, true) else forth.play(677, false, true)
    }
    private fun draw(out: Frame, of: Guide) {
        val o = of.places[of.at]
        val px = (cursor.goalX - camera.x shr 16) + WIDTH / 2; val py = (cursor.goalY - camera.y shr 16) + HEIGHT / 2
        g.draw(out, 741, 0, px, py)
        g.point(741, 0, 0).let { ui.text(out, "${of.at + 1}", Ui.BOLD, px + it[0], py + it[1], Align.CENTER or Align.BOTTOM) }
        val tall = g.height(700); val side = g.width(700, 3); val wide = g.width(674); val high = g.height(674)
        ui.frame(out, 0, 0, WIDTH, HEIGHT, 700, -1)
        ui.text(out, texts[802], Ui.BOLD, WIDTH / 2, tall shr 1, Align.CENTER or Align.MIDDLE)
        ui.text(out, "${of.at + 1}${texts[559]}${if (o.has(NAMED) && o.of.nameText != Ui.EMPTY) texts[o.of.nameText] else ""}", Ui.PLAIN, WIDTH / 2, HEIGHT - (tall shr 1), Align.CENTER or Align.MIDDLE)
        val y = HEIGHT - high - tall - 3; val left = side + 3; val right = 237 - wide - side
        back.draw(out, left, y); forth.draw(out, right + wide + 1, y)
        ui.zones[Zones.PREVIOUS, left - 5, y - 5, wide + 10] = high + 10
        ui.zones[Zones.NEXT, right - 5, y - 5, wide + 10] = high + 10
    }

    // windows and screens

    private class Message(val text: CharSequence, val title: Int, val question: Boolean = false, val then: () -> Unit = {}) { var shown = false; var long = false }
    private val messages = ArrayList<Message>()
    private var screen: Screen? = null
    private var wishCame = false
    /** Pictures to remember, shown one after another when no window is open. */
    private val memories = ArrayList<() -> Memory>()
    private fun remember(kind: Int, person: Int = -1, above: CharSequence? = null, below: CharSequence? = null) {
        memories += { Memory(desk, kind, person, above, below, look, figure, content.wardrobe, { ms -> follow(ms); camera.arrived }) }
    }
    private fun showMemory() { game.pause(); closeMenus(); guide = null; cursor.stop(); ui.marquee.clear(); screen = memories.removeAt(0)() }
    private fun after(m: Memory) {
        when (m.kind) {
            Memory.END -> over = true
            // ten of such things in a day are too many
            Memory.NIGHT -> if (game.playMinigame()) died(Texts.fill(texts[817], game.playerName))
            Memory.PROMOTION -> if (game.positions[0] == data.careers[game.careers[0]].positions.size - 1) remember(Memory.WORK, 0)
            Memory.WORK -> if (m.own) {
                val career = game.careers[0]
                home.finishWork(career) { was, now ->
                    game.forgetThing(0, was)
                    if (game.place == Game.Place.HOUSE && house == 0) scene.objects.firstOrNull { it.number == was && it.type == Memory.PLACES[career] }?.let { o ->
                        o.remove(); scene.put(Memory.TROPHIES[career], o.x, o.y, o.direction, number = now)
                    }
                }
                tell(if (m.skipped) 1057 else 1058, 1056)
            }
        }
    }
    private val lessons = HashSet<Int>().also { set -> life?.get("lessons")?.let { set += it.toList() } }
    private fun tell(text: Int, title: Int) = message(texts[text], title)
    private fun open(s: Screen) { closeMenus(); guide = null; watched = null; screen = s }
    private fun sold(o: SceneObject) { hero.reserve(null); queue.filter { it.target === o }.forEach(::cancel) }

    /** The menu of a piece of furniture, while the player arranges the house. */
    private fun furnitureMenu(c: Catalogue, o: SceneObject): Choices {
        val f = Furnishing(scene, home); val list = ArrayList<Choice>()
        fun add(name: Int, action: () -> Unit) { list += Choice(name) { closeMenus(); action() } }
        if (f.inUse(o)) add(64) {} else {
            if (f.canTurn(o)) add(99) { c.turn() }
            if (f.canMove(o)) add(86) { c.move() }
            if (f.canSell(o)) add(101) { c.sell() }
        }
        if (list.isEmpty()) add(NOTHING) {}
        return Choices(o.of.nameText, list, Menu.RIGHT)
    }

    // steps

    fun step(keys: Keys, ms: Int) {
        next?.let { next = null; it() }
        val s = screen
        if (s != null) return stepScreen(s, keys, ms)
        desk.begin()
        val message = messages.firstOrNull()
        when {
            fading != LIGHT -> { desk.keys(0, 0); fade(keys, ms); tick(ms) }
            message != null -> stepMessage(message, keys, ms)
            memories.isNotEmpty() -> { showMemory(); return stepScreen(screen!!, NO_KEYS, ms) }
            menus.isNotEmpty() -> { stepMenu(keys); if (!stopped) tick(ms) }
            guide != null -> { stepGuide(guide!!, keys); if (menus.isEmpty()) tick(ms) }
            else -> stepPlace(keys, ms)
        }
        if (screen == null) desk.advance(ms)
    }
    private fun stepMessage(m: Message, k: Keys, ms: Int) {
        if (!m.shown) { closeMenus(); guide = null; cursor.stop(); ui.marquee.clear(); desk.prepare(NoContent); desk.ask(m.text, m.title); m.shown = true
            // a long text gets the whole height and a scroll bar, as the help in the main menu does
            m.long = content.forms.page.size > SHORT
            if (m.long) content.forms.page.set(ui, m.text, 216 * 17 / 20 - ui.scrollBarWidth, false)
            content.forms.page.top = 0 }
        if (m.question) desk.keys(512, 256) else desk.keys(0, 8)
        content.forms.page.move(ui, k, ms)
        val yes = desk.yes(k); val no = desk.back(k)
        if (yes || no) { messages.remove(m); if (yes || !m.question) m.then() }
    }
    private fun stepMenu(k: Keys) {
        val m = menus.last()
        desk.keys(4, 16)
        if (desk.back(k)) { if (menus.size == 1) closeMenus() else { menus.removeAt(menus.size - 1); ui.marquee.clear() } }
        else if (desk.yes(k)) m.list[m.menu.selected].action()
        else if (m.menu.moveDown(k)) ui.marquee.restart()
    }
    private fun stepScreen(s: Screen, keys: Keys, ms: Int) {
        if (s is Minigame) return stepMinigame(s, keys, ms)
        if (menus.isNotEmpty()) { desk.begin(); stepMenu(keys); cursor.stop(); cursor.advance(ms, scene); desk.advance(ms); if (menus.isEmpty()) desk.keys(4, 16) }
        else {
            val arranging = s is Catalogue && s.page == Catalogue.Page.LOOK
            s.step(keys, ms)
            if (arranging && !s.closed && desk.yes(keys) && cursor.arrived) cursor.target?.let { openMenu(furnitureMenu(s as Catalogue, it)) }
        }
        val placing = s is Catalogue && s.page != Catalogue.Page.LIST
        if (placing) follow(ms)
        if (!s.closed) return
        screen = null; menus.clear(); ui.marquee.clear(); cursor.choose(ANYTHING)
        if (s is Memory) after(s)
        // from a page the player comes back to its line of the menu
        if (s is Pages) gameMenu().let { m -> openMenu(m); m.menu.selected = m.list.indexOfFirst { it.name == s.page.title } }
    }
    /** The help and the menu of the pause lie over the minigame, which stands meanwhile. */
    private fun stepMinigame(s: Minigame, k: Keys, ms: Int) {
        val message = messages.firstOrNull()
        if (message != null || menus.isNotEmpty()) {
            desk.begin()
            if (message != null) stepMessage(message, k, ms) else stepMenu(k)
            desk.advance(ms)
            if (messages.isEmpty() && menus.isEmpty()) s.goOn()
            return
        }
        if (desk.back(k)) { desk.begin(); return openMenu(pauseMenu()) }
        s.step(k, ms)
        if (!s.closed) return
        screen = null; ui.marquee.clear(); cursor.choose(ANYTHING)
        deeds!!.played(playing, playedAt, s.result!!)
        if (playedAt?.gone == false) cursor.attach(playedAt)
        playedAt = null
    }
    private fun stepPlace(k: Keys, ms: Int) {
        desk.keys(1, 1024)
        if (skipping) { skip(); return }
        if (game.dreamCameTrue && !game.wentOn) { game.wentOn = true; return remember(Memory.DREAM, -1, texts[data.characters[game.character].name], texts[643]) }
        if (game.allReached && !game.rewarded) { game.allReached = false; game.rewarded = true; messages += Message(texts[502], 251) { remember(Memory.SUMMARY) }; return }
        if (wishCame) { wishCame = false; if (game.wish != -1) return open(WishCame(desk)) }
        if (desk.back(k)) return openMenu(pauseMenu())
        if (desk.left(k)) return openMenu(gameMenu())
        cursor.steer(k, false)
        if (k.held(MOVES)) watched = null
        if (k.pressed(Keys.OK)) act()
        tick(ms)
    }
    /** The middle key: the menu of the thing under the cursor, or a walk there. */
    private fun act() {
        watched = null
        if (!cursor.arrived && cursor.gliding) return
        val o = cursor.target
        if (o != null) { if (o !== hero) ask(o) else if (game.place == Game.Place.TOWN) openGuide(); return }
        val x = Ground.x(cursor.x, cursor.y); val y = Ground.y(cursor.x, cursor.y)
        if (scene.grid.free(Grid.cell(x), Grid.cell(y))) plan(Deeds.GO, null, x, y)
    }
    private fun follow(ms: Int) {
        val at = watched
        var x = at?.pointX() ?: cursor.goalX; val y = at?.pointY() ?: cursor.goalY
        // the menu of a person is on the left, that of a thing on the right
        if (at == null && menus.isNotEmpty() && !stopped) x += if (menus.last().look and Menu.LEFT != 0) -(WIDTH shl 14) else WIDTH shl 14
        val fromX = camera.x; val fromY = camera.y
        camera.follow(scene.layers[0], x, y, ms, guide != null)
        if (at != null) cursor.shift(camera.x - fromX, camera.y - fromY)
    }
    private fun tick(ms: Int) {
        company.ownWill = settings.switches[OWN_WILL] == true
        if (fading == LIGHT) deeds!!.advance(ms, menus.isNotEmpty()) else scene.advance(ms)
        if (menus.isNotEmpty() || fading != LIGHT) cursor.stop()
        cursor.advance(ms, scene)
        if (cursor.target?.gone == true) cursor.attach(null)
        follow(ms); ticker?.advance(ms)
        clock.play(if (stopped) CLOCK_STANDS else if (game.hurry) CLOCK_RUNS else CLOCK_GOES, true); clock.advance(ms)
        back.advance(ms); forth.advance(ms); if (!back.playing) back.play(674, true); if (!forth.playing) forth.play(676, true)
        if (!stopped) { good.advance(ms); bad.advance(ms); crystal.advance(ms) }
        for (i in wishes.indices) { wishes[i].advance(ms); if (!wishes[i].playing && (wishes[i].animation == WISH_KEPT || game.keptWishes[i] != -1)) wishes[i].play(WISH, true) }
        val feeling = game.feelingStrength; val rest = feeling - shownFeeling
        val by = rest / 256 * ms / 2
        shownFeeling += if (kotlin.math.abs(by) >= kotlin.math.abs(rest) || by == 0) rest else by
        if (fading != LIGHT) return
        if (!hero.task.steps.contains(LEAVE)) {
            val work = game.workTime(0)
            if (ticker == null) if (work and 1 != 0) line(texts[330]) else if (work and 2 != 0) line(texts[422])
        } else if (hero.task.action == Walker.WORK) ticker = null
        advanceQueue()
    }

    /** For checks: what takes the screen now. */
    val shown get() = screen?.takeIf { it !is Minigame || messages.isEmpty() && menus.isEmpty() }?.let { it::class.java.simpleName } ?: if (fading != LIGHT) "dark" else if (messages.isNotEmpty()) "message" else if (guide != null) "guide" else if (menus.isNotEmpty()) "menu" else ""

    /** For checks: the page about the player or the kind of the picture that is shown, and where the guide is. */
    val page get() = (screen as? Pages)?.page; val picture get() = (screen as? Memory)?.kind ?: -1; val guided get() = guide?.let { it.places[it.at] }
    /** For checks: the names in the open menu, the minigame that is on, also under a window, and the text of the window. */
    val lines get() = menus.lastOrNull()?.list?.map { it.name } ?: emptyList()
    val minigame get() = screen as? Minigame
    val said get() = messages.firstOrNull()?.text?.toString()

    /** For checks: where a thing is on the screen now. */
    fun onScreen(o: SceneObject) = (o.pointX() - camera.x shr 16) + WIDTH / 2 to (o.pointY() - camera.y shr 16) + HEIGHT / 2

    // touches

    fun press(x: Int, y: Int): Touch {
        pressedRow = -1
        val s = screen
        val touch = desk.press(x, y) { row -> if (menus.isNotEmpty()) row(row) else s?.touch(row) }
        if (touch.held != 0 || y >= HEIGHT || menus.isNotEmpty() || guide != null || messages.isNotEmpty() || fading != LIGHT || !::scene.isInitialized) return touch
        if (s != null && !(s is Catalogue && s.page in ON_MAP)) return touch
        val there = cursor.touch(scene, camera.x + (x - WIDTH / 2 shl 16), camera.y + (y - HEIGHT / 2 shl 16))
        watched = null
        return if (there) Touch(Keys.OK, Keys.OK) else touch
    }
    private fun row(row: Int) { val m = menus.last().menu; if (m.selected == row) pressedRow = row else if (row < m.size) { m.selected = row; ui.marquee.restart() } }
    fun drag(y: Int) = if (screen is Minigame && messages.isEmpty() && menus.isEmpty()) Touch(0, 0) else if (screen != null || menus.isNotEmpty()) desk.drag(y) else Touch(0, 0)
    fun release(): Touch { val t = desk.release(); val open = pressedRow != -1 && menus.lastOrNull()?.menu?.selected == pressedRow; pressedRow = -1; return if (open) Touch(0, Keys.OK) else t }

    // pictures

    private class Ticker(val text: CharSequence, val width: Int) {
        var time = 0; var shift = 0
        val over get() = shift > width + 5 shl 16
        fun advance(ms: Int) { time += ms; if (time > 2000) shift += ms * 3276 }
    }
    private var ticker: Ticker? = null
        get() { if (field?.over == true) field = null; return field }
    private val clock = AnimationPlayer(g).apply { play(CLOCK_GOES, true) }
    private val good = AnimationPlayer(g).apply { play(725, true) }
    private val bad = AnimationPlayer(g).apply { play(724, true) }
    private val crystal = AnimationPlayer(g).apply { play(702, true) }
    private val wishes = Array(4) { AnimationPlayer(g) }
    private var shownFeeling = 0

    fun draw(out: Frame) {
        out.noClip()
        val s = screen
        if (s is Minigame) {
            s.draw(out) {}
            if (messages.isNotEmpty() || menus.isNotEmpty()) { ui.zones.clear(); windows(out); desk.bar(out) }
            return
        }
        if (s != null) {
            s.draw(out) { place(out, !s.overPlace, s !is Memory) }
            if (menus.isNotEmpty()) menu(out, menus.last())
            return
        }
        place(out, false)
        windows(out)
        desk.bar(out)
    }
    private fun windows(out: Frame) {
        val m = messages.firstOrNull()
        if (m != null && m.shown && fading == LIGHT) desk.window(out, if (m.long) LONG_TEXT else Desk.QUESTION)
        else menus.lastOrNull()?.let { if (it.look == Menu.FRAMED) ui.shade(out); menu(out, it) }
    }
    private fun menu(out: Frame, m: Choices) = m.menu.draw(ui, out, m.look, m.wide)
    private fun place(out: Frame, arranging: Boolean, pointed: Boolean = true) {
        scene.draw(out, camera.x, camera.y, 0, 0, WIDTH, HEIGHT)
        val guide = guide
        if (guide == null) { if (!arranging) plans(out); time(out) }
        if (dark > 0) { val h = (dark * HEIGHT / 1000 shr 1) + 1; out.color(0); out.fillRect(0, 0, WIDTH, h); out.fillRect(0, HEIGHT - h, WIDTH, h) }
        else if (guide != null) draw(out, guide)
        else if (pointed && (menus.isEmpty() || stopped)) {
            out.clip(0, 0, WIDTH, HEIGHT)
            cursor.draw(ui, out, WIDTH / 2 - (camera.x shr 16), HEIGHT / 2 - (camera.y shr 16), cursor.target?.let(::nameOf))
            out.noClip()
        }
        panel(out, arranging)
    }
    private fun nameOf(o: SceneObject): CharSequence? = when {
        o === hero -> game.playerName
        o is Walker -> texts[data.people[o.id].name]
        o.has(OF_SOMEBODY) -> data.houseName(texts, content.houses.indexOfFirst { it.id == o.type }, game.playerName) { game.home(it) }
        o.has(NAMED) && o.of.nameText != Ui.EMPTY -> texts[o.of.nameText]
        else -> null
    }
    /** What the player is going to do, in the corner. */
    private fun plans(out: Frame) {
        val first = g.width(7); val other = g.width(8)
        var x = 5 + (other shr 1); val y = 3 + (other shr 1)
        for ((i, p) in queue.withIndex()) {
            g.draw(out, if (i == 0) 7 else 8, 0, x, y)
            val icon = if (p.action == Deeds.GO) 5 else p.target?.of?.icon ?: ObjectType.NO_ANIMATION
            if (icon != ObjectType.NO_ANIMATION) g.draw(out, icon, 0, x, y)
            x += (if (i == 0) first else other) + 2
        }
    }
    private fun time(out: Frame) {
        g.draw(out, 716, 0, WIDTH, 0)
        val hour = g.point(716, 0, 0); val day = g.point(716, 0, 1); val sign = g.point(716, 0, if (stopped || screen != null) 2 else if (game.hurry) 4 else 3)
        ui.text(out, Texts.clock(game.minuteOfDay), 2, WIDTH + hour[0] + 1, hour[1], Align.RIGHT)
        ui.text(out, texts[Game.DAY_NAMES[game.dayOfWeek]], 2, WIDTH + day[0] + 1, day[1])
        clock.draw(out, WIDTH + sign[0], sign[1])
    }
    private fun panel(out: Frame, arranging: Boolean) {
        val line = ticker; val tall = g.height(755)
        if (!arranging && guide == null) {
            var y = HEIGHT - if (line != null) tall else 0
            for (mood in game.moods) {
                if (mood == -1) continue
                val name = texts[data.moods[mood].name]; val h = ui.lineHeight
                val x = 6 + g.width(bad.animation, bad.frame)
                ui.fill(out, 47, 0, y - h, ui.width(name, Ui.PLAIN) + x + 3, h)
                (if (data.moods[mood].kind and 1 == 0) bad else good).draw(out, 3, y)
                ui.text(out, name, Ui.PLAIN, x, y - h)
                y -= h
            }
        }
        g.draw(out, 708, 0, 120, 295)
        if (line != null) {
            val at = g.point(755, 0, 0); val y = HEIGHT - tall
            g.draw(out, 755, 0, 0, y)
            if (line.time >= 1000 || line.time and 511 <= 255) ui.text(out, line.text, Ui.BOLD, at[0] - (line.shift shr 16), y + at[1])
        }
        val kept = g.area(708, 0); val needs = g.area(708, 1)
        for (i in wishes.indices) if (wishes[i].playing) wishes[i].draw(out, 120 + kept[0] + i * (g.width(WISH) + 3), 295 + kept[1])
        // the needs that want something from the right, then those that are full
        val wide = g.width(data.needs[0].whenLow); val from = 120 + needs[0] - (wide shr 1)
        var x = from + needs[2]; val y = 295 + needs[1] + (needs[3] shr 1)
        for (full in 0..1) for ((i, n) in data.needs.withIndex()) {
            if (x <= from || if (full == 0) game.needs[i] >= 0x230000 else game.needs[i] <= 0x410000) continue
            g.draw(out, if (full == 0) n.whenLow else n.whenHigh, 0, x, y); x -= wide
        }
        g.draw(out, 707, 0, 120, 295)
        val sad = shownFeeling < 0; val width = g.width(705) * minOf(100, kotlin.math.abs(shownFeeling shr 16)) / 100
        out.columns(120 - if (sad) width else 0, width) { g.draw(out, if (sad) 706 else 705, 0, 120, 295) }
        figure.drawFace(out, look, 120, 295)
    }

    // news

    override fun message(text: CharSequence, title: Int, picture: Int) {
        messages += Message(text, title) {
            when (picture) {
                1 -> goToTown(25)
                2 -> if (hero.task.action == Walker.WORK) hero.interrupt()
                3 -> remember(Memory.JOB, -1, texts[947]); 4 -> remember(Memory.PROMOTION, -1, texts[496])
                6 -> lesson(30, 1031, 1030); 7 -> lesson(29, 1029, 1028)
            }
        }
    }
    override fun line(text: CharSequence) { ticker = Ticker(text, ui.width(text, Ui.BOLD)) }
    override fun lesson(number: Int, title: Int, text: Int) { if (settings.switches[TEACHING] == true && lessons.add(number)) tell(text, title) }
    override fun moodCame(mood: Int) { deeds?.moodCame(mood) }
    override fun moodWent(mood: Int) { deeds?.moodWent(mood) }
    override fun fellAsleep() { deeds?.fellAsleep() }
    override fun accident() { deeds?.accident() }
    override fun died(text: CharSequence) { died = true; messages.clear(); memories.clear(); remember(Memory.END, -1, text) }
    override fun married(person: Int) = remember(Memory.WEDDING, person, texts[143])
    override fun wishCame(wish: Int) { wishCame = wish != -1 }
    override fun wishLeft(wish: Int) = line("${texts[620]} ${texts[data.wishes[wish].text]}")
    override fun wishKept(place: Int) { wishes[place].play(WISH_KEPT, false, true) }
    override fun wishDone(wish: Int, place: Int) {
        settings.wishesDone = settings.wishesDone or (1L shl wish); settings.wishesGiven = settings.wishesGiven or (1L shl wish)
        line("${texts[348]} ${texts[data.wishes[wish].text]}")
        if (place != -1) wishes[place].play(WISH_DONE, false, true)
        deeds?.wishCameTrue()
    }

    // errands: what cannot be done at once waits for the next step

    override fun minigame(number: Int, at: SceneObject?) { next = {
        val of = deeds!!
        game.pause()
        playing = number; playedAt = at
        open(Minigame.of(number, desk, game.level(of.skillOf(number)), random, this).also { it.behind = { ms -> of.advanceBehind(ms, at) } })
        Minigame.LESSONS[number].let { (title, text) -> lesson(3 + number, title, text) }
    } }
    /** Which minigame is on the screen, and the thing or the person it is played with. */
    private var playing = 0; private var playedAt: SceneObject? = null
    override fun moment(number: Int, person: Int, text: Int) =
        remember(number, person, texts[text], if (number == Memory.SKILL) Texts.fill(texts[856], texts[data.skills[person].name]) else null)
    override fun memory(number: Int) = remember(Memory.WORK, number)
    override fun gathered(item: Int, many: Int) { next = { open(Gathered(desk, content.items, item, many)) } }
    override fun shop(type: Int) { next = { open(Shop(desk, type, content.items)) } }
    override fun catalogue() { next = {
        val shop = if (game.place == Game.Place.BUILDING) 0x8000000 shl game.map - FIRST_DISTRICT else 0
        open(Catalogue(desk, Furnishing(scene, home), scene, cursor, shop, ::sold))
    } }
    override fun job(career: Int, position: Int) { next = { open(JobOffer(desk, career, position)) } }
    override fun quitJob() { next = { open(QuitJob(desk)) } }
    override fun promotion(career: Int, position: Int, refused: Boolean) = job(career, position)
    override fun leavingJob() = quitJob()
    override fun favour(number: Int, person: Int, done: Boolean) {
        val f = data.favours[number]
        messages += Message(texts[if (done) f.thanks else f.request], if (person == -1) 226 else data.people[person].name) { if (done) game.doFavour(number) }
    }
    override fun poster() {
        val first = 425 + 8 * intArrayOf(79, 80, 81, 82).indexOf(game.map)
        if (first >= 425) { tell(random.range(first, first + 7), 985); game.postersRead++ }
    }
    override fun goInto(place: SceneObject?) {
        if (place is Walker) return travel(0) { openStreet(place) }
        val district = ENTRANCES[place?.type]; val number = content.houses.indexOfFirst { it.id == place?.type }
        if (district != null) travel(0) { openDistrict(district) } else if (number != -1) travel(0) { openHouse(number, false) }
    }
    override fun town() { next = { goToTown(0) } }
    override fun skipTime() { skipping = true }
    override fun watch(at: SceneObject) { watched = at }

    init {
        openHouse(0, true)
        lesson(0, 923, 924)
    }

    private val NO_KEYS = Keys(0, 0)
    private object NoContent : FormContent
    companion object {
        const val WIDTH = 240; const val HEIGHT = 265
        private const val LONG_TEXT = 2; private const val SHORT = 11
        private val OF_PEOPLE = Regex("sims_[mf]_(1_1_[ns]w|hair\\d+)")
        private const val LIGHT = 0; private const val CLOSING = 1; private const val DARK = 2; private const val OPENING = 3
        /** Hidden things that mark where people come in. */
        private const val INSIDE = 2; private const val STREET = 3
        private const val FIRST_DISTRICT = 79; private const val STREETSIDE = 84
        private val DISTRICTS = mapOf(79 to "district_art", 80 to "district_fashion", 81 to "district_festival", 82 to "district_sports", STREETSIDE to "streetside")
        /** Things on the map of the town and where they lead. */
        private val ENTRANCES = mapOf(111 to 79, 113 to 80, 112 to 81, 114 to 82)
        private val CAREERS = intArrayOf(79, 81, 80, 82)
        private val WELCOME = mapOf(79 to intArrayOf(17, 905, 906), 81 to intArrayOf(19, 907, 908), 80 to intArrayOf(18, 909, 910), 82 to intArrayOf(20, 911, 912))
        private const val TEACHING = 937; private const val OWN_WILL = 142
        /** The pages in the menu. */
        private val ORDER = intArrayOf(803, 796, 804, 798, 805, 801, 800)
        private const val CANCEL = 795; private const val NOTHING = 44
        private const val NOT_LISTED = 0x40000; private const val SEEDS = 32
        private const val SLEEP = 128; private const val FALL_ASLEEP = 6; private const val LEAVE = 25
        /** Flags of types. */
        private const val ANYTHING = 1; private const val NAMED = 16; private const val OF_SOMEBODY = 64; private const val GO_TO = 4096
        private const val MOVES = 8 or 16 or 32 or 64 or 128 or 256 or 512 or 1024
        private const val CLOCK_GOES = 757; private const val CLOCK_RUNS = 756; private const val CLOCK_STANDS = 758
        private const val WISH = 709; private const val WISH_KEPT = 710; private const val WISH_DONE = 711
        private val ON_MAP = setOf(Catalogue.Page.LOOK, Catalogue.Page.PLACE, Catalogue.Page.MOVE)
    }
}
