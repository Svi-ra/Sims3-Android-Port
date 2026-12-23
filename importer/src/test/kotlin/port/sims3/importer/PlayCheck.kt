package port.sims3.importer

import java.awt.image.BufferedImage
import java.io.File
import java.util.TreeMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.concurrent.thread
import kotlin.system.exitProcess
import port.sims3.core.*

private const val STORED = "sims3-port people 1\n1 0 0 142=true 780=true 847=true 937=true 938=true\n" +
    "true ZED 0 0,2,1,3,0,6,0,1,2,5 0,1,2,3,4\ntrue ANN 2 1,1,2,2,0,3,1,2,1,2 5,6,7,8,9\ntrue BOB 3 0,0,0,0,0,0,0,0,0,0 1,3,5,7,9"

private class Player(private val content: Content, seed: Long, stored: String? = STORED) {
    val session = Session(content, Random(seed), "1", stored)
    fun wait(ms: Int) { repeat(ms / 25) { session.step(25) } }
    fun tap(key: Int, ms: Int = 100) { session.key(key, true); session.step(25); session.key(key, false); wait(ms) }
    fun messages() { var i = 0; while (session.play?.shown == "message" && i++ < 20) tap(Keys.OK, 200) }
    /** Brings the cursor to a thing with touches and opens its menu. */
    fun touch(type: Int) = session.play!!.scene.objects.firstOrNull { it.type == type }?.let { touch(it) } ?: false
    fun touch(o: SceneObject): Boolean {
        val play = session.play ?: return false
        repeat(60) {
            messages()
            if (play.shown != "") return play.shown == "menu"
            val (x, y) = play.onScreen(o); val px = x.coerceIn(5, 235); val py = y.coerceIn(5, 255)
            session.press(px, py); session.step(25); session.release(px, py); wait(400)
        }
        return false
    }
    /** Through the splash and the menu into the life of the first person. */
    fun enter(slot: Int = 0) {
        var i = 0
        while (session.play == null && i++ < 200) { tap(Keys.OK, 1000); if (i > 40 && slot > 0 && i % 3 == 0) tap(Keys.DOWN) }
        checkNotNull(session.play) { "the game has not begun" }
    }
}

/** The very first start: the language, a new person, a life, then the program is closed and started again. */
private fun firstStart(content: Content, save: (String, Session) -> Unit): Boolean {
    val p = Player(content, 9, null); var i = 0
    p.wait(500); save("first0", p.session); p.tap(Keys.DOWN, 200)
    // through the splash to the empty places for people
    while (i++ < 12) p.tap(Keys.OK, 1500)
    save("first1", p.session); i = 0
    // every page: choose something, then "next"
    while (p.session.play == null && i++ < 8) {
        repeat(5) { p.tap(Keys.OK, 100); p.tap(Keys.DOWN, 100) }
        save("first${i * 2}", p.session); p.tap(Keys.LEFT_SOFT, 2500); save("first${i * 2 + 1}", p.session)
    }
    val stored = p.session.store(); val begun = p.session.play != null
    val again = Player(content, 9, stored); again.enter(); again.messages()
    val same = again.session.store() == stored && again.session.play!!.game.playerName == p.session.play?.game?.playerName
    // a broken file must not stop the program
    val broken = listOf("", "x", stored.dropLast(9), stored.replace("true", "?"), stored.lines().first()).all { val b = Player(content, 1, it); b.wait(500); !b.session.quit }
    println("${if (begun && same && broken) "PASS" else "FAIL"} first start: begun $begun after $i, again $same, broken files $broken")
    println(stored)
    return begun && same && broken
}

