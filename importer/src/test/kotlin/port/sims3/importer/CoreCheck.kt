package port.sims3.importer

import java.io.File
import kotlin.system.exitProcess
import port.sims3.core.*

private var failed = false

/** Compares line by line and shows the first differences. */
internal fun compare(dir: File, name: String, lines: (List<String>) -> List<String>) {
    if (System.getenv("CORE_ONLY")?.split(',')?.contains(name) == false) return // to look into some parts quickly
    val expected = File(dir, "$name.txt").readLines()
    val actual = lines(expected)
    val bad = expected.indices.filter { expected[it] != actual.getOrNull(it) }
    val same = bad.isEmpty() && actual.size == expected.size && expected.isNotEmpty()
    println("${if (same) "PASS" else "FAIL"} $name: ${expected.size} lines" + if (same) "" else ", ${bad.size} differ, got ${actual.size}")
    if (!same) println("  " + bad.groupingBy { expected[it].substringBefore(' ') }.eachCount())
    for (i in bad.take(if (System.getenv("CORE_ONLY") == null) 4 else 40)) println("  line ${i + 1}\n    original ${expected[i]}\n    core     ${actual.getOrNull(i)}")
    if (!same) { failed = true; File(dir, "$name.core.txt").writeText(actual.joinToString("\n")) }
}

/** Writes down what the game tells, the way News.java does it with the original. */
internal open class Told : News {
    val lines = ArrayList<String>()
    protected fun tell(s: String) { lines += s.replace('\n', '~').replace(';', ',') }
    override fun message(text: CharSequence, title: Int, picture: Int) = tell("window $text|$title|$picture")
    override fun line(text: CharSequence) = tell("line $text")
    override fun lesson(number: Int, title: Int, text: Int) = tell("lesson $number|$title|$text")
    override fun sound(number: Int) = tell("sound $number")
    override fun shake(ms: Int) = tell("shake $ms")
    override fun moodCame(mood: Int) = tell("came $mood")
    override fun moodWent(mood: Int) = tell("went $mood")
    override fun fellAsleep() = tell("asleep")
    override fun accident() = tell("do 4")
    override fun died(text: CharSequence) = tell("end $text")
    override fun married(person: Int) = tell("married $person")
    override fun lateForWork() = tell("late")
    override fun promotion(career: Int, position: Int, refused: Boolean) = tell("${if (refused) "refused" else "job"} $career|$position")
    override fun leavingJob() = tell("quit")
    override fun favour(number: Int, person: Int, done: Boolean) = tell("${if (done) "thanks" else "favour"} $number|$person")
    override fun wishCame(wish: Int) = tell("wish")
    override fun wishLeft(wish: Int) = tell("left $wish")
    override fun wishKept(place: Int) = tell("kept $place")
    override fun wishDone(wish: Int, place: Int) = tell("done $wish|$place")
}

/** Real actions: the news of the game act on the body of the player, and what the actions ask for is written down. */
internal class ToldOfDeeds : Told(), Errands {
    var deeds: Deeds? = null
    override fun moodCame(mood: Int) { deeds?.moodCame(mood) }
    override fun moodWent(mood: Int) { deeds?.moodWent(mood) }
    override fun fellAsleep() { deeds!!.fellAsleep() }
    override fun accident() { deeds!!.accident() }
    override fun wishDone(wish: Int, place: Int) { super.wishDone(wish, place); deeds?.wishCameTrue() }
    private fun number(o: SceneObject?) = if (o == null) -1 else if (o is Walker) 1000 + o.id else o.type
    override fun minigame(number: Int, at: SceneObject?) = tell("minigame $number|${number(at)}")
    override fun shop(type: Int) = tell("shop $type")
    override fun catalogue() = tell("catalogue")
    override fun job(career: Int, position: Int) = tell("job $career|$position")
    override fun quitJob() = tell("quit")
    override fun moment(number: Int, person: Int, text: Int) = tell("moment $number|$person|$text")
    override fun poster() = tell("poster")
    override fun memory(number: Int) = tell("memory $number")
    override fun goInto(place: SceneObject?) = tell("into ${number(place)}")
    override fun town() = tell("town")
    override fun skipTime() = tell("skip")
    override fun watch(at: SceneObject) = tell("watch ${number(at)}")
    override fun gathered(item: Int, many: Int) = tell("gathered $item|$many")
}

/** args: directory with the resources of the original, directory written by CoreDump. */
/** People of the check only do what the body can; step 48 is to be busy for two seconds. */
internal object Quiet : Walker.Life {
    override fun step(who: Walker, step: Int, task: Task) { check(step == 48); who.beBusy(4, 2000) }
    /** The original looks for a television and for music that are on; there are none, but chance has been used. */
    override fun idle(who: Walker, ms: Int) {
        if (who.posture == Walker.SITTING && who.seat!!.of.kind == 8) who.scene.any(21)
        if (who.posture == Walker.STANDING && who.since > 5000) who.scene.any(17)
    }
}

