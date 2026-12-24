package port.sims3.core

/** All that is read from the files once and never changes. */
class Content(val ui: Ui, val forms: Forms, val data: GameData, val wardrobe: Wardrobe, val types: ObjectTypes, val styles: WallStyles, val items: List<Item>, val recipes: List<Recipe>,
    val houses: List<HousePlan>, /** by names of the original */ val places: Map<String, Place>, val streetTiles: Sheet, val wallTiles: Sheet,
    /** files, see [Sounds.NAMES] */ val sounds: List<ByteArray> = emptyList(),
    /** How entries are called in saved lives. */
    val names: Names = Names(Named(types.types.size), Named(items.size), Named(data.people.size), Named(data.wishes.size), types),
    val surfaces: Surfaces = Surfaces.NONE)

/**
 * A life while it is played: the place on the screen, the cursor, what the player is going to do, the panel and the menus over the place.
 * [slot] is the person. A [life] goes on at home, as in the original, wherever it was left; without it a new one begins.
 */
class Play(private val content: Content, slot: Slot, private val settings: Settings, private val random: Random, stored: Saved? = null, private val sounds: Sounds = Sounds(settings), private val keep: () -> Unit = {}) : News, Errands {
    override fun sound(number: Int) = sounds.play(number)
    override fun shake(ms: Int) = sounds.shake(ms)

    private val ui = content.ui; private val g = ui.graphics; private val texts = ui.texts; private val data = content.data; private val types = content.types
    private val life = stored?.let(content.names::enter)
    /** What the life has of add-ons that are not there. */
    private val absent = stored?.let(content.names::absent) ?: emptyMap()
    val game = Game(data, types, content.items, texts, random, this).apply {
        playerName = slot.name; character = slot.character; slot.traits.copyInto(traits); wishesSeen = settings.wishesGiven; wishesEver = settings.wishesDone; addedSeen += settings.addedGiven; addedEver += settings.addedDone
        if (life != null) load(life) else begin()
    }
    private val desk = Desk(ui, content.forms, game, types)
    private val look = slot.look.copy()
    private val figure = Figure(g, content.wardrobe).also { it.dress(look) }
    private val clothes = Array<Sheet?>(g.sheets.size) { i ->
        val s = g.sheets[i]
        if (s.id == SIGNS || OF_PEOPLE.matches(s.id)) content.wardrobe.dress(look, s) else if (s.id in OF_TOWN) content.wardrobe.paint(data.people[0].color, s) else s
    }.also { g.common = it }
    /** The life began in the [SmallHouse]. */
    private val small = if (life != null) life[SmallHouse.NAME]?.firstOrNull() == 1 else settings.small && settings.extras
    private val own = content.houses[0].let { if (small) SmallHouse.of(it) else it }
    val home = FurnitureList(own.furniture).also { list ->
        life?.get("home")?.let { list.load(it, types) }
        val chosen = life?.get(TOOLS_AT)
        if (chosen != null) for (k in 0 until chosen.size - 2 step 3) if (chosen[k] in FurnitureList.TOOLS) {
            val sizes = chosen[k] + 1..chosen[k] + 3
            if (chosen[k + 1] in sizes) list.chosen[chosen[k]] = chosen[k + 1]
            if (chosen[k + 2] in sizes) list.known[chosen[k]] = chosen[k + 2]
        }
    }
    /** Clothes of others, made when they are seen for the first time. */
    private val wardrobes = HashMap<Int, Array<Sheet?>>()
    private val painted = HashMap<Int, Array<Sheet?>>()
    override fun dress(who: Walker) {
        if (game.place == Game.Place.TOWN) {
            val color = data.people[who.id].color
            who.sheets = painted.getOrPut(color) { Array(g.sheets.size) { i -> val s = g.sheets[i]; if (s.id in OF_TOWN) content.wardrobe.paint(color, s) else s } }
            return
        }
        who.sheets = wardrobes.getOrPut(who.id) {
            val of = data.people[who.id].look
            Array(g.sheets.size) { i -> val s = g.sheets[i]; if (s.id == SIGNS || OF_PEOPLE.matches(s.id) && (s.id[5] == 'm') == of.male) content.wardrobe.dress(of, s) else s }
        }
    }
    /** The player goes back to the main menu. */
    var over = false; private set
    /** With [over]: the player leaves the program too. */
    var quitting = false; private set
    /** With [over]: what was not saved is given up. */
    var abandoned = false; private set
    /** The player is dead, and this life is not to be saved. */
    var died = false; private set
    fun save() = content.names.leave(numbers()).also { for ((k, v) in absent) it[k] = v }
    private fun numbers() = Saved().also { game.save(it); it["look"] = look.values.copyOf(); it["lessons"] = lessons.sorted().toIntArray(); it["home"] = home.save(); if (small) it[SmallHouse.NAME] = intArrayOf(1); if (settings.extras) it[TOOLS_AT] = home.known.toSortedMap().flatMap { (t, n) -> listOf(t, home.chosen[t] ?: 0, n) }.toIntArray(); for ((k, v) in paint) it[k] = v }
    /** The colours of the house of the player, see [HouseShape.changes]. */
    private var paint: Map<String, IntArray> = HouseShape.NAMES.mapNotNull { n -> life?.get(n)?.let { n to it } }.toMap()

    // the place

    lateinit var scene: Scene; private set
    private var deeds: Deeds? = null
    lateinit var hero: Walker; private set
    private val camera = Camera(WIDTH, HEIGHT)
    private val cursor = Cursor(g)
    /** The camera shows this and not the cursor. */
    private var watched: SceneObject? = null
    /** The cursor still rides with the camera, though nobody is watched any more. */
    private var riding = false
    private fun unwatch() { watched = null; riding = false }
    /** The number of the house where the player is or was last. */
    var house = 0; private set
    /** To be done before the next step, when nobody goes through the lists of the scene. */
    private var next: (() -> Unit)? = null

    // a trip: the curtain falls, the other place is made, the curtain rises

    private val curtain = Curtain()
    private var leaving: (() -> Unit)? = null; private var ending = false; private var arriving: (() -> Unit)? = null
    /** The player leaves for another place; [minutes] go by when it is on the screen. */
    private fun travel(minutes: Int = 0, open: () -> Unit) {
        fun go() { if (!curtain.closing) curtain.close(); cursor.stop(); leaving = { open(); deeds!!.leap = minutes } }
        if (settings.switches[REMINDING] != true) return go()
        closeMenus(); guide = null; cursor.stop()
        messages.add(0, Message(texts[781], 788, question = true, otherwise = ::go) { keep(); go() })
    }
    /** The curtain falls and the life is left. */
    private fun end() { if (!curtain.closing) curtain.close(); cursor.stop(); ending = true; leaving = {} }
    /** Behind the fallen curtain. Returns true when there is nothing more to do in this step. */
    private fun left(): Boolean {
        if (leaving == null || curtain.moving) return false
        if (ending) over = true else { arriving = leaving; leaving = null; screen = null; messages.clear() }
        return true
    }
    /** The new place comes on the screen, if there is one to come. */
    fun arrive() { val open = arriving ?: return; arriving = null; open(); curtain.open(); setClock() }

