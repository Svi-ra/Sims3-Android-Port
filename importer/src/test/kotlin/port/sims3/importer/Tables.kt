package port.sims3.importer

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import port.sims3.core.*

/** Prints the tables of the game with names, for docs/CONTENT.md and for people who write add-ons. args: folder with the files of the original, where to write. */
fun main(args: Array<String>) {
    val c = readContent { File(args[0], it).readBytes() }; val t = c.ui.texts; val d = c.data
    t.language = t.languages.indexOf("ru")
    fun s(n: Int) = if (n in 0 until t.size) t[n].replace('|', ' ').replace("\u00AD", "") else "-"
    val out = StringBuilder()
    fun table(name: String, head: String, rows: Iterable<String>) { out.append("## $name\n$head\n"); rows.forEach { out.append(it).append('\n') }; out.append('\n') }
    table("types", "n|name|kind|flags|price|resale|w|d|animation|states|spots|uses|actions|icon", c.types.types.mapIndexed { i, o ->
        "$i|${s(o.nameText)}|${o.kind}|${o.flags.toString(16)}|${o.price}|${o.resale}|${o.width}|${o.depth}|${o.animation}|${o.states.joinToString(",")}|${o.spots.joinToString(",")}|${o.uses.toString(16)}|${o.actions.joinToString(",")}|${o.icon}" })
    table("items", "n|name|icon|flags|price|resale|limit", c.items.mapIndexed { i, o -> "$i|${s(o.name)}|${o.icon}|${o.flags.toString(16)}|${o.price}|${o.resale}|${o.limit}" })
    table("recipes", "n|dish|food|needs", c.recipes.mapIndexed { i, o -> "$i|${s(c.items[o.dish].name)} (${o.dish})|${o.food}|${o.needs.joinToString { n -> "${s(c.items[n].name)} ($n)" }}" })
    table("people", "n|name|look|home|flags|partner|career|position|traits|favours", d.people.mapIndexed { i, o -> "$i|${s(o.name)}|${o.look.values.joinToString(",")}|${o.home}|${o.flags}|${o.partner}|${o.career}|${o.position}|${o.traits.joinToString(",")}|${o.favours.joinToString(",")}" })
    table("wishes", "n|text|mask", d.wishes.mapIndexed { i, o -> "$i|${s(o.text)}|${o.mask.toString(16)}" })
    table("traits", "n|name|opposite", d.traits.mapIndexed { i, o -> "$i|${s(o.name)}|${o.opposite}" })
    table("needs", "n|name", d.needs.mapIndexed { i, o -> "$i|${s(o.name)}|bit ${o.bit}" })
    table("actions", "n|name|label|flags|pose|steps", d.actions.mapIndexed { i, o -> "$i|${s(o.name)}|${s(o.label)}|${o.flags.toString(16)}|${o.pose}|${o.steps.joinToString(",")}" })
    table("houses", "n|id|rooms|furniture", c.houses.mapIndexed { i, o -> "$i|${o.id}|${o.rooms.size}|${o.furniture.size}" })
    table("characters", "n|name|mask", d.characters.mapIndexed { i, o -> "$i|${s(o.name)}|${o.mask.toString(16)}" })
    table("careers", "n|name|positions", d.careers.mapIndexed { i, o -> "$i|${s(o.name)}|${o.positions.joinToString { p -> s(p.name) }}" })
    fun commands(n: Int) = c.ui.graphics[n].let { a -> (0 until a.frames).joinToString(" / ") { f -> (a.start(f) until a.end(f) step Animation.STRIDE).joinToString(" ") { k -> a.commands.slice(k until k + 5).let { x -> if (x[0].toInt() == 0) c.ui.graphics.sprites[x[3].toInt()].let { q -> "$x:${c.ui.graphics.sheets[q.sheet].id} ${q.width}x${q.height}" } else "$x" } } } }
    table("pictures", "state|direction|commands", c.types.types.withIndex().filter { it.index in listOf(50, 59, 71, 88, 96, 97) }.flatMap { (i, o) -> o.states.flatMap { st -> (0..3).map { dir -> "$i|$st|$dir|${c.types.picture(st, dir)}|${commands(c.types.picture(st, dir))}" } } })
    table("icons", "item|animation|commands", listOf(40, 37, 60).map { "$it|${c.items[it].icon}|${commands(c.items[it].icon)}" })
    File(args[1]).writeText(out.toString())
    samples(c, File(args[1]).resolveSibling("style"))
}

/**
 * Pictures of the game as samples of the style for new ones: furniture and icons of food, each cut to what is seen.
 * They are material of the original: they stay in work/.
 */
private fun samples(c: Content, to: File) {
    to.mkdirs()
    fun save(name: String, animation: Int) {
        val f = Frame(128, 128); val a = c.ui.graphics[animation]
        for (k in a.start(0) until a.end(0) step Animation.STRIDE) {
            val code = a.commands[k].toInt()
            if (code != Animation.SPRITE && code != Animation.SPRITE_MIRRORED) continue
            val s = c.ui.graphics.sprites[a.commands[k + 3].toInt()]
            f.draw(c.ui.graphics.sheets[s.sheet], s.x, s.y, s.width, s.height, 64 + a.commands[k + 1], 96 + a.commands[k + 2], code == Animation.SPRITE_MIRRORED)
        }
        val seen = f.pixels.indices.filter { f.pixels[it] ushr 24 != 0 }
        if (seen.isEmpty()) return
        val left = seen.minOf { it % 128 }; val top = seen.minOf { it / 128 }
        val image = BufferedImage(seen.maxOf { it % 128 } - left + 1, seen.maxOf { it / 128 } - top + 1, BufferedImage.TYPE_INT_ARGB)
        for (i in seen) image.setRGB(i % 128 - left, i / 128 - top, f.pixels[i])
        ImageIO.write(image, "png", File(to, "$name.png"))
    }
    c.types.types.forEachIndexed { i, t -> if (t.price != -1 && t.has(ObjectType.FURNITURE)) t.states.forEachIndexed { n, state -> save("type${i}_$n", c.types.picture(state, 0)) } }
    for (i in 35..76) save("item$i", c.items[i].icon)
}
