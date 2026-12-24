package port.sims3.importer

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import port.sims3.core.*

/** Whole places by the hour. args: resources of the original, directory for the pictures, hours, names of places or numbers of houses (all without them). */
fun main(args: Array<String>) {
    val c = readContent(::finishFile) { File(args[0], it).readBytes() }; val hours = args[2].split(',').map { it.toFloat() }; val only = args.getOrNull(3)?.split(',')
    val out = File(args[1]); val builder = SceneBuilder(c.ui.graphics, c.types, c.styles, Random(1), c.surfaces)
    fun save(name: String, scene: Scene, w: Int, h: Int) {
        if (only != null && name !in only) return
        val light = Light(scene); scene.light = light; val frame = Frame(w, h); frame.planes = Planes(w * h); frame.soft = true; val shown = IntArray(w * h)
        for (hour in hours) {
            repeat(2) { light.move(1000, hour * 60, 0, 0, w, h) }
            frame.isPlain(); scene.draw(frame, w shl 15, h shl 15, 0, 0, w, h); light.shade(frame, shown)
            ImageIO.write(BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, w, h, shown, 0, w) }, "png", File(out, "light_${name}_${hour.toString().removeSuffix(".0")}.png"))
        }
    }
    val places = readPlaces(Archive { File(args[0], it).readBytes() })
    for (p in places) save(p.name, if (p.name == "macromap") builder.town(p) else builder.district(p), p.ground.width, p.ground.height)
    for ((n, mode) in listOf("floor" to HouseView.FLOOR, "walls" to HouseView.WALLS, "roof" to HouseView.ROOF, "original" to HouseView.ORIGINAL)) for ((i, plan) in (listOf(SmallHouse.of(c.houses[0])) + c.houses).withIndex()) {
        val s = builder.house(plan, c.streetTiles, c.wallTiles, home = true) { if (it in setOf(17, 21, 25, 29)) -1 else it }; s.view!!.mode = mode; s.view!!.look(-30, -30)
        // somebody in every third room, and every other lamp burns
        s.objects.filter { it.of.kind == 14 }.forEachIndexed { k, o -> if (k % 2 == 0) o.switch(true) }; s.objects.filter { it.of.kind == 21 }.forEach { it.switch(true) }
        val shape = s.view!!.shape
        for (r in 0..shape.room.max()) if (r % 3 == 0) shape.room.indices.firstOrNull { shape.room[it] == r && s.grid.free(HouseShape.x(it), HouseShape.y(it)) }?.let { s.putPerson(1, c.data.people[1].look, 1, Grid.middle(HouseShape.x(it)), Grid.middle(HouseShape.y(it)), 0) }
        save("$n$i", s, s.layers[0].width, s.layers[0].height)
    }
}
