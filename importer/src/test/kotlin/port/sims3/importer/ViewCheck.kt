package port.sims3.importer

import port.sims3.core.*

/** The house of the player in other colours: through the keys, back, stored, read again, damaged. */
private fun paints(content: Content, save: (String, Session) -> Unit): Boolean {
    var good = true
    fun check(name: String, ok: Boolean) { println("${if (ok) "PASS" else "FAIL"} paint: $name"); good = good && ok }
    if (content.surfaces.empty) { println("     paint: no art/finish, run tools/finish.py"); return true }
    val fonts = content.ui.fonts
    val texts = with(content.surfaces) { floors + walls + roofs + doors + windows }.flatMap { it.names } + Building.RU + Building.PL
    check("${texts.size} texts, letters that are not in the fonts: ${texts.flatMap { it.toList() }.filter { c -> c != ' ' && (!fonts[Ui.BOLD].has(c) || !fonts[Ui.PLAIN].has(c)) }.toSet()}", texts.all { t -> t.all { it == ' ' || fonts[Ui.BOLD].has(it) && fonts[Ui.PLAIN].has(it) } })
    val rich = Player(content, 21).run { enter(); messages(); session.store().replace(Regex("(?m)^money=.*"), "money=20000") }
    Player(content, 21, rich).run {
        enter(); messages(); wait(1000); messages()
        val play = session.play!!; val shape = play.scene.view!!.shape; val first = shape.changes()
        fun open(tool: Building.Tool) {
            var i = 0; while ((play.shown != "" || play.hero.task.action !in 0..2) && i++ < 200) { if (play.shown == "menu") tap(Keys.BACK); messages(); wait(200) }
            tap(Keys.LEFT_SOFT, 300); repeat(play.lines.indexOf(794)) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300); if (tool == Building.Tool.FLOOR) save("paint_tools", session)
            repeat(tool.ordinal + 1) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300)
        }
        /** Sample [n], then the line [at] of the places. */
        fun use(n: Int, at: Int, name: String) {
            repeat(60) { tap(Keys.UP, 25) }; repeat(n) { tap(Keys.DOWN, 25) }; save("paint_${name}_list", session); tap(Keys.OK, 300)
            tap(Keys.OK, 300); save("paint_${name}_menu", session); repeat(at) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300); save("paint_$name", session)
        }
        val money = play.game.money
        open(Building.Tool.FLOOR); check("the list of floors is open: ${play.shown}", play.building?.page == Building.Page.LIST)
        use(8, 0, "floor"); val afterRoom = play.game.money; val room = shape.changes()
        check("a room for ${money - afterRoom}, ${room["paint.floor"]?.size?.div(2)} cells", afterRoom < money && room.keys == setOf("paint.floor"))
        // once more only the last line is there: back
        tap(Keys.OK, 300); tap(Keys.OK, 300)
        check("back with the money: ${play.game.money}", play.game.money == money && shape.changes() == first)
        tap(Keys.BACK, 200); use(3, 1, "cell"); check("one cell: ${shape.changes()["paint.floor"]?.toList()}", shape.changes()["paint.floor"]?.size == 2)
        tap(Keys.BACK, 200); tap(Keys.BACK, 300); check("back in the menu: ${play.shown}", play.shown == "menu" && play.lines.size == Building.Tool.entries.size + 1); tap(Keys.BACK, 300); check("the game goes on: ${play.shown}", play.shown == "")
        open(Building.Tool.WALL); use(37, 0, "wall"); tap(Keys.BACK, 200); tap(Keys.BACK, 300)
        open(Building.Tool.FRONT); use(12, 0, "front"); tap(Keys.BACK, 200); tap(Keys.BACK, 300)
        open(Building.Tool.ROOF); use(2, 0, "roof"); tap(Keys.BACK, 200); tap(Keys.BACK, 300)
        val now = shape.changes(); check("all is painted: ${now.mapValues { it.value.size }}", now.keys == HouseShape.NAMES.take(4).toSet())
        save("paint_game", session)
        fun same(a: Map<String, IntArray>, b: Map<String, IntArray>) = a.keys == b.keys && a.all { (k, v) -> v.contentEquals(b[k]) }
        val stored = session.store()
        fun again(text: String) = Player(content, 21, text).run { enter(); messages(); session.play!!.scene.view!!.shape.changes() to session.store() }
        val (kept, twice) = again(stored)
        check("stored and read again", same(now, kept) && HouseShape.NAMES.take(4).all { n -> twice.lines().first { it.startsWith("$n=") } == stored.lines().first { it.startsWith("$n=") } })
        // without the pictures the numbers stay
        val bare = with(content) { Content(ui, forms, data, wardrobe, types, styles, items, recipes, houses, places, streetTiles, wallTiles, sounds, names) }
        val (without, _) = Player(bare, 21, stored).run { session.settings.view = 2; enter(); messages(); wait(500); session.play!!.scene.view!!.shape.changes() to session.store() }
        check("the same without the pictures", same(now, without))
        val broken = listOf("5", "-7,101,99999,3,5", "2080,-5,2080,100,2080,99", "").map { b -> try { again(stored.replace(Regex("(?m)^paint[.](floor|left|right|roof)=.*"), "paint.$1=$b")).first.size } catch (e: Exception) { println(e); -1 } }
        check("damaged records only lose the paint: $broken", broken.all { it in 0..1 })
        check("a life of before has no paint", again(rich).first.isEmpty())
        // with nothing in the purse
        Player(content, 21, stored.replace(Regex("(?m)^money=.*"), "money=1")).run {
            enter(); messages(); wait(1000); messages(); val p = session.play!!; val was = p.scene.view!!.shape.changes()
            var i = 0; while ((p.shown != "" || p.hero.task.action !in 0..2) && i++ < 200) { messages(); wait(200) }
            tap(Keys.LEFT_SOFT, 300); repeat(p.lines.indexOf(794)) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300); repeat(Building.Tool.ROOF.ordinal + 1) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300); tap(Keys.OK, 300); tap(Keys.OK, 300); tap(Keys.OK, 300)
            save("paint_poor", session); check("no money: ${p.building?.page}, ${p.game.money}", p.building?.page == Building.Page.NO_MONEY && p.game.money >= 0 && same(was, p.scene.view!!.shape.changes()))
            tap(Keys.OK, 300); check("goes on: ${p.building?.page}", p.building?.page == Building.Page.PLACE)
        }
    }
    return good
}

