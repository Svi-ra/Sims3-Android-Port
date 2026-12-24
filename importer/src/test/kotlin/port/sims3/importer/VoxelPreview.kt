package port.sims3.importer

import java.awt.image.BufferedImage
import java.io.File
import java.util.stream.IntStream
import javax.imageio.ImageIO
import kotlin.math.*
import port.sims3.core.*

/**
 * A DRAFT for docs/LIGHTING.md, not a part of the game: the first house by voxels, with the sun, shadows, a lamp and light that bounces three times.
 * args: work/oracle/res, directory for vox_<hour>.png, vox_l_<hour>.png (only the light) and vox_g.png (depth and normals), hours.
 *
 * Voxels: 8 to a cell across, the same real size upwards, which is UP pixels of the screen. A hull of each thing is cut out of its footprint by its pictures.
 */
const val UP = 2.4495f
class Hull(val nx: Int, val ny: Int, val nz: Int, val cells: BooleanArray, val fit: Float)
fun opaque(g: Graphics, animation: Int, w: Int, h: Int, ox: Int, oy: Int): BooleanArray {
    val black = Frame(w, h); black.pixels.fill(0xFF000000.toInt()); val white = Frame(w, h); white.pixels.fill(-1)
    g.draw(black, animation, 0, ox, oy); g.draw(white, animation, 0, ox, oy); return BooleanArray(w * h) { black.pixels[it] == white.pixels[it] }
}
fun hull(g: Graphics, types: ObjectTypes, o: SceneObject): Hull? {
    val w = 220; val h = 220; val ox = 110; val oy = 150; val of = o.of; val turned = o.direction and 1 == 1
    val cw = max(if (turned) of.depth else of.width, 1); val cd = max(if (turned) of.width else of.depth, 1); val state = of.states.firstOrNull() ?: 0
    val views = (0..3).map { d -> val a = if (state != 0) types.picture(state, d) else of.animation; if (a == ObjectType.NO_ANIMATION || state == 0 && d != 0) null else opaque(g, a, w, h, ox, oy) }
    val here = if (state == 0) 0 else o.direction; val own = views[here] ?: return null; val nx = cw * 8; val ny = cd * 8
    var top = 0; for (y in 0 until h) if ((0 until w).any { own[it + y * w] }) { top = y; break }
    val nz = min(40, ((oy + 8 - top) / UP).toInt() + 2)
    fun seen(v: BooleanArray, x: Float, y: Float, z: Float, cw: Int, cd: Int): Boolean {
        // the footprint goes from the cell of the object to smaller x and y; the point of the object is the middle of its cell
        val u = x / 8 - (cw - 1) - .5f; val t = y / 8 - (cd - 1) - .5f; val sx = ((u - t) * 16 + ox).roundToInt(); val sy = ((u + t) * 8 + oy - z * UP).roundToInt()
        for (j in -1..1) for (i in -1..1) if (sx + i in 0 until w && sy + j in 0 until h && v[sx + i + (sy + j) * w]) return true
        return false
    }
    var best: Hull? = null
    for (sense in intArrayOf(1, -1, 0)) {
        val cells = BooleanArray(nx * ny * nz)
        for (z in 0 until nz) for (y in 0 until ny) for (x in 0 until nx) {
            val cx = x + .5f; val cy = y + .5f; val cz = z + .5f
            var ok = seen(own, cx, cy, cz, cw, cd)
            if (sense != 0) for (k in 1..3) { if (!ok) break; val v = views[(here + k) % 4] ?: continue
                val r = if (sense == 1) k else 4 - k
                val (px, py) = when (r) { 1 -> (ny - cy) to cx; 2 -> (nx - cx) to (ny - cy); else -> cy to (nx - cx) }
                ok = if (r % 2 == 1) seen(v, px, py, cz, cd, cw) else seen(v, px, py, cz, cw, cd) }
            cells[x + (y + z * ny) * nx] = ok
        }
        // how much of its own picture is still covered
        val covered = BooleanArray(w * h)
        for (z in 0 until nz) for (y in 0 until ny) for (x in 0 until nx) if (cells[x + (y + z * ny) * nx]) { val u = (x + .5f) / 8 - cw + .5f; val t = (y + .5f) / 8 - cd + .5f; val sx = ((u - t) * 16 + ox).roundToInt(); val sy = ((u + t) * 8 + oy - (z + .5f) * UP).roundToInt()
            for (j in -2..2) for (i in -2..2) if (sx + i in 0 until w && sy + j in 0 until h) covered[sx + i + (sy + j) * w] = true }
        val all = own.count { it }; val part = own.indices.count { own[it] && covered[it] } / max(all, 1).toFloat()
        if (best == null || part > best.fit + .02f) best = Hull(nx, ny, nz, cells, part)
        if (best.fit > .93f) break
    }
    return best
}
fun main(args: Array<String>) {
    val c = readContent(::finishFile) { File(args[0], it).readBytes() }; val g = c.ui.graphics; val out = args[1]
    val s = SceneBuilder(g, c.types, c.styles, Random(1), c.surfaces).house(SmallHouse.of(c.houses[0]), c.streetTiles, c.wallTiles, home = true) { if (it in setOf(17, 21, 25, 29)) -1 else it }
    val v = s.view!!; val shape = v.shape; v.mode = HouseView.WALLS; v.look(8, 6); s.light = Light(s)
    val x0 = -3; val y0 = -2; val CX = 18; val CY = 16; val nx = CX * 8; val ny = CY * 8; val nz = 40; val N = nx * ny
    val lit = ByteArray(N * nz); val view = ByteArray(N * nz); val albedo = IntArray(N * nz) { 0x808080 }
    fun stands(x: Int, y: Int) = shape[x, y] == HouseShape.WALL || shape[x, y] == HouseShape.OPENING && (shape.fit[HouseShape.at(x, y)] != 0 && !v.isOpen(HouseShape.at(x, y)) || HouseShape.at(x, y) == shape.front)
    val wallTop = 31
    for (cy in 0 until CY) for (cx in 0 until CX) { val x = cx + x0; val y = cy + y0; val i = HouseShape.at(x, y)
        val kind = shape[x, y]; val door = kind == HouseShape.OPENING
        for (b in 0..7) for (a in 0..7) {
            val at = cx * 8 + a + (cy * 8 + b) * nx; val ma = a in 2..5; val mb = b in 2..5
            fun st(x: Int, y: Int) = shape[x, y] == HouseShape.WALL || shape[x, y] == HouseShape.OPENING
            val solid = kind != HouseShape.OUTSIDE && kind != HouseShape.ROOM && (ma && mb || mb && st(x + if (a < 4) -1 else 1, y) || ma && st(x, y + if (b < 4) -1 else 1))
            if (solid) for (z in 0 until wallTop) {
                val up = ((z + .5f) * UP).toInt(); var hole = door && !stands(x, y) && up < 60
                // the glass of windows, that hang over into the cells beside theirs
                for ((dx, dy) in listOf(0 to 0, 1 to 0, -1 to 0, 0 to 1, 0 to -1)) { val k = HouseShape.at(x + dx, y + dy); if (shape.kind[k] != HouseShape.WALL || shape.fit[k] == 0) continue
                    val by = shape.across(shape.kind, k); val t = if (by == 1) (b - dy * 8 + .5f) * 2 else (a - dx * 8 + .5f) * 2; if (by == 1 && dx != 0 || by != 1 && dy != 0) continue
                    val u = (t + 6).toInt(); if (u !in 0 until Surfaces.FIT_WIDTH) continue
                    val q = v.fitColor(shape.fit[k], false, 0, u, up); if (q != Surfaces.IS_WALL && (q == Surfaces.IS_HOLE || Planes.isGlass(q or (255 shl 24)))) hole = true }
                if (!hole) lit[at + z * N] = 1
                if (z * UP < (if (v.isLow(x, y)) 6 else 76)) view[at + z * N] = 1
                val inner = listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1).firstOrNull { shape[it.first, it.second] == HouseShape.ROOM }?.let { shape.finish[0][HouseShape.at(it.first, it.second)] } ?: HouseShape.OUTER
                albedo[at + z * N] = v.wallColor(inner, true, a, 30 + z % 8, 76)
            }
            if (kind != HouseShape.OUTSIDE) for (z in wallTop..wallTop + 1) { lit[at + z * N] = 1; albedo[at + z * N] = 0xD8D4CC } // the ceiling
        } }
    // the floor of the world, below z = 0
    val floor = IntArray(N) { k -> val x = Math.floorDiv(k % nx, 8) + x0; val y = Math.floorDiv(k / nx, 8) + y0; val i = HouseShape.at(x, y); if (shape.floor[i] >= 0 && shape.kind[i] != HouseShape.OUTSIDE) { var r = 0; var gr = 0; var b = 0; for (q in 0..7) { val p = v.floorColor(shape.floor[i], 12 + q, 4 + q); r += p shr 16 and 255; gr += p shr 8 and 255; b += p and 255 }; (r / 8 shl 16) or (gr / 8 shl 8) or b / 8 } else 0x7A9A48 }
    var t0 = System.nanoTime(); val lamps = ArrayList<FloatArray>(); var hulls = 0
    for (o in s.objects) { if (o.gone || o.type < 18 && o.type != 7 || o is Walker || o.of.kind == 9 || o.of.kind == 10) continue; val h = hull(g, c.types, o) ?: continue; hulls++
        println("%3d dir %d cells %dx%d high %d covers %.2f".format(o.type, o.direction, h.nx / 8, h.ny / 8, h.nz, h.fit))
        val bx = (Grid.cell(o.x) - x0 + 1) * 8 - h.nx; val by = (Grid.cell(o.y) - y0 + 1) * 8 - h.ny; val shot = Frame(220, 220); g.draw(shot, o.player.animation, 0, 110, 150)
        val used = shot.pixels.filter { it != 0 }; val mean = if (used.isEmpty()) 0x808080 else (used.sumOf { it shr 16 and 255 } / used.size shl 16) or (used.sumOf { it shr 8 and 255 } / used.size shl 8) or used.sumOf { it and 255 } / used.size
        for (z in 0 until min(h.nz, nz)) for (y in 0 until h.ny) for (x in 0 until h.nx) if (h.cells[x + (y + z * h.ny) * h.nx] && bx + x in 0 until nx && by + y in 0 until ny) { val at = bx + x + (by + y) * nx + z * N; if (view[at] == 0.toByte()) { view[at] = 2; if (o.of.kind != 14) lit[at] = 2; albedo[at] = mean } }
        if (o.of.kind == 14) lamps += floatArrayOf(bx + h.nx / 2f, by + h.ny / 2f, min(h.nz - 5f, 24f))
    }
    println("$hulls hulls in ${(System.nanoTime() - t0) / 1000000} ms; world ${nx}x${ny}x$nz = ${N * nz / 1024} KB")
    // the distance to go through empty space without looking: Chebyshev distance to matter, up to 15
    t0 = System.nanoTime(); val skip = ByteArray(N * nz)
    run { val d = IntArray(N * nz) { if (lit[it] != 0.toByte()) 0 else 15 }
        for (pass in 0..1) { val r = if (pass == 0) 0 until N * nz else N * nz - 1 downTo 0; val sg = if (pass == 0) -1 else 1
            for (k in r) { if (d[k] == 0) continue; val x = k % nx; val y = k / nx % ny; val z = k / N; var m = d[k]
                for (dz in 0..1) for (dy in -1..1) for (dx in -1..1) { if (dz == 0 && (dy > 0 || dy == 0 && dx >= 0)) continue; val X = x - dx * sg * -1; val Y = y - dy * sg * -1; val Z = z + dz * sg; if (X in 0 until nx && Y in 0 until ny && Z in 0 until nz) m = min(m, d[X + (Y + Z * ny) * nx] + 1) }; d[k] = m } }
        for (k in d.indices) skip[k] = d[k].toByte() }
    println("distances ${(System.nanoTime() - t0) / 1000000} ms")
    /** Index of the matter that a ray meets, -1 the sky, -2 - k the floor at k; -9e6 when farther than [far]. */
    fun trace(ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float, far: Float): Int {
        var t = 0f; val big = max(abs(dx), max(abs(dy), abs(dz)))
        while (t < far) { val x = ox + dx * t; val y = oy + dy * t; val z = oz + dz * t
            if (z < 0) { val q = -oz / dz; val fx = (ox + dx * q).toInt(); val fy = (oy + dy * q).toInt(); return if (fx in 0 until nx && fy in 0 until ny) -2 - (fx + fy * nx) else -1 }
            if (z >= nz || x < 0 || y < 0 || x >= nx || y >= ny) { if (dz >= 0 || z < nz && (x < -40 || y < -40 || x > nx + 40 || y > ny + 40)) return -1; t += 1f; continue }
            val k = x.toInt() + (y.toInt() + z.toInt() * ny) * nx; val e = skip[k].toInt(); if (e == 0) return k; t += if (e <= 1) .5f else (e - 1) / big }
        return -9000000
    }
    val G = 4; val px = nx / G + 1; val py = ny / G + 1; val pz = wallTop / G + 2; val P = px * py * pz
    val rays = 96; val dirs = Array(rays) { i -> val z = 1 - (2 * i + 1f) / rays; val r = sqrt(1 - z * z); val a = i * 2.399963f; floatArrayOf(r * cos(a), r * sin(a), z) }
    val W = 460; val H = 330; val camX = 60; val camY = 110 // the corner of the picture relative to the zero cell
    val frame = Frame(W, H); val mx0 = 512 - 230 + 0; val my0 = 264 - camY
    frame.planes = Planes(W * H); s.draw(frame, mx0 + W / 2 shl 16, my0 + H / 2 shl 16, 0, 0, W, H)
    // where every pixel is, along the view: towards the eye x + 1, y + 1, z + .8165 a step
    val pos = FloatArray(W * H * 3); val nor = FloatArray(W * H * 3); val hit = IntArray(W * H)
    for (y in 0 until H) for (x in 0 until W) { val i = x + y * W
        val a = (x + mx0 + .5f - 512) / 16; val b = (y + my0 + .5f - 264) / 8; val wx = ((a + b) / 2 - x0) * 8; val wy = ((b - a) / 2 - y0) * 8 // on the ground
        var t = nz / .8165f; var last = -1; var k = -1
        while (t > 0) { val X = floor(wx + t).toInt(); val Y = floor(wy + t).toInt(); val Z = (t * .8165f).toInt(); if (X in 0 until nx && Y in 0 until ny && Z in 0 until nz) { val q = X + (Y + Z * ny) * nx; if (view[q] != 0.toByte()) { k = q; break } }; t -= .05f }
        if (k < 0) { t = 0f; nor[i * 3 + 2] = 1f; hit[i] = 0 } else { hit[i] = view[k].toInt()
            val X = k % nx; val Y = k / nx % ny; val Z = k / N
            fun has(x: Int, y: Int, z: Int) = x in 0 until nx && y in 0 until ny && z in 0 until nz && view[x + (y + z * ny) * nx] != 0.toByte()
            if (view[k] == 1.toByte()) { val fx = X + 1 - (wx + t); val fy = Y + 1 - (wy + t); val fz = (Z + 1 - t * .8165f) / .8165f; val ex = has(X + 1, Y, Z); val ey = has(X, Y + 1, Z); val ez = has(X, Y, Z + 1)
                val m = listOf(if (ex) 9f else fx, if (ey) 9f else fy, if (ez) 9f else fz); val j = m.indexOf(m.min()); nor[i * 3 + j] = 1f }
            else { var gx = 0f; var gy = 0f; var gz = 0f; for (dz in -2..2) for (dy in -2..2) for (dx in -2..2) if (has(X + dx, Y + dy, Z + dz)) { gx -= dx; gy -= dy; gz -= dz }
                // flat sides of furniture stay flat
                val l = sqrt(gx * gx + gy * gy + gz * gz) + 1e-4f; gx /= l; gy /= l; gz /= l; 
fun f(q: Float) = sign(q) * abs(q).pow(2.2f)
 gx = f(gx); gy = f(gy); gz = f(gz); val n = sqrt(gx * gx + gy * gy + gz * gz) + 1e-4f; nor[i * 3] = gx / n; nor[i * 3 + 1] = gy / n; nor[i * 3 + 2] = gz / n } }
        pos[i * 3] = wx + t; pos[i * 3 + 1] = wy + t; pos[i * 3 + 2] = t * .8165f }
    run { val im = BufferedImage(W * 2, H, 1); for (y in 0 until H) for (x in 0 until W) { val i = x + y * W; val e = ((pos[i * 3] + pos[i * 3 + 1]) * .9f).toInt().coerceIn(0, 255); im.setRGB(x, y, e * 0x10101); 
fun q(f: Float) = (f * 127 + 128).toInt().coerceIn(0, 255)
 im.setRGB(x + W, y, (q(nor[i * 3]) shl 16) or (q(nor[i * 3 + 1]) shl 8) or q(nor[i * 3 + 2])) }; ImageIO.write(im, "png", File(out, "vox_g.png")) }
    for (hour in args[2].split(',').map { it.toFloat() }) {
        val day = ((hour - 5.5f) / 15f); val up = sin(PI.toFloat() * day.coerceIn(0f, 1f)); val el = up * 40 * PI.toFloat() / 180
        // from the left edge of the screen by way of the eye to the right one
        val az = (135 - 180 * day) * PI.toFloat() / 180; val sx = cos(el) * cos(az); val sy = cos(el) * sin(az); val sz = sin(el)
        val low = (1 - up).pow(2); val sunny = if (day in 0f..1f) min(1f, up * 4) else 0f; val sun = floatArrayOf(2.6f * sunny, (2.45f - 1.15f * low) * sunny, (2.2f - 1.75f * low) * sunny)
        val sky = if (sunny > 0) floatArrayOf(.50f * sunny + .05f, .62f * sunny + .06f, .85f * sunny + .12f) else floatArrayOf(.05f, .06f, .12f); val on = hour > 19 || hour < 6; val lamp = floatArrayOf(30f, 21f, 11f)
        t0 = System.nanoTime(); val cache = ByteArray(N * (nz + 1)) // whether the sun comes to it: 0 unknown, 1 no, 2 yes
        fun sunAt(k: Int): Boolean { val i = if (k <= -2) -2 - k else N + k; val was = cache[i]; if (was != 0.toByte()) return was == 2.toByte(); val x = i % nx + .5f; val y = i / nx % ny + .5f; val z = if (k <= -2) .3f else k / N + .5f; val r = trace(x + sx * 1.8f, y + sy * 1.8f, z + sz * 1.8f, sx, sy, sz, 400f) == -1; cache[i] = if (r) 2 else 1; return r }
        var irr = FloatArray(P * 18); var steps = 0
        fun inside(p: Int): Boolean { val x = p % px * G; val y = p / px % py * G; val z = p / (px * py) * G + 1; return x in 0 until nx && y in 0 until ny && lit[x + (y + min(z, nz - 1) * ny) * nx] == 1.toByte() }
        val dead = BooleanArray(P) { inside(it) }
        val axes = arrayOf(floatArrayOf(1f, 0f, 0f), floatArrayOf(-1f, 0f, 0f), floatArrayOf(0f, 1f, 0f), floatArrayOf(0f, -1f, 0f), floatArrayOf(0f, 0f, 1f), floatArrayOf(0f, 0f, -1f))
        fun gather(x: Float, y: Float, z: Float, nX: Float, nY: Float, nZ: Float, to: FloatArray) {
            val fx = x / G; val fy = y / G; val fz = (z - 1) / G; val ix = floor(fx).toInt(); val iy = floor(fy).toInt(); val iz = floor(fz).toInt(); var sum = 0f; to.fill(0f)
            for (q in 0..7) { val a = ix + (q and 1); val b = iy + (q shr 1 and 1); val e = iz + (q shr 2); if (a !in 0 until px || b !in 0 until py || e >= pz) continue; val p = a + (b + max(e, 0) * py) * px; if (dead[p]) continue
                // probes behind the surface are of another room
                val back = (a * G - x) * nX + (b * G - y) * nY + (e * G + 1 - z) * nZ; if (back < -1.5f) continue
                val w = (1 - abs(fx - a)) * (1 - abs(fy - b)) * (1 - abs(fz - e)) + 1e-3f; sum += w
                val nn = floatArrayOf(max(nX, 0f), max(-nX, 0f), max(nY, 0f), max(-nY, 0f), max(nZ, 0f), max(-nZ, 0f)); for (d in 0..5) if (nn[d] > 0) for (j in 0..2) to[j] += w * nn[d] * nn[d] * irr[p * 18 + d * 3 + j] }
            if (sum > 0) for (j in 0..2) to[j] /= sum
        }
        fun lampAt(x: Float, y: Float, z: Float, nX: Float, nY: Float, nZ: Float, to: FloatArray) { if (on) for (l in lamps.take(1)) { val dx = l[0] - x; val dy = l[1] - y; val dz = l[2] - z; val d = sqrt(dx * dx + dy * dy + dz * dz) + .01f; val cs = (dx * nX + dy * nY + dz * nZ) / d; if (cs <= 0) continue; if (trace(x + nX, y + nY, z + nZ, dx / d, dy / d, dz / d, d - 2) != -9000000) continue; val e = cs * 8 / (d * d + 60); for (j in 0..2) to[j] += lamp[j] * e } }
        for (bounce in 1..3) { val next = FloatArray(P * 18)
            IntStream.range(0, P).parallel().forEach { p -> if (dead[p]) return@forEach; val x = (p % px * G).toFloat() + .01f; val y = (p / px % py * G).toFloat() + .01f; val z = p / (px * py) * G + 1f; val e = FloatArray(3); val L = FloatArray(3)
                for (d in dirs) { val k = trace(x, y, z, d[0], d[1], d[2], 200f)
                    if (k == -1) { val f = .45f + .55f * max(d[2], 0f); for (j in 0..2) L[j] = sky[j] * f * if (d[2] < 0) .4f else 1f } else if (k == -9000000) L.fill(0f) else {
                        val col = if (k <= -2) floor[-2 - k] else albedo[k]; val hx: Float; val hy: Float; val hz: Float; if (k <= -2) { val i = -2 - k; hx = i % nx + .5f; hy = i / nx + .5f; hz = .5f } else { hx = k % nx + .5f; hy = k / nx % ny + .5f; hz = k / N + .5f }
                        // the side that the ray has come to
                        var nX = 0f; var nY = 0f; var nZ = 0f; if (k <= -2) nZ = 1f else { val ax = abs(d[0]); val ay = abs(d[1]); val az2 = abs(d[2]); if (ax >= ay && ax >= az2) nX = -sign(d[0]) else if (ay >= az2) nY = -sign(d[1]) else nZ = -sign(d[2]) }
                        gather(hx + nX, hy + nY, hz + nZ, nX, nY, nZ, e); val cs = nX * sx + nY * sy + nZ * sz; if (sunny > 0 && cs > 0 && sunAt(k)) for (j in 0..2) e[j] += sun[j] * cs
                        lampAt(hx + nX, hy + nY, hz + nZ, nX, nY, nZ, e)
                        for (j in 0..2) L[j] = e[j] * ((col shr 16 - j * 8 and 255) / 255f).pow(1.6f) }
                    for (a in 0..5) { val w = d[0] * axes[a][0] + d[1] * axes[a][1] + d[2] * axes[a][2]; if (w > 0) for (j in 0..2) next[p * 18 + a * 3 + j] += L[j] * w * 4 / rays } } }
            irr = next }
        val gi = (System.nanoTime() - t0) / 1000000; t0 = System.nanoTime()
        val E = FloatArray(W * H * 3); val direct = FloatArray(W * H)
        IntStream.range(0, H).parallel().forEach { y -> val e = FloatArray(3); val r = java.util.Random(y.toLong()); for (x in 0 until W) { val i = x + y * W; val nX = nor[i * 3]; val nY = nor[i * 3 + 1]; val nZ = nor[i * 3 + 2]; val X = pos[i * 3]; val Y = pos[i * 3 + 1]; val Z = pos[i * 3 + 2]
            gather(X + nX * 1.5f, Y + nY * 1.5f, Z + nZ * 1.5f, nX, nY, nZ, e); val cs = nX * sx + nY * sy + nZ * sz
            if (sunny > 0 && cs > 0) { var q = 0; val n = 6; for (m in 0 until n) { val a = .035f; if (trace(X + nX * 1.6f + sx, Y + nY * 1.6f + sy, Z + nZ * 1.6f + sz, sx + (r.nextFloat() - .5f) * 2 * a, sy + (r.nextFloat() - .5f) * 2 * a, sz + (r.nextFloat() - .5f) * 2 * a, 400f) == -1) q++ }; direct[i] = q / n.toFloat() * cs; for (j in 0..2) e[j] += sun[j] * direct[i] }
            lampAt(X + nX * 1.5f, Y + nY * 1.5f, Z + nZ * 1.5f, nX, nY, nZ, e); for (j in 0..2) E[i * 3 + j] = e[j] } }
        println("hour $hour: 3 bounces of $P probes x $rays rays $gi ms, pixels ${(System.nanoTime() - t0) / 1000000} ms on ${Runtime.getRuntime().availableProcessors()} threads")
        // the eye gets used to the light of the rooms
        val inRooms = (0 until W * H).filter { val x = floor(pos[it * 3] / 8).toInt() + x0; val y = floor(pos[it * 3 + 1] / 8).toInt() + y0; shape[x, y] == HouseShape.ROOM }.map { E[it * 3 + 1] }.sorted(); val mid = inRooms[inRooms.size * 6 / 10]; val inner = (.60f / (mid + .03f)).coerceIn(.5f, 9f); val outer = if (on) 2.2f else (1f / (sun[1] * .8f + sky[1])).coerceIn(.38f, 1.6f)
        println("  middle of rooms %.3f, exposure %.2f outside %.2f".format(mid, inner, outer))
        val im = BufferedImage(W, H, 1); val only = BufferedImage(W, H, 1)
        for (i in 0 until W * H) { var o = 0; var l = 0; val cell = shape[floor((pos[i * 3] - .6f * nor[i * 3].let { if (hit[i] == 1) -4f * it else 0f }) / 8).toInt() + x0, floor((pos[i * 3 + 1] + (if (hit[i] == 1) 2.4f * nor[i * 3 + 1] else 0f)) / 8).toInt() + y0]; val expose = if (cell == HouseShape.ROOM) inner else outer; for (j in 0..2) { val a = E[i * 3 + j] * expose; val k = if (a < .7f) a else .7f + .75f * (1 - exp(-(a - .7f) / .75f)); val cc = ((frame.pixels[i] shr 16 - j * 8 and 255) / 255f).pow(2.0f) * k * 1.15f; o = o shl 8 or (min(1f, cc.pow(.5f)) * 255).toInt(); l = l shl 8 or (min(1f, (k * .6f).pow(.5f)) * 255).toInt() }; im.setRGB(i % W, i / W, o); only.setRGB(i % W, i / W, l) }
        ImageIO.write(im, "png", File(out, "vox_$hour.png")); ImageIO.write(only, "png", File(out, "vox_l_$hour.png"))
    }
}
