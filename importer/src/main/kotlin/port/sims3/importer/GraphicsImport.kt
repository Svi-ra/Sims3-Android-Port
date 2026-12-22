package port.sims3.importer

import port.sims3.core.Animation
import port.sims3.core.Graphics
import port.sims3.core.Sprite

/** Names of the sheets in the order in which image.bin refers to them. */
val sheetNames: List<String> by lazy {
    checkNotNull(Archive::class.java.getResourceAsStream("sheets.txt")).bufferedReader().readLines().filter { it.isNotEmpty() }
}

fun readGraphics(archive: Archive): Graphics {
    val sheets = Array(sheetNames.size) { readSheet(sheetNames[it], archive.read(sheetNames[it] + ".png")) }

    val images = Reader(archive.read("image.bin"))
    val sprites = ArrayList<Sprite>()
    while (images.more) sprites += Sprite(images.u8(), images.i16(), images.i16(), images.i16(), images.i16())
    for ((i, s) in sprites.withIndex()) check(s.sheet < sheets.size) { "sprite $i is on sheet ${s.sheet}" }

    val data = Reader(archive.read("animdata.bin"))
    val animations = ArrayList<Animation>()
    while (data.more) {
        val durations = IntArray(data.u8()); val starts = IntArray(durations.size)
        val commands = ArrayList<Short>()
        for (f in durations.indices) {
            durations[f] = data.i16(); starts[f] = commands.size
            repeat(data.u8()) {
                val code = data.u8()
                val args = when (code) {
                    0, 11 -> { val sprite = data.i16(); check(sprite in sprites.indices); intArrayOf(data.i16(), data.i16(), sprite) }
                    in 1..6, 8 -> IntArray(4) { data.i16() }
                    7 -> IntArray(2) { data.i16() }
                    10 -> intArrayOf(data.i8())
                    else -> error("animation ${animations.size}: command $code")
                }
                commands += code.toShort()
                for (k in 0 until Animation.STRIDE - 1) commands += (args.getOrNull(k) ?: 0).toShort()
            }
        }
        animations += Animation(durations, starts, commands.toShortArray())
    }

    val c = Reader(archive.read("color.bin"))
    val colors = ArrayList<Int>()
    while (c.more) colors += c.u24()
    return Graphics(sheets, sprites.toTypedArray(), animations.toTypedArray(), colors.toIntArray())
}
