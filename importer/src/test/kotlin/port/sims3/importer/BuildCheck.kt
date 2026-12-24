package port.sims3.importer

import port.sims3.core.*

/** The house of the player built anew: through the keys with furniture in a new room, then thousands of works by chance. */
internal fun building(content: Content, save: (String, Session) -> Unit): Boolean {
    var good = true
    fun check(name: String, ok: Boolean) { println("${if (ok) "PASS" else "FAIL"} build: $name"); good = good && ok }
    if (content.surfaces.empty) { println("     build: no art/finish, run tools/finish.py"); return true }
    small(content, save, ::check)
    for (small in listOf(true, false)) delivery(content, small, save, ::check)
    val rich = Player(content, 33, small = false).run { enter(); messages(); session.store().replace(Regex("(?m)^money=.*"), "money=50000") }
    fun same(a: Map<String, IntArray>, b: Map<String, IntArray>) = a.keys == b.keys && a.all { (k, v) -> v.contentEquals(b[k]) }

    Player(content, 33, rich).run {
        enter(); messages(); wait(1000); messages()
        val play = session.play!!; val scene = play.scene; val shape = scene.view!!.shape
        fun idle() { var i = 0; while ((play.shown != "" || play.hero.task.action !in 0..2) && i++ < 300) { if (play.shown == "menu") tap(Keys.BACK); messages(); wait(200) } }
        fun open(tool: Building.Tool) { idle(); tap(Keys.LEFT_SOFT, 300); repeat(play.lines.indexOf(794)) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300); save("build_tools", session); repeat(tool.ordinal + 1) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300) }
        fun point(x: Int, y: Int) { play.pointAt(Ground.mapX(Grid.middle(x), Grid.middle(y)), Ground.mapY(Grid.middle(x), Grid.middle(y))); wait(1500) }
        val money = play.game.money; val first = scene.grid.cells.copyOf()
        open(Building.Tool.ROOM); check("the tool is open: ${play.building?.page}", play.building?.page == Building.Page.PLACE)
        // over the street, then a room beside the lower one
        point(12, 6); tap(Keys.OK, 300); point(16, 10); save("build_wrong", session); tap(Keys.OK, 300); save("build_wrong_menu", session); tap(Keys.OK, 300); tap(Keys.BACK, 300)
        check("nothing on the street", play.game.money == money && shape.changes().isEmpty() && play.building?.closed == false)
        point(-8, 9); tap(Keys.OK, 300); point(-1, 16); save("build_corner", session); tap(Keys.OK, 300); save("build_price", session); tap(Keys.OK, 500); save("build_room", session)
        val paid = money - play.game.money; val rooms = shape.room.max() + 1
        check("a room for $paid, $rooms rooms, openings ${shape.kind.count { it == HouseShape.OPENING }}", paid > 500 && rooms == 7 && shape.built)
        val grid = scene.grid.cells.copyOf()
        point(-4, 12); tap(Keys.OK, 300); repeat(play.building!!.places().size - 1) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300)
        check("back with the money and the ways", play.game.money == money && shape.changes().isEmpty() && scene.grid.cells.contentEquals(first))
        point(-8, 9); tap(Keys.OK, 300); if (play.shown == "menu" || play.lines.isNotEmpty()) tap(Keys.OK, 300); point(-1, 16); tap(Keys.OK, 300); tap(Keys.OK, 500)
        check("the same once more", play.game.money == money - paid && scene.grid.cells.contentEquals(grid))
        point(-4, 12); tap(Keys.BACK, 300); if (play.shown != "") tap(Keys.BACK, 300); check("the game goes on: ${play.shown}", play.shown == "")
        for ((name, mode) in listOf("floor" to HouseView.FLOOR, "walls" to HouseView.WALLS, "roof" to HouseView.ROOF, "plain" to HouseView.ORIGINAL)) { session.settings.view = mode; wait(1700); messages(); wait(50); save("build_look_$name", session) }
        session.settings.view = HouseView.FLOOR
        // a sofa in the new room, by the rules of the catalogue, and somebody sits down on it
        val f = Furnishing(scene, play.furniture); val room = shape.roomAt(-4, 12)
        val places = f.offer(SOFA); val marks = scene.objects.filter { it.has(ObjectType.PLACEMARK) && shape.roomAt(Grid.cell(it.x), Grid.cell(it.y)) == room }
        messages(); wait(50); save("build_marks", session); check("$places places for a sofa, ${marks.size} in the new room", marks.isNotEmpty())
        val sofa = f.buy(SOFA, marks[marks.size / 2])!!; check("the marks are gone", scene.objects.none { it.has(ObjectType.PLACEMARK) })
        idle(); val came = touch(sofa); save("build_sofa_menu", session); tap(Keys.OK, 300)
        var i = 0; while (play.hero.seat !== sofa && i++ < 200) { wait(200); messages() }
        save("build_sofa", session); check("the player sits there: $came, ${i / 5} s", play.hero.seat === sofa)
        val now = shape.changes(); val stored = session.store()
        Player(content, 33, stored).run { enter(); messages(); val s = session.play!!.scene; check("stored and read again", same(now, s.view!!.shape.changes()) && s.grid.cells.contentEquals(scene.grid.cells)); wait(3000); messages(); session.settings.view = HouseView.WALLS; wait(100); save("build_again", session) }
        val line = Regex("(?m)^build[.]cells=.*"); val cells = now.getValue("build.cells").toList()
        val broken = listOf("5", "", "-1,2", cells.drop(2).joinToString(","), cells.dropLast(6).joinToString(","), "2080,0,2081,0", cells.joinToString(",") { "$it" }.replace(",2", ",7"), "${HouseShape.at(1, 4)},2").map { b ->
            try { Player(content, 33, stored.replace(line, "build.cells=$b")).run { enter(); messages(); wait(5000); messages(); session.store(); if (session.play!!.scene.view!!.shape.built) 1 else 0 } } catch (e: Exception) { println(e); -1 }
        }
        check("damaged records cost the new walls at most: $broken", broken.all { it == 0 })
    }
    good = doors(content, rich, save, ::check, ::same) && good
    val anew = Player(content, 33, rebuilt(content, rich)).run { enter(); messages(); wait(2000); messages(); session.settings.view = HouseView.FLOOR; wait(100); save("build_rebuilt", session); session.play!!.scene.view!!.shape }
    check("a house with ${anew.room.max() + 1} rooms", anew.built && anew.room.max() == 9)
    return randomWorks(content, ::check) && good
}
private const val SOFA = 52

