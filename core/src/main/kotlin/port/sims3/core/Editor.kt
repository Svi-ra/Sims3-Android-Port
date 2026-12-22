package port.sims3.core

/** The arrows to the previous and the next value. The screen of the name shows them as the editor left them. */
class Arrows(graphics: Graphics) {
    val left = AnimationPlayer(graphics).apply { play(674, true) }
    val right = AnimationPlayer(graphics).apply { play(676, true) }
}

/** The screen where a person is made: a column of parts at the left, the values of the chosen part at the top right. */
class Editor(private val ui: Ui, private val wardrobe: Wardrobe, private val random: Random, private val figure: Figure = Figure(ui.graphics, wardrobe), private val arrows: Arrows = Arrows(ui.graphics)) {
    /** Name of the row, part of the look, colours to choose from. A row without colours chooses by pictures. */
    private class Row(val name: Int, val part: Int = -1, val colors: Int = -1)
    private val rows = listOf(
        Row(ANYONE), Row(SEX, Look.SEX), Row(215, Look.SKIN, Wardrobe.SKIN), Row(HAIR, Look.HAIR), Row(206, Look.HAIR_COLOR, Wardrobe.HAIR),
        Row(HAIR_SHADE, Look.HAIR_SHADE, Wardrobe.HAIR_SHADE), Row(213, Look.SHIRT, Wardrobe.SHIRT), Row(SLEEVE_LENGTH), Row(SLEEVES, Look.SLEEVES, Wardrobe.SLEEVES),
        Row(210, Look.TROUSERS, Wardrobe.TROUSERS), Row(LEG_LENGTH), Row(LEGS, Look.LEGS, Wardrobe.LEGS), Row(214, Look.SHOES, Wardrobe.SHOES))
    private val g = ui.graphics
    var look = Look.first(); private set
    var row = 0; private set
    var value = 0; private set
    private var first = 0
    private var last = 0
    private var longSleeves = false
    private var longLegs = true
    /** Only some hair has a second colour. */
    private var shaded = false
    // both bands slide to their goals, 16.16
    private var rowsAt = 0; private var rowsGoal = 0
    private var valuesAt = 0; private var valuesGoal = 0
    private val up = AnimationPlayer(g).apply { play(678, true) }
    private val down = AnimationPlayer(g).apply { play(672, true) }
    private val left get() = arrows.left
    private val right get() = arrows.right

    init { figure.dress(look); show(0, 0) }

    private fun paletteOf(row: Row, index: Int) = wardrobe.palettes[wardrobe.choices[row.colors][index]]
    /** Pictures of the values: the chosen one and the others. */
    private fun picture(chosen: Boolean) = when (rows[row].name) {
        SEX -> if (chosen) 777 else 778
        HAIR -> (if (look.male) 781 else 779) + if (chosen) 0 else 1
        SLEEVE_LENGTH -> if (chosen) 787 else 788
        LEG_LENGTH -> if (chosen) 785 else 786
        else -> 359
    }

    /** direction: the way in which rows that make no sense now are passed over. */
    private fun show(index: Int, direction: Int) {
        var n = index
        if (!longSleeves && rows[n].name == SLEEVES) n += direction
        if (!longLegs && rows[n].name == LEGS) n += direction
        if (!shaded && rows[n].name == HAIR_SHADE) n += direction
        val place = 295 - (g.height(784) shl 1); val tall = g.height(775)
        val at = Fixed.clamp((place shr 1) + 2 - tall * n - (tall shr 1), place - 2 - tall * g[774].frames, 2)
        rowsGoal = at shl 16
        if (direction == 0) rowsAt = rowsGoal
        row = n
        val r = rows[n]
        if (r.name == SLEEVE_LENGTH) value = if (longSleeves) 0 else 1
        if (r.name == LEG_LENGTH) value = if (longLegs) 0 else 1
        first = if (optional(r)) 1 else 0
        last = (if (r.colors != -1) wardrobe.choices[r.colors].size else g[picture(true)].frames) - 1
        choose(if (r.part != -1) look[r.part] else value, true)
    }
    private fun optional(r: Row) = r.name == SLEEVES || r.name == LEGS

