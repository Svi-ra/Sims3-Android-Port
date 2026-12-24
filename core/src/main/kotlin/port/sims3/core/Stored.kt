package port.sims3.core

/** The file of the program: the settings, three people and their lives, see [Saved]. Lines of version 1 had no lives. */
object Stored {
    fun write(settings: Settings, slots: List<Slot>) = buildString {
        append(FORMAT).append('\n')
        append(settings.language).append(' ').append(settings.wishesGiven).append(' ').append(settings.wishesDone)
        for ((k, v) in settings.switches.toSortedMap()) append(' ').append(k).append('=').append(v)
        if (settings.view != HouseView.ORIGINAL) append(" @view=").append(settings.view)
        if (!settings.light) append(" @light=0")
        for (w in settings.addedGiven) append(" +").append(w)
        for (w in settings.addedDone) append(" *").append(w)
        for (s in slots) append('\n').append(s.used).append(' ').append(s.name).append(' ').append(s.character).append(' ').append(s.look.values.joinToString(",")).append(' ').append(s.traits.joinToString(","))
        for ((i, s) in slots.withIndex()) for ((name, life) in listOf("life" to s.life, "safe" to s.safe)) if (life != null) append("\n#").append(name).append(' ').append(i).append('\n').append(life.write().trimEnd())
    }
    /** Throws [IllegalArgumentException] or [IndexOutOfBoundsException] if it is damaged; a damaged life is only left out. */
    fun read(text: String, settings: Settings, slots: List<Slot>) {
        val lines = text.lines()
        require(lines[0] == FORMAT || lines[0] == OLD)
        fun numbers(t: String) = t.split(',').map { it.toInt() }.toIntArray()
        val s = lines[1].split(' ')
        for ((i, slot) in slots.withIndex()) {
            val p = lines[i + 2].split(' ')
            val look = numbers(p[3]); val traits = numbers(p[4])
            require(look.size == Look.SIZE && traits.size == slot.traits.size)
            slot.name = p[1]; slot.character = p[2].toInt(); slot.look = Look(look); traits.copyInto(slot.traits); slot.used = p[0].toBoolean()
        }
        settings.wishesGiven = s[1].toLong(); settings.wishesDone = s[2].toLong()
        for (w in s.drop(3)) if (w[0] == '@') { if (w.startsWith("@view=")) settings.view = w.substringAfter('=').toInt().takeIf { it in 0 until HouseView.MODES } ?: HouseView.ORIGINAL else if (w == "@light=0") settings.light = false } else if (w[0] == '+') settings.addedGiven += w.substring(1) else if (w[0] == '*') settings.addedDone += w.substring(1) else settings.switches[w.substringBefore('=').toInt()] = w.substringAfter('=').toBoolean()
        settings.language = s[0].toInt()
        val starts = lines.indices.filter { lines[it].startsWith("#") }
        for ((k, at) in starts.withIndex()) try {
            val (name, n) = lines[at].drop(1).split(' '); val life = Saved.read(lines.subList(at + 1, starts.getOrElse(k + 1) { lines.size }).filter { it.isNotEmpty() })
            val of = slots[n.toInt()]; if (name == "life") of.life = life else of.safe = life
        } catch (_: IllegalArgumentException) {} catch (_: IndexOutOfBoundsException) {}
    }
    private const val FORMAT = "sims3-port people 2"; private const val OLD = "sims3-port people 1"
}
