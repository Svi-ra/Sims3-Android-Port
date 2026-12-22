package port.sims3.importer

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import port.sims3.core.*

/** Draws every house and place whole with the new core. args: directory with the resources of the original, directory for the pictures. */
fun main(args: Array<String>) {
    val archive = Archive { File(args[0], it).readBytes() }
    val graphics = readGraphics(archive); val world = readWorld(archive); val places = readPlaces(archive)
    val street = places.first { it.name == "streetside" }.ground.tileset; val walls = readSheet("tileset_wall_styles", archive.read("tileset_wall_styles.png"))
    val out = File(args[1]).apply { mkdirs() }
    val builder = SceneBuilder(graphics, world.types, world.styles, Random(1))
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
    for (p in places) save(p.name, if (p.name == "macromap") builder.town(p) else builder.district(p))
    println("${world.houses.size + places.size} places drawn to $out")
}
