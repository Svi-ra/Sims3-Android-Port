package port.sims3.core

/** A letter drawn by pieces of the font sheet. parts: sheet x, sheet y, offset x, height of the lower edge over the bottom, width, height. */
class Glyph(val width: Int, val parts: IntArray) {
    companion object { const val STRIDE = 6 }
}

/** Where the point given to [Font.draw] lies. */
object Align { const val CENTER = 1; const val MIDDLE = 2; const val RIGHT = 8; const val BOTTOM = 32; const val BASELINE = 64 }

/** A font of pictures: letters have their own colours, the drawing colour does not matter. */
class Font(
    val sheet: Sheet, val ascent: Int, val descent: Int, val leading: Int, val blankWidth: Int, private val spacing: Int,
    /** Sorted codes of the letters. */
    private val codes: CharArray, private val glyphs: Array<Glyph>,
) {
    val lineHeight get() = ascent + descent + leading

    private fun glyph(c: Char): Glyph? { val i = codes.binarySearch(c); return if (i < 0) null else glyphs[i] }
    fun has(c: Char) = glyph(c) != null
    private fun width(c: Char) = (glyph(c)?.width ?: blankWidth) + spacing
    fun width(text: CharSequence, from: Int = 0, to: Int = text.length): Int {
        var w = 0
        for (i in from until to) w += width(text[i])
        return w
    }

    fun draw(out: Frame, text: CharSequence, x: Int, y: Int, align: Int = 0, from: Int = 0, to: Int = text.length) {
        var left = x - if (align and Align.RIGHT != 0) width(text, from, to) else if (align and Align.CENTER != 0) width(text, from, to) shr 1 else 0
        val top = y - if (align and Align.BASELINE != 0) ascent else if (align and Align.BOTTOM != 0) lineHeight else 0
        for (i in from until to) {
            val c = text[i]
            if (c == SOFT_HYPHEN && i != to - 1) continue
            val g = glyph(c)
            if (g != null) {
                val p = g.parts
                for (k in p.indices step Glyph.STRIDE) out.draw(sheet, p[k], p[k + 1], p[k + 4], p[k + 5], left + p[k + 2], top + ascent - p[k + 3] - p[k + 5])
            } else if (c != ' ') missing(out, left, top, width(c))
            left += width(c)
        }
    }
    /** A crossed box instead of a letter that the font does not have. */
    private fun missing(out: Frame, x: Int, y: Int, w: Int) {
        val color = out.color
        out.color(0x00FF00); out.fillRect(x, y, w, lineHeight)
        out.color(0xFF0000); out.line(x, y, x + w, y + lineHeight); out.line(x, y + lineHeight, x + w, y)
        out.color(color)
    }

    /**
     * Splits the text into lines not wider than [width]: at spaces, soft hyphens and [NEW_LINE], and inside a word only when
     * it does not fit alone. Returns where every line starts and then the length of the text.
     */
    fun wrap(text: CharSequence, width: Int): IntArray {
        val starts = ArrayList<Int>()
        starts += 0
        var line = 0        // width of the line
        var word = 0        // width after the last place for a break
        var gap = -1        // the last place for a break
        for (i in text.indices) {
            val c = text[i]
            if (c == NEW_LINE) { starts += i + 1; line = 0; word = 0; gap = -1; continue }
            val w = width(c)
            line += w; word += w
            val breakable = c == ' ' || c == SOFT_HYPHEN
            if (line > width) {
                if (gap == -1) { starts += i; line = w }
                else { starts += gap + 1; gap = if (breakable) i else -1; line = word }
                word = 0
            } else if (breakable) { gap = i; word = 0 }
        }
        starts += text.length
        return starts.toIntArray()
    }
    /** Draws all lines made by [wrap]; MIDDLE and BOTTOM place the paragraph as a whole. */
    fun drawBlock(out: Frame, text: CharSequence, lines: IntArray, x: Int, y: Int, align: Int = 0) {
        val height = (lines.size - 1) * lineHeight - leading
        val up = if (align and Align.MIDDLE != 0) height shr 1 else if (align and Align.BOTTOM != 0) height else 0
        drawLines(out, text, lines, x, y - up, align and (Align.MIDDLE or Align.BOTTOM).inv())
    }
    /** Draws [count] lines made by [wrap]. The align is applied to every line; [gap] is added between lines. */
    fun drawLines(out: Frame, text: CharSequence, lines: IntArray, x: Int, y: Int, align: Int = 0, first: Int = 0, count: Int = lines.size - 1 - first, gap: Int = 0) {
        for (k in 0 until count) {
            val from = lines[first + k]; var to = lines[first + k + 1]
            // the space or the line end at which the line was broken is not a part of it
            if (to > from && (text[to - 1] == NEW_LINE || text[to - 1] == ' ')) to--
            draw(out, text, x, y + k * (lineHeight + gap), align, from, to)
        }
    }

    companion object {
        const val NEW_LINE = '|'
        const val SOFT_HYPHEN = '\u00AD'
    }
}

/** All phrases of the game: [strings] by language and number. */
class Texts(val languages: List<String>, private val strings: List<Array<String>>) {
    var language = 0
    val size get() = strings[0].size
    operator fun get(id: Int): String = strings[language][id]
    /** With more phrases at the end, by languages. */
    fun with(more: List<List<String>>) = Texts(languages, strings.mapIndexed { i, s -> s + more[i] }).also { it.language = language }
    /** The name of a language in that language. */
    fun languageName(index: Int): String = strings[index][0]
    fun money(amount: Int): String {
        val s = Math.abs(amount).toString(); val out = StringBuilder()
        for ((i, c) in s.withIndex()) { out.append(c); if (i < s.length - 1 && (s.length - 1 - i) % 3 == 0) out.append(this[854]) }
        return (if (amount < 0) "-" else "") + fill(this[475], out)
    }

    companion object {
        /** Puts values in place of \0, \1 ...; \\ is a backslash. */
        fun clock(minute: Int) = "${minute / 600}${minute / 60 % 10}:${minute % 60 / 10}${minute % 60 % 10}"
        fun fill(template: String, vararg values: CharSequence): String {
            val out = StringBuilder(template.length)
            var i = 0
            while (i < template.length) {
                val c = template[i++]
                val next = template.getOrNull(i)
                if (c != '\\' || next == null) out.append(c)
                else if (next == '\\') { out.append(c); i++ }
                else if (next in '0'..'Z') { out.append(values[next - '0']); i++ }
                else { out.append(c).append(next); i++ }
            }
            return out.toString()
        }
    }
}
