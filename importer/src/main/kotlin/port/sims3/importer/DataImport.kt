package port.sims3.importer

import port.sims3.core.*
import port.sims3.core.Character

/** simsdata.bin */
fun readGameData(archive: Archive): GameData {
    val r = Reader(archive.read("simsdata.bin")); val codes = codeTables.getValue("data")
    fun code() = codes[r.i16()]
    fun time() = r.i16().let { it % 100 + it / 100 * 60 }
    fun <T> list(read: () -> T) = List(r.i8()) { read() }
    val skills = list { Skill(code(), List(2) { Tool(code(), r.i8()) }, IntArray(3) { code() }, IntArray(5) { r.i32() }, IntArray(6) { code() }) }
    val careers = list {
        Career(code(), code(), code(), r.i8(), IntArray(2) { code() }, code(), code(),
            list { Position(code(), r.i16(), r.i16(), time(), time(), List(3) { Requirement(code(), r.i8()) }) })
    }
    val characters = list { Character(code(), code(), code(), r.i16()) }
    val wishes = list { Wish(code(), r.i16()) }
    val needs = list { Need(code(), r.i32(), r.i32(), r.i16(), r.i32(), code(), code()) }
    val moods = list { Mood(code(), r.i32(), r.i8(), r.i8(), list { Change(r.i8(), r.i32()) }, list { Change(code(), r.i8()) }, list { Change(r.i8(), r.i32()) }) }
    val traits = list { Trait(code(), r.i8()) }
    val scales = r.i8()
    val relations = list { Relation(code(), r.i8(), code(), code(), List(r.u8()) { Turn(r.i8(), r.i8(), r.i16()) }) }
    val people = list {
        Person(code(), r.i8(), Look(IntArray(Look.SIZE) { r.i8() }), code(), r.i8(), r.i8(), r.i8(), r.i8(), list { r.i8() }.toIntArray(), list { r.i8() }.toIntArray())
    }
    check(r.i8() == 0) { "the original has a table here that is empty and never used" }
    val talkMoods = list { code() }.toIntArray()
    val actions = ArrayList<Action>()
    repeat(r.i16()) {
        val name = code(); val label = code(); val flags = r.i32(); val place = code()
        val outcomes = list {
            Outcome(r.i8(), r.i8(), r.i32().let { if (it and 1 != 0) it.inv() else it }, r.i16(), r.i8(), r.i8(), r.i8(), r.i8(), r.i16())
        }
        val count = r.i8()
        actions += Action(name, label, flags, place, outcomes, if (flags and Action.COMMON_STEPS != 0) actions[Action.COMMON].steps else IntArray(count) { r.i8() })
    }
    val events = list { WorkEvent(code(), r.i8(), r.i8(), List(4) { Ending(r.i8(), code()) }) }
    val favours = list { Favour(code(), code(), r.i16(), code(), r.i16(), list { r.i16() }.toIntArray()) }
    r.end()
    return GameData(skills, careers, characters, wishes, needs, moods, traits, scales, relations, people, talkMoods, actions, events, favours)
}
