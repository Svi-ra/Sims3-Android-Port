package port.sims3

import android.app.Activity

/** The line that a build adds to the menu of the phone; this one adds none. */
object Extra {
    val title: Int? = null
    fun show(activity: Activity, game: Game) {}
}