/** The house of new lives: everything in it is used, more is bought, and it can be built on. */
private fun small(content: Content, save: (String, Session) -> Unit, check: (String, Boolean) -> Unit) {
    Player(content, 21).run {
        enter(); messages(); wait(1000); messages()
        val play = session.play!!; val scene = play.scene; val shape = scene.view!!.shape; val game = play.game
        fun free() { var i = 0; while ((play.shown != "" || play.hero.task.action !in 0..2) && i++ < 400) { for (n in game.needs.indices) game.changeNeed(n, 60 shl 16); messages(); if (play.shown != "" && play.shown != "message") tap(Keys.BACK, 200) else wait(200) } }
        save("small", session); check("small: ${shape.kind.count { it == HouseShape.ROOM }} cells, not built anew", shape.kind.count { it == HouseShape.ROOM } == 53 && !shape.built)
        val all = content.houses[0].furniture.filter { it.type !in 10..15 }.groupingBy { it.type }.eachCount(); val now = HashMap<Int, Int>(); play.furniture.each { _, f -> now.merge(f.type, 1, Int::plus) }
        check("small: the things are those of the original", all == now)
        val taken = HashMap<Int, Int>(); var over = 0
        play.furniture.each { n, f ->
            val t = content.types[f.type]; val turned = f.direction and 1 == 1
            if (f.type in 47..66 && f.type != 53 && f.type != 65) for (i in 0 until if (turned) t.depth else t.width) for (j in 0 until if (turned) t.width else t.depth) {
                if (taken.put(HouseShape.at(f.x - i, f.y - j), n) != null || shape[f.x - i, f.y - j] != HouseShape.ROOM) over++
            }
        }
        check("small: ${taken.size} cells under furniture, wrong $over", over == 0)
        val idle = ArrayList<Int>()
        for (type in listOf(56, 47, 64, 61, 48, 52, 66, 49, 60, 59)) {
            free(); var used = false; if (type == 60) game.relations[(1 until game.relations.size).first { game.home(it) != 0 }] = 1 // somebody to call
            if (touch(type)) { tap(Keys.OK, 100); var i = 0; while (!used && i++ < 400) { wait(50); used = play.hero.task.action !in 0..2 || play.shown !in listOf("", "message", "menu"); messages(); if (!used && play.shown == "menu") tap(Keys.OK, 50) /* whom to call */ } }
            if (!used) { println("     $type: shown ${play.shown} ${play.lines}, action ${play.hero.task.action}"); save("small_$type", session); idle += type }
        }
        free(); check("small: not used: $idle", idle.isEmpty())
        val f = Furnishing(scene, play.furniture); val offers = BIG.associateWith { t -> f.offer(t).also { f.endOffer() } }
        println("     places $offers"); check("small: a stove, a chair and a lamp still fit", offers.getValue(62) > 0 && offers.getValue(50) > 0 && offers.getValue(59) > 0)
        fun make(name: String, w: Construction.Work) { check("small: $name for ${w.price}, ${w.reason}", w.reason == HouseShape.FINE); if (w.reason == HouseShape.FINE) { shape.build(w.cells, w.fits); scene.rebuilt() } }
        make("a room behind", Construction(scene, play.furniture).room(2, -3, 10, 1)); make("a room around the tools", Construction(scene, play.furniture).room(-3, -13, 6, -3))
        val view = session.settings.view; session.settings.view = HouseView.FLOOR; wait(100); save("small_more", session); session.settings.view = view
        // the walls are stored when they are built with the tool, so here it is the house as it was
        val stored = session.store()
        Player(content, 21, stored, small = false).run { enter(); messages(); check("small: it is the same house again", stored.contains(SmallHouse.NAME) && session.play!!.scene.view!!.shape.room.count { it >= 0 } == 53) }
        Player(content, 21, small = false).run { enter(); messages(); check("the house of the original is still there", session.play!!.scene.view!!.shape.room.max() == 5 && SmallHouse.NAME !in session.store()) }
    }
}

