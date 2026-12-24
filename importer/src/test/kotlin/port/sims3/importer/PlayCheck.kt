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

internal class Player(private val content: Content, seed: Long, stored: String? = STORED, /** new lives begin in the small house */ small: Boolean = true) {
    val session = Session(content, Random(seed), "1", stored).also { it.settings.small = small }
    fun wait(ms: Int) { repeat(ms / 25) { session.step(25) } }
    fun tap(key: Int, ms: Int = 100) { session.key(key, true); session.step(25); session.key(key, false); wait(ms) }
    /** What comes by itself and is closed with OK. */
    var news = setOf("message", "WishCame", "Gathered", "Memory")
    fun messages() { var i = 0; while (session.play?.shown in news && i++ < 60) tap(Keys.OK, 200) }
    /** Opens the menu of the pause and chooses a line by its phrase. */
    fun pause(line: Int) {
        tap(Keys.RIGHT_SOFT, 300); val at = session.play!!.lines.indexOf(line); check(at >= 0) { "no $line in the pause, but ${session.play!!.lines}" }
        repeat(at) { tap(Keys.DOWN, 50) }; tap(Keys.OK, 300)
    }
    /** Brings the cursor to a thing with touches and opens its menu. */
    fun touch(type: Int) = session.play!!.scene.objects.firstOrNull { it.type == type }?.let { touch(it) } ?: false
    fun touch(o: SceneObject): Boolean {
        val play = session.play ?: return false
        repeat(60) {
            messages()
            if (play.shown != "") return play.shown == "menu"
            val (x, y) = play.onScreen(o); val px = x.coerceIn(5, 235); val py = (y + 28).coerceIn(5, 262) // the cursor is above the finger
            // beside the cursor the finger would touch the cursor itself, so it comes down elsewhere and is drawn there
            if (play.cursorAt !== o) { session.press(px, if (it % 2 == 0) 230 else 40); session.step(25); session.drag(px, py); session.step(25) } else session.press(px, py)
            session.step(25); session.release(px, py); wait(400)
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
    // the clock goes on, all the rest is as it was
    fun kept(text: String) = text.lines().run { take(5) + filter { l -> listOf("money=", "home=", "traits=", "look=", "skills=").any { l.startsWith(it) } } }
    val same = kept(again.session.store()) == kept(stored) && kept(stored).size == 15 && again.session.play!!.game.playerName == p.session.play?.game?.playerName
    // a broken file must not stop the program
    val broken = listOf("", "x", stored.dropLast(9), stored.replace("true", "?"), stored.lines().first()).all { val b = Player(content, 1, it); b.wait(500); !b.session.quit }
    println("${if (begun && same && broken) "PASS" else "FAIL"} first start: begun $begun after $i, again $same, broken files $broken")
    println(stored.lines().take(5).joinToString("\n"))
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
        // who is spoken to on the way out stays, and has to be told again
        var asked = 0; do town() while (game.place != Game.Place.TOWN && ++asked < 5); println("     out of the house after ${asked + 1}"); var i = 0; while (others().isEmpty() && i++ < 200) { full(); wait(1000); clear() }
        val one = others().firstOrNull(); val met = one != null && touch(one)
        save("townperson", session); tap(Keys.OK, 100); i = 0
        while (game.place == Game.Place.TOWN && i++ < 300) { full(); wait(200); messages(); if (play.shown == "menu" && game.place == Game.Place.TOWN) tap(Keys.OK, 100) } // a wish may come over the menu
        wait(1500); if (play.shown == "WishCame") tap(Keys.OK, 300); save("street", session)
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

/** The four minigames as a player gets to them: the help, the pause, leaving, the end, and one with somebody. Every place has a life of its own. */
private fun minigames(content: () -> Content, save: (String, Session) -> Unit): Boolean {
    val good = AtomicInteger(1)
    fun check(name: String, ok: Boolean) { println("${if (ok) "PASS" else "FAIL"} minigames: $name"); if (!ok) good.set(0) }
    val names = listOf("Painting", "Dressing", "Strings", "Hoops")
    /** One life with what the checks need. */
    class Life(seed: Long, small: Boolean = true, val all: Content = content()) {
        val p = Player(all, seed, small = small).also { it.enter() }
        val play = p.session.play!!; val game = play.game
        fun full() { for (i in game.needs.indices) game.changeNeed(i, 100 shl 16) }
        fun clear() { var i = 0; while (play.shown != "" && play.minigame == null && i++ < 90) p.tap(if (play.shown == "message") Keys.OK else Keys.BACK, 200) }
        fun free() { var i = 0; while (i++ < 300 && (play.shown != "" || play.hero.task.action !in 0..2)) { full(); clear(); p.wait(200) } }
        fun go(place: Int): Boolean {
            full(); free(); if (game.place != Game.Place.TOWN) { p.tap(Keys.LEFT_SOFT, 200); if (game.canGoToWork()) p.tap(Keys.DOWN, 100); p.tap(Keys.OK, 3500); clear() }
            p.touch(place); p.tap(Keys.OK, 100)
            var i = 0; while (game.place == Game.Place.TOWN && i++ < 300) { p.wait(200); clear() }
            p.wait(1000); clear()
            return game.place != Game.Place.TOWN
        }
        /** Chooses the minigame in the menu, again if something comes between. */
        fun begin(number: Int, o: SceneObject, level: Int = 1, stopAt: String? = null): Boolean {
            val names = all.data.actions.filter { it.steps.contains(51 + number) }.map { it.name }; val kinds = all.data.actions.filter { it.steps.contains(51 + number) }.map { it.label }
            repeat(8) {
                game.skills.fill(level shl 16) // beginners cannot play there; between the first and the last level tools are needed
                free(); full(); if (!p.touch(o)) { if (System.getenv("PLAY_TELL") != null) println("  $number not touched: ${play.shown} ${play.onScreen(o)}"); return@repeat }
                var line = play.lines.indexOfFirst { it in names }
                if (line == -1 && o is Walker) {
                    line = play.lines.indexOfFirst { it in kinds }; if (line == -1) return false
                    repeat(line) { p.tap(Keys.DOWN, 50) }; p.tap(Keys.OK, 200); line = play.lines.indexOfFirst { it in names }
                }
                if (line == -1) { println("  no $number in ${play.lines.map { all.ui.texts[it] }}"); return false }
                repeat(line) { p.tap(Keys.DOWN, 50) }; p.tap(Keys.OK, 200)
                var i = 0; while (i++ < 300 && play.minigame == null && (i < 40 || play.hero.task.action !in intArrayOf(0, 1, 2, 5, 6))) { if (stopAt != null && play.said == stopAt) return false; if (play.shown != "") clear(); p.wait(50) }
                if (play.minigame != null) return true
                if (System.getenv("PLAY_TELL") != null) println("  $number line $line of ${play.lines}: action ${play.hero.task.action} step ${play.hero.step} activity ${play.hero.activity} shown ${play.shown} at ${game.minutes} after $i")
            }
            return false
        }
        fun toEnd(seed: Long, during: () -> Unit = {}) {
            val r = java.util.Random(seed); var i = 0
            while (play.minigame != null && i++ < 8000) { p.tap(intArrayOf(1, 1, 8, 16, 32, 64)[r.nextInt(6)], 50); if (i == 60) during() }
        }
    }
    fun atThing(number: Int, place: Int, type: Int) = Life(21L + number).run {
        val name = names[number]; val s = p.session; val skill = intArrayOf(0, 2, 1, 3)[number]
        if (!go(place)) return@run check("$name: at the place", false)
        val o = play.scene.objects.first { it.type == type }
        // while others work there it is closed for players
val open = game.isFree(skill); val answer = all.ui.texts[intArrayOf(460, 462, 464, 470)[number]]; val early = begin(number, o, stopAt = answer); val word = play.said
        check("$name is closed at ${game.minutes}: open $open, begun $early, $word", !open && !early && word == answer); clear()
        var i = 0; while (!game.isFree(skill) && i++ < 5000) { game.advance(5000); full() }
        if (!begin(number, o)) return@run check("$name can be begun in ${game.map}", false)
        val help = play.said == all.ui.texts[Minigame.LESSONS[number].second]; save("mini${number}help", s)
        p.messages(); p.wait(1500); val seen = play.shown == name; save("mini${number}field", s)
        p.tap(Keys.RIGHT_SOFT, 300); val paused = play.shown == "menu"; val minute = game.minutes; val left = play.minigame!!.left
        save("mini${number}pause", s); p.wait(5000); val stands = play.minigame?.left == left
        p.tap(Keys.BACK, 200); val back = play.shown == name
        // the question whether to stop, and no
        p.pause(760); val asked = play.shown == "message"
        p.tap(Keys.RIGHT_SOFT, 300); val menu = play.shown == "menu"; p.tap(Keys.BACK, 300); val stays = menu && play.shown == name && !play.over // after "no" the pause is still there
        check("$name in ${game.map}: help $help, field $seen, pause $paused, stands $stands, back $back, asked $asked, stays $stays, minutes ${game.minutes - minute}", help && seen && paused && stands && back && asked && stays && game.minutes == minute)
        // the options and the help lie over the minigame too
        p.pause(622); val rest = play.minigame!!.left; save("mini${number}options", s); p.tap(Keys.BACK, 200); p.tap(Keys.BACK, 200); p.pause(362); p.tap(Keys.OK, 300); val reads = play.reading; save("mini${number}helptext", s)
        repeat(2) { p.tap(Keys.BACK, 200) }; val still = play.shown == "menu" && play.minigame!!.left <= rest; val before = play.minigame!!.left; p.wait(2000); val stood = play.minigame!!.left == before; p.tap(Keys.BACK, 200)
        check("$name: the help is read $reads, $still, $stood", reads && still && stood && play.shown == name)
        p.tap(Keys.LEFT_SOFT, 200); val told = play.shown; save("mini${number}left", s); p.messages(); p.wait(300)
        check("$name left: $told, minutes ${game.minutes - minute}", told == "message" && play.minigame == null && game.minutes - minute in 60..63)
        val again = begin(number, o); val noHelp = play.shown == name; val from = game.minutes; val had = game.skills[skill]; val won = game.gamesWon
        toEnd(number.toLong()) { save("mini${number}play", s) }
        val after = play.shown; save("mini${number}end", s); p.messages(); p.wait(300)
        check("$name to the end: begun $again, no help $noHelp, then $after, minutes ${game.minutes - from}, won ${game.gamesWon - won}, skill $had to ${game.skills[skill]}",
            again && noHelp && after == "message" && game.minutes - from in 60..75 && (game.skills[skill] > had) == (game.gamesWon > won))
        // out of the game altogether
        if (begin(number, o)) { p.pause(760); save("mini${number}ask", s); p.tap(Keys.OK, 1500) }
        check("$name to the main menu ${play.over}", play.over && s.play == null)
    }
    /** The best thing that was bought for the minigame stands at home: all three are used there. */
    fun atHome(number: Int) = Life(41L + number).run {
        val name = names[number]; val s = p.session; val skill = intArrayOf(0, 2, 1, 3)[number]
        val place = intArrayOf(17, 25, 21, 29)[number]; val item = intArrayOf(0, 7, 14, 21)[number]
        full(); free(); for (q in 0..2) if (game.bag[item + q] > 0) game.carry(item + q, -game.bag[item + q])
        play.visit(0, -1, true); p.wait(3000); clear()
        check("$name at home: nothing without a thing", play.scene.objects.none { it.type in place..place + 3 })
        for (q in 0..2) {
            full(); free(); game.carry(item + q, 1); play.visit(0, -1, true); p.wait(3000); clear()
            val o = play.scene.objects.firstOrNull { it.type == place + 1 + q } ?: return@run check("$name at home: thing $q", false)
            val label = "$name at home with ${all.ui.texts[o.of.nameText]}"
            if (!begin(number, o)) { check("$label can be begun", false); continue }
            val help = play.said == all.ui.texts[Minigame.LESSONS[number].second]; p.messages(); p.wait(500)
            p.tap(Keys.RIGHT_SOFT, 300); val paused = play.shown == "menu"; val left = play.minigame!!.left; p.wait(3000); val stands = play.minigame!!.left == left; p.tap(Keys.BACK, 200)
            val minute = game.minutes; p.tap(Keys.LEFT_SOFT, 200); val told = play.shown; p.messages(); p.wait(300)
            check("$label: help $help, pause $paused, stands $stands, left with $told, minutes ${game.minutes - minute}, cursor ${play.cursorAt === o}", help == (q == 0) && paused && stands && told == "message" && play.minigame == null && game.minutes - minute in 60..63 && play.cursorAt === o)
            val again = begin(number, o); val had = game.skills[skill]; val won = game.gamesWon; val from = game.minutes
            toEnd(number * 10L + q) { save("home$number$q", s) }
            val after = play.shown; p.messages(); p.wait(300)
            check("$label to the end: begun $again, then $after, minutes ${game.minutes - from}, won ${game.gamesWon - won}, skill $had to ${game.skills[skill]}",
                again && after == "message" && game.minutes - from in 60..75 && (game.skills[skill] > had) == (game.gamesWon > won) && !o.gone && game.place == Game.Place.HOUSE)
        }
    }
    /** Furniture is bought, moved and sold with the finger alone. */
    fun furnishing(small: Boolean) = Life(51, small).run {
        val s = p.session; val goods = all.types.forSale(0)
        fun finger(px: Int, py: Int, ms: Int = 300) { s.press(px, py); s.step(25); s.release(px, py); p.wait(ms) }
        fun right() { finger(225, 312) }
        fun left() { finger(15, 312) }
        /** The cursor is brought to a thing or a place and touched there. */
        fun at(o: SceneObject): Boolean { repeat(80) {
            val (x, y) = play.onScreen(o)
            if (play.cursorAt === o && x in 10..230 && y in 10..250) { p.wait(300); val (cx, cy) = play.onScreen(o); finger(cx + 8, cy + 8); return true }
            // away from the cursor, which would be a choice, and then drawn there
            val now = play.cursorAt?.let { play.onScreen(it) }; val low = now == null || now.second < 130
            s.press(120, if (low) 190 else 70); s.step(25); s.drag(x.coerceIn(5, 235), (y + 28).coerceIn(5, 262)); s.step(25); s.release(x.coerceIn(5, 235), (y + 28).coerceIn(5, 262)); p.wait(300)
        }; return false }
        full(); free(); game.pay(20000)
        for (type in if (small) listOf(50, 59) else goods.filter { !all.types[it].has(ObjectType.SMALL) }.take(4)) {
            val label = "${if (small) "small house: " else ""}furniture ${all.ui.texts[all.types[type].nameText]}"; full(); free()
            val money = game.money; play.furnish(); p.wait(200); repeat(goods.indexOf(type)) { p.tap(Keys.DOWN, 50) }; left()
            val place = play.arranging; val known = play.scene.objects.toSet(); val marks = play.scene.objects.filter { it.of.has(ObjectType.PLACEMARK) }
            val put = at(marks[marks.size / 2]); val asks = play.arranging; left(); p.wait(1900); val list = play.arranging; right()
            val o = play.scene.objects.firstOrNull { it.type == type && it !in known }
            check("$label bought: $place, $put, $asks, $list, paid ${money - game.money}", o != null && place == Catalogue.Page.PLACE && put && asks == Catalogue.Page.BUY && list == Catalogue.Page.LIST && money - game.money == all.types[type].price && play.shown == "")
            if (o == null) continue
            fun look() { p.tap(Keys.LEFT_SOFT, 200); repeat(play.lines.indexOf(794)) { p.tap(Keys.DOWN, 50) }; p.tap(Keys.OK, 300); p.tap(Keys.OK, 300) }
            fun line(n: Int): Boolean { val k = play.lines.indexOf(n); if (k == -1) return false; repeat(k) { p.tap(Keys.DOWN, 50) }; p.tap(Keys.OK, 300); return true }
            look(); val from = o.x to o.y; val opened = at(o); val may = line(86); val moving = play.arranging; val others = play.scene.objects.filter { it.of.has(ObjectType.PLACEMARK) && it.x to it.y != from }
            val there = others.first(); val to = there.x to there.y; val dropped = at(there); val moved = o.x to o.y; val seen = play.arranging
            check("$label moved: $opened, $may, $moving, $dropped, $seen, $from to $moved", opened && may && moving == Catalogue.Page.MOVE && dropped && moved == to && seen == Catalogue.Page.LOOK)
            val rich = game.money; at(o); val sells = line(101); val page = play.arranging; left(); val back = play.arranging; right(); val menu = play.shown; right()
            check("$label sold: $sells, $page, $back, for ${game.money - rich}", sells && page == Catalogue.Page.SELL && back == Catalogue.Page.LOOK && o.gone && game.money - rich == all.types[type].resale && menu == "menu" && play.shown == "")
        }
    }
    fun withSomebody() = Life(31).run {
        for (house in all.houses.drop(1)) {
            if (!go(house.id)) continue
            p.wait(3000); clear()
            for (n in 0..3) {
                val who = play.scene.people.firstOrNull { it !== play.hero && !it.gone } ?: break
                game.relations[who.id] = maxOf(game.relations[who.id], 1)
                if (!begin(n, who, 5)) continue
                fun feels() = game.scales[who.id].toList() to game.talkMood(who.id) // to agree is worth one point and to lose costs one
                val before = feels(); p.messages(); val shown = play.shown; save("minifriend", p.session)
                toEnd(7); save("minifriendend", p.session); val told = play.shown; p.messages(); p.wait(500)
                return@run check("$shown with ${who.id} in ${house.id}: then $told, felt $before, ${feels()}", shown == names[n] && told == "message" && feels() != before)
            }
        }
        check("one with somebody was played", false)
    }
    val each = listOf({ atThing(0, 111, 121) }, { atThing(1, 113, 144) }, { atThing(2, 112, 132) }, { atThing(3, 114, 157) }, { withSomebody() }, { atHome(0) }, { atHome(1) }, { atHome(2) }, { atHome(3) }, { furnishing(false) }, { furnishing(true) })
    each.map { java.util.concurrent.CompletableFuture.runAsync(it) }.forEach { it.join() }
    return good.get() == 1
}

/** args: files of the original, directory for pictures, how many random lives, steps in each. */
fun main(args: Array<String>) {
    val out = File(args[1]).apply { mkdirs() }
    // ADDONS=1: the random lives are played with the add-ons of the project
    val added = File(args[0]).resolve("../../../addons")
    fun plain() = readContent(::finishFile) { File(args[0], it).readBytes() }
    fun content() = plain().let { if (System.getenv("ADDONS") == null) it else it.with(addonsIn(added)) }
    fun shot(name: String, s: Session) { ImageIO.write(BufferedImage(240, 320, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, 240, 320, s.frame.pixels, 0, 240) }, "png", File(out, "$name.png")) }
    if (System.getenv("PLAY_ONLY") == "addons") exitProcess(if (addons(plain(), added, ::shot)) 0 else 1)
    if (System.getenv("PLAY_ONLY") == "people") exitProcess(if (people(content(), ::shot)) 0 else 1)
    if (System.getenv("PLAY_ONLY") == "views") exitProcess(if (views(content(), ::shot)) 0 else 1)
    if (System.getenv("PLAY_ONLY") == "sides") exitProcess(if (sides(content(), ::shot)) 0 else 1)
    if (System.getenv("PLAY_ONLY") == "building") exitProcess(if (building(content(), ::shot)) 0 else 1)
    val original = File(args[0]).resolveSibling("save-load/sdk.rms")
    if (System.getenv("PLAY_ONLY") == "random") return random(args, ::content)
    if (System.getenv("PLAY_ONLY") == "lives") exitProcess(if (lives(content(), original) { name, s -> ImageIO.write(BufferedImage(240, 320, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, 240, 320, s.frame.pixels, 0, 240) }, "png", File(out, "$name.png")) }) 0 else 1)
    if (System.getenv("PLAY_ONLY") == "pages") exitProcess(if (memories(content()) { name, s -> ImageIO.write(BufferedImage(240, 320, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, 240, 320, s.frame.pixels, 0, 240) }, "png", File(out, "$name.png")) }) 0 else 1)
    if (System.getenv("PLAY_ONLY") == "minigames") exitProcess(if (minigames(::content) { name, s -> ImageIO.write(BufferedImage(240, 320, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, 240, 320, s.frame.pixels, 0, 240) }, "png", File(out, "$name.png")) }) 0 else 1)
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
    val checks = listOf({ lives(content(), original, ::picture) }, { visits(content()) }, { people(content(), ::picture) }, { minigames(::content, ::picture) }, { memories(content(), ::picture) }, { addons(plain(), added, ::picture) }, { views(content(), ::picture) }, { sides(content(), ::picture) }, { building(content(), ::picture) }).map { f -> java.util.concurrent.CompletableFuture.supplyAsync { f() } }
    if (!checks.map { it.join() }.all { it }) exitProcess(1)

    if (System.getenv("PLAY_ONLY") != "fixed") random(args, ::content)
}