    private fun choose(to: Int, jump: Boolean) {
        value = to
        val r = rows[row]
        if (r.part != -1) look[r.part] = to
        // long sleeves and legs start with the next colour after that of the cloth
        when (r.name) {
            SLEEVE_LENGTH -> { longSleeves = to == 0; if (!longSleeves) look[Look.SLEEVES] = 0 else if (look[Look.SLEEVES] <= 0) look[Look.SLEEVES] = look[Look.SHIRT] + 1 }
            LEG_LENGTH -> { longLegs = to == 0; if (!longLegs) look[Look.LEGS] = 0 else if (look[Look.LEGS] <= 0) look[Look.LEGS] = look[Look.TROUSERS] + 1 }
            SEX, HAIR -> shaded = shaded()
        }
        val place = g.area(776, 0)[2]; val cell = g.width(770); val count = last - first + 1
        val wide = minOf(count * cell, place)
        var at = (wide shr 1) - cell * to - (cell shr 1) + (place - wide)
        if (optional(r)) at += cell
        valuesGoal = Fixed.clamp(at, wide - cell * count + (place - wide shr 1), 0) shl 16
        if (jump) valuesAt = valuesGoal
    }
    private fun shaded() = (1 shl look[Look.HAIR] shl if (look.male) 16 else 0) and 0xC000D != 0

    private fun anyone(sex: Int) {
        fun any(part: Int, colors: Int) { look[part] = random.range(0, wardrobe.choices[colors].size - 1) }
        any(Look.SLEEVES, Wardrobe.SLEEVES); any(Look.HAIR_COLOR, Wardrobe.HAIR); any(Look.HAIR_SHADE, Wardrobe.HAIR_SHADE)
        any(Look.LEGS, Wardrobe.LEGS); any(Look.TROUSERS, Wardrobe.TROUSERS); any(Look.SHIRT, Wardrobe.SHIRT)
        any(Look.SHOES, Wardrobe.SHOES); any(Look.SKIN, Wardrobe.SKIN)
        look[Look.SEX] = sex
        look[Look.HAIR] = random.range(0, g[if (look.male) 781 else 779].frames - 1)
        longSleeves = look[Look.SLEEVES] != 0; longLegs = look[Look.LEGS] != 0; shaded = shaded()
    }

    /** The screen is opened again. */
    fun resume() { up.play(678, true, true); down.play(672, true, true) }
    fun keys(keys: Keys) {
        val back = keys.pressed(Keys.LEFT); val on = keys.pressed(Keys.RIGHT)
        when {
            keys.pressed(Keys.UP) && row > 0 -> { up.play(679, false, true); show(row - 1, -1); return }
            keys.pressed(Keys.DOWN) && row < rows.size - 1 -> { down.play(673, false, true); show(row + 1, 1); return }
            rows[row].name == ANYONE -> if (back) anyone(Look.MALE) else if (on) anyone(Look.FEMALE) else return
            back && value > first -> choose(value - 1, false)
            on && value < last -> choose(value + 1, false)
            else -> return
        }
        figure.dress(look); figure.stand(look, false)
        if (back) left.play(675, false, true) else right.play(677, false, true)
    }
    fun advance(ms: Int) {
        figure.advance(ms, look, false)
        for ((arrow, calm) in listOf(up to 678, down to 672, left to 674, right to 676)) { arrow.advance(ms); if (!arrow.playing) arrow.play(calm, true, true) }
        rowsAt = slide(rowsAt, rowsGoal, ms); valuesAt = slide(valuesAt, valuesGoal, ms)
    }
    private fun slide(from: Int, to: Int, ms: Int) = Motion.approach(from, to, ms, 8).let { if (Math.abs(it - to) < 32768) to else it }