/** Things for hobbies: the player says where a new one is to stand, outside or inside, and may move it later. */
private fun delivery(content: Content, small: Boolean, save: (String, Session) -> Unit, check: (String, Boolean) -> Unit) {
    val label = if (small) "delivery" else "delivery to the old house"; var stored = ""
    class At(p: Player) { val play = p.session.play!!; val game = play.game; val list = play.furniture
        fun thing(tool: Int) = play.scene.objects.firstOrNull { it.type in tool + 1..tool + 3 }
        fun place(tool: Int): Furniture { var f: Furniture? = null; list.each { _, g -> if (g.type == tool) f = g }; return f!! }
        fun stands(tool: Int, type: Int, x: Int, y: Int) = thing(tool).let { it?.type == type && Grid.cell(it.x) == x && Grid.cell(it.y) == y && !it.marked(SceneObject.LIFTED) } && place(tool).let { it.x == x && it.y == y } }
    fun Player.home() { session.play!!.visit(0, -1, true); wait(3000); messages(); wait(300) }
    /** The cursor over the middle of the thing when that is to be at this cell. */
    fun Player.point(o: SceneObject, x: Int, y: Int) { val turned = o.direction and 1 == 1; val w = maxOf(if (turned) o.of.depth else o.of.width, 1) / 2; val d = maxOf(if (turned) o.of.width else o.of.depth, 1) / 2
        session.play!!.pointAt(Ground.mapX(Grid.middle(x - w), Grid.middle(y - d)), Ground.mapY(Grid.middle(x - w), Grid.middle(y - d))); wait(1500) }
    Player(content, 21, small = small).run {
        enter(); messages(); wait(1000); messages(); val a = At(this); val play = a.play; val game = a.game
        check("$label: nothing is asked at the beginning, ${play.shown}", play.shown == "")
        // a larger thing, 4 by 3 cells
        val at = a.place(25); game.carry(7, 1); home(); save("tool_new$small", session); check("$label: the question comes: ${play.shown}", play.shown == "Placing")
        tap(Keys.BACK, 300); check("$label: no answer, it stands where it stood", play.shown == "" && a.stands(25, 26, at.x, at.y)); home(); check("$label: it is not asked twice", play.shown == "")
        game.carry(8, 1); home(); check("$label: a better one is asked about: ${play.shown}", play.shown == "Placing" && a.thing(25)!!.type == 27)
        val o = a.thing(25)!!; val people = play.hero
        point(o, 24, 6); save("tool_wrong$small", session); tap(Keys.OK, 300); check("$label: not on the street", play.shown == "Placing")
        point(o, Grid.cell(people.x), Grid.cell(people.y)); tap(Keys.OK, 300); check("$label: not on the player", play.shown == "Placing")
        point(o, 6, 14); save("tool_right$small", session); tap(Keys.OK, 300); val lawn = play.scene.view!!.shape.let { s -> s.kind.indices.filter { s.kind[it] == HouseShape.OUTSIDE && s.plot[it] }.reversed() }; for (c in lawn) { if (play.shown != "Placing") break; point(o, HouseShape.x(c), HouseShape.y(c)); tap(Keys.OK, 100) }; wait(200)
        var x = Grid.cell(o.x); var y = Grid.cell(o.y); check("$label: it stands at $x, $y", play.shown == "" && a.stands(25, 27, x, y) && (x to y) != (at.x to at.y))
        // somebody can come to it
        var i = 0; while ((play.shown != "" || play.hero.task.action !in 0..2) && i++ < 300) { if (play.shown == "menu") tap(Keys.BACK); messages(); wait(200) }
        check("$label: it has a menu with a line to move it: ${touch(o)}, ${play.lines}", play.lines.size > 1 && play.lines.last() == 86)
        save("tool_menu$small", session); repeat(play.lines.size - 1) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300); check("$label: it is lifted by the menu: ${play.shown}", play.shown == "Placing" && o.marked(SceneObject.LIFTED))
        tap(Keys.BACK, 300); check("$label: and stays", play.shown == "" && a.stands(25, 27, x, y))
        // a small thing goes into the house
        val t = a.thing(17); if (t != null) {
            check("$label: the first thing has a menu", touch(t)); repeat(play.lines.size - 1) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300)
            val shape = play.scene.view!!.shape; var done = false
            for (c in shape.kind.indices.filter { shape.kind[it] == HouseShape.ROOM }) { point(t, HouseShape.x(c), HouseShape.y(c)); tap(Keys.OK, 100); if (play.shown == "") { done = true; break } }
            save("tool_inside$small", session); check("$label: the first thing is in the house at ${Grid.cell(t.x)}, ${Grid.cell(t.y)}", done && shape[Grid.cell(t.x), Grid.cell(t.y)] == HouseShape.ROOM)
        }
        // the same from the menu "building", with a reward of a career too
        i = 0; while ((play.shown != "" || play.hero.task.action !in 0..2) && i++ < 300) { messages(); wait(200) }
        val shape = play.scene.view!!.shape
        fun lawn(o: SceneObject, not: Int) { for (c in shape.kind.indices.filter { shape.kind[it] == HouseShape.OUTSIDE && shape.plot[it] && it != not }) { if (play.shown != "Placing") break; point(o, HouseShape.x(c), HouseShape.y(c)); tap(Keys.OK, 100) } }
        play.furniture.finishWork(1) { _, _ -> }; play.visit(0, -1, true); wait(3000); messages(); wait(300)
        val reward = play.scene.objects.firstOrNull { it.type == Memory.TROPHIES[1] }; check("$label: the reward stands", reward != null)
        tap(Keys.LEFT_SOFT, 300); repeat(play.lines.indexOf(794)) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300); val lines = play.lines.size; tap(Keys.OK, 300)
        check("$label: things are arranged from the menu of $lines lines: ${play.arranging}", lines == Building.Tool.entries.size + 1 && play.arranging == Catalogue.Page.LOOK)
        for (r in listOfNotNull(reward, a.thing(25))) {
            // the finger brings the cursor to it
            var k = 0; while (play.cursorAt !== r && k++ < 40) { val (px, py) = play.onScreen(r).let { (u, v) -> u.coerceIn(5, 235) to (v + 28).coerceIn(5, 262) }; session.press(px, if (k % 2 == 0) 230 else 40); session.step(25); session.drag(px, py); session.step(25); session.release(px, py); wait(400) }
            tap(Keys.OK, 300); save("career_menu${r.type}$small", session); val menu = play.lines
            // a trophy is turned to all its sides first
            val sides = HashSet<Int>()
            if (99 in menu) { repeat(4) { if (play.lines.isEmpty()) tap(Keys.OK, 300); tap(Keys.OK, 300); sides += r.direction }; if (play.lines.isEmpty()) tap(Keys.OK, 300); tap(Keys.DOWN, 50) }
            // in the old house it stands so close to the wall that nobody could come to its other side
            val turns = r === reward && r.of.sides != 0; if (turns && small) check("$label: ${r.type} is turned to $sides", sides.size == 4)
            tap(Keys.OK, 300); val lifted = play.shown; val from = HouseShape.at(Grid.cell(r.x), Grid.cell(r.y)); lawn(r, from); wait(200)
            var kept: Furniture? = null; play.furniture.each { n, f -> if (n == r.number) kept = f }
            check("$label: ${r.type} is moved while arranging: $menu, $lifted, then ${play.arranging}", menu.last() == 86 && menu.size == (if (turns && small) 2 else 1) && lifted == "Placing" && play.arranging == Catalogue.Page.LOOK && HouseShape.at(Grid.cell(r.x), Grid.cell(r.y)) != from && kept!!.x == Grid.cell(r.x) && kept!!.y == Grid.cell(r.y) && !r.marked(SceneObject.LIFTED))
            if (turns) check("$label: there it can be turned", Furnishing(play.scene, play.furniture).canTurn(r))
        }
        tap(Keys.BACK, 300); val menu = play.shown; tap(Keys.BACK, 300); messages(); check("$label: back through the menu: $menu", menu == "menu" && play.shown == "")
        x = Grid.cell(a.thing(25)!!.x); y = Grid.cell(a.thing(25)!!.y)
        stored = session.store(); val was = listOf(17, 25).map { a.place(it).let { f -> f.x to f.y } }
        Player(content, 21, stored, small = false).run { enter(); messages(); wait(500); messages(); val b = At(this)
            check("$label: stored and read again", b.play.shown == "" && b.stands(25, 27, x, y) && listOf(17, 25).map { b.place(it).let { f -> f.x to f.y } } == was)
            b.game.carry(9, 1); home(); check("$label: the best one is asked about: ${b.play.shown}", b.play.shown == "Placing" && b.thing(25)!!.type == 28); tap(Keys.OK, 300)
            check("$label: it takes the same place", b.play.shown == "" && b.stands(25, 28, x, y))
            for (n in 7..9) b.game.carry(n, -b.game.bag[n]); home(); check("$label: used up, nothing stands there: ${b.thing(25)?.type} ${b.play.shown} ${b.play.lines} ${b.play.said}, place ${b.list.known}", b.thing(25) == null && b.play.shown != "Placing"); b.game.carry(7, 1); home(); check("$label: the next one stands there again", b.stands(25, 26, x, y)) }
        // records from before the question and damaged ones
        val old = stored.lines().filter { !it.startsWith("home.tools") }.joinToString("\n"); val bad = stored.replace(Regex("(?m)^home.tools=.*"), "home.tools=25,999,-3,4,4,4,17,18")
        for ((n, s) in listOf("old" to old, "damaged" to bad)) Player(content, 21, s, small = false).run { enter(); messages(); wait(500); messages(); check("$label: $n records are read", At(this).let { it.stands(25, 27, x, y) }) }
    }
}

