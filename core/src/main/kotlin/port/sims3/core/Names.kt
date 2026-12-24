package port.sims3.core

/** Entries of one table: the first [base] are those of the original and are known by their numbers, the others by the names add-ons give them. */
class Named(val base: Int, val added: List<String> = emptyList()) {
    val size get() = base + added.size
    /** The number of a name now, or -1 if its add-on is not there. */
    fun find(name: String) = added.indexOf(name).let { if (it == -1) -1 else base + it }
    fun name(number: Int) = added[number - base]
}

/**
 * Lives are written so that add-ons may come, go and change their order: what concerns an entry of an add-on is kept apart, under its name, as "bag@trial:mushroom".
 * What belongs to an add-on that is not there now waits in the life untouched until it is back.
 */
class Names(private val types: Named, val items: Named, val people: Named, private val wishes: Named, private val of: ObjectTypes) {
    private fun table(field: String) = when (field) { "home" -> types; "bag" -> items; "wish", "keptWishes" -> wishes; else -> people }
    private fun split(name: String): Pair<String, String>? { val at = name.indexOf(MARK); return if (at == -1) null else name.substring(0, at) to name.substring(at + 1) }

    /** What the life has of add-ons that are not there. */
    fun absent(stored: Saved): Map<String, IntArray> = stored.names.filter { n -> split(n)?.let { (field, name) -> table(field).find(name) == -1 } ?: false }.associateWith { stored[it]!! }

    /** From numbers of today to names. */
    fun leave(raw: Saved): Saved {
        val out = raw.copy()
        fun cut(field: String, by: Named) {
            val v = raw[field] ?: return
            if (v.size <= by.base) return
            out[field] = v.copyOf(by.base)
            for (i in by.base until v.size) if (v[i] != 0) out["$field$MARK${by.name(i)}"] = intArrayOf(v[i])
        }
        cut("bag", items); for (f in OF_PEOPLE) cut(f, people)
        for (f in ROWS_OF_PEOPLE) for (i in people.base until people.size) raw["$f.$i"]?.let { out.remove("$f.$i"); if (it.any { v -> v != 0 }) out["$f$MARK${people.name(i)}"] = it }
        fun places(field: String, by: Named) {
            val v = raw[field] ?: return
            out[field] = IntArray(v.size) { if (v[it] < by.base) v[it] else -1 }
            for ((who, at) in v.indices.filter { v[it] >= by.base }.groupBy { v[it] }) out["$field$MARK${by.name(who)}"] = at.toIntArray()
        }
        places("favourBy", people); places("wish", wishes); places("keptWishes", wishes)
        raw["home"]?.let { v ->
            val (own, added) = v.toList().chunked(5).partition { it[1] < types.base }
            out["home"] = own.flatten().toIntArray()
            for ((type, things) in added.groupBy { it[1] }) out["home$MARK${types.name(type)}"] = things.flatMap { listOf(it[0]) + it.drop(2) }.toIntArray()
        }
        return out
    }

    /** From names to the numbers of today. Throws [IllegalArgumentException] if this cannot be a life. */
    fun enter(stored: Saved): Saved {
        val out = stored.copy()
        for ((field, by) in listOf("bag" to items) + OF_PEOPLE.map { it to people }) out[field]?.let { if (it.size == by.base) out[field] = it.copyOf(by.size) }
        val home = stored["home"]?.toList()?.chunked(5)?.toMutableList()
        val gone = HashSet<Int>()
        for (full in stored.names.toList()) {
            val (field, name) = split(full) ?: continue
            val v = stored[full]!!; val n = table(field).find(name)
            out.remove(full)
            if (field == "home") {
                require(v.size % 4 == 0 && home != null) { full }
                for (t in v.toList().chunked(4)) if (n == -1) gone += t[0] else {
                    require(t[0] in 0 until ROOM && t[3] in 0..3) { full }
                    // while the add-on was away, something else may have come to this place
                    val taken = home.any { it[2] == t[1] && it[3] == t[2] && of[it[1]].has(ObjectType.FURNITURE) && of[it[1]].has(ObjectType.SMALL) == of[n].has(ObjectType.SMALL) }
                    val number = if (home.none { it[0] == t[0] }) t[0] else (0 until ROOM).firstOrNull { i -> home.none { it[0] == i } }
                    if (taken || number == null) out["money"] = intArrayOf(out.number("money", 0) + of[n].resale) else home += listOf(number, n) + t.drop(1)
                }
            } else if (n != -1) when (field) {
                in ROWS_OF_PEOPLE -> out["$field.$n"] = v
                "favourBy", "wish", "keptWishes" -> { val at = out[field] ?: continue; for (i in v) { require(i in at.indices) { full }; if (at[i] == -1) at[i] = n } }
                else -> { require(v.size == 1) { full }; val at = out[field] ?: continue; if (n < at.size) at[n] = v[0] }
            }
        }
        if (home != null) out["home"] = home.flatten().toIntArray()
        // the next thing with the same number must not be found broken or dirty; the own house is 0, so the keys are the numbers
        if (gone.isNotEmpty()) out["things"]?.let { t -> out["things"] = t.toList().chunked(3).filter { it[0] !in gone }.flatten().toIntArray() }
        return out
    }
    private companion object {
        const val MARK = '@'; const val ROOM = 200
        val OF_PEOPLE = listOf("relations", "marks"); val ROWS_OF_PEOPLE = listOf("scales", "known")
    }
}