    fun draw(out: Frame) {
        val cap = g.height(784); val wide = g.width(784)
        val edge = wide + 4; val inner = wide - 4; val tall = 295 - (cap shl 1); val middle = edge + 242 shr 1
        g.draw(out, 789, 0, 240, 320)
        ui.fill(out, 31, 2, 0, 1, 295); ui.fill(out, 31, edge + 1, 0, 1, 295)
        ui.fill(out, 48, 3, 0, 1, 295); ui.fill(out, 48, edge, 0, 1, 295)
        ui.fill(out, 47, 4, cap, 2, tall); ui.fill(out, 47, edge - 2, cap, 2, tall)
        ui.bands(out, SHADE, 6, cap, inner, tall)
        g.draw(out, 784, 0, 4, 0); g.draw(out, 783, 0, 4, 295)
        val count = g[774].frames; val rowTall = g.height(775)
        if (row > 0) {
            val p = g.point(784, 0, 0); up.draw(out, 4 + p[0], p[1])
            ui.zones[UP, 2, 0, inner + 60] = cap + 60
        }
        if (row < count - 1) {
            val p = g.point(783, 0, 0); down.draw(out, 4 + p[0], 295 + p[1])
            ui.zones[DOWN, 2, cap + tall - 30, inner + 60] = 295 - (cap + tall) + 60
        }
        out.inside(6, cap, inner, tall) {
            val need = rowTall * 13 - 2
            var y = cap + (rowsAt shr 16) - if (tall > need) tall - need shr 1 else 0
            for (i in 0 until count) {
                val name = rows[i].name
                val off = if (name == SLEEVES && !longSleeves) 773 else if (name == LEGS && !longLegs) 772 else if (name == HAIR_SHADE && !shaded) 771 else -1
                if (off != -1) g.draw(out, off, 0, 6 + (inner shr 1), y) else g.draw(out, if (i == row) 775 else 774, i, 6 + (inner shr 1), y)
                y += rowTall
            }
        }
        val anyone = row == 0
        figure.draw(out, look, middle + if (look.male) g.width(794) shr 4 else g.width(791) shr 3, 256)

        val x = edge + 6; val w = 240 - edge - 10
        ui.tab(out, x, w, ui.texts[222], ui.texts[rows[row].name])
        val a = g.area(776, 0); val start = middle + a[0]; val cell = g.width(770); val r = rows[row]
        out.inside(start, 76 + a[1], a[2], a[3]) {
            val y = 76 + a[1] + (a[3] shr 1)
            var at = start + (valuesAt shr 16) + if (r.colors != -1) 0 else cell shr 1
            for (i in first..last) {
                if (r.colors != -1) swatch(out, at, y, paletteOf(r, i), i == value) else g.draw(out, picture(i == value), i, at, y)
                at += cell
            }
        }
        val aw = g.width(674); val ah = g.height(674)
        val lx = x + (middle - x - aw - (middle - start) shr 1); val y = 76 - (ah shr 1); val rx = x + w - (lx - x) - aw + 1
        val plate = g.width(790); val py = y - (plate - ah shr 1) - 1
        g.draw(out, 790, 0, lx - (plate - aw shr 1), py); g.draw(out, 790, 0, rx - (plate - aw shr 1) - 1, py)
        if (value > first || anyone) {
            left.draw(out, lx, y)
            if (anyone) g.draw(out, 778, 0, middle - (start shr 1), 76)
            ui.zones[Zones.PREVIOUS, lx - 30, y - 30, aw + 60] = ah + 60
        }
        if (value < last || anyone) {
            right.draw(out, rx + aw, y)
            if (anyone) g.draw(out, 778, 1, middle + (start shr 1) - 1, 76)
            ui.zones[Zones.NEXT, rx - 30, y - 30, aw + 60] = ah + 60
        }
    }
    /** A square of three shades. */
    private fun swatch(out: Frame, centerX: Int, centerY: Int, colors: IntArray, chosen: Boolean) {
        val a = g.area(769, 0); val x = centerX + a[0]; val y = centerY + a[1]; val size = a[2]
        if (chosen) { ui.fill(out, 47, x - 3, y - 3, size + 6, size + 6); ui.fill(out, 48, x - 2, y - 2, size + 4, size + 4) }
        val inner = size - 2
        fun square(color: Int, by: Int, w: Int, h: Int) { out.color(color); out.fillRect(x + by, y + by, w, h) }
        square(31, -1, size + 2, size + 2); square(colors[1], 0, size, size)
        square(colors[2], 1, inner, inner * 80 / 100 + size % 2)
        square(colors[3], 1, inner, maxOf(inner * 30 / 100, if (inner > 2) 1 else 0))
    }

    companion object {
        /** Touch zones of the arrows over and under the column. */
        const val UP = 3; const val DOWN = 4
        private const val HAIR_SHADE = 207; private const val HAIR = 208; private const val LEGS = 209; private const val LEG_LENGTH = 211
        private const val ANYONE = 212; private const val SEX = 205; private const val SLEEVES = 216; private const val SLEEVE_LENGTH = 217
        private val SHADE = intArrayOf(135169, 1516069, 5130572, 7170155, 8420222, 7170155, 5130572, 1516069, 135169)
    }
}
