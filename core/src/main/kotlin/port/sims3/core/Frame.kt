package port.sims3.core

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Picture memory, 0xAARRGGBB. The game draws into one of 240x320; the platform shows it. Drawing allocates nothing. */
class Frame(val width: Int, val height: Int) {
    val pixels = IntArray(width * height)
    /** Has points that one sees through; for other pictures only 0 is empty. */
    internal var clear = false
    /** Painted shadows are drawn as soft ones, see [Shade]. */
    var soft = false
    /** For the light, see [Light]: absent when nobody asks for it. */
    var planes: Planes? = null
    /** What is drawn from now on touches the ground at this row; is ground itself; is lit by the sky only; or always stays as it is painted. */
    fun standsAt(row: Int) { planes?.row = row }
    fun isGround() { planes?.row = Planes.FLAT_ROW }
    fun isOpen() { planes?.row = Planes.OPEN_ROW }
    fun isPlain() { planes?.row = Planes.PLAIN_ROW }
    var color = 0xFF000000.toInt(); private set
    private var x0 = 0; private var y0 = 0
    private var x1 = width; private var y1 = height

    fun color(rgb: Int) { color = 0xFF000000.toInt() or rgb }
    fun clip(x: Int, y: Int, w: Int, h: Int) {
        x0 = maxOf(0, x); y0 = maxOf(0, y)
        x1 = minOf(width, x + maxOf(0, w)); y1 = minOf(height, y + maxOf(0, h))
    }
    fun noClip() = clip(0, 0, width, height)
    /** Draws inside the given columns only; the rows of the clip stay. */
    inline fun columns(x: Int, w: Int, body: () -> Unit) { val c = intArrayOf(clipX, clipY, clipWidth, clipHeight); clip(x, c[1], w, c[3]); body(); clip(c[0], c[1], c[2], c[3]) }
    /** Draws inside the given rows only; the columns of the clip stay. */
    inline fun rows(y: Int, h: Int, body: () -> Unit) { val c = intArrayOf(clipX, clipY, clipWidth, clipHeight); clip(c[0], y, c[2], h); body(); clip(c[0], c[1], c[2], c[3]) }
    inline fun inside(x: Int, y: Int, w: Int, h: Int, body: () -> Unit) { val c = intArrayOf(clipX, clipY, clipWidth, clipHeight); clip(x, y, w, h); body(); clip(c[0], c[1], c[2], c[3]) }
    val clipX get() = x0
    val clipY get() = y0
    val clipWidth get() = x1 - x0
    val clipHeight get() = y1 - y0

    private fun dot(x: Int, y: Int) = plot(x, y, color)
    /** One point, 0xAARRGGBB. */
    fun plot(x: Int, y: Int, color: Int) { if (x in x0 until x1 && y in y0 until y1) { pixels[y * width + x] = color; planes?.set(y * width + x, y) } }
    /** The rows of what was copied there, [from] until [to]. */
    private fun cover(from: Int, to: Int, y: Int) { val p = planes ?: return; if (from < to) { p.foot.fill(p.value(y), y * width + from, y * width + to); p.glass.fill(0, y * width + from, y * width + to) } }
    /** Both ends included. */
    private fun span(from: Int, to: Int, y: Int) {
        if (y < y0 || y >= y1) return
        val a = maxOf(from, x0); val b = minOf(to, x1 - 1)
        if (a <= b) { pixels.fill(color, y * width + a, y * width + b + 1); cover(a, b + 1, y) }
    }

    fun fillRect(x: Int, y: Int, w: Int, h: Int) {
        if (w > 0) for (j in maxOf(y, y0) until minOf(y1, y + h)) span(x, x + w - 1, j)
    }
    /** Covers w + 1 by h + 1 pixels, as in Java ME. */
    fun drawRect(x: Int, y: Int, w: Int, h: Int) {
        if (w < 0 || h < 0) return
        span(x, x + w, y); span(x, x + w, y + h)
        for (j in y + 1 until y + h) { dot(x, j); dot(x + w, j) }
    }
    fun line(fromX: Int, fromY: Int, toX: Int, toY: Int) {
        if (fromY == toY) { span(minOf(fromX, toX), maxOf(fromX, toX), fromY); return }
        val dx = abs(toX - fromX); val dy = -abs(toY - fromY)
        val sx = if (fromX < toX) 1 else -1; val sy = if (fromY < toY) 1 else -1
        var x = fromX; var y = fromY; var error = dx + dy
        while (true) {
            dot(x, y)
            if (x == toX && y == toY) return
            val twice = 2 * error
            if (twice >= dy) { error += dy; x += sx }
            if (twice <= dx) { error += dx; y += sy }
        }
    }

    fun fillTriangle(ax: Int, ay: Int, bx: Int, by: Int, cx: Int, cy: Int) {
        for (y in maxOf(y0, minOf(ay, by, cy))..minOf(y1 - 1, maxOf(ay, by, cy))) {
            low = Int.MAX_VALUE; high = Int.MIN_VALUE
            edge(ax, ay, bx, by, y); edge(bx, by, cx, cy, y); edge(cx, cy, ax, ay, y)
            span(low, high, y)
        }
    }
    private var low = 0; private var high = 0
    private fun edge(ax: Int, ay: Int, bx: Int, by: Int, y: Int) {
        if (y < minOf(ay, by) || y > maxOf(ay, by)) return
        if (ay == by) { low = minOf(low, ax, bx); high = maxOf(high, ax, bx); return }
        val x = ax + ((bx - ax) * (y - ay) / (by - ay).toFloat()).roundToInt()
        low = minOf(low, x); high = maxOf(high, x)
    }