/** Doors and windows through the keys; the player goes through them, and a guest knocks at the front door only. */
private fun doors(content: Content, rich: String, save: (String, Session) -> Unit, check: (String, Boolean) -> Unit, same: (Map<String, IntArray>, Map<String, IntArray>) -> Boolean): Boolean {
    Player(content, 33, rich).run {
        enter(); messages(); wait(1000); messages()
        val play = session.play!!; val scene = play.scene; val view = scene.view!!; val shape = view.shape; val money = play.game.money
        fun idle() { var i = 0; while ((play.shown != "" || play.hero.task.action !in 0..2) && i++ < 300) { if (play.shown == "menu") tap(Keys.BACK); messages(); wait(200) } }
        fun open(tool: Building.Tool) { idle(); tap(Keys.LEFT_SOFT, 300); repeat(play.lines.indexOf(794)) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300); repeat(tool.ordinal + 1) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300) }
        fun point(i: Int) { play.pointAt(Ground.mapX(Grid.middle(HouseShape.x(i)), Grid.middle(HouseShape.y(i))), Ground.mapY(Grid.middle(HouseShape.x(i)), Grid.middle(HouseShape.y(i)))); wait(1500) }
        fun leave() { var i = 0; while ((play.building != null || play.shown == "menu") && i++ < 5) tap(Keys.BACK, 300) }
        val cells = shape.kind.indices; val inner = cells.filter { shape.kind[it] == HouseShape.OPENING && !shape.isKept(it) }
        open(Building.Tool.DOOR); check("the list of doors: ${play.building?.page}", play.building?.page == Building.Page.LIST); tap(Keys.DOWN, 50); tap(Keys.DOWN, 50); save("door_list", session); tap(Keys.OK, 300)
        for ((n, i) in inner.withIndex()) if (shape.fit[i] == 0 && shape.kind[i] == HouseShape.OPENING) { point(i); if (n == 0) save("door_place", session); tap(Keys.OK, 300); if (n == 0) save("door_menu", session); tap(Keys.OK, 300) }
        val many = cells.count { shape.fit[it] != 0 }; check("$many inner doors for ${money - play.game.money}", many >= 4 && play.game.money < money)
        val front = play.game.money; point(shape.front); tap(Keys.OK, 300); tap(Keys.OK, 300); check("another front door", shape.fit[shape.front] == 3 && play.game.money == front - 100); leave()
        // the garden: the nearest outer wall of the first room that takes a door
        val garden = cells.first { i -> shape.kind[i] == HouseShape.WALL && Construction(scene, play.furniture).door(i, 4).let { it != null && it.reason == HouseShape.FINE } && shape.across(shape.kind, i).let { shape.kind[i - it] == HouseShape.OUTSIDE || shape.kind[i + it] == HouseShape.OUTSIDE } }
        open(Building.Tool.DOOR); repeat(3) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300); point(garden); tap(Keys.OK, 300); tap(Keys.OK, 300); check("a door to the garden", shape.kind[garden] == HouseShape.OPENING && shape.fit[garden] == 4); leave()
        open(Building.Tool.WINDOW); tap(Keys.OK, 300)
        val outer = cells.filter { i -> i % 3 == 0 && Construction(scene, play.furniture).window(i, 1)?.reason == HouseShape.FINE }.take(5); for (i in outer) { point(i); if (i == outer[0]) save("window_place", session); tap(Keys.OK, 300); tap(Keys.OK, 300) }
        check("${cells.count { shape.fit[it] != 0 && shape.kind[it] == HouseShape.WALL }} windows", cells.count { shape.fit[it] != 0 && shape.kind[it] == HouseShape.WALL } >= 4); leave()
        val before = play.game.money; val had = shape.changes()
        open(Building.Tool.DEMOLISH); point(garden); tap(Keys.OK, 300); save("door_away", session); tap(Keys.OK, 300)
        check("the door to the garden is a wall again, ${play.game.money - before} came back", shape.kind[garden] == HouseShape.WALL && shape.fit[garden] == 0 && play.game.money == before + 20)
        tap(Keys.OK, 300); repeat(play.building!!.places().size - 1) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300); check("taken back", same(shape.changes(), had) && play.game.money == before); leave()
        // through all rooms: the doors open for the player and shut behind
        session.settings.view = HouseView.WALLS; val hero = play.hero; val came = HashSet<Int>(); val unseen = ArrayList<Int>(); var shut = 0; var last = -1
        val ways = cells.filter { shape.kind[it] == HouseShape.OPENING && shape.fit[it] != 0 && it != shape.front }
        repeat(1500) { k ->
            if (k % 25 == 0 && play.shown == "" && play.hero.task.action in 0..2) { val n = came.size; val to = ways.filter { it !in came }.ifEmpty { ways }[n % maxOf(1, ways.size - n)]; val by = shape.across(shape.kind, to); val at = listOf(to - by, to + by).maxBy { kotlin.math.abs(HouseShape.x(it) - Grid.cell(hero.x)) + kotlin.math.abs(HouseShape.y(it) - Grid.cell(hero.y)) }
                play.pointAt(Ground.mapX(Grid.middle(HouseShape.x(at)), Grid.middle(HouseShape.y(at))), Ground.mapY(Grid.middle(HouseShape.x(at)), Grid.middle(HouseShape.y(at)))); wait(600); tap(Keys.OK, 100) }
            wait(100); messages(); val i = HouseShape.at(Grid.cell(hero.x), Grid.cell(hero.y))
            if (i in ways) { if (view.isOpen(i)) { if (came.add(i)) save("door_open${came.size}", session) } else if (last == i) unseen += i }; last = i
            shut += ways.count { d -> !view.isOpen(d) }
        }
        check("went through ${came.size} doors of ${ways.size}, walked into ${unseen.size} shut ones", came.size >= 3 && unseen.isEmpty() && shut > 1500)
        val stored = session.store(); val now = shape.changes()
        Player(content, 33, stored).run { enter(); messages(); check("doors and windows are stored", same(now, session.play!!.scene.view!!.shape.changes())); wait(500); save("door_again", session) }
        // the number of a door is unknown, the pairs are odd, the window is in a corner, the garden is open
        val fits = Regex("(?m)^build[.]fits=.*"); val worse = listOf("5", "", "-1,2,99999,1", "$garden,998", "2080,3,2081,0", "$garden,-4").map { b ->
            try { Player(content, 33, stored.replace(fits, "build.fits=$b")).run { enter(); messages(); wait(3000); messages(); session.store(); session.play!!.scene.view!!.shape.let { s -> s.fault(s.kind) } } } catch (e: Exception) { println(e); -1 }
        }
        check("damaged doors do no harm: $worse", worse.all { it == 0 })
        val bare = with(content) { Content(ui, forms, data, wardrobe, types, styles, items, recipes, houses, places, streetTiles, wallTiles, sounds, names) }
        Player(bare, 33, stored).run { enter(); messages(); session.settings.view = HouseView.WALLS; wait(500); save("door_bare", session); check("they stay without the pictures", same(now, session.play!!.scene.view!!.shape.changes())) }
    }
    return true
}

