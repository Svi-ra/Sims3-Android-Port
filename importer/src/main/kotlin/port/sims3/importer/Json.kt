package port.sims3.importer

/** Something is wrong in an add-on; the text is for its author. */
class AddonError(text: String) : Exception(text)

/** A plain JSON reader: objects are maps, lists are lists, numbers are whole. Lines that begin with // are remarks. */
internal class Json(text: String) {
    private val s = text.removePrefix("\uFEFF").lines().joinToString("\n") { if (it.trimStart().startsWith("//")) "" else it }
    private var i = 0
    fun read(): Any? { val v = value(0); space(); if (i < s.length) fail("something after the end"); return v }

    private fun fail(what: String): Nothing = throw AddonError("line ${s.take(i).count { it == '\n' } + 1}: $what")
    private fun space() { while (i < s.length && s[i].isWhitespace()) i++ }
    private fun next(): Char { space(); if (i >= s.length) fail("the text ends too early"); return s[i] }
    private fun expect(c: Char) { if (next() != c) fail("'$c' expected, not '${s[i]}'"); i++ }
    private fun value(depth: Int): Any? {
        if (depth > 20) fail("too many brackets inside each other")
        return when (val c = next()) {
            '{' -> { val m = LinkedHashMap<String, Any?>(); list('}') { val k = string(); expect(':'); if (k in m) fail("\"$k\" is there twice"); m[k] = value(depth + 1) }; m }
            '[' -> { val l = ArrayList<Any?>(); list(']') { l += value(depth + 1) }; l }
            '"' -> string()
            else -> {
                val from = i; while (i < s.length && (s[i].isLetterOrDigit() || s[i] in "+-.")) i++
                when (val w = s.substring(from, i)) {
                    "true" -> true; "false" -> false; "null" -> null
                    else -> w.toIntOrNull() ?: fail(if (w.isEmpty()) "'$c' is not expected" else "\"$w\" is not a whole number")
                }
            }
        }
    }
    private fun list(end: Char, one: () -> Unit) {
        i++
        if (next() == end) { i++; return }
        while (true) { one(); if (next() == ',') i++ else { expect(end); return } }
    }
    private fun string(): String {
        expect('"'); val out = StringBuilder()
        while (true) {
            if (i >= s.length || s[i] == '\n') fail("a string is not closed")
            val c = s[i++]
            if (c == '"') return out.toString()
            if (c != '\\') { out.append(c); continue }
            when (val e = s.getOrNull(i++)) {
                'n' -> out.append('\n'); '"', '\\', '/' -> out.append(e)
                'u' -> { out.append((s.drop(i).take(4).toIntOrNull(16) ?: fail("\\u needs four digits")).toChar()); i += 4 }
                else -> fail("\\$e is not known")
            }
        }
    }
}

/** An object of the description. Every field has to be asked for, so a mistake in a name is noticed. */
internal class Fields(private val of: Map<*, *>, private val where: String) {
    private val asked = HashSet<String>()
    fun fail(what: String): Nothing = throw AddonError("$where: $what")
    fun has(name: String) = of[name] != null
    fun any(name: String): Any? { asked += name; return of[name] }
    fun number(name: String, range: IntRange, or: Int? = null): Int {
        val v = any(name) ?: return or ?: fail("no \"$name\"")
        if (v !is Int || v !in range) fail("\"$name\" must be a number from ${range.first} to ${range.last}")
        return v
    }
    fun text(name: String, or: String? = null): String = when (val v = any(name)) { null -> or ?: fail("no \"$name\""); is String -> v; else -> fail("\"$name\" must be a text") }
    fun flag(name: String): Boolean = when (val v = any(name)) { null -> false; is Boolean -> v; else -> fail("\"$name\" must be true or false") }
    fun list(name: String): List<Any?> = when (val v = any(name)) { null -> emptyList(); is List<*> -> v; else -> fail("\"$name\" must be a list") }
    fun numbers(name: String, count: IntRange, range: IntRange): List<Int> = list(name).map { if (it !is Int || it !in range) fail("\"$name\" must have numbers from ${range.first} to ${range.last}"); it }
        .also { if (it.size !in count) fail("\"$name\" must have ${if (count.first == count.last) "${count.first}" else "$count"} numbers") }
    fun <T> choice(name: String, of: Map<String, T>, or: T? = null): T { if (or != null && !has(name)) return or.also { any(name) }; val t = text(name); return of[t] ?: fail("\"$name\" is one of ${of.keys.joinToString()}, not \"$t\"") }
    fun done() { for (k in of.keys) if (k !in asked) fail("\"$k\" is not known here") }
}
