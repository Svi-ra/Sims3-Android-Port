package port.sims3.importer

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import port.sims3.core.*

/** All furniture from its four sides: every picture of a state in work/sides (its point is at 64, 112 of 128x144) and what there is in work/sides.txt. */
fun main(args: Array<String>) {
    val content = readContent(::finishFile) { File(args[0], it).readBytes() }; val g = content.ui.graphics; val out = File(args[1]); out.mkdirs(); val text = StringBuilder()
    for ((n, t) in content.types.types.withIndex()) {
        if (!t.has(ObjectType.FURNITURE)) continue
        text.append("$n\t${content.ui.texts[t.nameText]}\t${t.width}x${t.depth}\tkind ${t.kind}\t${if (t.has(ObjectType.AT_WALL)) "wall" else if (t.has(ObjectType.NOT_AT_WALL)) "nowall" else ""}${if (t.has(ObjectType.SMALL)) " small" else ""}${if (t.has(ObjectType.COVER)) " cover" else ""}\tprice ${t.price}\tfaces ${(0..3).filter { t.has(ObjectType.FACES shl it) }}\tspots ${t.spots.toList()}\tanimation ${t.animation}")
        for ((k, s) in t.states.withIndex()) {
            text.append("\tstate $k=$s:")
            for (d in 0..3) {
                val a = content.types.picture(s, d); text.append(" ${a and 0x3FFF}${if (a and 0x4000 != 0) "m" else ""}")
                if (a and 0x3FFF == ObjectType.NO_ANIMATION) continue
                val frames = g[a and 0x3FFF].frames; if (frames > 1) text.append("x$frames")
                for (f in 0 until frames) {
                    val p = Frame(128, 144); g.draw(p, a, f, 64, 112)
                    if (p.pixels.any { it != 0 }) ImageIO.write(BufferedImage(128, 144, BufferedImage.TYPE_INT_ARGB).apply { setRGB(0, 0, 128, 144, p.pixels, 0, 128) }, "png", File(out, "${n}_${k}_$d${if (f > 0) "_$f" else ""}.png"))
                }
            }
        }
        text.append('\n')
    }
    File(args[1] + ".txt").writeText(text.toString())
}