/** The looks of houses: the cells against the grid of the original, the order of walls and things, the key, the menu and the store. */
internal fun views(content: Content, save: (String, Session) -> Unit): Boolean {
    var good = true
    fun check(name: String, ok: Boolean) { println("${if (ok) "PASS" else "FAIL"} view: $name"); good = good && ok }
    val bought = setOf(17, 21, 25, 29)
    val big = Frame(1024, 512)
    var cells = 0; var outdoors = 0; var pieces = 0; val wrong = ArrayList<String>(); val early = ArrayList<String>(); var pairs = 0
    for ((n, plan) in content.houses.withIndex()) {
        val built = HouseBuilder(content.styles, Random(1)).also { it.build(plan) }; val shape = HouseShape(plan, built.grid)
        for (i in shape.kind.indices) {
            val x = HouseShape.x(i); val y = HouseShape.y(i); val c = built.grid[x, y]
            val expected = when (shape.kind[i]) { HouseShape.WALL -> if (c and Grid.SOLID == 0) Grid.BLOCKED.also { pieces++ } else Grid.BLOCKED or Grid.SOLID; HouseShape.ROOM -> Grid.ROOM or shape.room[i] + 1; else -> 0 }
            cells++
            // the original closes the grass behind its high walls and the edge of the map too
            if (shape.kind[i] == HouseShape.OUTSIDE && c and 255 == Grid.BLOCKED) outdoors++
            else if (c and 255 != expected) wrong += "house $n $x,$y ${c and 255} and not $expected"
        }
        val scene = SceneBuilder(content.ui.graphics, content.types, content.styles, Random(1)).house(plan, content.streetTiles, content.wallTiles) { if (it in bought) -1 else it }
        scene.view!!.mode = HouseView.WALLS; scene.draw(big, 512 shl 16, 256 shl 16, 0, 0, 1024, 512)
        // the walls that come before a thing are those behind it or behind an earlier one: none of them may stand in front of it
        val before = HashSet<Pair<Int, Int>>(); val walls = shape.kind.indices.filter { shape.kind[it] == HouseShape.WALL }.map { HouseShape.x(it) to HouseShape.y(it) }
        for (o in scene.order) {
            if (o.player.animation == ObjectType.NO_ANIMATION || o.of.kind == ObjectType.KIND_DOOR) continue
            val cx = Grid.cell(o.x); val cy = Grid.cell(o.y); val turned = o.direction and 1 == 1
            val w = maxOf(if (turned) o.of.depth else o.of.width, 1); val d = maxOf(if (turned) o.of.width else o.of.depth, 1)
            walls.filterTo(before) { (x, y) -> x <= cx && y <= cy }
            for ((x, y) in before) { pairs++; if (x > cx - w && y > cy - d && (x > cx || y > cy)) early += "house $n thing ${o.type} at $cx,$cy, wall $x,$y" }
        }
    }
    check("$cells cells of ${content.houses.size} houses, $outdoors closed only by the original, $pieces pieces of walls in openings; wrong ${wrong.take(5)}", wrong.isEmpty() && pieces == 2)
    check("$pairs pairs of a wall and a thing after it; hidden walls ${early.take(5)}", early.isEmpty() && pairs > 1000)
    val fonts = content.ui.fonts; for (c in "ВИДОМАКРГНЛЕПСТЫШWIDOKJAŁGŚCNYPHRE") if (!fonts[Ui.BOLD].has(c)) check("no letter $c", false)

    Player(content, 21).run {
        enter(); messages(); wait(1000); messages()
        fun shot(name: String): IntArray { save("view_$name", session); return session.frame.pixels.copyOf() }
        val seen = arrayListOf(shot("original"))
        for (name in listOf("floor", "walls", "roof")) { tap(Keys.STAR, 100); save("view_${name}_name", session); wait(1600); messages(); seen += shot(name) }
        check("four looks differ", seen.indices.all { i -> (0 until i).all { !seen[it].contentEquals(seen[i]) } } && session.settings.view == HouseView.ROOF)
        val again = Player(content, 21, session.store())
        check("the look is stored: ${again.session.settings.view}", again.session.settings.view == HouseView.ROOF)
        // back to the first look through the menu; the line is the last one
        val play = session.play!!
        var i = 0; while ((play.shown != "" || play.hero.task.action !in 0..2) && i++ < 200) { if (play.shown == "menu") tap(Keys.BACK); messages(); wait(200) }
        tap(Keys.LEFT_SOFT, 300); repeat(play.lines.size) { tap(Keys.DOWN, 50) }; save("view_menu", session); tap(Keys.OK, 300); save("view_list", session)
        repeat(4) { tap(Keys.UP, 50) }; tap(Keys.OK, 300)
        check("the menu brings the original back: ${session.settings.view}, ${play.shown}", session.settings.view == HouseView.ORIGINAL && play.shown == "")
        // the furniture is arranged with walls, but never under the roof
        repeat(3) { tap(Keys.STAR) }
        tap(Keys.LEFT_SOFT, 300); repeat(play.lines.indexOf(794)) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300); save("build_menu", session); tap(Keys.OK, 300)
        val under = play.scene.view!!.mode; val page = play.arranging; save("view_arranging", session)
        tap(Keys.STAR); val walls = play.scene.view!!.mode; tap(Keys.STAR); val floor = play.scene.view!!.mode
        check("arranging: $page, looks $under, $walls, $floor", page == Catalogue.Page.LOOK && under == HouseView.FLOOR && walls == HouseView.WALLS && floor == HouseView.FLOOR)
    }
    good = paints(content, save) && good
    // how long a picture takes, against that of the original
    Player(content, 21).run {
        enter(); messages(); val times = LongArray(4)
        for (mode in HouseView.ORIGINAL..HouseView.ROOF) { session.settings.view = mode; repeat(300) { session.play!!.draw(session.frame) }; val t = System.nanoTime(); repeat(1000) { session.play!!.draw(session.frame) }; times[mode + 1] = (System.nanoTime() - t) / 1_000_000 }
        check("milliseconds for 1000 pictures, the original first: ${times.toList()}", times.drop(1).all { it < times[0] * 3 + 500 })
    }
    return good
}