/** Goes to every place of the town and to work in every career. */
private fun visits(content: Content): Boolean {
    var good = true
    fun check(name: String, ok: Boolean) { println("${if (ok) "PASS" else "FAIL"} $name"); good = good && ok }
    Player(content, 3).run {
        enter(); val play = session.play!!; val game = play.game
        fun full() { for (i in game.needs.indices) game.changeNeed(i, 100 shl 16) }
        fun ready() { var i = 0; while (i++ < 200 && (play.shown != "" || play.hero.task.action !in 0..2)) { messages(); if (play.shown != "" && play.shown != "message") tap(Keys.BACK, 200) else wait(200) } }
        /** Chooses a line of the game menu; the hero is free, so nothing can be cancelled there. */
        fun menu(line: Int) { ready(); tap(Keys.LEFT_SOFT, 200); repeat(line) { tap(Keys.DOWN, 100) }; tap(Keys.OK, 3500); messages() }
        fun town() { full(); ready(); if (game.place != Game.Place.TOWN) menu(if (game.canGoToWork()) 1 else 0); ready() }
        val goal = mapOf(111 to 79, 113 to 80, 112 to 81, 114 to 82)
        for ((type, map) in goal) {
            town(); touch(type); tap(Keys.OK, 100)
            var i = 0; while (game.place == Game.Place.TOWN && i++ < 300) { wait(200); messages() }
            check("district $map", game.place == Game.Place.BUILDING && game.map == map)
        }
        for ((number, house) in content.houses.withIndex()) {
            town(); touch(house.id); tap(Keys.OK, 100)
            var i = 0; while (game.place == Game.Place.TOWN && i++ < 300) { wait(200); messages() }
            check("house ${house.id}", game.place == Game.Place.HOUSE && play.house == number)
        }
        for (career in 0..3) {
            full(); ready(); game.takeJob(career, 0)
            var i = 0; while (!game.canGoToWork() && i++ < 5000) { game.advance(5000); full() }
            game.pay(0); val money = game.money; ready(); tap(Keys.LEFT_SOFT, 200); tap(Keys.OK, 0)
            var began = false
            i = 0; while (play.shown != "PayDay" && i++ < 1200) { wait(50); messages(); if (play.hero.task.action == Walker.WORK && game.place == Game.Place.BUILDING && game.map == intArrayOf(79, 81, 80, 82)[career]) began = true }
            check("work $career: began $began, shown ${play.shown}, money $money to ${game.money}", began && play.shown == "PayDay" && game.money > money)
            tap(Keys.OK, 300)
        }
    }
    return good
}

/** Other people: their menu, a talk, the telephone, a meeting in the town and what happens when the player faints. */
private fun people(content: Content, save: (String, Session) -> Unit): Boolean {
    var good = true
    fun check(name: String, ok: Boolean) { println("${if (ok) "PASS" else "FAIL"} people: $name"); good = good && ok }
    Player(content, 11).run {
        enter(); val play = session.play!!; val game = play.game
        fun full() { for (i in game.needs.indices) game.changeNeed(i, 100 shl 16) }
        fun clear() { var i = 0; while (play.shown != "" && i++ < 60) { messages(); if (play.shown != "") tap(Keys.BACK, 200) } }
        fun free() { var i = 0; while (i++ < 300 && (play.shown != "" || play.hero.task.action !in 0..2)) { full(); clear(); wait(200) } }
        fun town() { full(); free(); if (game.place != Game.Place.TOWN) { tap(Keys.LEFT_SOFT, 200); if (game.canGoToWork()) tap(Keys.DOWN, 100); tap(Keys.OK, 3500); clear() } }
        fun others() = play.scene.people.filter { it !== play.hero && !it.gone }
        // to houses until somebody is at home
        var talks = 0; var answered = 0; var menus = 0; var closed = 0; val dressed = HashSet<Boolean>()
        for (house in content.houses.drop(1)) {
            town(); touch(house.id); tap(Keys.OK, 100)
            var i = 0; while (game.place == Game.Place.TOWN && i++ < 300) { wait(200); clear() }
            wait(4000); clear()
            repeat(4) { n ->
                val who = others().firstOrNull() ?: return@repeat; free(); full()
                val before = game.relations[who.id] to game.scales[who.id].toList()
                if (!touch(who)) return@repeat
                menus++; dressed += who.sheets != null
                if (menus <= 2) save("person$menus", session)
                if (n == 1) { tap(Keys.BACK, 300); if (play.shown == "") closed++; return@repeat }
                repeat(n) { tap(Keys.DOWN, 100) }; tap(Keys.OK, 300); if (play.shown == "menu") { if (menus <= 4) save("persons$menus", session); tap(Keys.OK, 300) }
                i = 0; while (i++ < 60 && play.hero.task.action in 0..2) wait(50)
                if (play.hero.target === who) talks++
                i = 0; while (i++ < 200 && play.hero.task.action !in 0..2) { wait(100); if (talks == 1 && play.hero.step != 1 && i > 5) save("talk", session); messages() }
                if (game.relations[who.id] to game.scales[who.id].toList() != before) answered++
            }
        }
        check("menus $menus, closed $closed, talks $talks, felt $answered, dressed $dressed", menus > 6 && closed > 0 && talks > 3 && answered > 0 && dressed == setOf(true))
        // somebody met in the town
        town(); var i = 0; while (others().isEmpty() && i++ < 200) { full(); wait(1000); clear() }
        val one = others().firstOrNull(); val met = one != null && touch(one)
        save("townperson", session); tap(Keys.OK, 100); i = 0
        while (game.place == Game.Place.TOWN && i++ < 300) { full(); wait(200); if (play.shown == "message") messages() }
        wait(1500); save("street", session)
        check("met ${one?.id} $met, ${game.place} ${game.map}, menu ${play.shown}", met && game.place == Game.Place.BUILDING && game.map == 84 && others().any { it.id == one!!.id } && play.shown == "menu")
        clear(); val back = town().let { i = 0; while (game.place != Game.Place.TOWN && i++ < 100) wait(200); game.place }
        check("back in the town: $back, still there ${others().any { it.id == one?.id }}", back == Game.Place.TOWN && others().any { it.id == one?.id })
        // the telephone at home
        touch(content.houses[0].id); tap(Keys.OK, 100); i = 0
        while (game.place == Game.Place.TOWN && i++ < 300) { full(); wait(200); clear() }
        var called = false; var listed = false; val phone = play.scene.objects.firstOrNull { 143 in it.of.actions }
        for (line in 0..5) {
            if (called || phone == null) break
            free(); if (!touch(phone)) continue
            repeat(line) { tap(Keys.DOWN, 100) }; tap(Keys.OK, 300)
            if (play.shown == "menu") { listed = true; save("phone", session); tap(Keys.OK, 300) }
            i = 0; while (i++ < 40 && play.hero.task.action != 143) wait(50)
            called = play.hero.task.action == 143
        }
        i = 0; while (i++ < 200 && play.hero.task.action == 143) { wait(100); messages() }
        check("telephone in house ${play.house}: list $listed, called $called", listed && called)
        // too tired: sleeps where he or she is, the time goes on
        free(); val at = game.minutes; game.changeNeed(Game.SLEEP, -(200 shl 16)); var slept = false; i = 0
        while (i++ < 300 && !slept) { wait(100); messages(); slept = play.hero.task.action in intArrayOf(6, 128, 129) }
        save("faint", session); i = 0; while (i++ < 600 && play.hero.task.action !in 0..2) { wait(100); messages() }
        check("fainted $slept, ${game.minutes - at} minutes later, energy ${game.needs[Game.SLEEP] shr 16}", slept && game.minutes - at >= 120)
    }
    return good
}

