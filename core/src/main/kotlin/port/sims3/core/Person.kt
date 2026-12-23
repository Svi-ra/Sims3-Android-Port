package port.sims3.core

/** Colours of people. A palette is four shades of one colour, from dark to light; choices tell which palettes a part may have. */
class Wardrobe(val palettes: List<IntArray>, val choices: List<IntArray>) {
    /**
     * Replaces the colours in which people are painted on the sheets. As in the original, palettes are written one after another
     * into a list of 32 pairs, so a colour given earlier may be replaced again by a later pair.
     */
    fun dress(look: Look, sheet: Sheet): Sheet {
        val from = IntArray(32) { UNUSED }; val to = IntArray(32) { UNUSED }
        for ((painted, part, choice) in PARTS) {
            val at = from.indexOf(UNUSED)
            palettes[painted].copyInto(from, at); palettes[choices[choice][look[part]]].copyInto(to, at)
        }
        return sheet.recolored(from, to)
    }
    /** The small people and cars of the town, in one of four colours. */
    fun paint(color: Int, sheet: Sheet) = sheet.recolored(palettes[0], palettes[1 + color])
    companion object {
        private const val UNUSED = 0xFF00FF
        const val SKIN = 0; const val HAIR = 1; const val HAIR_SHADE = 2; const val SHIRT = 3; const val SLEEVES = 4
        const val TROUSERS = 5; const val LEGS = 6; const val SHOES = 7
        /** painted palette, part of the look, list of choices */
        private val PARTS = listOf(
            Triple(16, Look.HAIR_COLOR, HAIR), Triple(39, Look.HAIR_SHADE, HAIR_SHADE), Triple(25, Look.SHIRT, SHIRT), Triple(35, Look.SLEEVES, SLEEVES),
            Triple(36, Look.TROUSERS, TROUSERS), Triple(37, Look.LEGS, LEGS), Triple(38, Look.SHOES, SHOES), Triple(5, Look.SKIN, SKIN))
    }
}

/** What a person looks like. Values are places in the lists of [Wardrobe.choices]; SLEEVES and LEGS of 0 are short ones. */
class Look(val values: IntArray = IntArray(SIZE)) {
    operator fun get(part: Int) = values[part]
    operator fun set(part: Int, value: Int) { values[part] = value }
    fun copy() = Look(values.copyOf())
    val male get() = values[SEX] == MALE

    companion object {
        const val SIZE = 10
        const val SEX = 0; const val SKIN = 1; const val HAIR = 2; const val HAIR_COLOR = 3; const val HAIR_SHADE = 4
        const val SHIRT = 5; const val SLEEVES = 6; const val TROUSERS = 7; const val LEGS = 8; const val SHOES = 9
        const val MALE = 0; const val FEMALE = 1
        /** The person with whom the editor opens. */
        fun first() = Look().apply { this[HAIR_COLOR] = 3; this[LEGS] = 2; this[TROUSERS] = 1; this[SHIRT] = 6; this[SHOES] = 5; this[SKIN] = 2; this[HAIR] = 1 }
    }
}

/** The big person of the editor. */
class Figure(private val graphics: Graphics, private val wardrobe: Wardrobe) {
    private val player = AnimationPlayer(graphics)
    private var hair = 0
    /** The sheets with the colours of the person. */
    var sheets: Array<Sheet?> = arrayOf(*graphics.sheets); private set

    /** Takes the colours of the look. The sheet of the other sex is left out. */
    fun dress(look: Look) {
        sheets = Array(graphics.sheets.size) {
            val s = graphics.sheets[it]
            when (s.id) {
                MEN, WOMEN, MEN_FACES, WOMEN_FACES -> if ((s.id == MEN || s.id == MEN_FACES) == look.male) wardrobe.dress(look, s) else null
                else -> s
            }
        }
    }
    fun stand(look: Look, front: Boolean) {
        val m = Animation.MIRRORED
        val body = if (!look.male) 791 else if (front) 794 else 794 or m
        hair = if (!look.male) 793 else if (front) 796 else 796 or m
        player.play(body, true)
    }
    fun advance(ms: Int, look: Look, front: Boolean) { if (!player.playing) stand(look, front); player.advance(ms) }
    /** Puts the middle of the person, not the feet, to the point. */
    fun drawCentered(out: Frame, look: Look, x: Int, y: Int) { val p = graphics.point(player.animation, 0, 1); draw(out, look, x - p[0], y - p[1]) }
    /** [big] is for windows, the other one for the panel. */
    fun drawFace(out: Frame, look: Look, x: Int, y: Int, big: Boolean = false) = graphics.draw(out, (if (look.male) 714 else 712) + if (big) 1 else 0, look[Look.HAIR], x, y, use = sheets)
    fun draw(out: Frame, look: Look, x: Int, y: Int) {
        player.draw(out, x, y, sheets)
        val head = graphics.point(player.animation, player.frame, 0)
        graphics.draw(out, hair, look[Look.HAIR], x + head[0], y + head[1], use = sheets)
        // long legs are a picture over the body
        if (look[Look.LEGS] != 0) {
            val over = when (player.animation) { 791 -> 792; 794 -> 795; else -> 795 or Animation.MIRRORED }
            graphics.draw(out, over, 0, x, y, use = sheets)
        }
    }
    private companion object { const val MEN = "sims_m_1_1_cas"; const val WOMEN = "sims_f_1_1_cas"; const val MEN_FACES = "sims_m_1_1_portrait"; const val WOMEN_FACES = "sims_f_1_1_portrait" }
}