    fun fillEllipse(x: Int, y: Int, w: Int, h: Int) {
        if (w > 0 && h > 0) for (j in 0 until h) { val i = inset(j, w, h); span(x + i, x + w - 1 - i, y + j) }
    }
    /** Covers w + 1 by h + 1 pixels, as in Java ME. */
    fun drawEllipse(x: Int, y: Int, width: Int, height: Int) {
        val w = width + 1; val h = height + 1
        if (w <= 0 || h <= 0) return
        val middle = (w - 1) / 2
        for (j in 0 until h) {
            val i = inset(j, w, h)
            // reach the narrower neighbouring row, otherwise the outline has gaps
            val narrow = maxOf(if (j > 0) inset(j - 1, w, h) else middle, if (j + 1 < h) inset(j + 1, w, h) else middle)
            val to = if (j == 0 || j == h - 1) middle else maxOf(i, minOf(narrow - 1, middle))
            span(x + i, x + to, y + j); span(x + w - 1 - to, x + w - 1 - i, y + j)
        }
    }
    private fun inset(j: Int, w: Int, h: Int): Int {
        val t = (2.0 * j + 1 - h) / h
        return (w / 2.0 * (1 - sqrt(1 - t * t))).roundToInt().coerceIn(0, (w - 1) / 2)
    }

    fun draw(sheet: Sheet, sx: Int, sy: Int, w: Int, h: Int, x: Int, y: Int, mirrored: Boolean = false, without: BooleanArray? = null) {
        require(sx >= 0 && sy >= 0 && sx + w <= sheet.width && sy + h <= sheet.height) { "outside of ${sheet.id}: $sx,$sy ${w}x$h" }
        val left = maxOf(x, x0); val right = minOf(x + w, x1)
        val step = if (mirrored) -1 else 1
        val first = if (mirrored) sx + w - 1 - (left - x) else sx + left - x
        val source = sheet.pixels; val palette = sheet.palette; val out = pixels; val p = planes; val glass = if (p == null || !p.building) null else sheet.glass
        for (j in maxOf(y, y0) until minOf(y + h, y1)) {
            var s = (sy + j - y) * sheet.width + first; val foot = p?.value(j) ?: 0
            for (o in j * width + left until j * width + right) {
                if (without != null && without[s % sheet.width - sx + (s / sheet.width - sy) * w]) { s += step; continue }
                val n = source[s].toInt() and 255; val c = palette[n]
                val alpha = c ushr 24
                if (alpha == 255) out[o] = c else if (alpha != 0) out[o] = blend(c, out[o], alpha)
                // what is seen through keeps its light
                if (p != null && alpha > 127) { p.foot[o] = foot; p.glass[o] = if (glass != null && glass[n] && sheet.windows[s] != 0) Planes.window((sheet.windows[s] * 31 + x + p.left) * 1009 + y + p.top) else 0 }
                s += step
            }
        }
    }
    /** Makes what is there darker, by 0..255 for every point. */
    internal fun darken(dark: ByteArray, w: Int, h: Int, x: Int, y: Int, mirrored: Boolean) {
        for (j in maxOf(y, y0) until minOf(y + h, y1)) for (i in maxOf(x, x0) until minOf(x + w, x1)) {
            val alpha = dark[(if (mirrored) w - 1 - (i - x) else i - x) + (j - y) * w].toInt() and 255
            if (alpha != 0) pixels[i + j * width] = blend(0xFF000000.toInt(), pixels[i + j * width], alpha)
        }
    }
    /** Another picture with its corner at the point; its pixels that nobody has painted are not drawn. */
    fun draw(picture: Frame, x: Int, y: Int) {
        val clear = picture.clear
        val left = maxOf(x, x0); val right = minOf(x + picture.width, x1); val source = picture.pixels
        for (j in maxOf(y, y0) until minOf(y + picture.height, y1)) {
            var s = (j - y) * picture.width + left - x
            for (o in j * width + left until j * width + right) {
                val c = source[s]
                // what is behind glass keeps the light that it has there
                if (clear && c ushr 24 != 255) { if (c != 0) pixels[o] = blend(c, pixels[o], c ushr 24) }
                else if (c != 0) { pixels[o] = c; val p = planes; if (p != null) { val own = picture.planes; if (own != null) { p.foot[o] = own.foot[s]; p.glass[o] = own.glass[s] } else p.set(o, j) } }
                s++
            }
        }
    }
    /** The same for a picture without holes. */
    fun lay(picture: Frame, x: Int, y: Int) {
        val left = maxOf(x, x0); val right = minOf(x + picture.width, x1)
        if (left < right) for (j in maxOf(y, y0) until minOf(y + picture.height, y1)) ((j - y) * picture.width + left - x).let { picture.pixels.copyInto(pixels, j * width + left, it, it + right - left); cover(left, right, j) }
    }
    /** A part of a picture without holes. */
    fun lay(from: IntArray, across: Int, sx: Int, sy: Int, w: Int, h: Int, x: Int, y: Int) {
        val left = maxOf(x, x0); val right = minOf(x + w, x1)
        if (left < right) for (j in maxOf(y, y0) until minOf(y + h, y1)) { val s = (sy + j - y) * across + sx + left - x; from.copyInto(pixels, j * width + left, s, s + right - left); cover(left, right, j) }
    }
    private fun blend(c: Int, d: Int, alpha: Int): Int {
        val rest = 255 - alpha
        return 0xFF000000.toInt() or
            (part((c shr 16 and 255) * alpha + (d shr 16 and 255) * rest) shl 16) or
            (part((c shr 8 and 255) * alpha + (d shr 8 and 255) * rest) shl 8) or
            part((c and 255) * alpha + (d and 255) * rest)
    }
    private fun part(v: Int) = (v + 127) / 255
}
