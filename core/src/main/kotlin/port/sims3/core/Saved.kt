package port.sims3.core

import kotlin.reflect.KMutableProperty0

/**
 * Numbers under names: a life as it is stored. A list may be shorter or longer than now, so things, people and wishes can be added at the end;
 * what a life does not know stays as it is in a new one.
 */
class Saved(private val values: MutableMap<String, IntArray> = LinkedHashMap()) {
    val names get() = values.keys
    operator fun get(name: String): IntArray? = values[name]
    operator fun set(name: String, numbers: IntArray) { values[name] = numbers }
    fun remove(name: String) { values.remove(name) }
    fun number(name: String, or: Int) = values[name]?.firstOrNull() ?: or
    fun copy() = Saved(values.mapValuesTo(LinkedHashMap()) { it.value.copyOf() })

    fun write() = buildString { for ((name, v) in values) append(name).append('=').append(v.joinToString(",")).append('\n') }
    companion object {
        /** Throws [IllegalArgumentException] if the text is damaged. */
        fun read(lines: List<String>) = Saved().also { s ->
            for (l in lines) {
                val at = l.indexOf('='); require(at > 0) { l }
                s[l.substring(0, at)] = if (at == l.length - 1) IntArray(0) else l.substring(at + 1).split(',').map { it.toInt() }.toIntArray()
            }
        }
    }
}

/** Goes through the fields of something that is saved, and either writes or reads them: so both ways have one list. */
class Exchange(val saved: Saved, val reading: Boolean) {
    fun number(name: String, p: KMutableProperty0<Int>, range: IntRange = Int.MIN_VALUE..Int.MAX_VALUE) {
        if (!reading) saved[name] = intArrayOf(p.get()) else saved[name]?.firstOrNull()?.let { require(it in range) { "$name $it" }; p.set(it) }
    }
    fun flag(name: String, p: KMutableProperty0<Boolean>) {
        if (!reading) saved[name] = intArrayOf(if (p.get()) 1 else 0) else saved[name]?.firstOrNull()?.let { p.set(it != 0) }
    }
    fun list(name: String, of: IntArray, range: IntRange = Int.MIN_VALUE..Int.MAX_VALUE) {
        if (!reading) { saved[name] = of.copyOf(); return }
        val v = saved[name] ?: return
        for (i in 0 until minOf(v.size, of.size)) { require(v[i] in range) { "$name ${v[i]}" }; of[i] = v[i] }
    }
    fun list(name: String, of: ByteArray) { val v = IntArray(of.size) { of[it].toInt() }; list(name, v, -128..127); if (reading) for (i in v.indices) of[i] = v[i].toByte() }
    /** One of [of] at the place [at], the others are not saved. */
    fun one(name: String, of: IntArray, at: Int, range: IntRange) { val v = intArrayOf(of[at]); list(name, v, range); of[at] = v[0] }
}