/** Doors in many openings, one to the garden, another front door, windows all around. */
internal fun fitted(scene: Scene, list: FurnitureList, tell: (String, Construction.Work) -> Unit = { _, _ -> }) {
    val shape = scene.view!!.shape; val all = shape.kind.indices
    fun make(name: String, w: Construction.Work?): Boolean { if (w == null || w.reason != HouseShape.FINE) return false; tell(name, w); shape.build(w.cells, w.fits); scene.rebuilt(); return true }
    check(make("front door", Construction(scene, list).door(shape.front, 5))) { "no other front door" }
    var n = 1; for (i in all) if (shape.kind[i] == HouseShape.OPENING && shape.fit[i] == 0 && make("door $n", Construction(scene, list).door(i, 1 + n % 14))) n += 1
    fun outer(i: Int) = shape.kind[i] == HouseShape.WALL && shape.across(shape.kind, i).let { it != 0 && (shape.kind[i - it] == HouseShape.OUTSIDE || shape.kind[i + it] == HouseShape.OUTSIDE) }
    var garden = 0; for (i in all.reversed()) if (garden < 2 && outer(i) && i % 5 == 2 && make("garden door", Construction(scene, list).door(i, 4 + garden))) garden++
    var k = 0; for (i in all) if (outer(i) && (HouseShape.x(i) + HouseShape.y(i)) % 3 == 0 && make("window $k", Construction(scene, list).window(i, 1 + k % 15))) k++
    check(scene.objects.count { it.of.kind == ObjectType.KIND_DOOR } == 1) { "guests knock at any of several doors" }
    check(n > 4 && garden == 2 && k > 10) { "$n doors, $garden to the garden, $k windows" }
}

