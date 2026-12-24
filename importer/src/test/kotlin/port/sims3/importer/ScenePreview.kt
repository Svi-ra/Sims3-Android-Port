package port.sims3.importer

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import port.sims3.core.*

/** What tools/finish.py has made, if it was run. */
internal fun finishFile(name: String): ByteArray? = File("../art/finish/$name").let { if (it.isFile) it else File("art/finish/$name") }.takeIf { it.isFile }?.readBytes()

/** Draws every house and place whole with the new core. args: directory with the resources of the original, directory for the pictures. */
fun main(args: Array<String>) {
    val archive = Archive { File(args[0], it).readBytes() }
    val graphics = readGraphics(archive); val world = readWorld(archive); val places = readPlaces(archive)
    val street = places.first { it.name == "streetside" }.ground.tileset; val walls = readSheet("tileset_wall_styles", archive.read("tileset_wall_styles.png"))
    val out = File(args[1]).apply { mkdirs() }
    val builder = SceneBuilder(graphics, world.types, world.styles, Random(1), readSurfaces(listOf("pl", "ru")) { finishFile(it) })
    fun save(name: String, scene: Scene) {
        val map = scene.layers[0]
        val frame = Frame(map.width, map.height)
        scene.draw(frame, map.width shl 15, map.height shl 15, 0, 0, map.width, map.height)
        val image = BufferedImage(map.width, map.height, BufferedImage.TYPE_INT_RGB)
        image.setRGB(0, 0, map.width, map.height, frame.pixels, 0, map.width)
        ImageIO.write(image, "png", File(out, "$name.png"))
    }
    val bought = setOf(17, 21, 25, 29)
    world.houses.forEachIndexed { i, h -> save("house$i", builder.house(h, street, walls) { if (it in bought) -1 else it }) }
    // the other looks: low walls, whole ones, the same with somebody in the first room and in the last, the roof
    world.houses.forEachIndexed { i, h ->
        fun look(name: String, mode: Int, vararg at: Int) = save("view$i$name", builder.house(h, street, walls) { if (it in bought) -1 else it }.also { s -> s.view!!.mode = mode; s.view!!.look(*at) })
        fun middle(r: Room) = intArrayOf(r.x + r.w / 2, r.y + r.h / 2)
        look("floor", HouseView.FLOOR); look("walls", HouseView.WALLS); look("first", HouseView.WALLS, *middle(h.rooms.first())); look("last", HouseView.WALLS, *middle(h.rooms.last())); look("roof", HouseView.ROOF)
    }
    // the house of the player painted anew
    run {
        val s = builder.house(world.houses[0], street, walls) { if (it in bought) -1 else it }; val v = s.view!!; val shape = v.shape
        val floors = listOf(1, 6, 9, 15, 20, 5, 2); val papers = listOf(33, 27, 29, 21, 36, 12, 35)
        for (i in shape.kind.indices) if (shape.room[i] >= 0) { shape.floor[i] = 100 + floors[shape.room[i] % 7]; for (f in shape.finish) f[i] = 100 + papers[shape.room[i] % 7] } else for (f in shape.finish) f[i] = 100 + 8
        shape.roof = 103; v.repaint()
        for ((name, mode) in listOf("original" to -1, "floor" to 0, "walls" to 1, "roof" to 2)) { v.mode = mode; v.look(Grid.cell(0), 0); save("painted_$name", s) }
    }
    // the house of new lives, without the tools of careers and with them
    for ((name, mode) in listOf("original" to -1, "floor" to 0, "walls" to 1, "all" to 1, "roof" to 2)) save("small_$name", builder.house(SmallHouse.of(world.houses[0]), street, walls, home = true) { if (it in bought) -1 else it }.also { s -> s.view!!.mode = mode; if (name == "all") s.view!!.look(-30, -30) else s.view!!.look(6, 5) })
    // the front door shut and open in every look, with the wall whole and low
    for ((plan, of) in listOf("small" to SmallHouse.of(world.houses[0]), "old" to world.houses[0])) for (open in 0..1) for ((name, mode) in listOf("original" to -1, "floor" to 0, "walls" to 1, "all" to 1, "roof" to 2))
        save("front_${plan}_$name$open", builder.house(of, street, walls, home = true) { if (it in bought) -1 else it }.also { s -> s.view!!.mode = mode; if (name == "all") s.view!!.look(-30, -30) else s.view!!.look(9, 4); s.objects.filter { it.of.kind == ObjectType.KIND_DOOR }.forEach { it.change(open) } })
    save("small_tools", builder.house(SmallHouse.of(world.houses[0]), street, walls, home = true) { if (it in bought) it + 3 else it })
    // the same house with rooms beside it, one taken down and two made one
    run {
        val list = FurnitureList(world.houses[0].furniture); val s = builder.house(world.houses[0], street, walls, list, home = true) { if (it in bought) -1 else it }; val v = s.view!!
        fun work(name: String, make: Construction.() -> Construction.Work?) { val w = Construction(s, list).make()!!; println("$name ${w.reason} ${w.price}"); if (w.reason == HouseShape.FINE) { v.shape.build(w.cells, w.fits); s.rebuilt() } }
        work("room") { room(-8, 9, -1, 18) }; work("large room") { room(-12, -11, -5, -5) }; work("wall") { wall(line(-7, 14, -2, 14)) }; work("no wall") { noWall(HouseShape.at(-3, 14)) }; work("wall") { wall(line(-7, 13, -2, 13)) }; work("no room") { noRoom(HouseShape.at(-4, 16)) }; work("far room") { room(-20, -3, -12, 6) }
        for ((name, mode) in listOf("original" to -1, "floor" to 0, "walls" to 1, "roof" to 2)) { v.mode = mode; v.look(3, 5); save("built_$name", s) }
        fitted(s, list) { name, w -> println("$name ${w.reason} ${w.price}") }
        for ((name, mode) in listOf("original" to -1, "floor" to 0, "walls" to 1, "roof" to 2)) { v.mode = mode; v.look(3, 5); save("fitted_$name", s) }
        v.mode = 1; v.look(-30, -30); save("fitted_all", s)
        // all doors open
        for (o in s.objects.toList()) if (o.of.kind == ObjectType.KIND_DOOR) o.change(1)
        for (i in v.shape.kind.indices) if (v.shape.kind[i] == HouseShape.OPENING && v.shape.fit[i] != 0) s.putPerson(1, readGameData(archive).people[1].look, 1, Grid.middle(HouseShape.x(i)), Grid.middle(HouseShape.y(i)), 0)
        v.move(1000, s.objects); save("fitted_open", s)
    }
    // the furniture of the house of new lives as it can be turned, one picture for each turn
    run {
        val (g, types) = readSides(graphics, world.types, ::finishFile); val turning = SceneBuilder(g, types, world.styles, Random(1), readSurfaces(listOf("pl", "ru")) { finishFile(it) })
        val list = FurnitureList(world.houses[0].furniture); val s = turning.house(world.houses[0], street, walls, list, home = true) { if (it in bought) -1 else it }; val f = Furnishing(s, list); s.view!!.mode = HouseView.FLOOR
        for (n in 0..3) { save("turned$n", s); for (o in s.objects.toList()) if (o.number >= 0 && list[o.number] != null && o.has(ObjectType.FURNITURE) && f.canTurn(o)) f.turn(o) }
        // and one of each kind on the grass, all four ways
        var k = 0
        for (t in types.types.indices) if (types[t].sides != 0 && !types[t].has(ObjectType.SMALL)) { for (d in 0..3) s.putInCell(t, -28 + k % 6 * 4, -20 + k / 6 * 4, d).also { k++ } }
        save("turned_all", s)
    }
    for (p in places) save(p.name, if (p.name == "macromap") builder.town(p) else builder.district(p))
    println("${world.houses.size + places.size} places drawn to $out")
}
