package port.sims3.core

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

    fun smoothStep(from: Int, to: Int, v: Int): Int {
        if (v < from) return 0
        if (v >= to) return ONE
        val t = div(v - from, to - from)
        val t2 = mul(t, t)
        return -2 * mul(t2, t) + t2 * 3
    }
}
