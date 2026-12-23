package port.sims3.core

/** Keys of one step of the game: bits held now and in the step before. */
class Keys(val now: Int, val before: Int) {
    fun held(mask: Int) = now and mask > 0
    fun pressed(mask: Int) = now and mask > 0 && before and mask == 0
    fun released(mask: Int) = before and mask > 0 && now and mask == 0

    companion object { const val LEFT = 8; const val RIGHT = 16; const val UP = 32; const val DOWN = 64; const val OK = 1; const val BACK = 4
        /** Not a key of the original. */
        const val STAR = 8192
        /** The keys under the screen. */
        const val LEFT_SOFT = 2048; const val RIGHT_SOFT = 4096
    }
}

/** The way from one value to another; t goes from 0 to 65536. */
object Motion {
    const val STEADY = 0; const val SMOOTH = 1; const val BRAKE = 2
    /** These run over the goal and come back. */
    const val OVER_5 = 3; const val OVER_5_LONG = 4; const val OVER_50 = 5; const val SPRING = 6

    /** STEADY, SMOOTH and BRAKE do not move down: for a smaller goal they stay at [from], as in the original. */
    fun at(from: Int, to: Int, t: Int, kind: Int): Int {
        val way = to - from
        fun kept(part: Int) = from + maxOf(0, minOf(way, Fixed.mul(part, way)))
        fun over(end: Int, speed: Int, by: Int) = from + Fixed.mul(
            if (t < end) Fixed.mul(Fixed.smoothStep(0, end, t), speed) else 65536 + Fixed.mul(by, 65536 - Fixed.div(t - end, 65536 - end)), way)
        return when (kind) {
            SMOOTH -> kept(Fixed.smoothStep(0, 65536, t))
            BRAKE -> kept(Fixed.smoothStep(0, 65536, 32768 + (t shr 1)))
            OVER_5 -> over(58982, 68812, 3276)
            OVER_5_LONG -> over(55705, 68812, 3276)
            OVER_50 -> over(49152, 98304, 32768)
            SPRING -> from + Fixed.mul(spring(t, 32768), way)
            else -> kept(t)
        }
    }
    /** One step of [ms] towards the goal, fast at first; at least by 1, never past it. */
    fun approach(from: Int, to: Int, ms: Int, shift: Int): Int {
        val way = to - from
        val step = way * ms shr shift
        return from + if (step == 0) Integer.signum(way) else if (way > 0 && from + step > to || way < 0 && from + step < to) way else step
    }
    /** Runs to 1.1 in [half], then swings around 1. */
    fun spring(t: Int, half: Int): Int {
        if (t < half) return Fixed.mul(Fixed.sin(Fixed.div(Fixed.mul(t, 102944), half)), 72089)
        val rest = Fixed.div(t - half, half)
        return Fixed.mul(Fixed.cos(Fixed.mul(rest, 617662)), 6554 - Fixed.mul(6554, rest)) + 65536
    }
}

/** Black bands that close and open the screen. */
class Curtain {
    private var open = 0
    private var direction = 0
    var moving = false; private set
    val closing get() = moving && direction == -1

    fun close() { open = OPEN; direction = -1; moving = true }
    fun open() { open = 0; direction = 1; moving = true }
    fun stop() { moving = false }
    fun advance(ms: Int) {
        if (!moving) return
        open += direction * STEP * (ms shr 3)
        if (direction > 0 && open >= OPEN) open = OPEN else if (direction < 0 && open <= 0) open = 0
    }
    /** The movement ends when its last position has been shown. */
    fun draw(out: Frame) {
        if (!moving) return
        val band = 161 - ((open and 255) * 320 shr 9)
        out.color(0)
        out.fillRect(0, 0, 240, band); out.fillRect(0, 320 - band, 240, band)
        if (direction > 0 && open >= OPEN || direction < 0 && open <= 0) moving = false
    }
    private companion object { const val OPEN = 0xFFFFFF; const val STEP = 0x030303 }
}
