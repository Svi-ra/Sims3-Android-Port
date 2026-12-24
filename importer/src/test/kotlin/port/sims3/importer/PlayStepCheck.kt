package port.sims3.importer

import port.sims3.core.*
import java.io.File

/** What the original calls the same picture; some have several names there. */
private fun names(play: Play): List<String> = when (val w = play.shown.let { if (it == "trip") it else play.window }) {
    in setOf("Painting", "Dressing", "Strings", "Hoops") -> listOf("minigame"); "" -> listOf("place"); "dark" -> listOf("dark1", "dark2", "dark3")
    "menu" -> listOf(when (play.title) { 625 -> "pause"; 622 -> "options"; 362 -> "help"; 458 -> "game"; else -> "menu" })
    "message" -> if (play.reading) listOf("helptext") else ASKED[play.said]?.let { listOf(it) } ?: listOf("message", "screen18")
    "Pages" -> listOf("screen8"); "PayDay" -> listOf("screen11", "screen18"); "JobOffer" -> listOf("screen10", "screen12"); "QuitJob" -> listOf("screen13"); "WishCame" -> listOf("screen14"); "Gathered" -> listOf("screen15"); "Shop" -> listOf("screen17")
    "Catalogue" -> listOf("catalogue" + PAGES[play.arranging]); "Memory" -> listOf("memory${play.picture}")
    else -> listOf(w)
}
private val ASKED = HashMap<String, String>()
private val PAGES = mapOf(Catalogue.Page.LOOK to 1, Catalogue.Page.LIST to 2, Catalogue.Page.NO_PLACE to 3, Catalogue.Page.PLACE to 4, Catalogue.Page.BUY to 5, Catalogue.Page.DONE to 6, Catalogue.Page.NO_MONEY to 7,
    Catalogue.Page.SELL to 9, Catalogue.Page.MOVE to 10, Catalogue.Page.DELIVERED to 11, Catalogue.Page.NO_ROOM to 12, Catalogue.Page.FULL to 20)