/** The same lives in a house with three more rooms, a new wall and one wall less. */
internal fun rebuilt(content: Content, stored: String): String {
    val plan = content.houses[0]; val list = FurnitureList(plan.furniture)
    val scene = SceneBuilder(content.ui.graphics, content.types, content.styles, Random(1), content.surfaces).house(plan, content.streetTiles, content.wallTiles, list, home = true) { if (it in setOf(17, 21, 25, 29)) -1 else it }; val shape = scene.view!!.shape
    for (make in listOf<Construction.() -> Construction.Work>({ room(-8, 9, -1, 18) }, { wall(line(-7, 13, -2, 13)) }, { room(-12, -11, -5, -5) }, { room(-20, -3, -12, 6) }, { opening(HouseShape.at(-7, 2))!! })) {
        val w = Construction(scene, list).make(); check(w.reason == HouseShape.FINE) { "work ${w.reason}" }; shape.build(w.cells, w.fits); scene.rebuilt()
    }
    fitted(scene, list)
    val lines = shape.changes().map { (k, v) -> "$k=${v.joinToString(",")}" }
    return stored.lines().flatMap { if (it.startsWith("#life ") || it.startsWith("#safe ")) listOf(it) + lines else listOf(it) }.joinToString("\n")
}

private fun randomWorks(content: Content, check: (String, Boolean) -> Unit): Boolean {
    val bought = setOf(17, 21, 25, 29); val wrong = java.util.Collections.synchronizedList(ArrayList<String>()); val done = java.util.concurrent.ConcurrentHashMap<String, Int>()
    fun count(what: String) { done.merge(what, 1, Int::plus) }
    (0 until SEEDS).map { seed -> java.util.concurrent.CompletableFuture.runAsync { try {
        val plan = content.houses[0].let { if (seed % 2 == 0) SmallHouse.of(it) else it }; val r = java.util.Random(seed.toLong()); val list = FurnitureList(plan.furniture)
        fun house(changes: Map<String, IntArray>) = SceneBuilder(content.ui.graphics, content.types, content.styles, Random(1), content.surfaces).house(plan, content.streetTiles, content.wallTiles, list, home = true, changes = changes) { if (it in bought) -1 else it }
        val scene = house(emptyMap()); val shape = scene.view!!.shape; val paths = PathFinder(scene.grid); val from = scene.entrances.first { it.type == HouseShape.INSIDE }
        fun bad(what: String) { wrong += "seed $seed: $what" }
        fun reached(x: Int, y: Int) = x == from.x && y == from.y || paths.find(Grid.middle(from.x), Grid.middle(from.y), Grid.middle(x), Grid.middle(y), PathFinder.STRAIGHT).isNotEmpty()
        fun usable(o: SceneObject) = (0 until o.of.spotCount).any { reached(Grid.cell(o.spotX(it)), Grid.cell(o.spotY(it))) }
        fun used() = scene.objects.filter { it.of.spotCount > 0 && usable(it) }
        var money = 0; val history = ArrayList<Triple<Map<String, IntArray>, Int, ByteArray>>()
        repeat(WORKS) {
            val rules = Construction(scene, list); fun cell() = r.nextInt(44) - 24 to r.nextInt(44) - 21
            fun some(kind: Byte) = shape.kind.indices.filter { shape.kind[it] == kind }.let { all -> all.filter { shape.first(it) != kind }.ifEmpty { all } }.let { it[r.nextInt(it.size)] }
            val (x, y) = cell()
            val (name, work) = when (r.nextInt(14)) {
                in 0..3 -> "room" to rules.room(x, y, x + r.nextInt(12) - 1, y + r.nextInt(12) - 1)
                in 4..5 -> { val n = r.nextInt(14); "wall" to rules.wall(if (r.nextBoolean()) rules.line(x, y, x + n, y) else rules.line(x, y, x, y + n)) }
                6 -> "opening" to rules.opening(some(HouseShape.WALL)); 7 -> "no wall" to rules.noWall(some(HouseShape.WALL)); 8 -> "no room" to rules.noRoom(some(HouseShape.ROOM))
                9 -> "door" to rules.door(if (r.nextInt(5) == 0) shape.front else some(if (r.nextBoolean()) HouseShape.WALL else HouseShape.OPENING), 1 + r.nextInt(14)); 10 -> "window" to rules.window(some(HouseShape.WALL), 1 + r.nextInt(15))
                11 -> "bare" to shape.fit.indices.filter { shape.fit[it] != 0 }.let { if (it.isEmpty()) null else rules.bare(it[r.nextInt(it.size)]) }
                12 -> { val i = some(HouseShape.WALL); val cx = HouseShape.x(i); val cy = HouseShape.y(i); val n = r.nextInt(5); "wide" to rules.openings(if (r.nextBoolean()) rules.line(cx, cy, cx + n, cy) else rules.line(cx, cy, cx, cy + n)) }
                else -> {
                    // furniture between the works
                    val f = Furnishing(scene, list); val type = BIG[r.nextInt(BIG.size)]; val before = used()
                    if (!list.full && f.offer(type) > 0) { val marks = scene.objects.filter { it.has(ObjectType.PLACEMARK) }; val o = f.buy(type, marks[r.nextInt(marks.size)])!!; count("furniture")
                        if (shape.built || shape.free) { if (o.of.spotCount > 0 && !usable(o)) bad("$type at ${Grid.cell(o.x)},${Grid.cell(o.y)} cannot be used"); before.firstOrNull { !usable(it) }?.let { bad("${it.type} cut off by $type") }
                            for (n in 0..shape.room.max()) if (shape.room.indices.none { shape.room[it] == n && reached(HouseShape.x(it), HouseShape.y(it)) }) bad("room $n closed by $type at ${Grid.cell(o.x)},${Grid.cell(o.y)}") }
                        history.clear(); money = 0 } else f.endOffer()
                    "" to null
                }
            }
            if (work == null) return@repeat
            if (work.reason != HouseShape.FINE) { count("refused ${work.reason}"); return@repeat }
            val before = used(); history += Triple(shape.changes(), work.price, scene.grid.cells.copyOf()); money += work.price
            val was = shape.kind.copyOf(); shape.build(work.cells, work.fits); scene.rebuilt(); count(name)
            for (i in shape.fit.indices) if (shape.fit[i] != 0) { if (!shape.suits(shape.kind, shape.fit, i)) bad("${shape.fit[i]} is left in the air after $name")
                if (shape.kind[i] == HouseShape.OPENING && was[i] == HouseShape.WALL) { val by = shape.across(shape.kind, i); for (j in listOf(i - by, i + by)) if (name == "door" && !reached(HouseShape.x(j), HouseShape.y(j))) bad("a door leads nowhere") } }
            before.firstOrNull { !usable(it) }?.let { bad("${it.type} cut off by $name at $x,$y") }
            val open = shape.kind.indices.filter { shape.kind[it] == HouseShape.ROOM }.groupBy { shape.room[it] }
            for ((n, cells) in open) if (cells.none { reached(HouseShape.x(it), HouseShape.y(it)) }) bad("room $n of ${cells.size} cells has no way in after $name at $x,$y")
            val again = house(shape.changes())
            if (!again.view!!.shape.kind.contentEquals(shape.kind) || !again.grid.cells.contentEquals(scene.grid.cells)) bad("read again it is another house after $name at $x,$y")
            if (!again.view!!.shape.fit.contentEquals(shape.fit)) bad("read again it has other doors after $name")
            for (n in 0..1) if (!again.view!!.shape.finish[n].contentEquals(shape.finish[n]) || !again.view!!.shape.floor.contentEquals(shape.floor)) bad("read again it has other colours after $name")
            // now and then all is taken back
            if (r.nextInt(12) == 0) {
                while (history.isNotEmpty()) { val (changes, price, grid) = history.removeAt(history.size - 1); shape.change(changes, content.styles); scene.rebuilt(); money -= price; if (!scene.grid.cells.contentEquals(grid)) bad("back, but the ways are others") }
                if (money != 0) bad("back, but $money are missing"); count("taken back")
            }
        }
    } catch (e: Throwable) { wrong += "seed $seed: $e ${e.stackTrace.take(4)}" } } }.forEach { it.join() }
    check("$SEEDS houses of $WORKS works ${java.util.TreeMap(done)}; wrong ${wrong.size}: ${wrong.take(6)}", wrong.isEmpty() && listOf("room", "wall", "opening", "no wall", "no room", "door", "window", "bare", "wide", "furniture", "taken back").all { (done[it] ?: 0) > 20 })
    return wrong.isEmpty()
}
private const val SEEDS = 72; private const val WORKS = 250
private val BIG = intArrayOf(48, 49, 50, 52, 56, 59, 61, 62, 64, 63, 67)
