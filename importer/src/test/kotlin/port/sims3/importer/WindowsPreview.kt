package port.sims3.importer

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import port.sims3.core.*

/** All windows in the walls of the first house, from inside and from outside. args: resources of the original, directory; makes windows.png. */
fun main(args: Array<String>) {
    val c = readContent(::finishFile) { File(args[0], it).readBytes() }; val w = 360; val h = 280; val sheet = BufferedImage(w * 5, h * 3, BufferedImage.TYPE_INT_RGB)
    for ((n, window) in c.surfaces.windows.withIndex()) {
        val s = SceneBuilder(c.ui.graphics, c.types, c.styles, Random(1), c.surfaces).house(SmallHouse.of(c.houses[0]), c.streetTiles, c.wallTiles, home = true) { if (it in setOf(17, 21, 25, 29)) -1 else it }
        val v = s.view!!; val shape = v.shape; for (i in shape.fit.indices) if (shape.fit[i] != 0 && shape.kind[i] == HouseShape.WALL) shape.fit[i] = window.number
        v.repaint(); v.mode = HouseView.WALLS; v.look(3, 6); val f = Frame(w, h); s.draw(f, 520 shl 16, 300 shl 16, 0, 0, w, h)
        sheet.setRGB(n % 5 * w, n / 5 * h, w, h, f.pixels, 0, w)
    }
    ImageIO.write(sheet, "png", File(args[1], "windows.png"))
}
