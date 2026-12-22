package port.sims3

import android.graphics.Color
import android.graphics.Rect
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.json.JSONObject

/** Draws a phone body pixel by pixel, without smoothing. */
class PixelPainter(private val w: Int, private val h: Int) {
    val pixels = IntArray(w * h)

    private fun mix(a: Int, b: Int, t: Float): Int {
        fun c(s: Int) = ((a ushr s and 255) * (1 - t) + (b ushr s and 255) * t).roundToInt()
        return Color.rgb(c(16), c(8), c(0))
    }
    /** Cut of a rounded corner in the given row. */
    private fun inset(row: Int, height: Int, r: Int): Int {
        val d = r - 0.5f - minOf(row, height - 1 - row)
        return if (d <= 0) 0 else max(0, (r - sqrt(r * r - d * d)).roundToInt())
    }
    /** style: top and bottom colours of the gradient, optional border, light (upper edge). Pressed: gradient turned over. */
    fun box(rect: Rect, radius: Int, style: JSONObject, pressed: Boolean) {
        val r = minOf(radius, rect.width() / 2, rect.height() / 2)
        val border = style.optString("border").takeIf { it.isNotEmpty() }?.let(Color::parseColor)
        val light = style.optString("light").takeIf { it.isNotEmpty() }?.let(Color::parseColor)
        var a = Color.parseColor(style.getString("top"))
        var b = Color.parseColor(style.getString("bottom"))
        if (pressed) { val t = a; a = mix(b, Color.BLACK, 0.15f); b = t }
        val n = rect.height()
        for (j in 0 until n) {
            val y = rect.top + j
            if (y !in 0 until h) continue
            val cut = inset(j, n, r)
            val edge = if (j == 0 || j == n - 1) rect.width() else max(1, max(inset(j - 1, n, r), inset(j + 1, n, r)) - cut)
            for (x in max(0, rect.left + cut) until minOf(w, rect.right - cut)) {
                val side = minOf(x - rect.left - cut, rect.right - cut - 1 - x)
                pixels[y * w + x] = when {
                    border != null && side < edge -> border
                    light != null && !pressed && j == (if (border != null) 1 else 0) -> light
                    else -> mix(a, b, j / max(1f, n - 1f))
                }
            }
        }
    }
    fun text(s: String, x: Int, y: Int, color: Int) {
        var cx = x
        for (glyph in PixelFont.glyphs(s)) {
            glyph.forEachIndexed { j, row -> row.forEachIndexed { i, c -> if (c == '#' && cx + i in 0 until w && y + j in 0 until h) pixels[(y + j) * w + cx + i] = color } }
            cx += glyph[0].length + 1
        }
    }
}

/** Labels: 5x7 digits, 3x5 capital letters and icons written as "<name>". */
object PixelFont {
    fun width(s: String) = glyphs(s).sumOf { it[0].length + 1 }.let { if (it > 0) it - 1 else 0 }
    fun height(s: String) = glyphs(s).maxOfOrNull { it.size } ?: 0
    fun glyphs(s: String): List<List<String>> =
        if (s.startsWith("<")) listOfNotNull(all[s]) else s.mapNotNull { all[it.toString()] }

    private val all = HashMap<String, List<String>>().apply {
        fun table(names: String, rows: String) {
            val lines = rows.trimIndent().lines().map { it.split(' ') }
            names.split(' ').forEachIndexed { i, n -> put(n, lines.map { it[i] }) }
        }
        table("1 2 3 4 5 6 7 8 9 0 * #", """
            ..#.. .###. .###. ...#. ##### .###. ##### .###. .###. .###. ..... .#.#.
            .##.. #...# #...# ..##. #.... #.... ....# #...# #...# #...# #.#.# .#.#.
            ..#.. ....# ....# .#.#. ####. #.... ...#. #...# #...# #...# .###. #####
            ..#.. ..##. ..##. #..#. ....# ####. ..#.. .###. .#### #...# ##### .#.#.
            ..#.. .#... ....# ##### ....# #...# ..#.. #...# ....# #...# .###. #####
            ..#.. #.... #...# ...#. #...# #...# ..#.. #...# ....# #...# #.#.# .#.#.
            .###. ##### .###. ...#. .###. .###. ..#.. .###. .###. .###. ..... .#.#.
        """)
        table("A B C D E F G H I J K L M", """
            .#. ##. .## ##. ### ### .## #.# ### ..# #.# #.. #...#
            #.# #.# #.. #.# #.. #.. #.. #.# .#. ..# #.# #.. ##.##
            ### ##. #.. #.# ##. ##. #.# ### .#. ..# ##. #.. #.#.#
            #.# #.# #.. #.# #.. #.. #.# #.# .#. #.# #.# #.. #...#
            #.# ##. .## ##. ### #.. .## #.# ### .#. #.# ### #...#
        """)
        table("N O P Q R S T U V W X Y Z +", """
            #..# .#. ##. .#. ##. .## ### #.# #.# #...# #.# #.# ### ...
            ##.# #.# #.# #.# #.# #.. .#. #.# #.# #...# #.# #.# ..# .#.
            #.## #.# ##. #.# ##. .#. .#. #.# #.# #.#.# .#. .#. .#. ###
            #..# #.# #.. #.# #.# ..# .#. #.# #.# ##.## #.# .#. #.. .#.
            #..# .#. #.. .## #.# ##. .#. ### .#. #...# #.# .#. ### ...
        """)
        table("<up> <down>", """
            ....#.... #########
            ...###... .#######.
            ..#####.. ..#####..
            .#######. ...###...
            ######### ....#....
        """)
        table("<left> <right>", """
            ....# #....
            ...## ##...
            ..### ###..
            .#### ####.
            ##### #####
            .#### ####.
            ..### ###..
            ...## ##...
            ....# #....
        """)
        table("<soft>", """
            ############
            ############
        """)
        table("<menu>", """
            ###.#######
            ###.#######
            ...........
            ###.#######
            ###.#######
            ...........
            ###.#######
            ###.#######
        """)
        table("<star>", """
            ...#...
            ...#...
            #######
            .#####.
            ..###..
            .##.##.
            .#...#.
        """)
    }
}
