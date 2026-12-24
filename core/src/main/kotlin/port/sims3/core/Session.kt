package port.sims3.core

/**
 * The whole program over the core: the menu, then a life, then the menu again. A frontend gives it keys, touches and time and shows [frame];
 * all of it on one thread.
 */
class Session(private val content: Content, private val random: Random, private val version: String, stored: String? = null, speaker: Speaker = object : Speaker {}) {
    val frame = Frame(240, 320)
    /** The light to put on the [frame], or null when it is shown as it is. Only for a frontend that has asked with [lighting]. */
    val light: Light? get() = play?.takeIf { it.lit }?.scene?.light
    fun lighting() { frame.planes = Planes(frame.pixels.size) }
    private val slots = List(3) { Slot() }
    val settings = Settings()
    private val sounds = Sounds(settings, speaker)
    private var menu: MainMenu? = null
    var play: Play? = null; private set
    var quit = false; private set

    private var held = 0; private var touched = 0; private var once = 0; private var before = 0
    /** Keys that count as released until they are pressed anew. */
    private var used = 0

    init {
        try { if (stored != null) Stored.read(stored, settings, slots) } catch (_: IllegalArgumentException) {} catch (_: IndexOutOfBoundsException) {}
        // the menu shows what is in a life, so a damaged one is found before that
        for (s in slots) { s.safe = s.safe?.takeIf(::whole); s.life = s.life?.takeIf(::whole) ?: s.safe; s.life?.let { s.show(it) } }
        openMenu(if (settings.language == -1) MainMenu.LANGUAGE else MainMenu.SPLASH)
    }
    private fun openMenu(at: Int) {
        content.ui.marquee.clear()
        play = null
        menu = MainMenu(content.ui, content.forms, content.data, content.wardrobe, random, slots, settings, version, sounds = sounds).also { it.open(at) }
    }

    fun key(mask: Int, down: Boolean) { if (down) { held = held or mask; once = once or mask } else { held = held and mask.inv(); used = used and mask.inv() } }
    fun press(x: Int, y: Int) = touch(play?.press(x, y) ?: menu!!.press(x, y))
    fun drag(x: Int, y: Int) { val t = play?.drag(x, y) ?: menu!!.drag(y); once = once or t.once }
    fun release(x: Int, y: Int) = touch(play?.release(x, y) ?: menu!!.release(x, y), true)
    private fun touch(t: Touch, up: Boolean = false) { touched = if (up) 0 else t.held and t.once.inv(); once = once or t.once }

    fun step(ms: Int) {
        val all = held or touched or once
        once = 0
        val now = all and used.inv()
        // a key that was let go and pressed again between two steps is pressed anew only in the next one
        val keys = Keys(now, before); before = now
        val time = minOf(ms, LONGEST)
        val p = play
        if (p != null) {
            p.step(keys, time)
            if (!p.over) p.draw(frame)
            else {
                if (p.abandoned) giveUp() else keep(true)
                if (p.quitting) { sounds.silence(); quit = true } else openMenu(MainMenu.MAIN)
            }
        }
        val m = menu
        if (play == null && m != null) {
            // all is read before the start, so the menu never has to wait
            m.loaded()
            m.step(keys, time)
            if (m.keysUsed) used = held
            when (m.leaving) {
                MainMenu.Leave.PLAY -> { menu = null; sounds.music(false); content.ui.marquee.clear(); used = held; slot = m.slot; saved = Kept(slots[slot]); play = Play(content, slots[slot], settings, random, slots[slot].life, sounds) { keep(true); saved = Kept(slots[slot]) }.also { it.step(Keys(0, 0), 0); it.draw(frame) } }
                MainMenu.Leave.QUIT -> { sounds.silence(); quit = true }
                else -> m.draw(frame)
            }
        }
    }

    /** Which person is played. */
    private var slot = 0
    /** All that "leave without saving" brings back. */
    private inner class Kept(of: Slot) {
        val life = of.life; val safe = of.safe; val person = Slot().also { it.set(of) }
        val given = settings.wishesGiven; val done = settings.wishesDone
        val addedGiven = settings.addedGiven.toSet(); val addedDone = settings.addedDone.toSet()
    }
    /** As the player saved the life last, or as it was when it was begun or gone on with. */
    private var saved: Kept? = null
    private fun giveUp() {
        val s = slots[slot]; val k = saved!!
        s.life = k.life; s.safe = k.safe; s.set(k.person); settings.wishesGiven = k.given; settings.wishesDone = k.done
        settings.addedGiven.clear(); settings.addedGiven += k.addedGiven; settings.addedDone.clear(); settings.addedDone += k.addedDone
    }
    /** Whether a life can be gone on with; it is tried on a game that nobody plays. */
    fun whole(life: Saved) = try {
        val game = Game(content.data, content.types, content.items, content.ui.texts, Random(0), object : News {}); val now = content.names.enter(life); game.load(now)
        now["home"]?.let { FurnitureList(emptyList()).load(it, content.types) }
        life["feeling"] = intArrayOf(game.feeling)
        true
    } catch (_: IllegalArgumentException) { false } catch (_: IndexOutOfBoundsException) { false }
    /**
     * Writes the present life down. The original does so only when the player leaves; here the phone may stop the program at any time, so it is done often.
     * That could keep a life one step before its end, therefore an older one is kept too, not older than a day of the game while all is well.
     */
    private fun keep(leaving: Boolean = false) {
        val p = play ?: return; val s = slots[slot]
        if (p.died) { s.life = s.safe; s.life?.let { s.show(it) }; return }
        settings.wishesGiven = settings.wishesGiven or p.game.wishesSeen; settings.wishesDone = settings.wishesDone or p.game.wishesEver
        settings.addedGiven += p.game.addedSeen; settings.addedDone += p.game.addedEver
        val now = p.save(); s.life = now; s.show(now)
        val since = s.safe?.let { p.game.minutes - it.number("minutes", 0) }
        if (since == null || p.game.safe && (leaving || since >= Game.DAY)) s.safe = now
    }

    /** Copies of the three people, for the shell. */
    fun people() = slots.map { s -> Slot().also { it.set(s); it.name = s.name; it.used = s.used; it.life = s.life } }
    /**
     * Puts a person with a life from elsewhere at a place, instead of the one who was there; [from] tells which wishes are already known.
     * Only from the main menu: false while a life is played or if the new one is damaged.
     */
    fun adopt(person: Slot, at: Int, from: Settings): Boolean {
        val life = person.life?.takeIf(::whole)
        if (play != null || life == null) return false
        val s = slots[at]
        s.set(person); s.name = person.name; s.used = true; s.life = life.copy(); s.safe = life.copy(); s.show(life)
        settings.wishesGiven = settings.wishesGiven or from.wishesGiven; settings.wishesDone = settings.wishesDone or from.wishesDone
        settings.addedGiven += from.addedGiven; settings.addedDone += from.addedDone
        if (settings.language != -1) { sounds.silence(); openMenu(MainMenu.MAIN) }
        return true
    }

    /** The people, their lives and the settings. */
    fun store(): String { keep(); return Stored.write(settings, slots) }
    private companion object { const val LONGEST = 150 }
}
