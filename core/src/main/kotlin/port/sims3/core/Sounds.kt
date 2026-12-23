package port.sims3.core

/** What can be heard and felt of the phone. There is one voice: a new sound ends the one before. */
interface Speaker {
    /** [number] is a place in [Sounds.NAMES]. */
    fun play(number: Int, forever: Boolean) {}
    fun stop() {}
    fun shake(ms: Int) {}
}

/** Music and sounds of the game, as far as the player has not switched them off. */
class Sounds(private val settings: Settings, private val out: Speaker = object : Speaker {}) {
    private val on get() = settings.switches[Settings.SOUND] == true
    private var music = false

    /** The music of the main menu; it goes on until it is ended. A sound in between ends it, but it does not begin anew then. */
    fun music(wanted: Boolean) {
        if (!on || music == wanted && wanted) return
        music = wanted
        if (wanted) out.play(MENU, true) else out.stop()
    }
    fun play(number: Int) { if (on) out.play(number, false) }
    fun silence() = out.stop()
    fun shake(ms: Int) { if (settings.switches[Settings.VIBRATION] == true) out.shake(ms) }

    companion object {
        /** Files of the original by the numbers that the game calls them by. */
        val NAMES = listOf("ui_toggle.wav", "goalcomplete.mid", "menu.mid", "district_art.mid", "district_fashion.mid", "district_festival.mid", "district_sports.mid", "townmap.mid",
            "male_0.wav", "female_0.wav", "skillpoint.mid", "minigame_win.mid", "minigame_lose.mid", "awesome.mid", "career.mid", "romantic.mid", "death.mid", "superawesome.mid",
            "male_1.wav", "female_1.wav", "male_2.wav", "female_2.wav")
        const val CLICK = 0; const val WISH = 1; const val MENU = 2; const val TOWN = 7; const val WORK = 13; const val CAREER = 14; const val LOVE = 15; const val DEATH = 16; const val SUMMARY = 17
    }
}
