package port.sims3.importer

import port.sims3.core.*
import java.io.File

/** What only the game itself changes. */
private fun put(game: Game, name: String, value: Int) { Game::class.java.getDeclaredField(name).also { it.isAccessible = true }.setInt(game, value) }

/** The screens of trade and work under the keys and touches that the original got, see ScreenDump.java. */
internal fun compareScreens(name: String, dir: File, g: Graphics, archive: Archive, texts: Texts, fonts: Array<Font>, places: Map<String, Place>, world: World, frame: Frame, print: (Game) -> String) = compare(dir, name) { expected ->
    val streetTiles = readSheet("tileset_streetside", archive.read("tileset_streetside.png")); val wallTiles = readSheet("tileset_wall_styles", archive.read("tileset_wall_styles.png"))
    val data = readGameData(archive); val random = Random(0); texts.language = 0
    val formList = readForms(archive); var ui = Ui(g, fonts, texts); var forms = Forms(ui, formList)
    val pages = mapOf(Catalogue.Page.LOOK to 1, Catalogue.Page.LIST to 2, Catalogue.Page.NO_PLACE to 3, Catalogue.Page.PLACE to 4, Catalogue.Page.BUY to 5, Catalogue.Page.DONE to 6, Catalogue.Page.NO_MONEY to 7,
        Catalogue.Page.SELL to 9, Catalogue.Page.MOVE to 10, Catalogue.Page.DELIVERED to 11, Catalogue.Page.NO_ROOM to 12, Catalogue.Page.FULL to 20)
    val flags = mapOf(79 to 0x8000000, 80 to 0x10000000, 81 to 0x20000000, 82 to 0x40000000)
    val wardrobe = readWardrobe(archive)
    lateinit var game: Game; lateinit var scene: Scene; lateinit var list: FurnitureList; lateinit var desk: Desk; var tune = ""; lateinit var screen: Screen; lateinit var cursor: Cursor
    var steps = 0; val shots = System.getenv("SHOTS").orEmpty().split(',').mapNotNull { it.toIntOrNull() } // steps to be drawn into files
    var before = ""; var broken = false
    expected.map { line ->
        val p = line.substringBefore(" = ").split(' ')
        fun n(i: Int) = p[i].toInt()
        if (p[0] == "life" || p[0] == "enter") broken = false
        if (p[0] == "step") steps++
        if (broken && p[0] in listOf("step", "choose")) return@map line
        try {
            when (p[0]) {
                "life" -> { ui = Ui(g, fonts, texts); forms = Forms(ui, formList); random.restore(p[1].toLong()); game = Game(data, world.types, world.items, texts, random, object : News {}); game.playerName = "Zed"; game.character = n(2); game.begin(); list = FurnitureList(world.houses[0].furniture) }
                "place" -> {
                    random.restore(p[3].toLong()); before = ""
                    val home = p[1] == "house0"
                    game.place = if (home) Game.Place.HOUSE else Game.Place.BUILDING; game.map = n(2)
                    val builder = SceneBuilder(g, world.types, world.styles, random); val keeper = KeptThings(game, 0, object : News {})
                    scene = if (home) builder.house(world.houses[0], streetTiles, wallTiles, list, keeper, true) { game.bought(it) } else builder.district(places.getValue(p[1]), keeper)
                    game.arrive()
                }
                "random" -> random.restore(p[1].toLong())
                "person" -> scene.putPerson(0, data.people[0].look, 0, n(2), n(3), n(4))
                "fill" -> repeat(n(1)) { check(list.add(Furniture(5, 0, 0, 0)) != -1) }
                "job" -> game.takeJob(n(1), n(2))
                "spent" -> { game.spentOnFurniture = n(1); game.spentOnTools = n(2); for (i in 0..3) game.sold[i] = n(3 + i) }
                "days" -> repeat(n(1)) { game.finishDay() }
                "relation" -> game.setRelation(n(1), n(2))
                "skill" -> game.skills[n(1)] = n(2)
                "carry" -> game.carry(n(1), n(2))
                "pay" -> game.pay(n(1))
                "wishes" -> for (i in 0..3) game.keptWishes[i] = n(i + 1)
                "scale" -> game.scales[n(1)][n(2)] = n(3)
                "stand" -> list.add(Furniture(n(1), 0, 0, 0))
                "trait" -> game.chooseTrait(n(1))
                "notice" -> game.notice(n(1), n(2))
                "done" -> game.wishDone(n(1))
                "come" -> put(game, "wish", n(1))
                "need" -> game.needs[n(1)] = n(2)
                "give" -> game.pay(n(1), when (n(2)) { 0 -> Game.Purpose.GIFTS; 1 -> Game.Purpose.FURNITURE; 2 -> Game.Purpose.FOOD; else -> Game.Purpose.SALES })
                "counts" -> { for ((i, name) in listOf("gifts", "promotions", "dismissals").withIndex()) put(game, name, n(i + 1)); game.kisses = n(4); game.fights = n(5); put(game, "gamesWon", n(6)); game.timesFainted = n(7); game.postersRead = n(8); game.timesWashed = n(9) }
                "enter" -> {
                    ui.zones.clear()
                    desk = Desk(ui, forms, game, world.types)
                    screen = when (p[1]) {
                        "shop" -> Shop(desk, n(2), world.items).also { if (p.size > 3) it.touch(n(3)) }
                        "job?" -> JobOffer(desk, n(2), n(3))
                        "quit" -> QuitJob(desk)
                        "payday" -> PayDay(desk, random)
                        "pages" -> Pages(desk, world.items, world.recipes, wardrobe, data.people[0].look, Pages.Page.entries[n(2)])
                        "wish" -> WishCame(desk)
                        "gathered" -> Gathered(desk, world.items, n(2), n(3))
                        "memory" -> {
                            fun text(i: Int) = if (n(i) == -1) null else texts[n(i)]
                            val look = data.people[0].look
                            // the camera is there at once
                            Memory(desk, n(2), n(3), text(4), text(5), look, Figure(g, wardrobe).also { it.dress(look) }, wardrobe, { tune = " tune $it" }, { true }).also {
                                Memory::class.java.getDeclaredField("coming").run { isAccessible = true; setBoolean(it, false) }
                                if (it.kind != Memory.WORK) desk.keys(0, 8)
                            }
                        }
                        else -> {
                            cursor = Cursor(g); cursor.place(n(2), n(3))
                            Catalogue(desk, Furnishing(scene, list), scene, cursor, flags[game.map] ?: 0).also { if (p[1] == "look") it.look() }
                        }
                    }
                }
                "choose" -> (screen as Catalogue).let { when (n(1)) { 101 -> it.sell(); 99 -> it.turn(); else -> it.move() } }
                "step" -> {
                    val touch = if (p[4] == "-") "-" else {
                        val t = when (p[4]) { "press" -> desk.press(n(5), n(6), screen::touch); "drag" -> desk.drag(n(6)); else -> desk.release() }
                        "${p[4]} ${p[5]} ${p[6]} ${t.held} ${t.once}"
                    }
                    frame.noClip(); frame.pixels.fill(0xFF405060.toInt())
                    val wishes = game.keptWishes.toList()
                    screen.step(Keys(n(2), n(3)), n(1))
                    val c = screen as? Catalogue
                    val b = StringBuilder("step ${p[1]} ${p[2]} ${p[3]} $touch = " + if (screen.closed) "closed" else if (c != null) "page ${pages[c.page]}" else "open").append(' ')
                    if (!screen.closed) {
                        screen.draw(frame) {}
                        if (steps in shots) java.awt.image.BufferedImage(240, 320, 1).let { it.setRGB(0, 0, 240, 320, frame.pixels, 0, 240); javax.imageio.ImageIO.write(it, "png", File(dir, "screen$steps.core.png")) }
                        var h = 1; for (y in 0 until 320 step 7) for (x in 0 until 240 step 9) h = h * 31 + ui.zones.find(x, y)
                        if (screen is Shop || c?.page == Catalogue.Page.LIST) b.append("${forms.list.selected} ${forms.list.first}")
                        b.append(" ${(screen as? Shop)?.count ?: 0} ${desk.shownMoney} $h ${if (wishes != game.keptWishes.toList()) "kept" else frame.pixels.contentHashCode()}")
                        if (c != null && c.page != Catalogue.Page.FULL) b.append(" ${cursor.x} ${cursor.y} ${cursor.target?.type ?: -1}")
                    }
                    (screen as? Memory)?.let { if (it.closed && it.kind == Memory.NIGHT) game.playMinigame(); if (it.closed && it.own) list.finishWork(game.careers[0]) { was, _ -> game.forgetThing(0, was) } }
                    val now = print(game) + " ${game.spentOnFurniture} ${game.spentOnTools} ${game.sold.joinToString(" ")}"
                    b.append(" ${scene.objects.size} ${scene.grid.cells.contentHashCode()} ${ShortArray(list.size) { (list[it]?.type ?: -1).toShort() }.contentHashCode()} |${if (now == before) "" else now}$tune"); tune = ""
                    before = now
                    return@map b.toString().also { broken = it != line }
                }
                else -> error(line)
            }
            line
        } catch (e: RuntimeException) { broken = true; "$line, but $e ${e.stackTrace.first { "port" in it.className }}" }
    }
}
