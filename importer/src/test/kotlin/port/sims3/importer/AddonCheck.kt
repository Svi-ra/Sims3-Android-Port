package port.sims3.importer

import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicInteger
import port.sims3.core.*

/** An add-on made of texts, for checks. */
private class Written(override val folder: String, private val files: Map<String, ByteArray>) : AddonSource {
    constructor(folder: String, json: String, files: Map<String, ByteArray> = emptyMap()) : this(folder, files + ("addon.json" to json.toByteArray()))
    override fun read(file: String) = files[file]
}

/** The trial add-on is played through; lives go on without it and get all back with it; mistakes are told and harm nobody. [dir] is the folder "addons". */
internal fun addons(base: Content, dir: File, save: (String, Session) -> Unit): Boolean {
    val good = AtomicInteger(1)
    fun check(name: String, ok: Boolean) { println("${if (ok) "PASS" else "FAIL"} addons: $name"); if (!ok) good.set(0) }
    val sources = addonsIn(dir); val results = ArrayList<AddonResult>()
    fun trial() = base.with(sources)
    val all = base.with(sources, results); val lamp = base.types.types.size; val mushroom = base.items.size; val soup = mushroom + 1; val sofia = base.data.people.size; val wish = base.data.wishes.size
    check("loaded: $results", results.size == 1 && results[0].error == null)
    check("what was there is the same", (0 until lamp).all { all.types[it] === base.types[it] } && base.items.indices.all { all.items[it] === base.items[it] } && base.data.wishes.indices.all { all.data.wishes[it] === base.data.wishes[it] }
        && base.ui.texts.languages.indices.all { l -> base.ui.texts.language = l; all.ui.texts.language = l; (0 until base.ui.texts.size).all { base.ui.texts[it] == all.ui.texts[it] } }.also { base.ui.texts.language = 0 })

    fun pictures(c: Content, type: Int) = c.types[type].let { t -> if (t.states.isEmpty()) listOf(t.animation) else t.states.map { c.types.picture(it, 0) } }.map { n -> c.ui.graphics[n].let { a -> a.frames to c.ui.graphics.sprites[a.commands[3].toInt()].let { s -> "${c.ui.graphics.sheets[s.sheet].id} ${s.x} ${s.width}" } } }
    check("pictures of the lamp ${pictures(all, lamp)}", pictures(all, lamp) == listOf(1 to "trial:lamp.png 0 20", 2 to "trial:lamp.png 20 20"))

    class Life(val content: Content, seed: Long, stored: String? = null) {
        val p = if (stored == null) Player(content, seed) else Player(content, seed, stored); init { p.enter() }
        val play = p.session.play!!; val game = play.game
        fun full() { for (i in game.needs.indices) game.changeNeed(i, 100 shl 16) }
        fun clear() { var i = 0; while (play.shown != "" && i++ < 90) p.tap(if (play.shown == "message") Keys.OK else Keys.BACK, 200) }
        fun free() { var i = 0; while (i++ < 300 && (play.shown != "" || play.hero.task.action !in 0..2)) { full(); clear(); p.wait(200) } }
        fun line(n: Int): Boolean { val k = play.lines.indexOf(n); if (k == -1) return false; repeat(k) { p.tap(Keys.DOWN, 50) }; p.tap(Keys.OK, 300); return true }
        fun until(times: Int = 400, done: () -> Boolean): Boolean { var i = 0; while (!done() && i++ < times) { full(); if (play.shown != "") clear(); p.wait(100) }; return done() }
        fun lamps() = play.home.let { h -> (0 until h.size).mapNotNull { h[it] }.filter { it.type >= base.types.types.size } }
        /** Bought in the catalogue at home and put to the middle one of the places. */
        fun buyLamp(type: Int): SceneObject? {
            full(); free(); game.pay(1000); play.furnish(); p.wait(200); repeat(content.types.forSale(0).indexOf(type)) { p.tap(Keys.DOWN, 50) }; p.wait(300); save("addonlist", p.session)
            p.tap(Keys.OK, 500); save("addonplaces", p.session); p.tap(Keys.OK, 500); p.tap(Keys.OK, 2500); p.tap(Keys.BACK, 500); free()
            return play.scene.objects.firstOrNull { it.type == type }
        }
        fun store(): String = p.session.store()
    }
    /** The names of [field] in the first life of a store. */
    fun kept(stored: String, name: String) = stored.lines().firstOrNull { it.startsWith("$name=") }?.substringAfter('=')

    fun things() = Life(trial(), 61).run {
        all.ui.texts.language = 1
        val money = game.money; game.keptWishes[0] = wish
        val o = buyLamp(lamp); val price = all.types[lamp].price
        check("the lamp is bought: ${o != null}, the wish is done ${game.keptWishes[0]}, ${game.money - money - 1000}", o != null && lamps().size == 1 && game.keptWishes[0] == -1 && game.money - money == 1000 - price + 50 && "trial:lamp" in p.session.settings.addedDone)
        if (o == null) return@run
        p.touch(o); save("addonmenu", p.session); val dark = play.lines; line(all.data.actions[141].name); until(60) { false }; free(); save("addonlamp", p.session)
        p.touch(o); val lit = play.lines
        // its own action: seen only while the lamp is lit, and it brings what is written
        val own = all.data.actions.size - 1
        check("its own action is offered only when lit: ${all.ui.texts[all.data.actions[own].name]}", all.data.actions[own].name !in dark && all.data.actions[own].name in lit)
        game.changeNeed(Game.FUN, -Game.FULL); game.changeNeed(Game.FUN, 20 shl 16); line(all.data.actions[own].name); save("addonaction", p.session)
        var began = false; var i = 0; while (i++ < 300 && !(began && play.hero.task.action != own)) { if (play.hero.task.action == own) began = true; clear(); p.wait(100) }
        val fun_ = game.needs[Game.FUN] shr 16
        check("and it cheers up: done $began, fun from 20 to $fun_", began && play.hero.task.action != own && fun_ in 40..55)
        clear()
        check("it is lit: ${dark.map { all.ui.texts[it] }} then ${lit.map { all.ui.texts[it] }}", all.data.actions[141].name in dark && all.data.actions[142].name in lit && all.data.actions[141].name !in lit)
        // the shop, the mushroom and the soup
        free(); game.bag.fill(0); game.keptWishes[1] = wish + 1; play.shop(115); p.wait(300)
        val goods = all.items.indices.filter { all.items[it].has(0x2000) }
        // a press goes three lines on, so a line is chosen with the finger
        repeat(3) { p.tap(Keys.DOWN, 100) }; p.session.press(100, 118); p.session.step(25); p.session.release(100, 118); p.wait(200); save("addonshop", p.session); p.tap(Keys.RIGHT, 100); p.tap(Keys.OK, 300)
        check("the shop sells ${goods.size} things, mushrooms in the bag ${game.bag[mushroom]}", mushroom in goods && soup in goods && game.bag[mushroom] > 0)
        clear(); game.carry(mushroom, 1); game.carry(soup, 1); game.carry(40, 1); game.carry(38, 1); val had = game.bag[mushroom]
        val stove = buyLamp(62) ?: return@run check("a stove", false)
        free(); p.touch(stove); line(all.data.actions[133].name); save("addonrecipes", p.session); val offered = line(all.items[soup].name)
        val cooked = until(900) { "trial:soup" in p.session.settings.addedDone }
        check("the soup is offered $offered and cooked $cooked, mushrooms $had to ${game.bag[mushroom]}, wish ${game.keptWishes[1]}", offered && cooked && game.bag[mushroom] == (had - 1).toByte() && game.keptWishes[1] == -1)
        // everything is written under names
        free(); game.relations[sofia] = 5; game.scales[sofia][0] = 777; game.keptWishes[2] = wish; game.favourBy[1] = sofia; p.wait(300)
        val stored = store()
        check("names in the life: ${kept(stored, "bag@trial:mushroom")} ${kept(stored, "home@trial:mushroom_lamp")} ${kept(stored, "relations@trial:sofia")}", kept(stored, "bag@trial:mushroom")?.toInt() == game.bag[mushroom].toInt() && kept(stored, "home@trial:mushroom_lamp") != null
            && kept(stored, "relations@trial:sofia") == "5" && kept(stored, "keptWishes@trial:lamp") == "2" && kept(stored, "favourBy@trial:sofia") == "1" && kept(stored, "bag")!!.split(',').size == base.items.size && kept(stored, "home")!!.split(',').chunked(5).all { it[1].toInt() < lamp })
        // without the add-on
        val gone = Life(base, 62, stored); val number = lamps()[0].let { f -> (0 until play.home.size).first { play.home[it] === f } }
        check("without the add-on: money ${gone.game.money} of ${game.money}, lamps ${gone.lamps().size}, wish ${gone.game.keptWishes[2]}", gone.game.money == game.money && gone.lamps().isEmpty() && gone.play.home[number] == null && gone.game.keptWishes[2] == -1 && gone.game.favourBy[1] == -1)
        val dirty = Saved.read(listOf("home=1,59,0,0,0", "home@trial:mushroom_lamp=7,3,8,0", "things=7,1,5,8,1,5"))
        check("the state of what is gone is not left to another thing", base.names.enter(dirty)["things"]!!.toList() == listOf(8, 1, 5) && all.names.enter(dirty)["things"]!!.toList() == listOf(7, 1, 5, 8, 1, 5))
        gone.free(); gone.p.wait(3000); val between = gone.store()
        check("it waits in the life", listOf("bag@trial:mushroom", "home@trial:mushroom_lamp", "relations@trial:sofia", "scales@trial:sofia", "keptWishes@trial:lamp").all { kept(between, it) != null && kept(between, it) == kept(stored, it) } && "+trial:lamp *trial:lamp" in between.lines()[1].replace(" +trial:soup", ""))
        // back again, and another add-on comes before it
        val first = Written("a", """{"format":1,"id":"aaa","name":"A","objects":[{"id":"box","like":50,"name":"BOX","states":[{"all":{"file":"p.png"}},{"all":{"file":"p.png"}}]}],"items":[{"id":"x","like":40,"name":"X"}],
            "people":[{"id":"q","name":"Q","look":{"sex":"male","skin":0,"hair":0,"hair_color":0,"hair_shade":0,"shirt":0,"sleeves":0,"trousers":0,"legs":0,"shoes":0},"traits":[1],"home":5}],"wishes":[{"id":"w","name":"W","when":"buy_item","what":"x"}]}""",
            mapOf("p.png" to sources[0].read("icons.png")!!))
        val two = base.with(listOf(first) + sources); val back = Life(two, 63, between)
        check("back beside another: lamps ${back.lamps().map { two.ui.texts[two.types[it.type].nameText] }}, mushrooms ${back.game.bag[mushroom + 1]}, relation ${back.game.relations[sofia + 1]}, wish ${back.game.keptWishes[2]}",
            two.items.size == base.items.size + 3 && back.lamps().single().type == lamp + 1 && back.game.bag[mushroom + 1] == game.bag[mushroom] && back.game.bag[mushroom].toInt() == 0 && back.game.relations[sofia + 1] == 5 && back.game.scales[sofia + 1][0] == 777
                && back.game.keptWishes[2] == wish + 1 && back.game.favourBy[1] == sofia + 1 && back.play.home[number]?.type == lamp + 1)
        // its place is taken in the meantime: the money comes back
        val f = lamps()[0]; val at = between.lines().first { it.startsWith("home=") }
        val taken = Life(trial(), 64, between.replace(at, "$at,199,59,${f.x},${f.y},0"))
        check("the place is taken: lamps ${taken.lamps().size}, money ${taken.game.money - game.money}", taken.lamps().isEmpty() && taken.game.money - game.money == all.types[lamp].resale)
        val renumbered = Life(trial(), 65, between.replace(at, "$at,$number,59,1,1,0"))
        check("only the number is taken: lamps ${renumbered.lamps().size}", renumbered.lamps().size == 1 && renumbered.play.home[number]?.type == 59)
        check("a damaged life is refused", !Session(trial(), Random(1), "1", between.replace("home@trial:mushroom_lamp=", "home@trial:mushroom_lamp=1,")).people()[0].let { it.life != null })
    }
    /** Somebody new lives in the town. */
    fun people() = Life(trial(), 66).run {
        var seen: Walker? = null
        full(); free(); play.visit(3, -1, false); p.wait(3000); clear()
        var i = 0; while (seen == null && i++ < 400) { full(); game.advance(1000); p.wait(500); clear(); seen = play.scene.people.firstOrNull { it.id == sofia } }
        save("addonperson", p.session)
        check("the new person is at home: ${seen != null}", seen != null)
        if (seen == null) return@run
        free(); val menu = p.touch(seen); save("addontalk", p.session); val name = play.title
        check("and can be spoken to: $menu, $name", menu && name == all.data.people[sofia].name)
    }
    /** Money, a lesson and giving up of an action of an add-on. */
    fun paid() {
        val lamp2 = Written("z", """{"format":1,"id":"z","name":"Z","objects":[{"id":"o","like":59,"name":"O","states":[{"all":{"file":"p.png"}},{"all":{"file":"p.png"}}],
            "actions":[{"id":"a","name":"A","seconds":6,"price":40,"earn":15,"skill":"music","needs":{"fun":20},"fast":true}]}]}""", mapOf("p.png" to sources[0].read("icons.png")!!))
        Life(base.with(listOf(lamp2)), 67).run {
            val o = buyLamp(lamp) ?: return@run check("a thing with a paid action", false)
            val own = content.data.actions.size - 1; val name = content.data.actions[own].name
            fun doing() = play.hero.task.action == own && play.hero.step == Deeds.ACT
            /** Chooses the action and waits until it is begun, or until it is clear that it will not be. */
            fun choose(): Boolean { free(); p.touch(o); line(name); var i = 0; while (!doing() && i++ < 100) p.wait(100); return doing() }
            fun toTheEnd() { var i = 0; while (doing() && i++ < 300) { clear(); p.wait(100) } }
            game.pay(100 - game.money); val skill = game.skills[1]
            val began = choose(); val paid = game.money; val fast = game.hurry; toTheEnd(); clear()
            check("40 is taken at the beginning and 15 is earned: $began, 100, $paid, ${game.money}; fast $fast; music $skill to ${game.skills[1]}", began && paid == 60 && game.money == 75 && fast && !game.hurry && game.skills[1] > skill)
            val again = choose(); val before = game.money; val learnt = game.skills[1]
            p.wait(1000); clear(); play.hero.interrupt(); p.wait(2000)
            check("given up it brings nothing: $again, money $before to ${game.money}, music $learnt to ${game.skills[1]}", again && !doing() && game.money == before && game.skills[1] == learnt && !game.hurry)
            free(); game.pay(10 - game.money); p.touch(o); line(name); var told = false; var i = 0
            while (!told && i++ < 100) { p.wait(100); told = play.shown == "message" }
            check("without money it is refused: $told, money ${game.money}", told && game.money == 10 && !doing())
        }
    }
    fun mistakes() {
        val png = mapOf("p.png" to sources[0].read("icons.png")!!, "bad.png" to byteArrayOf(1, 2, 3)); val head = "\"format\":1,\"id\":\"m\",\"name\":\"M\""
        fun lampOf(more: String = "", like: String = "59", state: String = "{\"all\":{\"file\":\"p.png\"}}") = "{$head,\"objects\":[{\"id\":\"o\",\"like\":$like,\"name\":\"O\",\"states\":[$state,$state]$more}]}"
        fun itemOf(more: String) = "{$head,\"items\":[{\"id\":\"i\",\"name\":\"I\",$more}]}"
        val cases = listOf("{" to "ends too early", "{\"format\":1,}" to "'\"' expected", "{\"format\":2,\"id\":\"m\"}" to "\"format\" must be", "{\"format\":1,\"id\":\"M M\"}" to "small latin", "{$head,\"objekts\":[]}" to "\"objekts\" is not known",
            "{$head,\"id\":\"n\"}" to "there twice", "{$head,\n\"items\": 5.5}" to "line 2", "{$head,\"items\":5}" to "must be a list", "[]" to "must be { ... }",
            "{$head,\"objects\":[{\"id\":\"o\",\"like\":63,\"name\":\"O\"}]}" to "\"picture\"", lampOf(like = "63") to "must be a \"picture\"", lampOf(like = "7") to "sold in the catalogue", lampOf(like = "999") to "from 0 to 164", lampOf(like = "\"no\"") to "there is no \"no\"", lampOf(",\"price\":-5") to "\"price\" must be a number", lampOf(",\"shop\":\"moon\"") to "is one of home",
            lampOf(state = "{\"all\":{\"file\":\"none.png\"}}") to "there is no none.png", lampOf(state = "{\"all\":{\"file\":\"../p.png\"}}") to "not a name of a picture", lampOf(state = "{\"all\":{\"file\":\"bad.png\"}}") to "bad.png",
            lampOf(state = "{\"all\":{\"file\":\"p.png\",\"x\":30,\"w\":20}}") to "\"w\" must be a number from 1 to 4", lampOf(state = "{\"directions\":[null]}") to "4 pictures", "{$head,\"objects\":[{\"id\":\"o\",\"like\":59,\"name\":\"O\",\"states\":[]}]}" to "must have 2 as in",
            itemOf("\"like\":3") to "food or a recipe", itemOf("\"like\":40,\"limit\":500") to "\"limit\" must be", itemOf("\"like\":40,\"taste\":1") to "\"taste\" is not known", "{$head,\"items\":[{\"id\":\"i\",\"name\":\"漢\",\"like\":40}]}" to "no letter",
            "{$head,\"items\":[{\"id\":\"i\",\"name\":{\"en\":\"I\"},\"like\":40}]}" to "languages are", "{$head,\"recipes\":[{\"id\":\"r\",\"dish\":60,\"food\":50,\"needs\":[40]}]}" to "a recipe for this dish", "{$head,\"recipes\":[{\"id\":\"r\",\"dish\":40,\"food\":50,\"needs\":[40]}]}" to "made like a recipe",
            "{$head,\"wishes\":[{\"id\":\"w\",\"name\":\"W\",\"when\":\"cook\",\"what\":40}]}" to "has no recipe", "{$head,\"wishes\":[{\"id\":\"w\",\"name\":\"W\",\"when\":\"befriend\",\"what\":0}]}" to "is the player", "{$head,\"needs\":[\"nobody\"]}" to "needs nobody",
            lampOf(",\"actions\":[{\"id\":\"a\",\"name\":\"A\",\"pose\":\"fly\"}]") to "is one of work", lampOf(",\"actions\":[{\"id\":\"a\",\"name\":\"A\",\"needs\":{\"joy\":5}}]") to "\"joy\" is not known",
            lampOf(",\"actions\":[{\"id\":\"a\",\"name\":\"A\",\"seconds\":0}]") to "\"seconds\" must be", "{$head,\"objects\":[{\"id\":\"o\",\"like\":63,\"name\":\"O\",\"picture\":{\"file\":\"p.png\"},\"actions\":[{\"id\":\"a\",\"name\":\"A\",\"when\":\"on\"}]}]}" to "cannot be switched on",
            "{\"format\":1,\"id\":\"trial\",\"name\":\"M\"}" to "another add-on")
        var told = 0
        for ((json, answer) in cases) {
            val r = ArrayList<AddonResult>(); val c = base.with(sources + Written("m", json, png), r); val e = r.firstOrNull { it.folder == "m" }?.error
            if (e != null && answer in e && c.items.size == base.items.size + 2 && c.types.types.size == lamp + 1 && c.ui.graphics.sheets.size == all.ui.graphics.sheets.size) told++ else println("  $json: $e instead of $answer, ${r.joinToString()}")
        }
        check("$told of ${cases.size} mistakes are told and change nothing", told == cases.size)
        val r = ArrayList<AddonResult>()
        val c = base.with(listOf(Written("0", "{\"format\":1,\"id\":\"late\",\"name\":\"L\",\"needs\":[\"trial\"],\"recipes\":[{\"id\":\"r\",\"dish\":\"d\",\"food\":50,\"needs\":[\"trial:mushroom\"]}],\"items\":[{\"id\":\"d\",\"like\":\"trial:soup\",\"name\":\"D\"}]}")) + sources, r)
        val table = base.with(listOf(Written("t", "{$head,\"objects\":[{\"id\":\"t\",\"like\":63,\"name\":\"T\",\"picture\":{\"file\":\"p.png\",\"w\":18}}]}", png)))
        check("a table has one picture: ${pictures(table, lamp)}", pictures(table, lamp) == listOf(1 to "m:p.png 0 18") && lamp in table.types.forSale(0))
        check("one that needs another waits for it: $r", r.all { it.error == null } && r.size == 2 && c.recipes.last().needs.single() == mushroom)
    }
    listOf(::things, ::people, ::paid, ::mistakes).map { f -> CompletableFuture.runAsync { try { f() } catch (e: Exception) { e.printStackTrace(); check("${f.name}: $e", false) } } }.forEach { it.join() }
    return good.get() == 1
}
