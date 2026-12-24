package port.sims3.core

/**
 * The house in which a new life begins: a kitchen with a living room, a bedroom and a bathroom, just large enough for the things the original gives at first.
 * The front door, the path, the garden, the car and the places where shops leave things are where they were. Lives that began in the house of the original stay in it.
 */
object SmallHouse {
    /** The name under which a life tells that it began here. */
    const val NAME = "home.plan"

    /** The same things as in [plan], the house of the player in the original; only the places for more furniture are gone, as here it stands anywhere. */
    fun of(plan: HousePlan): HousePlan {
        val left = PLACES.mapValues { it.value.toMutableList() }
        val things = plan.furniture.filter { it.type !in MARKS }.map { f -> left[f.type]?.removeFirstOrNull()?.let { (x, y, d) -> Furniture(f.type, x, y, d) } ?: f }
        return HousePlan(plan.id, listOf(Room(5, 2, 5, 7, 0, 3), Room(1, 2, 3, 4, 0, 1), Room(1, 7, 3, 2, 1, 2)), listOf(Doorway(10, 4, 1), Doorway(4, 3, 1), Doorway(4, 8, 1)), things, true, FITS)
    }
    /** The doors of the bedroom and the bathroom, then windows from the left corner of the house around it: x, y and the number in tools/finish.tsv. */
    private val FITS = listOf(Triple(4, 3, 3), Triple(4, 8, 3),
        Triple(0, 8, 3), Triple(0, 5, 1), Triple(3, 1, 1), Triple(7, 1, 3), Triple(9, 1, 3), Triple(10, 2, 1), Triple(10, 7, 1), Triple(7, 9, 1), Triple(2, 9, 3))
    private val MARKS = 10..15
    /** By types: x, y and direction. */
    private val PLACES = mapOf(
        2 to listOf(Triple(9, 5, 0), Triple(9, 4, 0)), // where people come in
        56 to listOf(Triple(5, 2, 1)), 57 to (6..9).map { Triple(it, 2, 1) }, 63 to listOf(Triple(9, 8, 0)), 50 to listOf(Triple(7, 8, 0), Triple(9, 6, 1)), // the kitchen, the table with its chairs
        52 to listOf(Triple(5, 6, 0)), 66 to listOf(Triple(7, 5, 2)), 59 to listOf(Triple(8, 4, 0)), // the sofa, the television, the lamp; the wall behind the sofa is left for a stove
        49 to listOf(Triple(2, 2, 1)), 48 to listOf(Triple(3, 5, 0)), 60 to listOf(Triple(1, 3, 0)), // the bedroom with the telephone
        61 to listOf(Triple(1, 7, 1)), 64 to listOf(Triple(2, 7, 1)), 47 to listOf(Triple(3, 7, 1)), // the bathroom
        17 to listOf(Triple(0, -4, 0)), 25 to listOf(Triple(1, -8, 1)), 21 to listOf(Triple(5, -10, 1))) // the tools of careers, behind the house until the player chooses another place
}
