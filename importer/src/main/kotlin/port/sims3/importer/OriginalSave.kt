package port.sims3.importer

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import port.sims3.core.*

/** Records of the original: the settings and three lives. The layout is written once, [Record] either reads or writes by it. */
class OriginalSave(private val data: GameData, private val items: Int) {
    private class Record(val saved: Saved, private val input: DataInputStream?, private val output: DataOutputStream?) {
        fun one(size: Int, value: Int): Int = if (input != null) when (size) { 1 -> input.readByte().toInt(); 2 -> input.readShort().toInt(); else -> input.readInt() }
            else { when (size) { 1 -> output!!.writeByte(value); 2 -> output!!.writeShort(value); else -> output!!.writeInt(value) }; value }
        /** Numbers of [size] bytes; what a life does not have is written as [none]. */
        fun list(name: String, many: Int, size: Int, none: Int = 0) { val v = saved[name]; saved[name] = IntArray(many) { one(size, v?.getOrNull(it) ?: none) } }
        fun number(name: String, size: Int = 4) = list(name, 1, size)
        /** Lists that lie row by row: one number of each. */
        fun rows(many: Int, vararg columns: Triple<String, Int, Int>) {
            val v = columns.map { (name, _, none) -> IntArray(many) { i -> saved[name]?.getOrNull(i) ?: none } }
            for (i in 0 until many) for ((c, column) in columns.withIndex()) v[c][i] = one(column.second, v[c][i])
            for ((c, column) in columns.withIndex()) saved[column.first] = v[c]
        }
    }

    private fun life(r: Record) {
        require(r.one(4, VERSION) == VERSION) { "version" }
        val s = r.saved
        val bits = r.one(4, s["lessons"]?.fold(0) { a, n -> a or (1 shl n) } ?: 0); s["lessons"] = (0..31).filter { bits ushr it and 1 != 0 }.toIntArray()
        r.list("look", Look.SIZE, 1); r.list("traits", 5, 1, -1)
        for (n in listOf("fraction", "minutes", "money", "spent")) r.number(n)
        val sums = s["sums"] ?: IntArray(4); for (i in intArrayOf(1, 2, 0, 3)) sums[i] = r.one(4, sums[i]); s["sums"] = sums
        r.list("bag", items, 1); r.list("skills", data.skills.size, 4)
        r.number("career", 1); r.number("position", 1); r.number("firstDay", 1); r.number("daysWorked", 2); r.number("timesLate", 2); r.list("reached", data.careers.size, 1)
        r.number("character", 1); r.number("wish", 1); r.number("wishTime"); r.list("keptWishes", 4, 1, -1); r.number("wishesDone")
        r.number("dreamCameTrue", 1); r.number("wentOn", 1); r.list("played", 10, 4, -1)
        repeat(10) { r.one(4, -1) } // never used by the original
        r.number("visits"); r.list("needs", data.needs.size, 4)
        r.rows(6, Triple("moods", 2, -1), Triple("moodTime", 4, 0))
        val people = data.people.size
        val relations = s["relations"] ?: IntArray(people); val marks = s["marks"] ?: IntArray(people)
        for (p in 1 until people) {
            relations[p] = r.one(1, relations[p]); marks[p] = r.one(2, marks[p])
            r.list("scales.$p", data.relationScales, 4); r.list("known.$p", data.people[p].traits.size, 1)
        }
        s["relations"] = relations; s["marks"] = marks
        things(r)
        r.rows(data.favours.size, Triple("favourBy", 1, -1), Triple("favourAt", 4, -1))
        r.number("rewarded", 1)
        for (i in data.skills.indices) r.list("worn.$i", 2, 4)
        for (n in listOf("gamesInRow", "gamesWon", "spentOnFurniture", "spentOnTools")) r.number(n)
        r.list("sold", 4, 4)
        for (n in listOf("kisses", "fights", "promotions", "dismissals", "postersRead", "timesWashed", "timesFainted")) r.number(n)
        home(r)
    }
    /** State of things: the place and the number, the state, the minute. There is room for a hundred. */
    private fun things(r: Record) {
        val v = r.saved["things"] ?: IntArray(0); val all = ArrayList<Int>()
        for (i in 0 until 100) {
            val has = i * 3 < v.size
            val key = r.one(2, if (has) v[i * 3] else -1); val state = r.one(4, if (has) v[i * 3 + 1] else 0); val at = r.one(4, if (has) v[i * 3 + 2] else 0)
            if (key != -1) { all += key; all += state; all += at }
        }
        r.saved["things"] = all.toIntArray()
    }
    private fun home(r: Record) {
        val v = r.saved["home"] ?: IntArray(0); val all = ArrayList<Int>()
        for (i in 0 until 200) {
            val at = (0 until v.size / 5).firstOrNull { v[it * 5] == i }
            fun of(n: Int, none: Int) = if (at == null) none else v[at * 5 + n]
            val type = r.one(2, of(1, -1)); val x = r.one(1, of(2, 0)); val y = r.one(1, of(3, 0)); val direction = r.one(1, of(4, 0))
            if (type != -1) all += listOf(i, type, x, y, direction)
        }
        r.saved["home"] = all.toIntArray()
    }

    /** One life; [IllegalArgumentException] or an EOFException if it is not one. */
    fun read(bytes: ByteArray) = Saved().also { life(Record(it, DataInputStream(ByteArrayInputStream(bytes)), null)) }
    fun write(saved: Saved): ByteArray { val out = ByteArrayOutputStream(); life(Record(saved.copy(), null, DataOutputStream(out))); return out.toByteArray() }
    /** A record of the store holds parts: a number, two bytes of length, the bytes. The game keeps all in the part 0 of the records: settings, then lives. */
    fun part(record: ByteArray, number: Int = 0): ByteArray? {
        var at = 0
        while (at + 3 <= record.size) {
            val size = (record[at + 1].toInt() and 255 shl 8) or (record[at + 2].toInt() and 255)
            if (record[at].toInt() == number) { require(at + 3 + size <= record.size) { "cut off" }; return record.copyOfRange(at + 3, at + 3 + size) }
            at += 3 + size
        }
        return null
    }
    /** The whole store of the original, its settings and up to three lives, as the file of the own program. */
    fun convert(records: List<ByteArray>): String {
        val settings = Settings(); val slots = List(3) { Slot() }
        DataInputStream(ByteArrayInputStream(requireNotNull(part(records[0])))).run {
            require(readInt() == VERSION && readInt() == slots.size) { "version" }
            for (s in intArrayOf(Settings.VIBRATION, 937, 142, 780)) settings.switches[s] = readBoolean()
            settings.wishesGiven = readLong(); settings.wishesDone = readLong(); settings.language = readByte().toInt()
            for (s in slots) { s.name = String(CharArray(8) { readChar() }).trim(); s.used = readBoolean(); if (s.name.isEmpty()) { s.name = "A"; s.used = false } }
        }
        for ((i, s) in slots.withIndex()) if (s.used) {
            val life = read(requireNotNull(records.getOrNull(i + 1)?.let { r -> part(r) }) { "no life" }); s.life = life; s.look = Look(life["look"]!!); s.show(life)
        }
        return Stored.write(settings, slots)
    }
    private companion object { const val VERSION = 5 }
}
