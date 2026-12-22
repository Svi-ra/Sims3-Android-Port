package port.sims3.core

/** The only source of chance in the game: its state is part of the game state. */
class Random(state: Long = 0) {
    var state = state; private set
    /** Goes on from another state, e.g. that of a saved game. */
    fun restore(state: Long) { this.state = state }
    private fun step() { state = state * 25214903917L + 11 and 0xFFFFFFFFFFFFL }

    fun byte(): Int { step(); return (state ushr 40).toInt() }
    fun int(): Int { step(); return (state ushr 32).toInt() }
    /** The original takes a remainder of 8 bits, so ranges wider than 256 never reach their end. */
    fun range(from: Int, to: Int): Int = from + byte() % (to - from + 1)
}