/** Lives of random keys and touches; PLAY_FROM is the first one, for several processes at once. */
private fun random(args: Array<String>, content: () -> Content) {
    val from = System.getenv("PLAY_FROM")?.toInt() ?: 0; val seeds = args[2].toInt(); val steps = args[3].toInt(); val failed = AtomicInteger(); val left = AtomicInteger(seeds)
    val seen = ConcurrentHashMap<String, AtomicInteger>()
    val started = System.nanoTime()
    List(minOf(seeds, System.getenv("PLAY_THREADS")?.toInt() ?: 6)) { thread {
        val content = content()
        while (true) {
            val seed = left.decrementAndGet() + from; if (seed < from) break
            val r = java.util.Random(seed.toLong()); var i = 0; var last = ""
            try {
                // every second one lives in the small house, every fourth in that of the original and every fourth in that one built anew
                var p = Player(content, seed.toLong(), small = seed % 2 == 0); p.enter(seed % 3)
                if (seed % 4 == 1 && !content.surfaces.empty) { p = Player(content, seed.toLong(), rebuilt(content, p.session.store())); p.enter(seed % 3); check(p.session.play!!.scene.view!!.shape.built) { "the house is not built anew" } }
                val s = p.session; s.lighting(); val shown = IntArray(240 * 320)
                val keys = intArrayOf(1, 1, 1, 1, 4, 8, 16, 32, 64, 8, 16, 32, 64, 128, 1024, 2048, 2048, 4096, 8192)
                while (i < steps && !s.quit) {
                    // the light is put on some of the frames, as phones without OpenGL do
                    if (r.nextInt(8) == 0) s.light?.let { it.shade(s.frame, shown); seen.getOrPut(if (it.night > 0) "screen Night" else "screen Day") { AtomicInteger() }.incrementAndGet() }
                    when (r.nextInt(8)) {
                        0, 1, 2 -> { val k = keys[r.nextInt(keys.size)]; last = "key $k"; s.key(k, true); val n = 1 + r.nextInt(if (k in 8..1024) 25 else 3); repeat(n) { s.step(25) }; s.key(k, false); i += n }
                        3 -> { val x = r.nextInt(240); val y = r.nextInt(320); last = "touch $x $y"; repeat(1 + r.nextInt(2)) { s.press(x, y); s.step(25); if (r.nextInt(4) == 0) { s.drag(x - 40 + r.nextInt(80), y - 60 + r.nextInt(120)); s.step(25) }; s.release(x, y); s.step(25) } }
                        4 -> { val n = r.nextInt(60); last = "wait"; repeat(n) { s.step(15 + r.nextInt(30)) }; i += n }
                        5, 6 -> s.play?.let { q ->
                            val things = q.scene.objects.filter { it.of.actions.isNotEmpty() }
                            if (things.isNotEmpty()) { val o = things[r.nextInt(things.size)]; last = "thing ${o.type}"; if (p.touch(o)) { repeat(r.nextInt(4)) { p.tap(Keys.DOWN, 50) }; p.tap(Keys.OK) }; i += 100 }
                        }
                        else -> { val n = r.nextInt(200); last = "wait long"; repeat(n) { s.step(100) }; i += n }
                    }
                    s.play?.let { q ->
                        // money and the bag let the random player reach shops, work and cooking
                        if (r.nextInt(400) == 0) { q.game.pay(1000); val item = r.nextInt(content.items.size); q.game.carry(item, 1) }
                        if (r.nextInt(100) == 0) q.game.changeNeed(r.nextInt(5), 100 shl 16)
                        if (r.nextInt(300) == 0 && q.shown == "") q.game.takeJob(r.nextInt(4), 0)
                        if (q.game.canGoToWork() && q.shown == "" && r.nextInt(3) == 0) { p.tap(Keys.LEFT_SOFT); p.tap(Keys.OK, 100) }
                        // a line of the menu "building"
                        if (r.nextInt(300) == 0 && q.shown == "" && q.house == 0 && q.game.place == Game.Place.HOUSE) { p.tap(Keys.LEFT_SOFT, 200); repeat(q.lines.indexOf(794)) { p.tap(Keys.DOWN, 50) }; p.tap(Keys.OK, 200); repeat(r.nextInt(Building.Tool.entries.size + 1)) { p.tap(Keys.DOWN, 50) }; p.tap(Keys.OK, 200) }
                        if (q.house == 0 && q.game.place == Game.Place.HOUSE && q.scene.view?.shape?.built == true) { seen.getOrPut("screen rebuilt") { AtomicInteger() }.incrementAndGet(); q.scene.view!!.let { v -> if (v.shape.fit.indices.any { v.isOpen(it) }) seen.getOrPut("screen open door") { AtomicInteger() }.incrementAndGet() } }
                        for (name in listOf("${q.game.place} ${if (q.game.place == Game.Place.BUILDING) q.game.map else ""}", "screen ${q.shown}", "action ${q.hero.task.action}")) seen.getOrPut(name) { AtomicInteger() }.incrementAndGet()
                    } ?: seen.getOrPut("menu") { AtomicInteger() }.incrementAndGet()
                }
                checkStored(content, s, seed % 3)
            } catch (e: Throwable) {
                failed.incrementAndGet()
                synchronized(seen) { println("seed $seed step $i after $last: $e"); e.stackTrace.filter { "port.sims3" in it.className }.take(9).forEach { println("    $it") } }
            }
        }
    } }.forEach { it.join() }
    println("$seeds lives of $steps steps in ${(System.nanoTime() - started) / 1000000000} s, failed: $failed")
    for ((k, v) in TreeMap(seen)) print("$k: $v; ")
    println()
    val missing = (listOf("Pages", "Memory", "WishCame", "guide") + if (content().surfaces.empty) emptyList() else listOf("Building", "rebuilt")).filter { !seen.containsKey("screen $it") }
    if (seeds >= 48 && missing.isNotEmpty()) println("FAIL never seen: $missing")
    if (failed.get() > 0 || seeds >= 48 && missing.isNotEmpty()) exitProcess(1)
}