/** args: files of the original, directory for pictures, how many random lives, steps in each. */
fun main(args: Array<String>) {
    val out = File(args[1]).apply { mkdirs() }
    fun content() = readContent { File(args[0], it).readBytes() }
    Player(content(), 5).run {
        fun save(name: String) = ImageIO.write(BufferedImage(240, 320, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, 240, 320, session.frame.pixels, 0, 240) }, "png", File(out, "play_$name.png"))
        var n = 0
        enter(); wait(500); save("${++n}welcome"); messages(); wait(1000)
        fun show(name: String) { save("${++n}$name"); println("$name: ${session.play!!.shown} ${session.play!!.game.place} ${session.play!!.game.minutes} ${session.play!!.game.money}") }
        for (type in listOf(56, 47, 64, 48, 60)) {
            if (!touch(type)) { println("no thing $type"); continue }
            show("menu$type"); tap(Keys.OK, 2500); show("does$type"); wait(12000); messages(); show("after$type")
            if (session.play!!.shown == "Catalogue") { tap(Keys.BACK, 500) }
        }
        tap(Keys.LEFT_SOFT, 300); show("gamemenu"); tap(Keys.BACK, 300); tap(Keys.RIGHT_SOFT, 300); show("pause"); tap(Keys.BACK, 300)
        while (session.play!!.hero.task.action !in listOf(0, 1, 2)) { wait(500); messages(); if (n++ > 60) break }
        tap(Keys.LEFT_SOFT, 300); tap(Keys.OK, 2500); messages(); show("town")
        for ((entrance, things) in listOf(112 to listOf(132, 131, 134), 114 to listOf(157, 158))) {
            println("to $entrance ${touch(entrance)}"); tap(Keys.OK, 15000); messages(); show("district$entrance")
            for (type in things) { println("thing $type ${touch(type)}"); show("menu$type"); tap(Keys.OK, 20000); show("does$type"); tap(Keys.OK, 500); messages(); if (session.play!!.shown !in listOf("", "menu")) { tap(Keys.BACK, 500); messages() } }
            println("back ${touch(4)}"); tap(Keys.OK, 25000); messages(); show("town again")
        }
    }
    println("pictures are in $out")

    fun picture(name: String, s: Session) { ImageIO.write(BufferedImage(240, 320, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, 240, 320, s.frame.pixels, 0, 240) }, "png", File(out, "$name.png")) }
    if (!firstStart(content(), ::picture)) exitProcess(1)
    val checks = listOf({ visits(content()) }, { people(content(), ::picture) }).map { f -> java.util.concurrent.CompletableFuture.supplyAsync { f() } }
    if (!checks.map { it.join() }.all { it }) exitProcess(1)

    val seeds = args[2].toInt(); val steps = args[3].toInt(); val failed = AtomicInteger(); val left = AtomicInteger(seeds)
    val seen = ConcurrentHashMap<String, AtomicInteger>()
    val started = System.nanoTime()
    List(minOf(seeds, 6)) { thread {
        val content = content()
        while (true) {
            val seed = left.decrementAndGet(); if (seed < 0) break
            val r = java.util.Random(seed.toLong()); var i = 0; var last = ""
            try {
                val p = Player(content, seed.toLong()); val s = p.session
                p.enter(seed % 3)
                val keys = intArrayOf(1, 1, 1, 1, 4, 8, 16, 32, 64, 8, 16, 32, 64, 128, 1024, 2048, 2048, 4096)
                while (i < steps && !s.quit) {
                    when (r.nextInt(8)) {
                        0, 1, 2 -> { val k = keys[r.nextInt(keys.size)]; last = "key $k"; s.key(k, true); val n = 1 + r.nextInt(if (k in 8..1024) 25 else 3); repeat(n) { s.step(25) }; s.key(k, false); i += n }
                        3 -> { val x = r.nextInt(240); val y = r.nextInt(320); last = "touch $x $y"; repeat(1 + r.nextInt(2)) { s.press(x, y); s.step(25); if (r.nextInt(4) == 0) { s.drag(y - 60 + r.nextInt(120)); s.step(25) }; s.release(x, y); s.step(25) } }
                        4 -> { val n = r.nextInt(60); last = "wait"; repeat(n) { s.step(15 + r.nextInt(30)) }; i += n }
                        5, 6 -> s.play?.let { q ->
                            val things = q.scene.objects.filter { it.of.actions.isNotEmpty() }
                            if (things.isNotEmpty()) { val o = things[r.nextInt(things.size)]; last = "thing ${o.type}"; if (p.touch(o)) { repeat(r.nextInt(4)) { p.tap(Keys.DOWN, 50) }; p.tap(Keys.OK) }; i += 100 }
                        }
                        else -> { val n = r.nextInt(200); last = "wait long"; repeat(n) { s.step(100) }; i += n }
                    }
                    s.play?.let { q ->
                        // money and the bag let the random player reach shops, work and cooking
                        if (r.nextInt(400) == 0) { q.game.pay(1000); val item = r.nextInt(77); q.game.carry(item, 1) }
                        if (r.nextInt(100) == 0) q.game.changeNeed(r.nextInt(5), 100 shl 16)
                        if (r.nextInt(300) == 0 && q.shown == "") q.game.takeJob(r.nextInt(4), 0)
                        if (q.game.canGoToWork() && q.shown == "" && r.nextInt(3) == 0) { p.tap(Keys.LEFT_SOFT); p.tap(Keys.OK, 100) }
                        for (name in listOf("${q.game.place} ${if (q.game.place == Game.Place.BUILDING) q.game.map else ""}", "screen ${q.shown}", "action ${q.hero.task.action}")) seen.getOrPut(name) { AtomicInteger() }.incrementAndGet()
                    } ?: seen.getOrPut("menu") { AtomicInteger() }.incrementAndGet()
                }
            } catch (e: Throwable) {
                failed.incrementAndGet()
                synchronized(seen) { println("seed $seed step $i after $last: $e"); e.stackTrace.filter { "port.sims3" in it.className }.take(9).forEach { println("    $it") } }
            }
        }
    } }.forEach { it.join() }
    println("$seeds lives of $steps steps in ${(System.nanoTime() - started) / 1000000000} s, failed: $failed")
    for ((k, v) in TreeMap(seen)) print("$k: $v; ")
    println()
    if (failed.get() > 0) exitProcess(1)
}