    private fun builder() = SceneBuilder(g, types, content.styles, random, content.surfaces)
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
        hero = scene.putPerson(0, look, 0, x, y, direction).also { it.life = now; it.sheets = clothes; it.crystal = { out, hx, hy -> if (!died && screen !is Memory) crystal.draw(out, hx, hy) } }
        now.enter(hero)
        queue.clear(); menus.clear(); asked = null; ui.marquee.clear(); guide = null; unwatch(); ticker = null
        fading = LIGHT; dark = 0; toWork = false; welcomed = false; desk.arrive(); shownFeeling = game.feelingStrength
        clock.play(CLOCK_GOES, true, true); good.play(725, true, true); bad.play(724, true, true); crystal.play(702, true, true); back.play(674, false, true); forth.play(676, false, true)
        cursor.place(Ground.mapX(x, y), Ground.mapY(x, y)); cursor.stop(); cursor.held = false; cursor.choose(ANYTHING)
        camera.jump(scene.layers[0], cursor.x, cursor.y)
    }
    private fun openHouse(number: Int, fromHouse: Boolean) {
        game.place = Game.Place.HOUSE; house = number
        val plan = if (number == 0) own else content.houses[number]; val list = if (number == 0) home else FurnitureList(plan.furniture)
        // puddles made there on the last visit are gone
        if (number != 0) for (i in plan.furniture.size until list.size) game.forgetThing(number, i)
        val built = builder().house(plan, content.streetTiles, content.wallTiles, list, KeptThings(game, number, this), number == 0, if (number == 0) paint else emptyMap()) { if (number == 0) shownTool(it) else game.bought(it) }
        // hidden things show where people come in: at home inside, else from the street
        val from = plan.furniture.first { it.type == if (number == 0 || fromHouse) INSIDE else STREET }
        show(built, Grid.middle(from.x), Grid.middle(from.y), from.direction, list)
        company.fillHouse(number == 0 || fromHouse)
        if (number == 0) lesson(0, 923, 925)
        // what a new life begins with, or what one from before the question has, stands where it always stood; its menu moves it
        if (number == 0 && unasked) { unasked = false; for (t in FurnitureList.TOOLS) game.bought(t).let { if (it != -1) home.known[t] = it } }
        delivered.clear(); if (number == 0 && settings.extras && scene.view != null) FurnitureList.TOOLS.filterTo(delivered) { game.bought(it) > (home.known[it] ?: 0) }
    }

    // things for hobbies: the player says where they are to stand

    /** Places of tools that have got something larger than what they were chosen for. */
    private val delivered = ArrayList<Int>()
    private var unasked = life?.get(TOOLS_AT) == null
    /** What stands there: nothing that is larger than the place. */
    private fun shownTool(type: Int): Int { val now = game.bought(type); val room = home.chosen[type]; return if (now == -1 || room == null || type !in FurnitureList.TOOLS) now else minOf(now, room) }
    private fun toolAt(o: SceneObject) = if (house == 0 && game.place == Game.Place.HOUSE) FurnitureList.TOOLS.firstOrNull { o.type in it + 1..it + 3 } ?: -1 else -1
    /** The next thing that has come is put somewhere. Returns false if there is none. */
    private fun unpack(): Boolean {
        if (house != 0 || game.place != Game.Place.HOUSE) delivered.clear()
        val tool = delivered.removeFirstOrNull() ?: return false
        val now = game.bought(tool); val o = scene.objects.firstOrNull { toolAt(it) == tool } ?: return false
        if (now == -1 || o.isTaken) return false
        putTool(tool, o, now); return true
    }
    /** The player moves a thing of a career: what is used at home or what the career has brought. */
    private fun putThing(o: SceneObject) {
        val tool = toolAt(o); if (tool != -1) return putTool(tool, o, maxOf(o.type, game.bought(tool)))
        o.settle(false); o.marks = o.marks or SceneObject.LIFTED; val x = o.x; val y = o.y
        open(Placing(desk, o, Construction(scene, home), cursor, scene) { at ->
            o.marks = o.marks and SceneObject.LIFTED.inv()
            if (at != null) { o.move(Grid.middle(at.first), Grid.middle(at.second)); home.put(o.number, at.first, at.second, o.direction) } else o.move(x, y)
            o.settle(); scene.people.forEach { it.seekAgain() }
        })
    }
    private fun putTool(tool: Int, was: SceneObject, type: Int) {
        val number = was.number; val x = was.x; val y = was.y; val before = was.type
        fun other(o: SceneObject, to: Int): SceneObject { if (o.type == to) return o; val d = o.direction; o.remove(); return scene.put(to, o.x, o.y, d, number = number)!! }
        was.settle(false)
        val o = other(was, type); o.settle(false); o.marks = o.marks or SceneObject.LIFTED
        val rules = Construction(scene, home, tool); val stays = type == before && home.chosen[tool] == null || rules.stands(o.of, Grid.cell(x), Grid.cell(y), o.direction) == HouseShape.FINE
        open(Placing(desk, o, rules, cursor, scene) { at ->
            o.marks = o.marks and SceneObject.LIFTED.inv()
            // it is asked again next time only if the new thing has found no place
            if (at != null || stays || home.chosen[tool] == null) home.known[tool] = maxOf(home.known[tool] ?: 0, type)
            if (at != null) { o.move(Grid.middle(at.first), Grid.middle(at.second)); home.put(number, at.first, at.second, o.direction); home.chosen[tool] = type; o.settle() }
            else {
                o.move(x, y)
                // the place of the plan has room for all three; one that was chosen may be too small, then the old thing stays until the next time
                if (home.chosen[tool] != null && stays) home.chosen[tool] = maxOf(home.chosen.getValue(tool), type)
                (if (stays) o else other(o, before)).settle()
            }
            scene.people.forEach { it.seekAgain() }
        })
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
        val from = built.anyOfType(STREET)!!.let { if (at == STREET) it else built.anyOfType(at)!! }
        val (x, y) = if (at == STREET) from.x to from.y else spotOf(built, from)
        show(built, x, y, if (at == STREET) 3 else 0)
        toWork = at != STREET
        if (map == STREETSIDE) {
            // the camera is at once where the menu of the person needs it
            val who = company.meetInStreet(met!![4]) ?: return
            cursor.jump(who); ask(who); val (toX, toY) = view(); camera.jump(scene.layers[0], toX, toY)
            return
        }
        company.fillDistrict()
        // the cursor is over the head when there is company, else at the feet
        if (scene.people.size > 1) { cursor.place(hero.pointX(), hero.pointY()); camera.jump(scene.layers[0], cursor.x, cursor.y) }
    }
    /** The player has just come to work: there is no cursor until the darkness is over. */
    private var toWork = false
    /** In a district the player is told a little later what it is for. */
    private var welcomed = false
    private fun welcome() {
        if (welcomed || game.place != Game.Place.BUILDING || company.pause <= if (game.hurry) 625 else 1250) return
        welcomed = true
        WELCOME[game.map]?.let { lesson(it[0], it[1], it[2]); sound(it[3]) }
        if (rareGoods) { rareGoods = false; lesson(30, 1031, 1030) }
    }
    /** The player saw something in a shop that has to be explained. */
    private var rareGoods = false
    private fun openTown() {
        val back = met.takeIf { game.place == Game.Place.BUILDING && game.map == STREETSIDE }
        val at = if (back != null) -1 else if (game.place == Game.Place.BUILDING) ENTRANCES.entries.first { it.value == game.map }.key else content.houses[house].id
        game.place = Game.Place.TOWN
        val built = builder().town(content.places.getValue("macromap"))
        if (back != null) { show(built, back[0], back[1], 0); company.back(back[4], back[2], back[3]) }
        else { val (x, y) = spotOf(built, built.anyOfType(at)!!); show(built, x, y, 0) }
        hero.flags = hero.flags or ANYTHING // here the player can be chosen, for the guide
        lesson(2, 926, 927); sound(Sounds.TOWN)
    }
    private fun spotOf(scene: Scene, o: SceneObject) = o.standing(scene.grid) ?: (o.x to o.y)

    // the screen goes dark, the hours go by, and it is light again

    private var fading = LIGHT; private var dark = 0
    /** What the player does in the dark. */
    private var inDark = 0
    override fun skipTime() { closeMenus(); guide = null; inDark = hero.task.action; phase(CLOSING) }
    /** Nothing wears out in the dark or behind the curtain. */
    private fun setWear() { scene.wearing = fading == LIGHT && !curtain.moving }
    private fun phase(to: Int) { fading = to; setWear(); dark = if (to == CLOSING || to == LIGHT) 0 else 1000; if (to == CLOSING) game.pause(); if (to == LIGHT) toWork = false }
    private fun fade(keys: Keys, ms: Int) {
        val hurry = keys.pressed(Keys.BACK)
        game.pause()
        when (fading) {
            CLOSING -> if (dark == 1000) { phase(DARK); hoursPass() } else dark = if (hurry) 1000 else minOf(dark + ms, 1000)
            DARK -> { dark += ms; if (dark >= 1500) phase(OPENING) }
            OPENING -> if (dark == 0) {
                phase(LIGHT)
                if (inDark == Walker.WORK) {
                    // now and then something has happened at work
                    if (random.range(0, 99) < 1 && game.daysWorked >= 2) died(Texts.fill(texts[data.careers[game.careers[0]].mishaps[if (random.range(0, 99) < 50) 0 else 1]], game.playerName)) else open(PayDay(desk, random))
                }
            } else dark = if (hurry) 0 else maxOf(dark - ms, 0)
        }
    }
    private fun hoursPass() {
        when (inDark) {
            Walker.WORK -> { game.atWork = true; game.endMood(3); game.work(); game.atWork = false; endWorkLine(); hero.next() }
            SLEEP -> deeds!!.sleepUntil(hero.left - 15)
            FALL_ASLEEP ->
                // in a district the player is left to sleep where he or she is, from other places somebody brings the player home
                if (game.place == Game.Place.HOUSE && house == 0 || game.place == Game.Place.BUILDING && game.map != STREETSIDE) { sleepHere(); company.afterFaint() }
                else arriving = {
                    openHouse(0, false); sleepHere(); phase(DARK)
                    cursor.shiftTo(Ground.mapX(hero.x, hero.y), Ground.mapY(hero.x, hero.y)); camera.jump(scene.layers[0], cursor.x, cursor.y)
                }
        }
    }
    private fun sleepHere() { company.goToBed(hero); deeds!!.leap = 120; game.pause() }
    private fun goHome() { game.pause(); travel(25) { openHouse(0, false) } }
    private fun goToTown() { game.pause(); travel(25) { openTown() } }
    private fun goToWork() {
        closeMenus(); game.endMood(3)
        travel(open = ::openWork)
    }
    private fun openWork() {
        val career = game.careers[0]
        game.talkTo(-1)
        openDistrict(CAREERS[career], data.careers[career].place)
        deeds!!.begin(hero, Walker.WORK, scene.objects.first { it.type == data.careers[career].place })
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
    private fun cancel(plan: Plan) { company.told(); hero.reserve(null); val at = queue.indexOf(plan); if (at == 0) hero.interrupt() else if (at > 0) queue.removeAt(at) }
    private fun cancelLast() { company.told(); hero.reserve(null); if (queue.isNotEmpty()) { queue.removeAt(queue.size - 1); if (queue.isEmpty()) hero.interrupt() } }

    // what can be done with a thing

    /** [label] is a ready text that the original does not have among its phrases. */
    private class Choice(val name: Int, val label: String? = null, val action: () -> Unit)
    private class Choices(val title: Int, val list: List<Choice>, val look: Int, val wide: Int = 192) { val menu = Menu(title, IntArray(list.size) { list[it].name }, if (list[0].label == null) null else list.map { it.label!! }) }
    /** Menus one over another: "back" closes the last. */
    private val menus = ArrayList<Choices>()
    private var pressedRow = -1
    /** The thing or the person whose menu is open. */
    private var asked: SceneObject? = null
        set(o) { field = o; deeds?.company?.asked = o }
    private fun closeMenus() {
        if (menus.isEmpty()) return
        menus.clear(); ui.marquee.clear()
        if (screen == null) desk.keys(1, 1024) // the keys rise anew, even when what comes next has the same ones
        if (asked != null) { asked = null; cursor.attach(cursor.target) }
    }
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
        val title = if (o.has(OF_SOMEBODY)) { ui.written[HOUSE_NAME] = nameOf(o); -HOUSE_NAME } else o.of.nameText
        val person = (o as? Walker)?.let { data.people[it.id].name }
        val planned = queue.firstOrNull { it.target === o }
        if (planned != null && planned.action != Company.LISTEN) return Choices(person ?: title, listOf(Choice(CANCEL) { cancel(planned); closeMenus() }), if (person != null) Menu.LEFT else Menu.RIGHT)
        if (o is Walker) return talk(o)
        val list = ArrayList<Choice>()
        fun add(action: Int) { list += Choice(data.actions[action].name) { choose(action, o) } }
        if (o.has(ObjectType.BREAKS) && o.marked(SceneObject.BROKEN)) add(118)
        if (o.has(ObjectType.GETS_DIRTY) && o.marked(SceneObject.DIRTY)) add(117)
        if (!o.timed) for (a in o.of.actions) if (allowed(o, a)) add(a)
        if (o.has(GO_TO) && (hero.reserved !== o || game.place == Game.Place.TOWN)) add(Deeds.GO)
        if (settings.extras && scene.view != null && !o.isTaken && house == 0 && game.place == Game.Place.HOUSE && o.type in CAREER_THINGS) list += Choice(86) { closeMenus(); putThing(o) }
        if (list.isEmpty()) list += Choice(NOTHING) { closeMenus() }
        return Choices(title, list, Menu.RIGHT)
    }
    /** What can be said to somebody: things of one kind have a menu of their own when there are several. */
    private fun talk(who: Walker): Choices {
        val can = company.choices(who)
        fun choice(action: Int) = Choice(data.actions[action].name) { closeMenus(); plan(action, who) }
        val list = ArrayList<Choice>(); val kinds = HashSet<Int>()
        if (can.size <= LINES) can.mapTo(list, ::choice)
        else for (action in can) {
            val kind = data.actions[action].label; val same = can.filter { data.actions[it].label == kind }
            if (kind == Ui.EMPTY || same.size < 2) list += choice(action)
            else if (kinds.add(kind)) list += Choice(kind) { openMenu(Choices(kind, same.map(::choice), Menu.LEFT)) }
        }
        if (list.isEmpty()) list += Choice(NOTHING) { closeMenus() }
        return Choices(data.people[who.id].name, list, Menu.LEFT)
    }
    /** The menu of a thing or a person, who waits for what is chosen. */
    private fun ask(o: SceneObject) { cursor.stop(); game.talkTo(-1); openMenu(choices(o)); asked = o }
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
        // the menu stays until the curtain is down
        fun town() { list += Choice(52) { goToTown() } }
        if (queue.isNotEmpty() && !deeds!!.absorbed) add(CANCEL, ::cancelLast)
        when (game.place) {
            Game.Place.HOUSE -> {
                if (game.canGoToWork()) add(53) { goToWork() }
                town()
                if (house == 0) if (canBuild) list += Choice(794) { scrolled = 0; openMenu(buildMenu()) } else add(794) { arrange() }
            }
            Game.Place.BUILDING -> { if (game.canGoToWork()) add(53) { goToWork() }; town() }
            Game.Place.TOWN -> { if (game.canGoToWork()) add(53) { goToWork() }; list += Choice(50) { goHome() }; add(802) { openGuide() } }
        }
        for (page in Pages.Page.entries.take(7).sortedBy { ORDER.indexOf(it.title) }) add(page.title) { open(Pages(desk, content.items, content.recipes, content.wardrobe, look, page)) }
        if (settings.extras && scene.view != null) { ui.written[VIEW] = word(0); list += Choice(-VIEW) { scrolled = 0; openMenu(viewMenu()) } }
        else if (settings.extras) { ui.written[VIEW] = word(if (settings.light) 6 else 5); list += Choice(-VIEW) { closeMenus(); settings.light = !settings.light } }
        return Choices(458, list, Menu.FRAMED)
    }

    // the house of the player: its furniture, walls and colours have one menu

    private val canBuild get() = settings.extras && scene.view != null && !content.surfaces.empty
    /** The furniture is turned, moved and sold; things of the careers are only moved, their trophies are turned too. */
    private fun arrange() = open(Catalogue(desk, Furnishing(scene, home), scene, cursor, 0, ::sold, if (settings.extras && scene.view != null) CAREER_THINGS else emptySet()).also { it.look() })
    /** The line of that menu from which a tool was opened: the player comes back to it. */
    private var tool = -1
    /** A thing of a career is moved while the furniture is arranged. */
    private var amongFurniture = false

    private fun built(n: Int) = (if (texts.languages[texts.language] == "pl") Building.PL else Building.RU)[n]
    private fun buildMenu() = Choices(794, listOf(Choice(-BUILD, built(Building.ARRANGE)) { closeMenus(); arrange(); tool = 0 }) + Building.Tool.entries.map { t -> Choice(-BUILD, built(t.named)) { closeMenus(); tool = t.ordinal + 1; open(Building(desk, t, scene.view!!, content.surfaces, content.styles, scene, home, cursor) { if (t <= Building.Tool.DEMOLISH) wallsMoved = true; paint = scene.view!!.shape.changes() }) } }, Menu.FRAMED)
    /** People who are on their way have to look for another one. */
    private var wallsMoved = false
    /** Where to put the sample, with the prices. */
    private fun placesMenu(b: Building): Choices {
        ui.written[BUILD] = built(b.tool.named)
        val list = b.places().map { p -> Choice(-BUILD, if (p.price > 0) "${built(p.name)} ${texts.money(p.price)}" else if (p.price < 0) "${built(p.name)} +${texts.money(-p.price)}" else built(p.name)) { closeMenus(); p.action() } }
        return Choices(-BUILD, list.ifEmpty { listOf(Choice(-BUILD, built(Building.NOTHING)) { closeMenus() }) }, Menu.FRAMED)
    }

    // how the house is shown

    private fun word(n: Int) = (if (texts.languages[texts.language] == "pl") VIEWS_PL else VIEWS_RU)[n]
    private fun viewMenu() = Choices(-VIEW, (HouseView.ORIGINAL until HouseView.MODES).map { mode -> Choice(-VIEW, word(mode + 2)) { closeMenus(); show(mode) } } + Choice(-VIEW, word(if (settings.light) 6 else 5)) { closeMenus(); settings.light = !settings.light }, Menu.FRAMED).also { it.menu.selected = settings.view + 1 }
    /** The name of the look is seen for a while after it was changed. */
    private var viewNamed = 0
    private fun show(mode: Int) { settings.view = mode; viewNamed = 1500 }
    /** The next look; furniture is not arranged under a roof. */
    private fun turnView() = show((viewed() + 1) % if (screen is Catalogue || screen is Placing) HouseView.ROOF else HouseView.MODES)
    private fun viewed() = if (screen is Building) (screen as Building).look else if ((screen is Catalogue || screen is Placing) && settings.view == HouseView.ROOF) HouseView.FLOOR else settings.view
    private fun setView() {
        val view = scene.view ?: return
        view.mode = viewed()
        val at = cursor.target
        view.look(Grid.cell(hero.x), Grid.cell(hero.y), Grid.cell(at?.x ?: Ground.x(cursor.x, cursor.y)), Grid.cell(at?.y ?: Ground.y(cursor.x, cursor.y)))
    }
    private fun pauseMenu(): Choices {
        sounds.silence()
        fun ask(name: Int, text: Int, title: Int, yes: () -> Unit) = Choice(name) { messages.add(0, Message(texts[text], title, question = true, then = yes)) }
        return Choices(625, listOf(
            Choice(779) { closeMenus() },
            Choice(622) { menus += options() },
            Choice(362) { menus += help() },
            ask(782, 783, 788) { keep(); closeMenus() },
            ask(786, 787, 788) { keep(); end() },
            ask(784, 785, 788) { keep(); quitting = true; end() },
            ask(760, 761, 760) { abandoned = true; end() }), Menu.FRAMED)
    }
    private fun options() = Choices(622, Settings.IN_GAME.map { Choice(it) { switch(it) } }, Menu.FRAMED, 202).also { it.menu.switches += settings.switches }
    private fun switch(item: Int) {
        val on = !settings.switches.getValue(item)
        if (!on && item == Settings.SOUND) sounds.music(false)
        settings.switches[item] = on
        if (on && item == Settings.SOUND) sounds.play(Sounds.CLICK)
        if (item == Settings.VIBRATION) sounds.shake(600)
        menus.last().menu.switches[item] = on
    }
    private fun help() = Choices(362, MainMenu.HELP.mapIndexed { i, topic -> Choice(topic) { scrolled = 0; messages.add(0, Message(texts[MainMenu.HELP_TEXTS[i]], topic, reading = true)) } }, Menu.FRAMED)
    private val stopped get() = menus.isNotEmpty() && menus.last().look == Menu.FRAMED

    // the way to the places that were visited, shown over the map of the town

    private class Guide(val places: List<Int>) { var at = 0; lateinit var place: SceneObject }
    private var guide: Guide? = null
    private val back = AnimationPlayer(g).apply { play(674, true) }; private val forth = AnimationPlayer(g).apply { play(676, true) }
    private fun openGuide() {
        val places = types.types.indices.filter(game::hasVisited).filter { type -> scene.objects.any { it.type == type } }
        if (places.isEmpty()) return
        unwatch(); guide = Guide(places).also { point(it) }
    }
    private fun point(of: Guide) { of.place = scene.anyOfType(of.places[of.at])!!; cursor.attach(of.place) }
    private fun stepGuide(of: Guide, k: Keys) {
        if (desk.back(k)) { guide = null; return }
        if (desk.yes(k)) { guide = null; desk.keys(1, 1024); return act() } // the keys rise anew
        val by = if (k.pressed(Keys.LEFT)) -1 else if (k.pressed(Keys.RIGHT)) 1 else return
        of.at = (of.at + by + of.places.size) % of.places.size
        if (of.places.size > 1) point(of)
        if (by < 0) back.play(675, false, true) else forth.play(677, false, true)
    }
    private fun draw(out: Frame, of: Guide) {
        val o = of.place
        val px = (cursor.goalX shr 16) + WIDTH / 2 - (camera.x shr 16); val py = (cursor.goalY shr 16) + HEIGHT / 2 - (camera.y shr 16)
        g.draw(out, 741, 0, px, py)
        g.point(741, 0, 0).let { ui.text(out, "${of.at + 1}", Ui.BOLD, px + it[0], py + it[1], Align.CENTER or Align.BOTTOM) }
        val tall = g.height(700); val side = g.width(700, 3); val wide = g.width(674); val high = g.height(674)
        ui.frame(out, 0, 0, WIDTH, HEIGHT, 700, -1)
        ui.text(out, texts[802], Ui.BOLD, WIDTH / 2, tall shr 1, Align.CENTER or Align.MIDDLE)
        ui.text(out, "${of.at + 1}${texts[559]}${nameOf(o) ?: ""}", Ui.PLAIN, WIDTH / 2, HEIGHT - (tall shr 1), Align.CENTER or Align.MIDDLE)
        val y = HEIGHT - high - tall - 3; val left = side + 3; val right = 237 - wide - side
        back.draw(out, left, y); forth.draw(out, right + wide + 1, y)
        ui.zones[Zones.PREVIOUS, left - 5, y - 5, wide + 10] = high + 10
        ui.zones[Zones.NEXT, right - 5, y - 5, wide + 10] = high + 10
    }

    // windows and screens

    /** [lesson]: its number; a lesson lies over the game, which stands but does not go to another picture. The first one may be ended at once with "no". */
    private class Message(val text: CharSequence, val title: Int, val question: Boolean = false, val lesson: Int = -1, val reading: Boolean = false, val otherwise: () -> Unit = {}, val then: () -> Unit = {}) { var shown = false; var long = false }
    private val messages = ArrayList<Message>()
    private var screen: Screen? = null
    private var wishCame = false
    /** Thanks for a favour and a find wait until the player can look at them. */
    private var thanks: Message? = null; private var found: (() -> Gathered)? = null
    /** Pictures to remember, shown one after another when no window is open. */
    private val memories = ArrayList<() -> Memory>()
    private fun remember(kind: Int, person: Int = -1, above: CharSequence? = null, below: CharSequence? = null) {
        if (memories.isEmpty()) { game.pause(); cursor.stop() }
        shake(1300)
        memories += { Memory(desk, kind, person, above, below, look, figure, content.wardrobe, ::sound, { ms -> follow(ms); camera.arrived.also { if (it) cursor.attach(null) } }) }
    }
    /** The cursor goes along with the camera to what is remembered, and then back to this. */
    private var pointed: SceneObject? = null
    private fun showMemory() { if (game.pause == 0) game.pause(); cursor.stop(); ui.marquee.clear(); pointed = cursor.target; cursor.attach(watched ?: hero); screen = memories.removeAt(0)() }
    private fun after(m: Memory) {
        cursor.attach(pointed); pointed = null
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
    private fun open(s: Screen) {
        closeMenus(); guide = null; cursor.stop(); screen = s
    }
    private fun sold(o: SceneObject) { hero.reserve(null); queue.filter { it.target === o }.forEach(::cancel) }

    /** The menu of a piece of furniture, while the player arranges the house. */
    private fun furnitureMenu(c: Catalogue, o: SceneObject): Choices {
        val f = Furnishing(scene, home); val list = ArrayList<Choice>()
        fun add(name: Int, action: () -> Unit) { list += Choice(name) { closeMenus(); action() } }
        if (o.type in CAREER_THINGS) if (o.isTaken) add(64) {} else {
            if (o.type in Memory.TROPHIES && f.canTurn(o)) add(99) { c.turn() }
            add(86) { amongFurniture = true; putThing(o) }
        }
        else if (f.inUse(o)) add(64) {} else {
            if (f.canTurn(o)) add(99) { c.turn() }
            if (f.canMove(o)) add(86) { c.move() }
            if (f.canSell(o)) add(101) { c.sell() }
        }
        if (list.isEmpty()) add(NOTHING) {}
        return Choices(o.of.nameText, list, Menu.RIGHT)
    }

    // steps

    /** Nothing but what lies over the place is alive. */
    private val busy get() = screen != null || stopped || messages.isNotEmpty()

    /** First the keys, then all that moves by itself; both only of what is on the screen. */
    fun step(keys: Keys, ms: Int) {
        sinceDrawn += ms
        arrive(); settle(); chooseKeys()
        val s = screen
        if (s is Minigame) return stepMinigame(s, keys, ms)
        desk.begin()
        curtain.advance(ms)
        val dim = fading != LIGHT && messages.isEmpty() && screen == null
        if (!dim && left()) return
        if (!dim && !curtain.moving) input(keys, ms)
        settle()
        if (over) return
        chooseKeys(); desk.curtain = curtain.moving; desk.advance(ms)
        update(keys, ms)
        settle(); chooseKeys()
    }
    /** What was asked for comes on the screen when nothing else is there. */
    private fun settle() {
        next?.let { next = null; it() }
        if (screen != null && screen !is Minigame) return
        val m = messages.firstOrNull()
        if (m != null) { if (!m.shown) show(m) } else if (screen == null && memories.isNotEmpty()) showMemory()
    }
    private fun chooseKeys() {
        val m = messages.firstOrNull()
        when {
            screen != null && (screen !is Minigame || m == null) -> if (menus.isNotEmpty()) desk.keys(4, if (menus.last().list[0].name == NOTHING) 0 else 16)
            m != null -> if (m.question) desk.keys(512, 256) else if (m.reading) desk.keys(4, 0) else desk.keys(0, 8)
            menus.isNotEmpty() || guide != null -> desk.keys(4, 16)
            fading != LIGHT -> desk.keys(0, 0)
            else -> desk.keys(1, 1024)
        }
    }
    private fun input(keys: Keys, ms: Int) {
        val s = screen; val m = messages.firstOrNull(); val guide = guide
        when {
            s != null -> inputScreen(s, keys, ms)
            m != null -> stepMessage(m, keys, ms)
            menus.isNotEmpty() -> stepMenu(keys)
            guide != null -> stepGuide(guide, keys)
            keys.pressed(Keys.STAR) && scene.view != null -> turnView()
            desk.back(keys) -> openMenu(pauseMenu().also { cursor.stop() })
            desk.left(keys) -> openMenu(gameMenu().also { cursor.stop() })
            !deeds!!.absorbed -> {
                cursor.steer(keys, false)
                if (keys.held(MOVES)) unwatch()
                if (keys.pressed(Keys.OK)) act()
            }
        }
    }
    private fun update(keys: Keys, ms: Int) {
        clock.advance(ms); viewNamed -= minOf(ms, viewNamed)
        if (!busy) { good.advance(ms); bad.advance(ms); crystal.advance(ms) } else (screen as? Memory)?.let { if (!it.coming) crystal.advance(ms) } // behind the picture
        val s = screen
        if (s == null && !stopped && messages.all { it.lesson != -1 } && menus.lastOrNull()?.look != Menu.FRAMED)
            for (i in wishes.indices) { wishes[i].advance(ms); if (!wishes[i].playing && (wishes[i].animation == WISH_KEPT || game.keptWishes[i] != -1)) wishes[i].play(WISH, true) }
        if (s != null) updateScreen(s, ms) else if (!busy) tick(keys, ms)
    }
    private fun show(m: Message) {
        if (!m.reading) ui.marquee.clear()
        desk.prepare(NoContent); desk.ask(m.text, m.title); m.shown = true
        // a long text gets the whole height and a scroll bar, as the help in the main menu does
        m.long = m.lesson != -1 || m.reading || content.forms.page.size > SHORT
        if (m.long) content.forms.page.set(ui, m.text, 216 * 17 / 20 - ui.scrollBarWidth, false)
        content.forms.page.top = 0
    }
    private fun stepMessage(m: Message, k: Keys, ms: Int) {
        content.forms.page.move(ui, k, ms)
        val yes = desk.yes(k); val no = desk.back(k)
        if (m.reading) { if (no) messages.remove(m); return }
        if ((yes || no) && m.lesson == -1 && screen == null) { ui.marquee.clear(); cursor.stop(); cursor.choose(ANYTHING) } // the place is entered anew
        if (yes || no) { if (yes || !m.question) m.then() else m.otherwise()
            // the message stays until the curtain is down
            if (!curtain.closing || leaving == null) messages.remove(m) }
    }
    private fun stepMenu(k: Keys) {
        val m = menus.last()
        if (desk.back(k)) { if (asked != null) company.told(); if (menus.size == 1) closeMenus() else if (menus.removeAt(menus.size - 1).look == Menu.FRAMED) scrolled = 0 else ui.marquee.clear() }
        else if (desk.yes(k)) m.list[m.menu.selected].action()
        else if (m.menu.moveDown(k)) ui.marquee.restart()
    }
    private fun inputScreen(s: Screen, keys: Keys, ms: Int) {
        if (menus.isNotEmpty()) { stepMenu(keys); if (menus.isEmpty() && s !is Building && (s !is Catalogue || s.page == Catalogue.Page.LOOK)) desk.keys(4, 16); if (menus.isEmpty() && s is Building) s.goOn() } // the other pages have chosen their keys
        else if ((s is Catalogue && s.page in ON_MAP || s is Placing) && keys.pressed(Keys.STAR) && scene.view != null) turnView()
        else {
            val arranging = s is Catalogue && s.page == Catalogue.Page.LOOK
            val placing = s is Building && s.page == Building.Page.PLACE
            s.input(keys, ms)
            if (placing && (s as Building).page == Building.Page.PLACE && desk.yes(keys)) { cursor.stop(); if (!s.begins()) { scrolled = 0; openMenu(placesMenu(s)) } }
            if (s is Shop && s.rare) rareGoods = true
            if (arranging && !s.closed && desk.yes(keys) && cursor.arrived) cursor.target?.let { game.talkTo(-1); openMenu(furnitureMenu(s as Catalogue, it)); cursor.stop(); asked = it }
        }
        if (s.closed) leave(s)
    }
    /** The menus over which a wish or a shop has come, they are there again afterwards. */
    private var aside: List<Choices> = emptyList()
    private fun leave(s: Screen) {
        if (s is WishCame) { screen = null; ui.marquee.clear(); cursor.choose(ANYTHING); menus += aside; aside = emptyList(); return }
        if (s is Shop && aside.isNotEmpty()) { screen = null; menus += aside; aside = emptyList(); cursor.stop(); ui.marquee.clear(); return }
        screen = null; closeMenus(); desk.keys(1, 1024); ui.marquee.clear(); cursor.stop(); cursor.choose(ANYTHING)
        if (s is Building && wallsMoved) { wallsMoved = false; scene.people.forEach { it.seekAgain() } }
        if (s is Memory) after(s)
        if (s is Placing && amongFurniture) { amongFurniture = false; val at = s.thing; arrange(); if (!at.gone) cursor.attach(at); return }
        if ((s is Catalogue || s is Building) && tool != -1) { scrolled = 0; openMenu(buildMenu().also { it.menu.selected = tool }); tool = -1 }
        // from a page the player comes back to its line of the menu
        if (s is Pages) gameMenu().let { m -> openMenu(m); m.menu.selected = m.list.indexOfFirst { it.name == s.page.title } }
    }
    private fun updateScreen(s: Screen, ms: Int) {
        if (s is Minigame) return
        val moves = s is Catalogue && s.page in ON_MAP + Catalogue.Page.DONE || s is Building && s.page == Building.Page.PLACE || s is Placing
        s.advance(ms)
        if (moves) { roll(ms); follow(ms) }
        if (s.closed) leave(s)
    }
    /** The help and the menu of the pause lie over the minigame, which stands meanwhile. */
    private fun stepMinigame(s: Minigame, k: Keys, ms: Int) {
        val message = messages.firstOrNull()
        if (message != null || menus.isNotEmpty()) {
            desk.begin(); curtain.advance(ms)
            if (left()) return
            if (curtain.moving) {} else if (message != null) stepMessage(message, k, ms) else stepMenu(k)
            desk.advance(ms)
            if (messages.isEmpty() && menus.isEmpty()) s.goOn()
            return
        }
        if (desk.back(k)) { desk.begin(); return openMenu(pauseMenu()) }
        s.step(k, ms)
        if (!s.closed) return
        screen = null; ui.marquee.clear(); cursor.stop(); cursor.choose(ANYTHING)
        deeds!!.played(playing, playedAt, s.result!!)
        if (playedAt?.gone == false) cursor.attach(playedAt)
        playedAt = null
    }
    /** The middle key: the menu of the thing under the cursor, or a walk there. */
    private fun act() {
        unwatch()
        if (!cursor.arrived) return
        val o = cursor.target
        if (o != null) { if (o !== hero) ask(o) else if (game.place == Game.Place.TOWN) openGuide(); return }
        val x = Ground.x(cursor.x, cursor.y); val y = Ground.y(cursor.x, cursor.y)
        if (scene.grid.free(Grid.cell(x), Grid.cell(y))) plan(Deeds.GO, null, x, y)
    }
    private fun follow(ms: Int) {
        val (x, y) = view()
        val fromX = camera.x; val fromY = camera.y
        if (cursor.held) { camera.push(scene.layers[0], leanX, leanY); return cursor.shift(camera.x - fromX, camera.y - fromY) }
        camera.follow(scene.layers[0], x, y, ms, guide != null)
        if (watched != null || riding) cursor.shift(camera.x - fromX, camera.y - fromY)
    }
    /** What the camera has to show. */
    private fun view(): Pair<Int, Int> {
        val at = watched
        var x = at?.pointX() ?: cursor.goalX; val y = at?.pointY() ?: cursor.goalY
        // the menu of a person is on the left, that of a thing on the right
        val beside = asked ?: (cursor.target as? Walker)?.takeIf { it.id == game.partner }
        if (at == null && beside != null) x += if (beside is Walker) -(WIDTH shl 14) else WIDTH shl 14
        return x to y
    }
    /** What the player has to see before the life goes on. */
    private fun waits(): Boolean {
        if (game.pause != 0) return false
        val finding = found
        when {
            thanks != null -> { messages += thanks!!; thanks = null }
            finding != null -> { found = null; open(finding()) }
            game.dreamCameTrue && !game.wentOn -> { game.wentOn = true; remember(Memory.DREAM, -1, texts[data.characters[game.character].name], texts[643]) }
            game.allReached && !game.rewarded -> { game.allReached = false; game.rewarded = true; guide = null; keep(); messages += Message(texts[502], 251) { remember(Memory.SUMMARY) } }
            wishCame -> { wishCame = false; if (game.wish == -1) return false; guide = null; aside = menus.toList(); menus.clear(); shake(600); screen = WishCame(desk) }
            delivered.isNotEmpty() && menus.isEmpty() && guide == null && !deeds!!.absorbed -> return unpack()
            else -> return false
        }
        cursor.stop()
        return true
    }
    /** The line at the bottom runs. */
    private fun roll(ms: Int) { if (ticker?.runs(ms) == false) ticker = null }
    private fun tick(keys: Keys, ms: Int) {
        if (fading != LIGHT && camera.arrived) fade(keys, ms)
        if (waits() || arriving != null) return
        roll(ms)
        val deeds = deeds!!; val company = deeds.company
        company.ownWill = settings.switches[OWN_WILL] == true
        setWear(); deeds.things(ms)
        if (cursor.target?.gone == true) cursor.attach(null)
        if (asked?.gone == true) closeMenus()
        if (fading == LIGHT) cursor.advance(ms, scene, asked != null)
        follow(ms)
        back.advance(ms); forth.advance(ms); if (!back.playing) back.play(674, true); if (!forth.playing) forth.play(676, true)
        if (fading != LIGHT || curtain.moving) return
        deeds.live(ms, messages.any { it.lesson == -1 && !it.question })
        shownFeeling = nearer(shownFeeling, game.feelingStrength, ms, 8)
        if (!hero.task.steps.contains(LEAVE)) {
            val work = game.workTime(0)
            if (ticker == null) if (work and 1 != 0) workLine(330) else if (work and 2 != 0) workLine(422)
        } else endWorkLine()
        deeds.others(ms)
        welcome()
        advanceQueue()
    }

    /** For checks: what takes the screen now. */
    val shown get() = if (arriving != null) "trip" else if (curtain.moving) "curtain" else window
    /** The same whatever the curtain does. */
    val window get() = screen?.takeIf { it !is Minigame || messages.isEmpty() && menus.isEmpty() }?.let { it::class.java.simpleName } ?: if (messages.isNotEmpty()) "message" else if (fading != LIGHT) "dark" else if (guide != null) "guide" else if (menus.isNotEmpty()) "menu" else ""

    /** For checks: the page about the player or the kind of the picture that is shown, and where the guide is. */
    val page get() = (screen as? Pages)?.page; val picture get() = (screen as? Memory)?.kind ?: -1; val guided get() = guide?.let { it.places[it.at] }
    /** For checks: the names in the open menu, the minigame that is on, also under a window, and the text of the window. */
    val lines get() = menus.lastOrNull()?.list?.map { it.name } ?: emptyList()
    val minigame get() = screen as? Minigame
    val reading get() = messages.firstOrNull()?.reading == true
    val said get() = messages.firstOrNull()?.text?.toString()

    /** For checks: all that a step shows and changes besides the life itself and the things. */
    val title get() = (messages.firstOrNull()?.title ?: menus.lastOrNull()?.title) ?: -1
    val building get() = screen as? Building
    val furniture get() = home
    fun pointAt(x: Int, y: Int) = cursor.place(x, y)
    val arranging get() = (screen as? Catalogue)?.page; val leap get() = deeds!!.leap; val others get() = company.print()
    fun zone(x: Int, y: Int) = ui.zones.find(x, y)
    fun print(name: (SceneObject?) -> String): String {
        val m = menus.lastOrNull()?.takeIf { screen == null && messages.isEmpty() }
        return "cur${cursor.x},${cursor.y},${name(cursor.target)} cam${camera.x},${camera.y} dark${minOf(dark, 1000)} mood$shownFeeling money${desk.shownMoney} plan${queue.joinToString("") { "${it.action}@${name(it.target)}," }} " +
            "rows${m?.let { "${it.title}:${it.menu.selected}:${it.list.joinToString("") { l -> "${l.name}," }}" } ?: ""}"
    }
    /** For checks: goes to a house, a district or, with -1 for both, the town; [arrive] does it. */
    fun visit(house: Int, district: Int, fromHouse: Boolean) { arriving = if (house != -1) { { openHouse(house, fromHouse) } } else if (district != -1) { { openDistrict(district) } } else { { game.place = Game.Place.BUILDING; game.map = 79; openTown() } } }
    val cursorAt get() = cursor.target
    fun visitWork() { messages.clear(); arriving = ::openWork }
    fun knowAll() { lessons += 0..63 }
    fun point(o: SceneObject) = cursor.attach(o)

    /** For checks: where a thing is on the screen now. */
    fun onScreen(o: SceneObject) = (o.pointX() - camera.x shr 16) + WIDTH / 2 to (o.pointY() - camera.y shr 16) + HEIGHT / 2

    // touches

    fun press(x: Int, y: Int): Touch {
        pressedRow = -1
        val s = screen
        val touch = desk.press(x, y) { row -> if (menus.isNotEmpty()) row(row) else s?.touch(row) }
        if (touch.held != 0 || guide != null || !onMap()) return touch
        if (cursor.under(x, y)) return Touch(Keys.OK, Keys.OK)
        cursor.held = y in 0..HEIGHT
        if (cursor.held) { hold(x, y); cursor.attach(null); lean(x, y) }
        return touch
    }
    /** A finger moves the cursor over the place. Near the edges of the screen the camera goes on by [leanX], [leanY] in every step. */
    private var leanX = 0; private var leanY = 0
    private fun onMap() = ::scene.isInitialized && menus.isEmpty() && messages.isEmpty() && (screen.let { it is Catalogue && it.page in ON_MAP || it is Building && it.page == Building.Page.PLACE || it is Placing } || screen == null && fading == LIGHT)
    /** The cursor is above the finger, so it can be seen. */
    private fun hold(x: Int, y: Int) = cursor.hold(scene, camera.x + (x - WIDTH / 2 shl 16), camera.y + (y - ABOVE - WIDTH / 2 shl 16))
    private fun lean(x: Int, y: Int) {
        fun of(at: Int, size: Int): Int {
            val edge = size * 25 / 100
            fun part(from: Int) = ((edge - from) * 100 / edge).coerceIn(20, 75) * 800000 / 100
            return if (at in size - edge + 1 until size) part(size - at) else if (at in 1 until edge) -part(at) else 0
        }
        leanX = of(x, WIDTH); leanY = of(y, HEIGHT)
    }
    private fun row(row: Int) { val m = menus.last().menu; if (m.selected == row) pressedRow = row else if (row < m.size) m.selected = row }
    fun drag(x: Int, y: Int): Touch {
        if (screen is Minigame && messages.isEmpty() && menus.isEmpty()) return Touch(0, 0)
        if (!onMap()) return if (screen != null || menus.isNotEmpty() || messages.isNotEmpty()) desk.drag(y) else Touch(0, 0)
        if (cursor.held && y in 0..HEIGHT) { hold(x, y); lean(x, y) } else cursor.held = false
        return Touch(0, 0)
    }
    fun release(x: Int, y: Int): Touch {
        if (cursor.held && onMap() && y in 0..HEIGHT) { hold(x, y); cursor.letGo(scene) }
        cursor.held = false
        val t = desk.release(); val open = pressedRow != -1 && messages.isEmpty() && menus.lastOrNull()?.menu?.selected == pressedRow; pressedRow = -1
        return if (open) Touch(Keys.OK, Keys.OK) else t
    }

    // pictures

    /** One phrase or two; [work] calls the player to work. */
    private class Ticker(val text: CharSequence, val more: CharSequence?, val from: Int, val width: Int, val work: Boolean = false) {
        var time = 0; var shift = 0
        /** False when it has gone out of sight. */
        fun runs(ms: Int): Boolean {
            time += ms
            if (time <= 2000) return true
            if (shift > width shl 16) return false
            shift += ms * 3276
            return true
        }
    }
    private var ticker: Ticker? = null
    private fun run(text: CharSequence, more: CharSequence? = null, work: Boolean = false) {
        val from = ui.width(text, Ui.BOLD) + 5
        ticker = Ticker(text, more, from, from + if (more == null) 0 else ui.width(more, Ui.BOLD) + 5, work)
    }
    private fun workLine(text: Int) = run(texts[text], null, true)
    private fun endWorkLine() { if (ticker?.work == true) ticker = null }
    private val clock = AnimationPlayer(g).apply { play(CLOCK_GOES, true) }
    private val good = AnimationPlayer(g).apply { play(725, true) }
    private val bad = AnimationPlayer(g).apply { play(724, true) }
    private val crystal = AnimationPlayer(g).apply { play(702, true) }
    private val wishes = Array(4) { AnimationPlayer(g) }
    private var shownFeeling = 0

    /** Whether there is a place in the frame that [Scene.light] has to be put on. */
    var lit = false; private set
    private var sinceDrawn = 0

    fun draw(out: Frame) {
        lit = false; out.isPlain()
        out.noClip()
        if (arriving != null) { out.color(0); return out.fillRect(0, 0, WIDTH, 320) }
        desk.curtain = curtain.moving
        picture(out)
        curtain.draw(out)
    }
    private fun picture(out: Frame) {
        val s = screen
        if (s is Minigame) {
            s.draw(out) {}
            if (messages.isNotEmpty() || menus.isNotEmpty()) { ui.zones.clear(); windows(out); desk.bar(out) }
            return
        }
        if (s != null) {
            s.draw(out) { place(out, s is Catalogue || s is Building || s is Placing, s !is Memory) }
            if (menus.isNotEmpty()) menu(out, menus.last())
            return
        }
        place(out, false)
        windows(out)
        desk.bar(out)
    }
    private fun windows(out: Frame) {
        val m = messages.firstOrNull()
        if (m != null && m.shown) desk.window(out, if (m.long) LONG_TEXT else Desk.QUESTION)
        else menus.lastOrNull()?.let { if (it.look == Menu.FRAMED) ui.shade(out); menu(out, it) }
    }
    /** All menus share the place to which they are scrolled. */
    private var scrolled = 0
    private fun menu(out: Frame, m: Choices) {
        m.menu.first = scrolled
        m.menu.draw(ui, out, m.look, m.wide, height = if (m.look and Menu.LEFT != 0) personTop else 0)
        scrolled = m.menu.first
    }
    private fun place(out: Frame, arranging: Boolean, pointed: Boolean = true) {
        setView()
        lit = settings.light && settings.extras && out.planes != null
        if (!lit) scene.light = null
        else {
            val light = scene.light ?: Light(scene).also { scene.light = it }
            light.move(sinceDrawn, game.exactMinute, (camera.x shr 16) - WIDTH / 2, (camera.y shr 16) - HEIGHT / 2, WIDTH, HEIGHT)
        }
        sinceDrawn = 0; out.soft = settings.extras
        scene.draw(out, camera.x, camera.y, 0, 0, WIDTH, HEIGHT)
        (screen as? Placing)?.let { out.clip(0, 0, WIDTH, HEIGHT); it.mark(out, (camera.x shr 16) - WIDTH / 2, (camera.y shr 16) - HEIGHT / 2); out.noClip() }
        (screen as? Building)?.let { out.clip(0, 0, WIDTH, HEIGHT); it.mark(out, (camera.x shr 16) - WIDTH / 2, (camera.y shr 16) - HEIGHT / 2); out.noClip() }
        out.soft = false
        val guide = guide
        if (guide == null) { if (arranging) ui.tab(out, 3, WIDTH - g.width(716) - 9, texts[BUILDING], g.height(716) + 2) else plans(out); time(out) }
        if (fading != LIGHT && camera.arrived) { val h = (minOf(dark, 1000) * HEIGHT / 1000 shr 1) + 1; out.color(0); out.fillRect(0, 0, WIDTH, h); out.fillRect(0, HEIGHT - h, WIDTH, h) }
        if (guide != null) { inTalk().let { if (it != -1) person(out, it) }; draw(out, guide) }
        else if (pointed && !toWork && screen.let { it !is Catalogue || it.page != Catalogue.Page.DONE && asked == null } && askedNow == null && !deeds!!.absorbed && messages.firstOrNull()?.lesson ?: -1 == -1) {
            out.clip(0, 0, WIDTH, HEIGHT)
            cursor.draw(ui, out, WIDTH / 2 - (camera.x shr 16), HEIGHT / 2 - (camera.y shr 16), cursor.target?.let { if (it === hero) null else nameOf(it) })
            out.noClip()
        }
        panel(out, arranging)
        if (viewNamed > 0 && scene.view != null) { val name = word(settings.view + 2); val w = ui.width(name, Ui.BOLD) + 24; ui.frame(out, WIDTH - w shr 1, 44, w, 22, 699, 52); ui.text(out, name, Ui.BOLD, WIDTH / 2, 55, Align.CENTER or Align.MIDDLE) }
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
            val of = p.target?.of
            val icon = if (p.action == Deeds.GO) 5 else if (of == null) ObjectType.NO_ANIMATION
                else if ((p.target is Walker || p.target.type in SPOKEN_TO) && game.place != Game.Place.TOWN) 10 else of.icon
            if (icon != ObjectType.NO_ANIMATION) g.draw(out, icon, 0, x, y)
            x += (if (i == 0) first else other) + 2
        }
    }
    /** Also when a place opens: the original paints it in the same step. */
    private fun setClock() = clock.play(if (busy) CLOCK_STANDS else if (game.hurry) CLOCK_RUNS else CLOCK_GOES, true)
    private fun time(out: Frame) {
        g.draw(out, 716, 0, WIDTH, 0)
        val hour = g.point(716, 0, 0); val day = g.point(716, 0, 1); val sign = g.point(716, 0, if (busy) 2 else if (game.hurry) 4 else 3)
        setClock()
        ui.text(out, Texts.clock(game.minuteOfDay), 2, WIDTH + hour[0] + 1, hour[1], Align.RIGHT)
        ui.text(out, texts[Game.DAY_NAMES[game.dayOfWeek]], 2, WIDTH + day[0] + 1, day[1])
        clock.draw(out, WIDTH + sign[0], sign[1])
    }
    private fun panel(out: Frame, arranging: Boolean) {
        val line = ticker; val tall = g.height(755); val who = inTalk()
        if (guide == null) person(out, who)
        if (!arranging && guide == null && who == -1) {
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
            if (line.time >= 1000 || line.time and 511 <= 255) {
                ui.text(out, line.text, Ui.BOLD, at[0] - (line.shift shr 16), y + at[1])
                line.more?.let { ui.text(out, it, Ui.BOLD, at[0] - (line.shift shr 16) + line.from, y + at[1]) }
            }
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

    /** Whom the menu on the screen is about; a menu under a message or a wish does not count. */
    private val askedNow get() = if (screen == null && messages.isEmpty()) asked else null
    /** Who is spoken to or asked about, -1 nobody. */
    private fun inTalk() = askedNow.let { if (it != null) (it as? Walker)?.id ?: -1 else if (game.talking) game.partner else -1 }
    /** The top of the box about somebody, 0 without it. */
    private var personTop = 0
    /** What the player and somebody are to each other, and what they do now. */
    private fun person(out: Frame, who: Int) {
        personTop = 0
        if (who == -1) return
        val near = game.turnsNear(who)
        // there is an empty line even when nothing is near
        var y = HEIGHT - 18 * (maxOf(near.size, 1) + 1) - if (ticker != null) g.height(755) else 0
        personTop = y
        desk.relation(out, 16, 3, y, 120, game.relations[who], Game.ONE, true)
        for ((i, n) in near.withIndex()) desk.relation(out, 17 + 2 * i, 3, y + 18 * (i + 1), 120, n.first, n.second, false)
        if (askedNow != null) return
        val name = if ((hero.target as? Walker)?.id == who) data.actions[hero.task.action].name else Ui.EMPTY
        y -= if (name != Ui.EMPTY) 30 else 18
        fun box(top: Int, h: Int) { ui.fill(out, 47, 3, top, 120, h); out.color(g.colors[48]); out.drawRect(3, top, 120, h) }
        box(y, 14)
        ui.text(out, texts[data.people[who].name], Ui.BOLD, 63, y + 7, Align.CENTER or Align.MIDDLE)
        if (name != Ui.EMPTY) { box(y + 14, 12); ui.fitted(out, texts[name], Ui.PLAIN, 5, y + 12, 116) }
    }

    // news

    override fun message(text: CharSequence, title: Int, picture: Int) {
        guide = null; cursor.stop()
        messages += Message(text, title) {
            when (picture) {
                1 -> travel { openTown() }
                2 -> if (hero.task.action == Walker.WORK) hero.interrupt()
                3 -> remember(Memory.JOB, -1, texts[947]); 4 -> remember(Memory.PROMOTION, -1, texts[496])
                6 -> lesson(30, 1031, 1030); 7 -> lesson(29, 1029, 1028)
            }
        }
        if (picture == 2) endWorkLine()
    }
    override fun line(text: CharSequence) = run(text)
    override fun lesson(number: Int, title: Int, text: Int) {
        if (!lessons.add(number) || settings.switches[TEACHING] != true) return
        closeMenus(); guide = null
        messages += Message(texts[text], title, number == 0, number) { if (number == 0) lesson(1, 923, 924) }
    }
    override fun moodCame(mood: Int) { deeds?.moodCame(mood) }
    override fun moodWent(mood: Int) { deeds?.moodWent(mood) }
    override fun fellAsleep() { deeds?.fellAsleep() }
    override fun accident() { deeds?.accident() }
    override fun died(text: CharSequence) { died = true; messages.clear(); memories.clear(); remember(Memory.END, -1, text) }
    override fun married(person: Int) = remember(Memory.WEDDING, person, texts[143])
    override fun wishCame(wish: Int) { wishCame = wish != -1 }
    override fun wishLeft(wish: Int) = run(texts[620], texts[data.wishes[wish].text])
    override fun wishKept(place: Int) { wishes[place].play(WISH_KEPT, false, true) }
    override fun wishDone(wish: Int, place: Int) {
        val id = data.wishes[wish].id
        if (id != null) { settings.addedDone += id; settings.addedGiven += id } else { settings.wishesDone = settings.wishesDone or (1L shl wish); settings.wishesGiven = settings.wishesGiven or (1L shl wish) }
        run(texts[348], texts[data.wishes[wish].text])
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
    override fun gathered(item: Int, many: Int) { found = { Gathered(desk, content.items, item, many) } }
    override fun shop(type: Int) { next = { aside = menus.toList(); menus.clear(); open(Shop(desk, type, content.items)) } }
    override fun catalogue() { next = ::furnish }
    /** Opens the list of the furniture that can be bought here. */
    fun furnish() {
        val shop = if (game.place == Game.Place.BUILDING) 0x8000000 shl game.map - FIRST_DISTRICT else 0
        open(Catalogue(desk, Furnishing(scene, home), scene, cursor, shop, ::sold))
    }
    override fun job(career: Int, position: Int) { next = { open(JobOffer(desk, career, position)) } }
    override fun quitJob() { next = { open(QuitJob(desk)) } }
    override fun promotion(career: Int, position: Int, refused: Boolean) = job(career, position)
    override fun leavingJob() = quitJob()
    override fun favour(number: Int, person: Int, done: Boolean) {
        val f = data.favours[number]
        val m = Message(texts[if (done) f.thanks else f.request], if (person == -1) 226 else data.people[person].name) { if (done) game.doFavour(number) }
        if (done) thanks = m else { guide = null; cursor.stop(); messages += m }
    }
    override fun poster() {
        val first = 425 + 8 * intArrayOf(79, 80, 81, 82).indexOf(game.map)
        if (first < 425) return
        var text: Int
        do text = random.range(first, first + 7) while (text == lastPoster)
        lastPoster = text; game.postersRead++
        tell(text, 985)
    }
    private var lastPoster = -1
    override fun goInto(place: SceneObject?) {
        if (place is Walker) return travel { openStreet(place) }
        val district = ENTRANCES[place?.type]; val number = content.houses.indexOfFirst { it.id == place?.type }
        if (district != null) travel { openDistrict(district) } else if (number != -1) travel { openHouse(number, false) }
    }
    override fun town() = travel { openTown() }
    override fun watch(at: SceneObject) { closeMenus(); cursor.jump(at); camera.snap(scene.layers[0], cursor.x, cursor.y) }
    override fun strolls(on: Boolean) {
        if (asked != null || guide != null || !on && watched !== hero) return
        if (on && hero.seen) return // the camera follows only who has left the screen
        cursor.loosen(); if (on) watched = hero else { watched = null; riding = true }
    }

    init {
        arriving = { openHouse(0, true) }
    }

    private object NoContent : FormContent
    companion object {
        /** Where the name of a house for the title of its menu is written. */
        private const val HOUSE_NAME = 10
        /** The same for the line about the look of the house. */
        private const val VIEW = 11; private const val BUILD = 12
        private val VIEWS_RU = listOf("ВИД ДОМА", "КАК В ОРИГИНАЛЕ", "ПОЛ", "СТЕНЫ", "КРЫША", "ВКЛЮЧИТЬ ДЕНЬ И НОЧЬ", "ВЫКЛЮЧИТЬ ДЕНЬ И НОЧЬ"); private val VIEWS_PL = listOf("WIDOK DOMU", "JAK W ORYGINALE", "PODŁOGA", "ŚCIANY", "DACH", "WŁĄCZ DZIEŃ I NOC", "WYŁĄCZ DZIEŃ I NOC")
        const val WIDTH = 240; const val HEIGHT = 266
        private const val LONG_TEXT = 2; private const val SHORT = 11
        /** The small face on the sign of a talk has the skin of the player. */
        private const val SIGNS = "sims_effects_ui"
        private val OF_TOWN = setOf("macromap_sims", "macromap_cars")
        private val OF_PEOPLE = Regex("sims_[mf]_(1_1_[ns]w|hair\\d+)")
        /** Lines of a menu beside a thing. */
        private const val LINES = 3
        /** Things that are spoken to. */
        private val SPOKEN_TO = setOf(127, 164)
        private const val LIGHT = 0; private const val CLOSING = 1; private const val DARK = 2; private const val OPENING = 3
        /** Hidden things that mark where people come in. */
        private const val INSIDE = 2; private const val STREET = 3
        private const val FIRST_DISTRICT = 79; private const val STREETSIDE = 84
        private val DISTRICTS = mapOf(79 to "district_art", 80 to "district_fashion", 81 to "district_festival", 82 to "district_sports", STREETSIDE to "streetside")
        /** Things on the map of the town and where they lead. */
        private val ENTRANCES = mapOf(111 to 79, 113 to 80, 112 to 81, 114 to 82)
        private val CAREERS = intArrayOf(79, 81, 80, 82)
        private val WELCOME = mapOf(79 to intArrayOf(17, 905, 906, 3), 81 to intArrayOf(19, 907, 908, 5), 80 to intArrayOf(18, 909, 910, 4), 82 to intArrayOf(20, 911, 912, 6))
        private const val TEACHING = 937; private const val REMINDING = 780; private const val OWN_WILL = 142
        /** The pages in the menu. */
        private val ORDER = intArrayOf(803, 796, 804, 798, 805, 801, 800)
        private const val CANCEL = 795; private const val NOTHING = 44
        private const val NOT_LISTED = 0x40000; private const val SEEDS = 32
        private const val SLEEP = 128; private const val FALL_ASLEEP = 6; private const val LEAVE = 25
        /** Flags of types. */
        private const val ANYTHING = 1; private const val NAMED = 16; private const val OF_SOMEBODY = 64; private const val GO_TO = 4096
        private const val MOVES = 8 or 16 or 32 or 64 or 128 or 256 or 512 or 1024
        private const val BUILDING = 794
        private const val CLOCK_GOES = 757; private const val CLOCK_RUNS = 756; private const val CLOCK_STANDS = 758
        private const val WISH = 709; private const val WISH_KEPT = 710; private const val WISH_DONE = 711
        private const val ABOVE = 40
        /** The name of [FurnitureList.chosen] in a saved life. */
        const val TOOLS_AT = "home.tools"
        private val CAREER_THINGS = FurnitureList.TOOLS.flatMap { it + 1..it + 3 }.toSet() + Memory.TROPHIES.toList()
        private val ON_MAP = setOf(Catalogue.Page.LOOK, Catalogue.Page.PLACE, Catalogue.Page.MOVE)
    }
}
