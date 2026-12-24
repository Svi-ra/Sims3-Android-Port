package port.sims3.core

/** Rides after a point of the map: gathers speed up to a limit and stops at the point without swinging. All numbers are 16.16 pixels. */
class Camera(private val viewWidth: Int, private val viewHeight: Int) {
    private class Axis {
        var at = 0; var speed = 0
        private var before = 0

        fun ride(to: Int, ms: Int, limit: Int, gain: Int) {
            val side = Integer.signum(to - at)
            when {
                side != 0 -> speed = if (Integer.signum(before) == side) speed + side * gain * ms else side * START
                before > 0 -> speed = -START
                before < 0 -> speed = START
            }
            speed = Fixed.clamp(speed, -limit, limit)
            val next = at + speed * ms
            at = if (speed > 0 && next > to || speed < 0 && next < to) to else next
            before = speed
        }
        fun jump(to: Int) { at = to; speed = 0; before = 0 }
    }
    private val horizontal = Axis(); private val vertical = Axis()
    val x get() = horizontal.at
    val y get() = vertical.at
    /** The camera shows its target, or as much of it as the edges of the map allow. */
    var arrived = true; private set

    private fun inside(v: Int, view: Int, map: Int) = Fixed.clamp(v, view shr 1 shl 16, map - (view shr 1) - 1 shl 16)
    /** Is at the point at once, a ride may go on. */
    fun snap(map: TileMap, toX: Int, toY: Int) {
        horizontal.at = inside(toX, viewWidth, map.width); vertical.at = inside(toY, viewHeight, map.height); arrived = true
    }
    fun jump(map: TileMap, toX: Int, toY: Int) {
        horizontal.jump(inside(toX, viewWidth, map.width)); vertical.jump(inside(toY, viewHeight, map.height))
        arrived = true
    }
    /** Moves without a goal, not beyond the edges. */
    fun push(map: TileMap, dx: Int, dy: Int) { horizontal.at = inside(x + dx, viewWidth, map.width); vertical.at = inside(y + dy, viewHeight, map.height) }
    /** [fast] is three times faster. */
    fun follow(map: TileMap, toX: Int, toY: Int, ms: Int, fast: Boolean = false) {
        val limit = if (fast) LIMIT * 3 else LIMIT; val gain = if (fast) GAIN * 3 else GAIN
        val tx = inside(toX, viewWidth, map.width); val ty = inside(toY, viewHeight, map.height)
        horizontal.ride(tx, ms, limit, gain); vertical.ride(ty, ms, limit, gain)
        arrived = x == tx && y == ty
    }
    private companion object {
        /** Speeds are per millisecond. */
        const val START = 1441; const val LIMIT = 11534; const val GAIN = 32
    }
}
