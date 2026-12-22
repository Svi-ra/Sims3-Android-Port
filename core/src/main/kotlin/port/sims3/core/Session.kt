package port.sims3.core

/**
 * The whole program over the core: the menu, then a life, then the menu again. A frontend gives it keys, touches and time and shows [frame];
 * all of it on one thread.
 */
class Session(private val content: Content, private val random: Random, private val version: String, stored: String? = null) {
    val frame = Frame(240, 320)
    private val slots = List(3) { Slot() }
    val settings = Settings()
    private var menu: MainMenu? = null
    var play: Play? = null; private set
    var quit = false; private set

    private var held = 0; private var touched = 0; private var once = 0; private var before = 0
    /** Keys that count as released until they are pressed anew. */
    private var used = 0

    init {
        try { if (stored != null) restore(stored) } catch (_: IllegalArgumentException) {} catch (_: IndexOutOfBoundsException) {}
        openMenu(if (settings.language == -1) MainMenu.LANGUAGE else MainMenu.SPLASH)
    }
    private fun openMenu(at: Int) {
        content.ui.marquee.clear()
        play = null
        menu = MainMenu(content.ui, content.forms, content.data, content.wardrobe, random, slots, settings, version).also { it.open(at) }
    }

    fun key(mask: Int, down: Boolean) { if (down) { held = held or mask; once = once or mask } else { held = held and mask.inv(); used = used and mask.inv() } }
    fun press(x: Int, y: Int) = touch(play?.press(x, y) ?: menu!!.press(x, y))
    fun drag(y: Int) { val t = play?.drag(y) ?: menu!!.drag(y); once = once or t.once }
    fun release(x: Int, y: Int) = touch(play?.release() ?: menu!!.release(x, y), true)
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
            if (p.over) openMenu(MainMenu.MAIN) else p.draw(frame)
        }
        val m = menu
        if (play == null && m != null) {
            // all is read before the start, so the menu never has to wait
            m.loaded()
            m.step(keys, time)
            if (m.keysUsed) used = held
            when (m.leaving) {
                MainMenu.Leave.PLAY -> { menu = null; content.ui.marquee.clear(); used = held; play = Play(content, slots[m.slot], settings, random).also { it.step(Keys(0, 0), 0); it.draw(frame) } }
                MainMenu.Leave.QUIT -> quit = true
                else -> m.draw(frame)
            }
        }
    }

    /** The people and the settings; a life itself is not kept yet. */
    fun store() = buildString {
        append(FORMAT).append('\n')
        append(settings.language).append(' ').append(settings.wishesGiven).append(' ').append(settings.wishesDone)
        for ((k, v) in settings.switches.toSortedMap()) append(' ').append(k).append('=').append(v)
        for (s in slots) append('\n').append(s.used).append(' ').append(s.name).append(' ').append(s.character).append(' ').append(s.look.values.joinToString(",")).append(' ').append(s.traits.joinToString(","))
    }
    private fun restore(text: String) {
        val lines = text.lines()
        require(lines[0] == FORMAT)
        fun numbers(t: String) = t.split(',').map { it.toInt() }.toIntArray()
        val s = lines[1].split(' ')
        for ((i, slot) in slots.withIndex()) {
            val p = lines[i + 2].split(' ')
            val look = numbers(p[3]); val traits = numbers(p[4])
            require(look.size == Look.SIZE && traits.size == slot.traits.size)
            slot.name = p[1]; slot.character = p[2].toInt(); slot.look = Look(look); traits.copyInto(slot.traits); slot.used = p[0].toBoolean()
        }
        settings.wishesGiven = s[1].toLong(); settings.wishesDone = s[2].toLong()
        for (w in s.drop(3)) settings.switches[w.substringBefore('=').toInt()] = w.substringAfter('=').toBoolean()
        settings.language = s[0].toInt()
    }
    private companion object { const val LONGEST = 150; const val FORMAT = "sims3-port people 1" }
}
