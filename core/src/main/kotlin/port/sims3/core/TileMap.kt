package port.sims3.core

/** The ground of a place: tiles of 16x8 pixels taken from a sheet with 8 tiles in a row. */
class TileMap(val columns: Int, val rows: Int, val tiles: ByteArray, val tileset: Sheet) {
    init { require(tiles.size == columns * rows) }
    /** Tiles without holes: their lines are only copied. */
    private val whole = BooleanArray(tileset.width / TILE_WIDTH * (tileset.height / TILE_HEIGHT)).also { w ->
        if (tileset.width == PER_ROW * TILE_WIDTH) for (t in w.indices) w[t] = (0 until TILE_WIDTH * TILE_HEIGHT).all { tileset.color(t % PER_ROW * TILE_WIDTH + it % TILE_WIDTH, t / PER_ROW * TILE_HEIGHT + it / TILE_WIDTH) ushr 24 == 255 }
    }
    val width get() = columns * TILE_WIDTH
    val height get() = rows * TILE_HEIGHT

    /**
     * Shows the part of the map that starts at [mapX], [mapY] in the given rectangle of the frame. The clip of the frame is replaced.
     * To the left and right of the map the neighbouring rows go on, as in the original; above and below nothing is drawn.
     */
    fun draw(out: Frame, mapX: Int, mapY: Int, x: Int, y: Int, w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        out.clip(x, y, w, h)
        val firstColumn = Math.floorDiv(mapX, TILE_WIDTH); val lastColumn = Math.floorDiv(mapX + w - 1, TILE_WIDTH)
        for (row in Math.floorDiv(mapY, TILE_HEIGHT)..Math.floorDiv(mapY + h - 1, TILE_HEIGHT)) {
            val start = row * columns + firstColumn
            if (start < 0) continue
            for (i in 0..lastColumn - firstColumn) {
                if (start + i >= tiles.size) return
                val tile = tiles[start + i].toInt() and 255
                if (tile == EMPTY) continue
                if (tile < whole.size && whole[tile]) out.lay(tileset.colors, tileset.width, tile % PER_ROW * TILE_WIDTH, tile / PER_ROW * TILE_HEIGHT, TILE_WIDTH, TILE_HEIGHT, x + (firstColumn + i) * TILE_WIDTH - mapX, y + row * TILE_HEIGHT - mapY)
                else out.draw(tileset, tile % PER_ROW * TILE_WIDTH, tile / PER_ROW * TILE_HEIGHT, TILE_WIDTH, TILE_HEIGHT,
                    x + (firstColumn + i) * TILE_WIDTH - mapX, y + row * TILE_HEIGHT - mapY)
            }
        }
    }

    companion object {
        const val TILE_WIDTH = 16; const val TILE_HEIGHT = 8
        const val EMPTY = 255
        private const val PER_ROW = 8
    }
}

/** Something put on a map by its author; x and y are pixels of the map. */
class Placed(val id: Int, val x: Int, val y: Int)

/** [objects] can be used and have a type; [decorations] are only animations. */
class Place(val name: String, val ground: TileMap, val objects: List<Placed>, val decorations: List<Placed>)

/**
 * The ground is a square grid seen from a corner. Objects live in ground coordinates, pictures in map pixels.
 * All numbers are 16.16; a cell of the grid is 8 units.
 */
object Ground {
    private const val X = 0x2000000
    private const val Y = 0x1080000

    fun mapX(x: Int, y: Int) = (x - y shl 1) + X
    fun mapY(x: Int, y: Int) = x + y + Y
    fun x(mapX: Int, mapY: Int) = (mapX - X shr 1) + (mapY - Y) shr 1
    fun y(mapX: Int, mapY: Int) = (-(mapX - X) shr 1) + (mapY - Y) shr 1
}
