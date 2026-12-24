package port.sims3.importer
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import port.sims3.core.*
/** Everything with a painted shadow, before and after it is made soft. args: resources of the original; makes work/preview/shade0.png and shade1.png. */
fun main(a: Array<String>) {
    val c = readContent(::finishFile) { File(a[0], it).readBytes() }; val g = c.ui.graphics
    val of = LinkedHashMap<Int, String>()
    fun put(n: Int, s: String) { if (n != ObjectType.NO_ANIMATION && n and 0x4000 == 0 && n in g.animations.indices && n !in of) of[n] = s }
    put(109, "SHADOW")
    for (t in 0 until c.types.types.size) { val o = c.types[t]; put(o.animation, "$t"); for (s in o.states) for (d in 0..3) put(c.types.picture(s, d), "$t.$s.$d") }
    for (p in readPlaces(Archive { File(a[0], it).readBytes() })) { val s = SceneBuilder(g, c.types, c.styles, Random(1), c.surfaces).let { if (p.name == "macromap") it.town(p) else it.district(p) }; for (o in s.objects) if (o !is Walker) put(o.player.animation and 0x3fff, "${p.name.takeLast(5)}${o.type}") }
    for (n in g.animations.indices) put(n, "-")
    val list = of.keys.filter { n -> g[n].frames > 0 && g.shade(n, 0) != null }; println("${list.size}: " + list.joinToString { "$it(${of[it]})" })
    var slowest = 0L; val all = g.animations.indices.filter { n -> (0 until g[n].frames).any { f -> val t = System.nanoTime(); val r = g.shade(n, f) != null; slowest = maxOf(slowest, System.nanoTime() - t); r } }
    println("only in later frames: ${all - list.toSet()}, slowest frame ${slowest / 1000000} ms")
    val W = 780; val H = 1500; val before = Frame(W, H); val after = Frame(W, H); after.soft = true; for (f in listOf(before, after)) for (i in f.pixels.indices) f.pixels[i] = if ((i % W / 8 + i / W / 8) % 2 == 0) 0xFFB4BEC8.toInt() else 0xFFA0AAB4.toInt()
    var x = 4; var y = 4; var h = 0; for (n in list) { val w = g.width(n); val t = g.height(n); if (w > 300 || t > 260) continue; if (x + w > W - 4) { x = 4; y += h + 6; h = 0 }; if (y + t > H) break; for (f in listOf(before, after)) g.draw(f, n, 0, x - g.left(n), y - g.top(n)); x += w + 8; h = maxOf(h, t) }
    for ((k, f) in listOf(before, after).withIndex()) ImageIO.write(BufferedImage(W, H, 1).apply { setRGB(0, 0, W, H, f.pixels, 0, W) }, "png", File("work/preview/shade$k.png")); println("bottom ${y + h}")
}
