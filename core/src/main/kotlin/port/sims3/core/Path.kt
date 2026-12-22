package port.sims3.core

import kotlin.math.abs

/**
 * Finds the way over the cells of a [Grid]. It is A*, but the order in which equal cells are taken, the cost of a turn and the
 * guess, which is far above the real cost of roads, all decide which way is chosen, so they are as in the original.
 */
class PathFinder(private val grid: Grid) {
    private val from = IntArray(SIDE * SIDE)
    private val cost = IntArray(SIDE * SIDE)
    private val guess = IntArray(SIDE * SIDE)
    private val total = IntArray(SIDE * SIDE)
    private val closed = BooleanArray(SIDE * SIDE)
    private val waiting = BooleanArray(SIDE * SIDE)
    private val open = IntArray(SIDE * SIDE)
    private var left = 0; private var top = 0

    /**
     * Returns the points to go through, x and y in turn, without the one where the way starts; an empty array if there is no way.
     * [avoid] holds cells, x and y in turn, that are better gone around: those of other people.
     */
    fun find(x: Int, y: Int, toX: Int, toY: Int, manner: Int, avoid: IntArray = NOBODY): IntArray {
        val goalX = Grid.cell(toX); val goalY = Grid.cell(toY)
        if (!grid.free(goalX, goalY)) return NOBODY
        // only a square around the middle of the way is looked at
        left = Grid.cell(x) + goalX - SIDE shr 1; top = Grid.cell(y) + goalY - SIDE shr 1
        val sx = Grid.cell(x) - left; val sy = Grid.cell(y) - top; val gx = goalX - left; val gy = goalY - top
        if (sx !in 0 until SIDE || sy !in 0 until SIDE || gx !in 0 until SIDE || gy !in 0 until SIDE) return NOBODY
        from.fill(0); cost.fill(0); guess.fill(0); total.fill(0); closed.fill(false); waiting.fill(false)
        val start = sx + sy * SIDE; val goal = gx + gy * SIDE
        open[0] = start; waiting[start] = true
        var count = 1
        while (true) {
            if (count == 0) return NOBODY
            var at = 0
            for (i in 1 until count) if (total[open[i]] < total[open[at]]) at = i
            val cell = open[at]; val cx = cell % SIDE; val cy = cell / SIDE
            for (side in 0 until 4) {
                val nx = cx + STEP_X[side]; val ny = cy + STEP_Y[side]
                if (nx !in 0 until SIDE || ny !in 0 until SIDE || closed[nx + ny * SIDE] || !grid.free(nx + left, ny + top)) continue
                val next = nx + ny * SIDE
                val ground = ground(nx, ny, manner)
                if (!waiting[next]) {
                    waiting[next] = true; open[count++] = next
                    guess[next] = abs(gx - nx) * 24 + abs(gy - ny) * 24
                    if (manner and AVOID_PEOPLE != 0 && (avoid.indices step 2).any { avoid[it] == nx + left && avoid[it + 1] == ny + top }) guess[next] += 250
                } else if (cost[cell] + ground >= cost[next]) continue
                from[next] = cell
                cost[next] = cost[cell] + ground + if (manner and STRAIGHT != 0 && turns(cell, nx, ny)) 20 else 0
                total[next] = guess[next] + cost[next]
            }
            closed[cell] = true; waiting[cell] = false
            open[at] = open[--count]
            if (cell == goal) break
        }
        var length = 0
        var cell = goal
        while (cell != start) { length++; cell = from[cell] }
        val way = IntArray(length * 2)
        cell = goal
        while (cell != start) {
            length--
            way[length * 2] = Grid.middle(cell % SIDE + left); way[length * 2 + 1] = Grid.middle(cell / SIDE + top)
            cell = from[cell]
        }
        return way
    }

    /** The start has no cell before it and counts as reached from the corner of the square, as in the original. */
    private fun turns(cell: Int, nx: Int, ny: Int): Boolean {
        val before = from[cell]; val cx = cell % SIDE; val cy = cell / SIDE
        return !(before % SIDE == cx && cx == nx || before / SIDE == cy && cy == ny)
    }

    private fun ground(x: Int, y: Int, manner: Int): Int {
        if (manner and (DRIVE or WALK_IN_TOWN) == 0) return 15
        val c = grid[x + left, y + top]
        return if (c and Grid.WAY != 0) { if (manner and DRIVE != 0) 5 else 50 } else if (c and Grid.ROOM != 0) 10 else 15
    }

    companion object {
        private const val SIDE = 46
        private val STEP_X = intArrayOf(-1, 1, 0, 0); private val STEP_Y = intArrayOf(0, 0, -1, 1)
        private val NOBODY = IntArray(0)
        const val AVOID_PEOPLE = 1
        /** In town: keep to the roads, or to their edges. */
        const val DRIVE = 2; const val WALK_IN_TOWN = 4
        /** Turn as seldom as possible. */
        const val STRAIGHT = 8
    }
}
