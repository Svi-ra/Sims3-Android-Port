package port.sims3.importer

import java.io.File
import port.sims3.core.*

/** What the light must not change, and how long it takes. args: resources of the original. */
fun main(args: Array<String>) {
    val c = readContent(::finishFile) { File(args[0], it).readBytes() }; val builder = SceneBuilder(c.ui.graphics, c.types, c.styles, Random(1), c.surfaces); var bad = 0
    fun say(name: String, ok: Boolean, more: String = "") { println("${if (ok) "PASS" else "FAIL"} $name $more"); if (!ok) bad++ }
    val places = readPlaces(Archive { File(args[0], it).readBytes() }); val w = 240; val h = 320
    val scenes = places.map { it.name to if (it.name == "macromap") builder.town(it) else builder.district(it) } +
        listOf(HouseView.ORIGINAL, HouseView.FLOOR, HouseView.WALLS, HouseView.ROOF).map { m -> "house mode $m" to builder.house(c.houses[1], c.streetTiles, c.wallTiles, home = true) { if (it in setOf(17, 21, 25, 29)) -1 else it }.also { it.view!!.mode = m } }
    for ((name, s) in scenes) {
        val cx = s.layers[0].width / 2 shl 16; val cy = s.layers[0].height / 2 shl 16; val left = (cx shr 16) - w / 2; val top = (cy shr 16) - h / 2
        val plain = Frame(w, h); plain.soft = true; s.draw(plain, cx, cy, 0, 0, w, h)
        val light = Light(s); s.light = light; val frame = Frame(w, h); frame.planes = Planes(w * h); frame.soft = true; val out = IntArray(w * h)
        fun at(hour: Float) { repeat(3) { light.move(1000, hour * 60, left, top, w, h) }; frame.isPlain(); s.draw(frame, cx, cy, 0, 0, w, h); light.shade(frame, out) }
        at(12f)
        // with the light a house is always drawn by HouseView, whose walls are a bit higher than those of the original
        val same = name != "house mode ${HouseView.ORIGINAL}"
        if (same) say("$name: colours are the same with the light", frame.pixels.contentEquals(plain.pixels))
        if (same) say("$name: noon is the picture of the original", out.contentEquals(plain.pixels), "${out.indices.count { out[it] != plain.pixels[it] }} differ")
        at(23f); val night = out.sumOf { it and 255 }; say("$name: night is darker", night < plain.pixels.sumOf { it and 255 })
        say("$name: no plain point is changed", out.indices.all { (frame.planes!!.foot[it].toInt() and 255) != Planes.PLAIN || out[it] == frame.pixels[it] })
        s.objects.filter { it.of.kind == 14 }.forEach { it.switch(true) }
        var t = System.nanoTime(); repeat(200) { light.move(25, 23 * 60f, left, top, w, h) }; val move = (System.nanoTime() - t) / 200e6
        t = System.nanoTime(); repeat(100) { light.shade(frame, out) }; println("     $name: light %.2f ms, shade %.2f ms, halos %d".format(move, (System.nanoTime() - t) / 100e6, light.halosCount))
    }
    println("$bad failed"); if (bad > 0) System.exit(1)
}