fun main(args: Array<String>) {
    val started = System.nanoTime()
    val g = readGraphics(Archive { File(args[0], it).readBytes() })
    println("imported ${g.sheets.size} sheets, ${g.sprites.size} sprites, ${g.animations.size} animations with ${g.animations.sumOf { it.frames }} frames in ${(System.nanoTime() - started) / 1000000} ms")
    val dir = File(args[1])

    compare(dir, "math") {
        val random = Random()
        val out = ArrayList<String>()
        for (i in 0 until 2000) out += (when (i % 3) { 0 -> random.int(); 1 -> random.byte(); else -> random.range(-i, i / 7) }).toString()
        var r = 12345L
        for (i in 0 until 20000) {
            r = r * 6364136223846793005L + 1442695040888963407L
            val a = r.toInt() shr (i % 20); val b = ((r ushr 32) or 1).toInt() shr (i % 17) or 1
            out += "${Fixed.mul(a, b)} ${Fixed.div(a, b)} ${Fixed.cos(a)} ${Fixed.sin(a)} ${Fixed.smoothStep(0, 58982, a and 0x1FFFF)}"
        }
        for (i in 0 until 20000) {
            r = r * 6364136223846793005L + 1442695040888963407L
            val a = r.toInt() shr (i % 20); val b = (r ushr 32).toInt() shr 8 + i % 17
            out += "${Fixed.sqrt(a and 0x7FFFFFFF)} ${Fixed.acos((a and 0x3FFFF) - 131072)} ${Fixed.angle(a shr 10, b)} ${Fixed.turn(b)}"
        }
        out
    }

    val frame = Frame(240, 320)
    compare(dir, "animations") {
        val out = ArrayList<String>()
        for ((id, a) in g.animations.withIndex()) for (f in 0 until a.frames) out += "$id $f " + (0 until 4).joinToString(" ") { k ->
            frame.pixels.fill(0xFF405060.toInt())
            frame.color(0)
            g.draw(frame, id, f, if (k < 2) 120 else 3, if (k < 2) 200 else 5, mirrored = k and 1 == 1)
            frame.pixels.contentHashCode().toString()
        }
        out
    }

    compare(dir, "blend") {
        val sheet = Sheet("blend", 256, 1, ByteArray(256) { it.toByte() }, IntArray(256) { it shl 24 or (it * 0x9E3779 and 0xFFFFFF) })
        List(256) { back ->
            frame.pixels.fill(0xFF000000.toInt() or (back * 0x7F4A7C and 0xFFFFFF))
            frame.draw(sheet, 0, 0, 240, 1, 0, 0, mirrored = true)
            frame.pixels.contentHashCode().toString()
        }
    }

    compare(dir, "recolor") { expected ->
        fun hash(s: Sheet) = IntArray(s.pixels.size) { s.palette[s.pixels[it].toInt() and 255] }.contentHashCode()
        expected.map { line ->
            val p = line.split(' ')
            val sheet = g.sheets[p[0].toInt()]
            fun colors(s: String) = s.split(',').map { it.toInt() }.toIntArray()
            "${p[0]} ${p[1]} ${p[2]} ${hash(sheet)} ${hash(sheet.recolored(colors(p[1]), colors(p[2])))}"
        }
    }

    compare(dir, "player") { expected ->
        val player = AnimationPlayer(g)
        expected.map { line ->
            val p = line.split(' ')
            if (p[0] == "play") { player.play(p[1].toInt(), p[2].toInt() and 4 != 0, p[2].toInt() and 16 != 0); line }
            else "${p[0]} ${player.advance(p[0].toInt())} ${player.frame} ${player.playing}"
        }
    }

    val textStarted = System.nanoTime()
    val texts = readTexts { File(args[0], it).readBytes() }
    val fonts = readFonts(Archive { File(args[0], it).readBytes() })
    println("imported ${texts.size} phrases in ${texts.languages} and ${fonts.size} fonts in ${(System.nanoTime() - textStarted) / 1000000} ms")
    val widths = intArrayOf(30, 77, 150, 226)
    compare(dir, "text") { expected ->
        expected.map { line ->
            val (lang, id) = line.split(' ').take(2).map { it.toInt() }
            texts.language = lang
            val t = texts[id]
            "$lang $id ${t.length} ${t.hashCode()} " + fonts.joinToString(" ") { f ->
                "${f.width(t)} ${f.width(t, t.length / 2)} " + widths.joinToString(" ") { f.wrap(t, it).joinToString(",").hashCode().toString() }
            }
        }
    }
    compare(dir, "textdraw") { expected ->
        val aligns = intArrayOf(20, 17, 24, 33, 65, 0, 18)
        expected.map { line ->
            val (lang, id) = line.split(' ').take(2).map { it.toInt() }
            texts.language = lang
            val t = texts[id]
            "$lang $id " + fonts.indices.joinToString(" ") { k ->
                val f = fonts[k]
                widths.drop(1).joinToString(" ") { to ->
                    val align = aligns[(id + k + to) % aligns.size]
                    val lines = f.wrap(t, to)
                    frame.pixels.fill(0xFF405060.toInt())
                    when (to) {
                        77 -> f.draw(frame, t, 100, 100, align)
                        150 -> f.drawBlock(frame, t, lines, 90, 40, align)
                        else -> f.drawLines(frame, t, lines, 90, 40, align, first = (lines.size - 1) / 3, gap = 1)
                    }
                    frame.pixels.contentHashCode().toString()
                }
            }
        }
    }
    compare(dir, "textfill") { expected ->
        expected.map { line ->
            val rest = line.substringBeforeLast(' ')
            texts.language = line[0] - '0'
            val filled = if (line[2] == '=') Texts.fill(rest.substring(3).replace('#', 92.toChar()), *Array(5) { "<$it>" })
            else {
                val p = rest.split(' ').map { it.toInt() }
                Texts.fill(texts[p[1]], *Array(5) { val id = p[it + 2]; if (id < 0) "$" + -id else texts[id] })
            }
            "$rest ${filled.hashCode()}"
        }
    }

    val places = readPlaces(Archive { File(args[0], it).readBytes() }).associateBy { it.name }
    compare(dir, "maps") { expected ->
        fun numbers(l: List<Placed>) = if (l.isEmpty()) "null" else l.flatMap { listOf(it.id, it.x, it.y) }.toString()
        expected.map { line ->
            val p = line.split(' ')
            val place = places.getValue(p[0])
            "${p[0]} ${p[1]} " + when (p[1]) {
                "size" -> "${place.ground.columns} ${place.ground.rows}"
                "objects" -> numbers(place.objects)
                "decorations" -> numbers(place.decorations)
                else -> {
                    val a = p.subList(2, 8).map { it.toInt() }
                    frame.pixels.fill(0xFF405060.toInt())
                    place.ground.draw(frame, a[0], a[1], a[2], a[3], a[4], a[5])
                    a.joinToString(" ") + " " + frame.pixels.contentHashCode()
                }
            }
        }
    }
    compare(dir, "ground") { expected ->
        expected.map { line ->
            val (x, y) = line.split(' ').map { it.toInt() }
            "$x $y ${Ground.mapX(x, y)} ${Ground.mapY(x, y)} ${Ground.x(x, y)} ${Ground.y(x, y)}"
        }
    }

    val archive = Archive { File(args[0], it).readBytes() }
    val world = readWorld(archive)
    compare(dir, "furnish") { expected ->
        val streetTiles = readSheet("tileset_streetside", archive.read("tileset_streetside.png")); val wallTiles = readSheet("tileset_wall_styles", archive.read("tileset_wall_styles.png"))
        val data = readGameData(archive); val homes = OriginalSave(data, world.items.size); val random = Random(0); var people = 0
        lateinit var scene: Scene; lateinit var f: Furnishing; var lifted: SceneObject? = null
        expected.map { line -> try {
            val p = line.split(' ')
            fun n(i: Int) = p[i].toInt()
            fun thing() = scene.objects[n(1)]
            val shown = when (p[0]) {
                "shop" -> return@map "shop ${p[1]} " + world.types.forSale(if (n(1) == 0) 0 else 0x8000000 shl n(1) - 79).joinToString(" ")
                "house" -> {
                    random.restore(p[2].toLong()); people = 0
                    val plan = world.houses[n(1)]; val list = FurnitureList(plan.furniture)
                    scene = SceneBuilder(g, world.types, world.styles, random).house(plan, streetTiles, wallTiles, list) { if (it in setOf(17, 21, 25, 29)) -1 else it }
                    f = Furnishing(scene, list)
                    random.restore(p[3].toLong())
                    return@map line
                }
                "saved" -> {
                    // the end of a record; the beginning is that of no life in particular
                    val again = FurnitureList(emptyList()); again.load(f.list.save(), world.types); val empty = homes.write(Saved()).dropLast(1000).toByteArray()
                    val whole = homes.write(Saved().also { it["home"] = again.save() }).drop(empty.size)
                    val theirs = ByteArray(1000) { p[1].substring(it * 2, it * 2 + 2).toInt(16).toByte() }
                    val back = homes.read(empty + theirs)["home"]!!
                    // in places without a thing the original leaves where the last one stood
                    for (i in 0 until 1000 step 5) if (theirs[i] == (-1).toByte()) theirs.fill(0, i + 2, i + 5)
                    return@map if (back contentEquals f.list.save() && whole == theirs.toList()) line else "saved in another way"
                }
                "where" -> return@map "where ${p[1]}" + (2 until p.size step 3).joinToString("") { " ${p[it]} ${p[it + 1]} ${f.directions(n(1), n(it), n(it + 1))}" }
                "menu" -> { val o = thing(); val used = f.inUse(o)
                    return@map "menu ${p[1]} $used " + (if (used) "000" else listOf(f.canTurn(o), f.canMove(o), f.canSell(o)).joinToString("") { if (it) "1" else "0" }) + " ${random.state}" }
                "offer" -> "offer ${p[1]} ${f.offer(n(1))}"
                "buy" -> { if (n(2) == -1) f.endOffer() else f.buy(n(1), scene.objects[n(2)]); "buy ${p[1]} ${p[2]}" }
                "lift" -> { lifted = thing(); "lift ${p[1]} ${f.lift(lifted!!)}" }
                "drop" -> { f.drop(lifted!!, scene.objects.getOrNull(n(1))); "drop ${p[1]}" }
                "turn" -> { f.turn(thing()); "turn ${p[1]}" }
                "sell" -> { f.sell(thing()); "sell ${p[1]}" }
                "take" -> "take ${p[1]} ${p[2]} ${thing().take(n(2))}"
                "leave" -> { thing().leave(n(2)); "leave ${p[1]} ${p[2]}" }
                "deliver" -> "deliver ${p[1]} ${f.deliver(n(1))}"
                "person" -> { scene.putPerson(++people, data.people[people].look, 1, Grid.middle(n(2)), Grid.middle(n(3)), 1).sheets = g.sheets; "person $people ${p[2]} ${p[3]}" }
                else -> error(line)
            }
            var hash = 1; var rows = 1
            for (o in scene.objects) { for (v in intArrayOf(o.type, o.x, o.y, o.direction, o.front, o.back, o.marks)) hash = hash * 31 + v; if (o !is Walker && o.type != 54) hash = hash * 31 + o.number }
            f.list.each { i, q -> for (v in intArrayOf(i, q.type, q.x, q.y, q.direction)) rows = rows * 31 + v }
            val at = p.takeLast(3)
            frame.pixels.fill(0xFF405060.toInt())
            scene.draw(frame, at[0].toInt(), at[1].toInt(), 0, 0, 240, 265)
            "$shown = ${scene.objects.size} $hash $rows ${scene.grid.cells.contentHashCode()} ${random.state} ${at[0]} ${at[1]} ${frame.pixels.contentHashCode()}"
            } catch (e: IndexOutOfBoundsException) { "$line, but $e" } // after a difference the numbers of things are others
        }
    }
    compare(dir, "life") { expected ->
        val records = OriginalSave(readGameData(archive), world.items.size); val data = readGameData(archive); val random = Random(0); texts.language = 0
        val told = Told(); lateinit var game: Game; var broken = false
        expected.map { line ->
            val p = line.substringBefore(" = ").split(' ')
            fun n(i: Int) = p[i].toInt()
            fun yes(i: Int) = p[i].toBoolean()
            if (p[0] == "life") broken = false
            if (broken) return@map line // one difference makes all that follows different
            told.lines.clear()
            val result: Any? = when (p[0]) {
                "life" -> { random.restore(p[2].toLong()); game = Game(data, world.types, world.items, texts, random, told); game.playerName = "Zed"; game.wishesEver = p[3].toLong(); null }
                "begin" -> { game.character = n(1); game.begin() }
                "trait" -> game.chooseTrait(n(1))
                "time" -> { game.atWork = yes(5); game.advance(n(1), n(2), yes(3), yes(4)); game.atWork = false }
                "need" -> game.changeNeed(n(1), n(2))
                "push" -> game.pushNeed(n(1), n(2))
                "pay" -> if (p[1] == "day") game.finishDay() else game.pay(n(1), when (n(2)) { 0 -> Game.Purpose.GIFTS; 1 -> Game.Purpose.FURNITURE; 2 -> Game.Purpose.FOOD; 3 -> Game.Purpose.SALES; else -> null })
                "carry" -> game.carry(n(1), n(2))
                "cook" -> game.cook(world.recipes[n(1)])
                "inspire" -> game.inspired = true
                "learn" -> game.learn(n(1))
                "wear" -> game.wearTools(n(1))
                "start" -> game.startingPosition(n(1))
                "fits" -> game.fits(n(1), n(2))
                "job" -> game.takeJob(n(1), n(2))
                "has" -> game.has(n(1), n(2))
                "work" -> { game.atWork = true; game.work(); game.atWork = false }
                "bring" -> game.bringHome()
                "ask" -> game.workEvent()
                "answer" -> game.workEnding(n(1), yes(2))
                "ending" -> game.applyWorkEnding(n(1), n(2))
                "when" -> game.workTime(n(1), n(2))
                "can" -> game.canGoToWork()
                "today" -> game.worksToday
                "wakes" -> game.wakesAt(n(1))
                "sleep" -> game.sleepUntil(n(1))
                "keep" -> game.keepWish()
                "done" -> game.wishDone(n(1))
                "go" -> game.wentOn = true
                "meet" -> game.meet(n(1))
                "talk" -> game.talkTo(n(1))
                "relation" -> game.setRelation(n(1), n(2))
                "feel" -> game.changeFeelings(n(1), n(2), n(3))
                "turn" -> game.turnTalk(n(1), n(2), n(3), yes(4))
                "notice" -> game.notice(n(1), n(2))
                "arrive" -> { game.place = Game.Place.entries[n(1)]; game.map = n(2); game.arrive() }
                "mark" -> game.mark(n(1), n(2))
                "favour" -> game.favourBy[n(1)] = n(2)
                "did" -> game.doFavour(n(1))
                "put" -> game.keepThing(n(1), n(2), n(3))
                "forget" -> game.forgetThing(n(1), n(2))
                "thing" -> "${game.thing(n(1), n(2))},${game.thingKeptAt(n(1), n(2))}"
                "visit" -> game.visit(n(1))
                "visited" -> game.hasVisited(n(1))
                "play" -> game.playMinigame()
                // saved, forgotten and read again: from the record of the original, or by the own text; both must be the same life
                "original", "again" -> {
                    val c = p[2].split(',').map { it.toInt() }; val bytes = ByteArray(p[1].length / 2) { p[1].substring(it * 2, it * 2 + 2).toInt(16).toByte() }
                    val record = ByteArray(8).also { it[3] = 5 } + bytes + ByteArray(200 * 5) { if (it % 5 < 2) -1 else 0 }
                    val theirs = records.read(record)
                    val own = Saved(); game.save(own)
                    // these are not of the life in this record: chance gave them
                    for ((i, n) in listOf("gamesInRow", "gamesWon", "spentOnFurniture", "spentOnTools").withIndex()) own[n] = intArrayOf(c[i])
                    own["sold"] = c.subList(4, 8).toIntArray(); own["postersRead"] = intArrayOf(c[8]); own["kisses"] = intArrayOf(c[9]); own["fights"] = intArrayOf(c[10])
                    own["look"] = theirs["look"]!!; for (n in listOf("timesWashed", "timesFainted")) own[n] = theirs[n]!!
                    fun things(s: Saved) { s["things"] = s["things"]!!.toList().chunked(3).sortedBy { it[0] }.flatten().toIntArray() }
                    things(own); things(theirs)
                    val names = theirs.names.filter { !(theirs[it] contentEquals (own[it] ?: IntArray(0))) } - setOf("lessons", "home")
                    val written = records.write(own); val same = names.isEmpty() && written contentEquals records.write(theirs) && (theirs["things"]!!.isNotEmpty() || written contentEquals record)
                    if (!same) return@map "a life is saved in another way: $names".also { broken = true }
                    val seen = game.wishesSeen; val ever = game.wishesEver; val all = game.allReached; val at = game.place; val on = game.map
                    game = Game(data, world.types, world.items, texts, random, told); game.playerName = "Zed"; game.wishesSeen = seen; game.wishesEver = ever; game.allReached = all; game.place = at; game.map = on
                    game.load(if (p[0] == "original") theirs else Saved.read(own.write().trimEnd().lines()))
                    null
                }
                else -> error(line)
            }
            val shown = when (result) { null, Unit -> "-"; is Boolean -> if (result) "1" else "0"; else -> result.toString() }
            ("${p.joinToString(" ")} = $shown [${told.lines.joinToString("") { "$it;" }}]${game.print()}").also { broken = it != line }
        }
    }
    compare(dir, "deeds") { expected ->
        val streetTiles = readSheet("tileset_streetside", archive.read("tileset_streetside.png")); val wallTiles = readSheet("tileset_wall_styles", archive.read("tileset_wall_styles.png"))
        val data = readGameData(archive); val random = Random(0); texts.language = 0
        lateinit var told: ToldOfDeeds; lateinit var game: Game; lateinit var scene: Scene; lateinit var deeds: Deeds; lateinit var list: FurnitureList
        val known = ArrayList<SceneObject>(); val before = ArrayList<String>(); val people = ArrayList<Walker>(); var lastHouse = 0; var broken = false
        fun know() { for (o in scene.objects) if (o !is Walker && o.type != 5 && o.type != 6 && known.none { it === o }) known += o }
        expected.map { line ->
            val p = line.substringBefore(" = ").split(' ')
            fun n(i: Int) = p[i].toInt()
            if (p[0] == "life") broken = false
            if (p[0] == "place" && p[1].startsWith("house")) lastHouse = p[1].drop(5).toInt()
            if (broken) return@map line // one difference makes all that follows in the life different
            when (p[0]) {
                "life" -> {
                    random.restore(n(1).toLong()); told = ToldOfDeeds(); game = Game(data, world.types, world.items, texts, random, told); game.playerName = "Zed"; game.character = n(2); game.begin()
                    list = FurnitureList(world.houses[0].furniture)
                    return@map line
                }
                "sleep" -> { told.deeds = null; deeds.sleepUntil(n(1)); game.hurry = false; return@map line }
                "place" -> {
                    random.restore(p[3].toLong()); known.clear(); before.clear(); people.clear(); told.deeds = null
                    val house = if (p[1].startsWith("house")) p[1].drop(5).toInt() else 0
                    game.place = if (p[1].startsWith("house")) Game.Place.HOUSE else Game.Place.BUILDING; game.map = n(2)
                    val builder = SceneBuilder(g, world.types, world.styles, random); val keeper = KeptThings(game, house, told)
                    val here = if (house == 0) list else FurnitureList(world.houses[house].furniture)
                    scene = if (p[1].startsWith("house")) builder.house(world.houses[house], streetTiles, wallTiles, here, keeper, house == 0) { game.bought(it) } else builder.district(places.getValue(p[1]), keeper)
                    deeds = Deeds(game, scene, lastHouse, list, world.items, world.recipes, texts, random, told, told); deeds.host = if (house > 0) house else -1
                    game.arrive(); told.deeds = deeds
                    return@map line
                }
                "random" -> { random.restore(p[1].toLong()); return@map line }
                "put" -> { if (n(5) != -1) { val i = list.add(Furniture(n(1), Grid.cell(n(2)), Grid.cell(n(3)), n(4))); check(i == n(5)) { "$line: $i" } }; scene.put(n(1), n(2), n(3), n(4), number = n(5)); return@map line }
                "person" -> {
                    val who = scene.putPerson(n(1), data.people[n(1)].look, if (n(1) == 0) 0 else 1, n(2), n(3), n(4)); who.life = deeds; who.thought = -1000000000; people += who
                    if (n(1) == 0) deeds.enter(who)
                    return@map "person ${n(1)} ${n(2)} ${n(3)} ${n(4)} ${who.figure}"
                }
            }
            told.lines.clear(); know()
            when (p[0]) {
                "next" -> people[n(1)].next()
                "begin" -> deeds.begin(people[n(1)], n(2), known.getOrNull(n(3)), n(4), n(5))
                "ask" -> deeds.ask(people[n(1)], n(2), known.getOrNull(n(3)))
                "stop" -> people[n(1)].interrupt()
                "move" -> people[n(1)].move(n(2), n(3))
                "carry" -> game.carry(n(1), n(2))
                "need" -> game.changeNeed(n(1), n(2))
                "pay" -> game.pay(n(1))
                "job" -> game.takeJob(n(1), n(2))
                "relation" -> game.setRelation(n(1), n(2))
                "skill" -> game.skills[n(1)] = n(2)
                "wishes" -> for (i in 0..3) game.keptWishes[i] = n(i + 1)
                "mood" -> game.moods[n(1)] = n(2)
                "on" -> known[n(1)].switch(true)
                "break" -> known[n(1)].breakDown()
                "dirty" -> known[n(1)].getDirty()
                "time" -> repeat(n(2)) { t -> deeds.advance(n(1), alive = false); if (System.getenv("TRACE") != null) people[0].let { println("T ${n(1)} ${n(2)} $t ${it.task.action} ${it.step} ${it.poseNumber} ${it.player.animation},${it.player.frame},${it.player.time} ${random.state}") } }
                else -> error(line)
            }
            know(); for (q in scene.people) if (q !in people) people += q
            val b = StringBuilder("${p.joinToString(" ")} = [${told.lines.joinToString("") { "$it;" }}]")
            for (q in people) {
                b.append(" ${q.activity},${q.posture},${q.goal},${q.figure},${q.poseNumber},${q.step},${q.left},${q.x},${q.y},${q.direction},${q.marks},${q.spot},${q.task.action},${q.later?.action ?: -1},${q.trail},${known.indexOf(q.target)},${!q.gone}")
                for (i in 0 until q.layerCount) q.layer(i)?.let { l -> b.append("/${l.animation},${l.frame},${l.time},${if (l.animation == -1) 0 else 1 + (if (l.playing) 2 else 0) + if (l.looped) 4 else 0},") }
            }
            b.append(" |")
            for ((c, q) in known.withIndex()) {
                val now = if (q.gone) "gone" else "${q.type},${q.x},${q.y},${q.direction},${q.marks},${q.state},${q.wear},${q.trail},${q.isTaken},${q.player.animation}"
                if (c < before.size) { if (before[c] == now) continue; before[c] = now } else before += now
                b.append(" $c:$now")
            }
            b.append(" | ${scene.objects.size} ${scene.grid.cells.contentHashCode()} ${ShortArray(list.size) { (list[it]?.type ?: -1).toShort() }.contentHashCode()} ${game.hurry} |${game.print()}")
            b.toString().also { broken = it != line }
        }
    }
    compare(dir, "talks") { expected ->
        val streetTiles = readSheet("tileset_streetside", archive.read("tileset_streetside.png")); val wallTiles = readSheet("tileset_wall_styles", archive.read("tileset_wall_styles.png"))
        val data = readGameData(archive); val random = Random(0); texts.language = 0
        lateinit var told: ToldOfDeeds; lateinit var game: Game; lateinit var scene: Scene; lateinit var deeds: Deeds; lateinit var list: FurnitureList
        val known = ArrayList<SceneObject>(); var broken = false; var lastHouse = 0; var town = false
        fun know() { for (o in scene.objects) if (o !is Walker && o.type != 5 && o.type != 6 && known.none { it === o }) known += o }
        expected.map { line ->
            val p = line.substringBefore(" = ").split(' ')
            fun n(i: Int) = p[i].toInt()
            if (p[0] == "life") broken = false
            if (p[0] == "place" && p[1].startsWith("house")) lastHouse = p[1].drop(5).toInt()
            if (broken) return@map line
            when (p[0]) {
                "life" -> {
                    random.restore(n(1).toLong()); told = ToldOfDeeds(); game = Game(data, world.types, world.items, texts, random, told); game.playerName = "Zed"; game.character = n(2); game.begin()
                    list = FurnitureList(world.houses[0].furniture) // the last house stays, as the check only begins a new life and not a new game
                    return@map line
                }
                "sleep" -> { told.deeds = null; deeds.sleepUntil(n(1)); game.hurry = false; return@map line }
                "chance" -> return@map "chance ${random.state}".also { broken = it != line }
                "will" -> if (p.size == 2 && " = " !in line) { deeds.company.ownWill = p[1].toBoolean(); return@map line }
                "place" -> {
                    known.clear(); told.deeds = null; game.arrive(); random.restore(p[3].toLong())
                    val inHouse = p[1].startsWith("house"); town = p[1] == "macromap"
                    game.place = if (inHouse) Game.Place.HOUSE else if (town) Game.Place.TOWN else Game.Place.BUILDING; game.map = n(2)
                    val builder = SceneBuilder(g, world.types, world.styles, random); val keeper = KeptThings(game, if (inHouse) lastHouse else 0, told)
                    val here = if (lastHouse == 0) list else FurnitureList(world.houses[lastHouse].furniture)
                    scene = if (inHouse) builder.house(world.houses[lastHouse], streetTiles, wallTiles, here, keeper, lastHouse == 0) { game.bought(it) } else if (town) builder.town(places.getValue(p[1])) else builder.district(places.getValue(p[1]), keeper)
                    deeds = Deeds(game, scene, lastHouse, list, world.items, world.recipes, texts, random, told, told); deeds.host = if (inHouse && lastHouse > 0) lastHouse else -1
                    deeds.company.houseType = { world.houses[it].id }
                    val inside = p[4].toBoolean() || inHouse && lastHouse == 0
                    val mark = if (inHouse) scene.entrances.first { it.type == if (inside) 2 else 3 } else null; val from = if (mark != null) null else if (town) scene.anyOfType(if (inside) world.houses[0].id else 111)!! else scene.anyOfType(3)!!
                    val at = if (mark != null) Grid.middle(mark.x) to Grid.middle(mark.y) else if (town) from!!.standing(scene.grid)!! else from!!.x to from.y
                    val hero = scene.putPerson(0, data.people[0].look, 0, at.first, at.second, mark?.direction ?: if (town) 0 else 3); hero.life = deeds; deeds.enter(hero)
                    if (inHouse) deeds.company.fillHouse(inside) else if (n(5) != -1) deeds.company.meetInStreet(n(5))?.let { deeds.company.choices(it) } else if (!town) deeds.company.fillDistrict()
                    told.deeds = deeds
                    return@map line
                }
            }
            told.lines.clear(); know(); val company = deeds.company
            fun person(i: Int) = scene.people.firstOrNull { it.id == n(i) }
            var result = ""
            when (p[0]) {
                "menu" -> result = company.choices(person(1)!!).toString()
                "with" -> { company.told(); deeds.act(n(1), person(2)) }
                "act" -> { company.told(); deeds.act(n(1), known[n(2)]) }
                "say" -> result = company.answer(person(1)!!, n(2), scene.hero!!).toString()
                "asked" -> company.asked = person(1)
                "feel" -> game.changeFeelings(n(1), n(2), n(3))
                "relation" -> game.setRelation(n(1), n(2))
                "need" -> game.changeNeed(n(1), n(2))
                "later" -> game.sleepUntil(game.minutes + n(1))
                "phone" -> company.phone(n(1), n(2))
                "seen" -> company.seen(n(1), scene.hero!!, person(2))
                "trait" -> game.chooseTrait(n(1))
                "smell" -> person(1)!!.smell(true)
                "clean" -> person(1)!!.smell(false)
                "will" -> company.ownWill = p[1].toBoolean()
                "job" -> game.takeJob(n(1), n(2))
                "bed" -> company.goToBed(person(1)!!)
                "skill" -> game.skills[n(1)] = n(2)
                "favour" -> game.favourBy[n(1)] = n(2)
                "mark" -> game.mark(n(1), n(2))
                "bag" -> game.carry(n(1), 1)
                "wish" -> game.keptWishes[n(1)] = n(2)
                "told" -> company.told()
                "time" -> repeat(n(2)) { deeds.advance(n(1)) }
                else -> error(line)
            }
            know()
            val b = StringBuilder("${p.joinToString(" ")} = $result [${told.lines.joinToString("") { "$it;" }}]"); var things = 0
            for (q in scene.objects) if (q is Walker) {
                b.append(" ${q.id}:${q.activity},${q.posture},${q.goal},${q.poseNumber},${q.task.action},${q.step},${q.task.p},${q.left},${q.later?.action ?: -1},${q.x},${q.y},${q.direction},${q.marks},${q.since},${q.partner},${q.talked},${q.rests},${q.wants},${q.thought},")
                val t = q.target; b.append(if (t == null) "-" else if (t is Walker) "p${t.id}" else "${known.indexOf(t)}")
            } else { for (v in intArrayOf(q.type, q.x, q.y, q.direction, q.marks, q.state, q.wear)) things = things * 31 + v; things = things * 31 + if (q.isTaken) 1 else 0; if (System.getenv("THINGS") == p[0]) print(" ${q.type},${q.x},${q.y},${q.direction},${q.marks},${q.state},${q.wear},${q.isTaken}") }
            if (System.getenv("THINGS") == p[0]) println()
            b.append(" | ${scene.objects.size} $things ${game.hurry} ${company.print()} |${game.print()}")
            b.toString().also { broken = it != line }
        }
    }
    for (name in listOf("screens", "pages")) compareScreens(name, dir, g, archive, texts, fonts, places, world, frame) { it.print() }
    comparePlay(dir, readContent { File(args[0], it).readBytes() }, frame)
    compareMinigames(dir, g, archive, texts, fonts, places, world, frame, ::ToldOfDeeds) { it.print() }
    compare(dir, "people") { expected ->
        val streetTiles = readSheet("tileset_streetside", archive.read("tileset_streetside.png")); val wallTiles = readSheet("tileset_wall_styles", archive.read("tileset_wall_styles.png"))
        val data = readGameData(archive)
        lateinit var scene: Scene; val random = Random(0); val people = ArrayList<Walker>(); var things = emptyList<SceneObject>(); var focus = 0
        expected.map { line ->
            val p = line.split(' ')
            fun n(i: Int) = p[i].toInt()
            when (p[0]) {
                "place" -> {
                    random.restore(p[2].toLong()); people.clear(); focus = 0
                    val builder = SceneBuilder(g, world.types, world.styles, random)
                    scene = if (p[1].startsWith("house")) builder.house(world.houses[p[1].drop(5).toInt()], streetTiles, wallTiles) { if (it in setOf(17, 21, 25, 29)) -1 else it }
                        else if (p[1] == "macromap") builder.town(places.getValue(p[1])) else builder.district(places.getValue(p[1]))
                    things = scene.objects.toList()
                    return@map line
                }
                "random" -> { random.restore(p[1].toLong()); return@map line }
                "person" -> { people += scene.putPerson(n(1), data.people[n(1)].look, 1, n(2), n(3), n(4)).also { it.sheets = g.sheets; it.life = Quiet; it.drives = p[5].toBoolean() }; return@map line }
                "begin" -> { focus = n(1); people[n(1)].begin(Task(40, p[2].drop(1).dropLast(1).split(',').map { it.toInt() }.toIntArray(), n(3), (things + people).getOrNull(n(4)), n(5), n(6))) }
                "stop" -> people[n(1)].interrupt()
                "marks" -> people[n(1)].marks = n(2)
                else -> scene.advance(n(1))
            }
            val b = StringBuilder(p.takeWhile { it != "=" }.joinToString(" ") + " =")
            for (q in people) {
                b.append(" ${q.activity},${q.posture},${q.goal},${q.figure},${q.poseNumber},${q.step},${q.left},${q.x},${q.y},${q.direction},${q.marks},${q.spot},${(things + people).indexOf(q.reserved)},${things.indexOf(q.seat)}")
                for (i in 0 until q.layerCount) q.layer(i)?.let { l -> b.append("/${l.animation},${l.frame},${l.time},${if (l.animation == -1) 0 else 1 + (if (l.playing) 2 else 0) + if (l.looped) 4 else 0},") }
            }
            val at = p.takeLast(3)
            frame.pixels.fill(0xFF405060.toInt())
            scene.draw(frame, at[0].toInt(), at[1].toInt(), 0, 0, 240, 265)
            "$b | ${random.state} ${at[0]} ${at[1]} ${frame.pixels.contentHashCode()}"
        }
    }
    compare(dir, "things") { expected ->
        val streetTiles = readSheet("tileset_streetside", archive.read("tileset_streetside.png")); val wallTiles = readSheet("tileset_wall_styles", archive.read("tileset_wall_styles.png"))
        texts.language = 1; val ui = Ui(g, fonts, texts)
        lateinit var scene: Scene; var o: SceneObject? = null; val random = Random(0)
        expected.map { line ->
            val p = line.split(' ')
            if (p[0] == "house") {
                scene = SceneBuilder(g, world.types, world.styles, random).house(world.houses[0], streetTiles, wallTiles) { if (it in setOf(17, 21, 25, 29)) -1 else it }
                scene.drawAmount = { out, money, x, y -> ui.text(out, texts.money(money), Ui.BOLD, x, y, Align.CENTER) }
                scene.objects.clear()
                return@map line
            }
            val v = p.drop(1).takeWhile { it != "=" }
            fun n(i: Int) = v[i].toInt()
            if (p[0] == "new") {
                scene.objects.toList().forEach { scene.forget(it) }
                scene.home = v[5].toBoolean(); scene.wearing = true; scene.playerBusy = false
                random.restore(v[6].toLong())
                o = if (n(0) == 6) { scene.showAmount(n(1), n(2), n(4)); scene.objects.last() } else scene.put(n(0), n(1), n(2), n(3), n(4))
                return@map "new ${v.dropLast(1).joinToString(" ")} ${o == null}"
            }
            val it = o!!
            when (p[0]) {
                "G" -> it.breakDown(); "e" -> if (v.isEmpty()) it.repair() else it.marks = n(0); "H" -> it.getDirty(); "f" -> it.clean(); "h" -> if (v.isEmpty()) it.switch(false) else it.busyFor(n(0))
                "g" -> if (v.isEmpty()) it.switch(true) else it.plant(n(0))
                "k" -> if (v.isEmpty()) it.startSteam() else it.turn(n(0)); "l" -> it.endSteam(); "s" -> it.uproot(); "q" -> it.tend(); "i" -> it.trail = n(0)
                "o" -> it.wearOut(n(0)); "n" -> it.change(n(0)); "a" -> it.chooseMusic(n(0) == 137)
                "time" -> { scene.wearing = v[2].toBoolean(); scene.playerBusy = v[3].toBoolean(); scene.advance(n(0), n(1)) }
                else -> error(line)
            }
            val shown = StringBuilder("${listOf(p[0]).plus(v).joinToString(" ")} = ${it.type} ${it.flags} ${it.marks} ${it.state} ${it.age} ${it.wear} ${it.direction} ${it.front} ${it.back} ${it.trail}")
            for (i in 0 until it.layerCount) shown.append(it.layer(i)?.let { l -> " ${l.animation},${l.frame},${l.time},${if (l.animation == -1) 0 else 1 + (if (l.playing) 2 else 0) + if (l.looped) 4 else 0}," } ?: " -")
            shown.append(" | ${!it.gone} ${it.toSave} ")
            shown.append(scene.objects.filter { q -> q !== it }.joinToString("") { q -> "${q.type},${q.x},${q.y},${q.front},${q.player.animation};" }.ifEmpty { "-" })
            val at = p.takeLast(4)
            frame.pixels.fill(0xFF405060.toInt()); frame.noClip()
            try { it.draw(frame, at[0].toInt(), at[1].toInt()) } catch (e: ArrayIndexOutOfBoundsException) { return@map "$shown $e" }
            "$shown ${at[0]} ${at[1]} ${frame.pixels.contentHashCode()} ${scene.grid.cells.contentHashCode()}"
        }
    }
    compare(dir, "scenes") { expected ->
        val streetTiles = readSheet("tileset_streetside", archive.read("tileset_streetside.png")); val wallTiles = readSheet("tileset_wall_styles", archive.read("tileset_wall_styles.png"))
        // things bought step by step, and the player of the reference has none of them
        val bought = setOf(17, 21, 25, 29)
        val people = readGameData(archive)
        lateinit var scene: Scene; lateinit var cursor: Cursor
        texts.language = 1; val cursorUi = Ui(g, fonts, texts)
        expected.map { line ->
            val p = line.split(' ')
            "${p[0]} ${p[1]}" + when (p[1]) {
                "start" -> {
                    val builder = SceneBuilder(g, world.types, world.styles, Random(p[2].toLong()))
                    scene = when {
                        p[0].startsWith("house") -> builder.house(world.houses[p[0].drop(5).toInt()], streetTiles, wallTiles) { if (it in bought) -1 else it }
                        p[0] == "macromap" -> builder.town(places.getValue(p[0]))
                        else -> builder.district(places.getValue(p[0]))
                    }
                    " ${p[2]}"
                }
                "ground" -> " ${scene.layers[0].tiles.contentHashCode()}"
                "walls" -> " ${scene.layers[1].tiles.contentHashCode()}"
                "grid" -> " ${scene.grid.cells.contentHashCode()}"
                "path" -> {
                    val a = p.subList(2, 7).map { it.toInt() }
                    val avoid = if (p[7] == "-") IntArray(0) else p[7].split(',').map { it.toInt() }.toIntArray()
                    val way = PathFinder(scene.grid).find(a[0], a[1], a[2], a[3], a[4], avoid)
                    " ${p.subList(2, 8).joinToString(" ")} ${way.size} ${way.contentHashCode()}"
                }
                "spots" -> { val o = scene.objects[p[2].toInt()]; " ${p[2]}" + (0 until o.of.spotCount).joinToString("") { " ${o.spotX(it)} ${o.spotY(it)}" } }
                "take" -> { val o = scene.objects[p[2].toInt()]; " ${p[2]} ${p[3]} ${o.take(p[3].toInt())} ${o.unused} ${o.hasRoom}" }
                "leave" -> { val o = scene.objects[p[2].toInt()]; o.leave(p[3].toInt()); " ${p[2]} ${p[3]} ${o.unused} ${o.hasRoom}" }
                "nearest" -> { val o = scene.objects[p[2].toInt()]; " ${p.subList(2, 6).joinToString(" ")} ${o.nearestSpot(scene.grid, p[3].toInt(), p[4].toInt(), p[5].toBoolean())}" }
                "cursor" -> {
                    val a = p.subList(2, p.size)
                    fun state(c: Cursor) = "${c.x} ${c.y} ${c.goalX} ${c.goalY} ${c.target?.let { scene.objects.indexOf(it) } ?: -1} ${c.arrived} ${c.gliding}"
                    when (a[0]) {
                        "new" -> { cursor = Cursor(g); cursor.place(a[1].toInt(), a[2].toInt()); " ${a.joinToString(" ")}" }
                        "mask" -> { cursor.choose(a[1].toInt()); " mask ${a[1]} ${state(cursor)}" }
                        "near" -> { cursor.attachNearest(scene); " near ${state(cursor)}" }
                        else -> {
                            val ms = a[2].toInt()
                            scene.advance(ms)
                            cursor.steer(Keys(a[1].toInt(), 0), a[3].toBoolean()); cursor.advance(ms, scene)
                            frame.pixels.fill(0xFF405060.toInt()); frame.noClip()
                            val name = cursor.target?.of?.let { if (it.has(64)) people.houseName(texts, world.houses.indexOfFirst { h -> h.id == cursor.target!!.type }, "A") else if (it.has(16)) texts[it.nameText] else null }
                            cursor.draw(cursorUi, frame, 120 - (cursor.x shr 16), 132 - (cursor.y shr 16), name)
                            " go ${a[1]} $ms ${a[3]} ${state(cursor)} ${frame.pixels.contentHashCode()}"
                        }
                    }
                }
                "objects" -> scene.objects.joinToString("") { " ${it.type},${it.x},${it.y},${it.direction},${it.front},${it.back},${it.player.animation}," }
                else -> {
                    val (ms, x, y) = p.subList(2, 5).map { it.toInt() }
                    scene.advance(ms)
                    frame.pixels.fill(0xFF405060.toInt())
                    scene.draw(frame, x, y, 0, 0, 240, 265)
                    " $ms $x $y ${scene.order.fold(1) { h, o -> h * 31 + scene.objects.indexOf(o) }} ${frame.pixels.contentHashCode()}"
                }
            }
        }
    }
    compare(dir, "camera") { expected ->
        val camera = Camera(240, 265); val map = places.getValue("district_sports").ground
        var x = 0; var y = 0; var fast = false
        expected.map { line ->
            val p = line.split(' ')
            if (p[0] == "ride") { camera.follow(map, x, y, p[1].toInt(), fast); "ride ${p[1]} ${camera.x} ${camera.y} ${camera.arrived}" }
            else {
                x = p[1].toInt(); y = p[2].toInt(); fast = p[3].toBoolean()
                if (p[0] == "jump") camera.snap(map, x, y)
                "${p[0]} $x $y $fast ${camera.x} ${camera.y}"
            }
        }
    }
    compareUi(dir, g, archive, texts, fonts, frame)
    compareEditor(dir, g, archive, texts, fonts, frame)
    compareMenu(dir, g, archive, texts, fonts, frame)
    compareData(dir, archive)
    exitProcess(if (failed) 1 else 0)
}
