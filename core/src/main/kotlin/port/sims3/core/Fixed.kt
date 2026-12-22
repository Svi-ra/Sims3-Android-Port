package port.sims3.core

import kotlin.math.abs

/** 16.16 fixed point arithmetic of the original game. Must stay bit-exact: positions and timings depend on it. */
object Fixed {
    const val ONE = 65536
    const val PI = 205887
    const val HALF_PI = 102944

    fun mul(a: Int, b: Int): Int = (a.toLong() * b shr 16).toInt()
    fun div(a: Int, b: Int): Int = ((a.toLong() shl 16) / b).toInt()
    fun clamp(v: Int, low: Int, high: Int): Int = maxOf(low, minOf(high, v))

    fun cos(angle: Int): Int {
        // 20861 is 1 / PI: the angle in quarter turns, whole part in bits 16..17
        val turns = mul(Math.abs(angle) shl 1, 20861) and 0x3FFFF
        val quarter = turns shr 16
        var a = turns and 0xFFFF
        var sign = 1
        if (quarter and 1 != 0) { sign = -1; a = ONE - a }
        if (quarter and 2 != 0) sign = -sign
        a = mul(a, PI) shr 1
        a = mul(a, a)
        var term = a shl 1
        var sum = (1 shl 18) - term
        term = mul(mul(a, term), 5461); sum += term
        term = mul(mul(a, term), 2185); sum -= term
        term = mul(mul(a, term), 1170)
        return (sum + term) * sign shr 2
    }
    fun sin(angle: Int): Int = cos(angle - HALF_PI)

    private val ROOTS = intArrayOf(0, 256, 362, 443, 512, 572, 627, 677, 724, 768, 810, 849, 887, 923, 958, 991, 1024, 1056, 1086, 1116, 1145, 1173, 1201, 1227, 1254, 1280, 1305, 1330, 1355, 1378, 1402,
        1425, 1448, 1471, 1493, 1515, 1536, 1557, 1578, 1599, 1619, 1639, 1659, 1679, 1698, 1717, 1736, 1755)
    fun sqrt(v: Int): Int {
        if (v < 0) return 0
        if (v < ROOTS.size) return ROOTS[v]
        val low = ROOTS.last()
        val n = if (v < low) v shl 2 else if (v > 0x400000) v shr 2 else v
        var root: Int
        if (n > 65200 && n < 65800) root = n + ONE shr 1
        else {
            var to = minOf((n shr 3) + 131072, 0x800000); var from = low
            root = to + from shr 1
            repeat(13) { if (mul(root, root) > n) to = root else from = root; root = to + from shr 1 }
        }
        return if (v < low) root shr 1 else if (v > 0x400000) root shl 1 else root
    }
    fun length(x: Int, y: Int): Int = sqrt((x.toLong() * x + y.toLong() * y shr 16).toInt())

    private val ACOS_LOW = intArrayOf(205525, 205375, 205260, 205163, 205077)
    private val ACOS_HIGH = intArrayOf(270, 512, 627, 724, 809)
    fun acos(v: Int): Int {
        if (v <= -ONE) return PI
        if (v + 65535 < ACOS_LOW.size) return ACOS_LOW[v + 65535]
        if (v >= ONE) return 0
        if (65535 - v < ACOS_HIGH.size) return ACOS_HIGH[65535 - v]
        val square = v.toLong() * v
        if (abs(v) > 46661) { val other = acos(sqrt(((1L shl 32) - square + 32768 shr 16).toInt())); return if (v > 0) HALF_PI - other else HALF_PI + other }
        val s = (square + 32768 shr 16).toInt()
        var power = mul(v, s); var sum = -v - mul(10923, power)
        power = mul(power, s); sum -= mul(4915, power)
        power = mul(power, s); sum -= mul(2926, power)
        return sum + HALF_PI
    }
    /** Of the vector to the right and down: 0 is to the right, a quarter is down. */
    fun angle(x: Int, y: Int): Int {
        if (y == 0) return if (x < 0) PI else 0
        if (x == 0) return if (y < 0) -HALF_PI else HALF_PI
        val l = length(x, y); val a = acos(if (l > 0) div(abs(x), l) else abs(x))
        return if (y < 0) { if (x < 0) a - PI else -a } else if (x < 0) PI - a else a
    }
    /** The same angle between -PI and PI. */
    fun turn(a: Int): Int = if (a > PI) a - maxOf(1, a / TURN) * TURN else if (a < -PI) a + maxOf(1, -a / TURN) * TURN else a
    private const val TURN = 411775

    fun smoothStep(from: Int, to: Int, v: Int): Int {
        if (v < from) return 0
        if (v >= to) return ONE
        val t = div(v - from, to - from)
        val t2 = mul(t, t)
        return -2 * mul(t2, t) + t2 * 3
    }
}
