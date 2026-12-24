package port.sims3.core

/** A floor, a wallpaper, a roof, a door or a window that the original does not have. [names] are by the languages of the game. [number] is kept in saved lives. */
class Surface(val number: Int, val price: Int, val names: List<String>, val width: Int, val height: Int, private val pixels: IntArray) {
    operator fun get(x: Int, y: Int) = pixels[x + y * width]
}
/** Everything that is not of the original, see tools/finish.py. The game goes without it too. */
class Surfaces(val floors: List<Surface> = emptyList(), val walls: List<Surface> = emptyList(), val roofs: List<Surface> = emptyList(),
    /** Three pictures beside each other: shut, half open and open. */ val doors: List<Surface> = emptyList(), val windows: List<Surface> = emptyList()) {
    private val byNumber = listOf(floors, walls, roofs, doors, windows).map { l -> l.associateBy { it.number } }
    fun floor(style: Int) = byNumber[0][style - FIRST]
    fun wall(style: Int) = byNumber[1][style - FIRST]
    fun roof(style: Int) = byNumber[2][style - FIRST]
    /** Doors and windows are kept by their numbers alone. */
    fun door(number: Int) = byNumber[3][number]
    fun window(number: Int) = byNumber[4][number]
    val empty get() = floors.isEmpty() && walls.isEmpty() && roofs.isEmpty()
    companion object {
        val NONE = Surfaces()
        /** In a house smaller numbers of styles are columns in the tables of the original, greater ones are [Surface.number] and this. */
        const val FIRST = 100
        const val FLOOR_WIDTH = 32; const val FLOOR_HEIGHT = 16; const val WALL_WIDTH = 16; const val ROOF_SIZE = 16
        const val FIT_WIDTH = 28; const val FIT_HEIGHT = 64
        /** Colours of doors and windows that are not painted: here is the wall, here one sees through. */
        const val IS_WALL = 0x00FF00; const val IS_HOLE = 0xFF00FF
    }
}