/** Whole steps of the game in every place under the keys and touches that the original got, see PlayDump.java. */
internal fun comparePlay(dir: File, content: Content, frame: Frame) = compare(dir, "play") { expected ->
    content.ui.texts.language = 0
    for ((text, name) in listOf(761 to "leave", 783 to "savego", 787 to "savemenu", 785 to "savequit", 781 to "remind")) ASKED[content.ui.texts[text]] = name
    lateinit var play: Play; val random = Random(0); val known = ArrayList<SceneObject>(); var before = ""; var broken = false; var first = true; var steps = 0
    val shots = System.getenv("SHOTS").orEmpty().split(',').mapNotNull { it.toIntOrNull() }
    val good = HashMap<String, Int>(); var lives = 0; var whole = 0; val firsts = HashMap<String, MutableList<String>>(); var life = ""
    val heard = StringBuilder(); var past = ""
    val speaker = object : Speaker {
        override fun play(number: Int, forever: Boolean) { heard.append("sound $number;") }
        override fun stop() { heard.append("silence;") }
        override fun shake(ms: Int) { heard.append("shake $ms;") }
    }
    fun name(o: SceneObject?) = if (o == null) "-" else if (o is Walker) "p${o.id}" else known.indexOfFirst { it === o }.let { if (it == -1) "?" else "$it" }
    fun know() { for (o in play.scene.objects) if (o !is Walker && o.type != 5 && o.type != 6 && known.none { it === o }) known += o }
    val result = expected.map { line ->
        val p = line.substringBefore(" = ").split(' ')
        fun n(i: Int) = p[i].toInt()
        if (p[0] == "step") steps++
        if (p[0] == "life") { if (life != "" && !broken) whole++; life = line; lives++; broken = false }
        if (broken) return@map line
        fun failed(what: String, core: String): String { broken = true; firsts.getOrPut(what) { ArrayList() } += "$life step $steps"; return core }
        if (p[0] == "heard") { past = "heard"; val core = "heard $heard"; heard.clear(); return@map if (core == line) line else failed("heard", core) }
        // what comes of an event between two steps, as a wedding, belongs to the next one
        val quiet = past == "step" || past == "place" || past == "heard"; past = p[0]
        if (quiet && heard.isNotEmpty() && p[0] != "life") { val core = "heard $heard before $line"; heard.clear(); return@map failed("heard too much", core) }
        try {
            val game = if (p[0] == "life") null else play.game
            when (p[0]) {
                "life" -> {
                    first = true; heard.clear(); random.restore(p[1].toLong())
                    val taught = p[3].toBoolean(); val settings = Settings().also { it.switches[780] = p[5].toBoolean(); it.extras = false }
                    val slot = Slot().apply { name = "Zed"; character = n(2); look = Look(p[4].split(',').map { it.toInt() }.toIntArray()); used = true }
                    play = Play(content.copy(Ui(content.ui.graphics, content.ui.fonts, content.ui.texts)), slot, settings, random, sounds = Sounds(settings, speaker)) { heard.append("save;") }
                    if (!taught) play.knowAll()
                }
                "place" -> {
                    if (first) if (n(1) == 99) play.visitWork() else play.visit(if (n(1) == -1) n(2) else -1, if (n(1) == 100) n(2) else -1, p[4].toBoolean())
                    first = false; random.restore(p[3].toLong()); known.clear(); before = ""
                    play.arrive(); know()
                    val core = "place ${p[1]} ${p[2]} ${p[3]} ${p[4]} ${random.state} ${play.leap}"
                    if (core != line) return@map failed("place", core)
                }
                "need" -> game!!.changeNeed(n(1), n(2))
                "relation" -> game!!.setRelation(n(1), n(2))
                "skill" -> game!!.skills[n(1)] = n(2)
                "bag" -> game!!.carry(n(1), 1)
                "job" -> game!!.takeJob(n(1), n(2))
                "later" -> game!!.sleepUntil(game.minutes + n(1))
                "pay" -> game!!.pay(n(1))
                "furnish" -> play.furnish()
                "wish" -> game!!.keptWishes[n(1)] = n(2)
                "trait" -> game!!.chooseTrait(n(1))
                "waited" -> Game::class.java.getDeclaredField("wishTime").run { isAccessible = true; setInt(game, n(1)) }
                "visited" -> game!!.visit(n(1))
                "mood" -> Game::class.java.getDeclaredMethod("setMood", Int::class.java, Int::class.java).run { isAccessible = true; invoke(game, n(1), n(2)) }
                "tired" -> { game!!.moods[n(1)] = 5; Game::class.java.getDeclaredField("moodTime").run { isAccessible = true; (get(game) as IntArray)[n(1)] = 1000000000 } }
                "cursor" -> play.point(if (p[1][0] == 'p') play.scene.objects.filterIsInstance<Walker>().first { it.id == p[1].drop(1).toInt() } else known[n(1)])
                "step" -> {
                    val touch = if (p[4] == "-") "-" else { val t = when (p[4]) { "press" -> play.press(n(5), n(6)); "drag" -> play.drag(n(5), n(6)); else -> play.release(n(5), n(6)) }; "${p[4]} ${p[5]} ${p[6]} ${t.held} ${t.once}" }
                    frame.noClip(); frame.pixels.fill(0xFF405060.toInt())
                    play.step(Keys(n(2), n(3)), n(1)); know()
                    val theirs = line.substringAfter(" = "); val shown = theirs.substringBefore(' '); val g = play.game
                    val mine = if (play.over) listOf("trip") else names(play).let { if (it == listOf("trip") && theirs in setOf("trip over", "trip quit")) listOf("wrong") else it }
                    val b = StringBuilder("step ${p[1]} ${p[2]} ${p[3]} $touch = ").append(if (shown in mine) shown else mine[0])
                    if (shown == "trip") { b.append(if (play.quitting) " quit" else if (play.over) " over" else theirs.drop(4)) }
                    else if (shown != "minigame") {
                        play.draw(frame)
                        if (shown == "guide") play.scene.anyOfType(0) // the original looks for the place again, which takes a random number, whenever it draws its name
                        if (steps in shots) println("  zones $steps " + (0 until 320 step 7).joinToString("/") { y -> listOf(5, 20, 120, 200, 235).joinToString(",") { x -> "${play.zone(x, y)}" } })
                        if (steps in shots) java.awt.image.BufferedImage(240, 320, 1).let { it.setRGB(0, 0, 240, 320, frame.pixels, 0, 240); javax.imageio.ImageIO.write(it, "png", File(dir, "play$steps.core.png")) }
                        var h = 1; for (y in 0 until 320 step 7) for (x in 0 until 240 step 9) h = h * 31 + play.zone(x, y)
                        // to look at the rest first
                        val pix = line.substringAfter(" pix").substringBefore(' ').let { p -> if (p == "-" || System.getenv("NO_PIX") != null) p else "${frame.pixels.contentHashCode()}" }
                        b.append(" pix$pix zone$h ${play.print(::name)}")
                        var things = 0
                        for (q in play.scene.objects) if (q is Walker) b.append(" ${q.id}:${q.task.action},${q.step},${q.left},${q.x},${q.y},${q.direction},${q.marks},${q.wants},${q.partner},${name(q.target)}")
                            else for (v in intArrayOf(q.type, q.x, q.y, q.direction, q.marks, q.state, q.wear)) things = things * 31 + v
                        b.append(" things${play.scene.objects.size},$things hurry${g.hurry} ${play.others.substringBeforeLast(',').split(',').take(3).joinToString(",")}")
                        val now = g.print(); b.append(" |${if (now == before) "" else now}"); before = now
                    }
                    val core = b.toString()
                    if (core == line) { good.merge(shown, 1, Int::plus); return@map core }
                    // which parts are not the same
                    val x = core.split(" |").let { it[0].split(' ') + it.drop(1) }; val y = line.split(" |").let { it[0].split(' ') + it.drop(1) }
                    val what = if (b.substring(0, b.indexOf(" = ")) != line.substringBefore(" = ")) "touch" else y.indices.filter { x.getOrNull(it) != y[it] }.joinToString(" ") { i -> if (i == y.size - 1 && line.contains(" |")) "life" else y[i].replace(Regex("(:|(?<=[a-z])-?\\d).*"), "") }
                    return@map failed("$shown: $what", core)
                }
                else -> error(line)
            }
            line
        } catch (e: RuntimeException) { failed("$e ${e.stackTrace.filter { "port" in it.className }.take(4)}", "$line, but $e") }
    }
    if (!broken) whole++
    println("  play: $whole of $lives lives are the same to the end; steps ${good.toSortedMap()}")
    if (System.getenv("CORE_ONLY") != null) for ((what, where) in firsts.entries.sortedByDescending { it.value.size }) println("  ${where.size} x $what   ${where.take(5)}")
    result
}
private fun Content.copy(ui: Ui) = Content(ui, Forms(ui, forms.forms), data, wardrobe, types, styles, items, recipes, houses, places, streetTiles, wallTiles)
