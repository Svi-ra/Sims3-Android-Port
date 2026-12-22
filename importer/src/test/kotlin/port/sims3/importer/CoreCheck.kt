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
    for (i in bad.take(4)) println("  line ${i + 1}\n    original ${expected[i]}\n    core     ${actual.getOrNull(i)}")
    if (!same) { failed = true; File(dir, "$name.core.txt").writeText(actual.joinToString("\n")) }
}

/** args: directory with the resources of the original, directory written by CoreDump. */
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
                if (p[0] == "jump") camera.jump(map, x, y)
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
