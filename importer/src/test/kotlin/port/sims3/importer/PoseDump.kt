package port.sims3.importer
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import port.sims3.core.*
/** People in furniture from every side. args: resources, picture, types */
fun main(args: Array<String>) {
    val archive = Archive { File(args[0], it).readBytes() }
    val c = readContent(::finishFile) { File(args[0], it).readBytes() }; val t = c.types; val g = c.ui.graphics; val data = readGameData(archive)
    val W = 150; val H = 120; val COLS = 12; val sheet = Frame(W * COLS, H * 28); var row = 0
    for (type in args[2].split(",").map { it.toInt() }) for (d in 0..3) {
        if (t[type].states.isEmpty() || t.picture(t[type].states[0], d) and 0x3FFF == 359) continue
        var col = 0
        for (spot in 0 until minOf(t[type].spotCount, 2)) for (p in if (t[type].kind in listOf(3, 4)) listOf(20, 17, 15, 48, 49, 16) else if (t[type].kind == 20) listOf(22, 23, 24) else listOf(20, 19, 53, 55, 18)) {
            val scene = SceneBuilder(g, c.types, c.styles, Random(1), c.surfaces).house(c.houses[0], c.streetTiles, c.wallTiles, FurnitureList(c.houses[0].furniture)) { if (it in setOf(17, 21, 25, 29)) -1 else it }
            for (o in scene.objects.toList()) o.remove()
            val o = scene.put(type, Grid.middle(4), Grid.middle(8), d)!!
            val who = scene.putPerson(1, data.people[1].look, 0, o.spotX(spot), o.spotY(spot), 0)
            val f = Figure(g, c.wardrobe); f.dress(who.look); who.sheets = f.sheets
            if (t[type].kind != 20 || p != 24) { if (t[type].kind in 3..4) who.lieIn(o) else { who.face(o); who.turn(who.direction + 2 and 3); o.receive(who) } } else who.face(o)
            if (t[type].kind == 6) { who.turn(d) }
            who.strike(p)
            val a = who.player(); a.finish()
            val part = Frame(W, H); val x = o.screenX; val y = o.screenY
            part.fill(0xFF6E8E6E.toInt()); val list = listOf(o, who).sortedBy { it.screenY }
            for (q in list) q.draw(part, q.screenX - x + 75, q.screenY - y + 90)
            for (j in 0 until H) for (i in 0 until W) sheet.pixels[(row * H + j) * sheet.width + col * W + i] = part.pixels[j * W + i]
            col++
        }
        row++
    }
    ImageIO.write(BufferedImage(sheet.width, H * row, 2).apply { setRGB(0, 0, sheet.width, H * row, sheet.pixels, 0, sheet.width) }, "png", File(args[1]))
}
private fun SceneObject.player() = SceneObject::class.java.getDeclaredField("player").let { it.isAccessible = true; it.get(this) as AnimationPlayer }
private fun Frame.fill(color: Int) { pixels.fill(color) }
