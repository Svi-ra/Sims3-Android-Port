package port.sims3.importer

import port.sims3.core.*
import port.sims3.core.Animation.Companion.MIRRORED
import port.sims3.core.Animation.Companion.POINT
import port.sims3.core.Animation.Companion.SPRITE
import port.sims3.core.ObjectType.Companion.NO_ANIMATION

/**
 * Furniture gets the sides that the original has no pictures for, out of sides.tsv and sides0.png... of tools/sides.py, which tells about the file.
 * Without the files everything stays as it is.
 */
internal fun readSides(g: Graphics, types: ObjectTypes, open: (String) -> ByteArray?): Pair<Graphics, ObjectTypes> {
    val rows = (open("sides.tsv") ?: return g to types).toString(Charsets.UTF_8).lines().filter { it.isNotBlank() }.map { it.split('\t') }
    val sheets = g.sheets.toMutableList(); val sprites = g.sprites.toMutableList(); val animations = g.animations.toMutableList(); val sheetOf = HashMap<String, Int>()
    val things = types.types.copyOf(); val changes = HashMap<Int, Int>(); val pictures = ArrayList<Int>()
    fun there(picture: Int) = picture and MIRRORED.inv() != NO_ANIMATION
    fun picture(state: Int, direction: Int): Int { val at = state * 4 + direction; return if (state >= types.states) pictures[at - types.states * 4] else changes[at] ?: types.picture(state, direction) }
    fun set(state: Int, direction: Int, to: Int) { val at = state * 4 + direction; if (state >= types.states) pictures[at - types.states * 4] = to else changes[at] = to }
    fun newState(vararg of: Int): Int { pictures += of.toList(); return types.states + pictures.size / 4 - 1 }
    fun make(durations: IntArray, frame: (Int, MutableList<Short>) -> Unit): Int {
        val commands = ArrayList<Short>(); val starts = IntArray(durations.size) { n -> commands.size.also { frame(n, commands) } }
        animations += Animation(durations, starts, commands.toShortArray()); return animations.size - 1
    }
    fun MutableList<Short>.command(vararg c: Int) { for (k in 0 until Animation.STRIDE) this += (c.getOrNull(k) ?: 0).toShort() }

    for (r in rows) {
        val type = r[0].toInt(); var of = things[type]
        val state = when {
            r[1] == "cover" -> { if (of.cover == 0) { of = of.sided(cover = newState(NO_ANIMATION, NO_ANIMATION, NO_ANIMATION, NO_ANIMATION)); things[type] = of }; of.cover }
            of.states.isEmpty() -> newState(of.animation, NO_ANIMATION, NO_ANIMATION, NO_ANIMATION).also { of = of.sided(only = it) }
            else -> of.states[r[1].toInt()]
        }
        val directions = r[2].split(','); val main = directions[0].toInt()
        val made = if (r[3].startsWith("=")) picture(state, r[3][1].digitToInt()) xor if (r[3].endsWith("m")) MIRRORED else 0 else {
            // it lasts as long as the picture of the game and has the same points, where smoke and signs are shown
            val like = (listOf(main xor 2) + (0..3)).map { picture(state, it) }.firstOrNull { there(it) && it and MIRRORED.inv() < g.animations.size }
            val given = r.drop(3).map { f ->
                val n = f.split(','); val sheet = sheetOf.getOrPut(n[0]) { sheets += readSheet("sides${n[0]}", open("sides${n[0]}.png") ?: error("no sides${n[0]}.png")); sheets.size - 1 }
                sprites += Sprite(sheet, n[1].toInt(), n[2].toInt(), n[3].toInt(), n[4].toInt()); intArrayOf(-n[5].toInt(), -n[6].toInt(), sprites.size - 1)
            }
            val durations = if (like == null) IntArray(given.size) { 150 } else g[like].durations
            require(given.size == 1 || given.size == durations.size) { "sides.tsv: $type has ${durations.size} frames" }
            make(durations) { n, c ->
                val s = given[if (given.size == 1) 0 else n]; c.command(SPRITE, s[0], s[1], s[2])
                if (like != null) for (p in 0 until g.points(like, n)) g.point(like, n, p).let { c.command(POINT, it[0], it[1]) }
            }
        }
        for (d in directions) set(state, d[0].digitToInt(), if (d.endsWith("m")) made xor MIRRORED else made)
        if (r[1] == "0") things[type] = of.sided(sides = of.sides or directions.filter { !of.has(ObjectType.FACES shl it[0].digitToInt()) }.sumOf { 1 shl it[0].digitToInt() })
    }

    // people did not need every pose from every side: the nearest one is taken
    val poses = types.poses.map { it.copyOf(maxOf(it.size, 128)) }
    for (figure in 0..1) {
        val p = poses[figure]
        fun fill(pose: Int, make: (Int) -> Int) { for (d in 0..3) if (p[pose * 2] != 0 && !there(picture(p[pose * 2], d))) set(p[pose * 2], d, make(d)) }
        fun whole(like: Int, d: Int): Int {
            val a = picture(p[like * 2], d); val b = picture(p[like * 2 + 1], d)
            if (!there(b)) return a
            val under = g[a]; val over = g[b]
            return make(under.durations) { n, c -> for (k in under.start(n) until under.end(n)) c += under.commands[k]; val m = minOf(n, over.frames - 1); for (k in over.start(m) until over.end(m)) c += over.commands[k] } or (a and MIRRORED)
        }
        fun still(a: Int): Int { val of = g[a]; return make(intArrayOf(300)) { _, c -> for (k in of.start(0) until of.end(0)) c += of.commands[k] } or (a and MIRRORED) }
        // on a toilet, that has no picture to cover them
        for ((pose, like) in listOf(22 to 20, 23 to 19, 25 to 18)) fill(pose) { whole(like, it) }
        fill(24) { picture(p[0], it) }; fill(32) { picture(p[4 * 2], it) }
        // on a sofa
        for (pose in listOf(46, 47, 48, 49, 50)) { fill(pose) { d -> picture(p[19 * 2], d).let { if (pose == 48 || pose == 50) still(it) else it } }; if (p[pose * 2 + 1] == 0) p[pose * 2 + 1] = p[19 * 2 + 1] }
    }
    return Graphics(sheets.toTypedArray(), sprites.toTypedArray(), animations.toTypedArray(), g.colors) to types.with(things, pictures, changes, poses)
}
