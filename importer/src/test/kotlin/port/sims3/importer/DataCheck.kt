package port.sims3.importer

import port.sims3.core.*
import java.io.File

/** Lays the tables out as the original keeps them: every field in its own array, in the order of DataDump. */
internal fun compareData(dir: File, archive: Archive) = compare(dir, "data") { expected ->
    val d = readGameData(archive)
    fun one(v: Any): String = when (v) {
        is IntArray -> v.joinToString(",", "[", "]"); is List<*> -> v.joinToString(",", "[", "]") { one(it!!) }; else -> v.toString()
    }
    val all = ArrayList<Any>()
    fun <T> each(list: List<T>, vararg fields: (T) -> Any) { for (f in fields) all.add(list.map(f)) }
    each(d.skills, { it.name }, { it.tools.map { t -> t.item } }, { it.tools.map { t -> t.uses } }, { it.gains }, { it.ingredients }, { it.levels })
    each(d.careers, { it.name }, { it.icon }, { it.place }, { it.boss }, { it.mishaps[0] }, { it.mishaps[1] }, { it.praise }, { it.praiseAtTop },
        { it.positions.map { p -> p.name } }, { it.positions.map { p -> p.pay } }, { it.positions.map { p -> p.flags } }, { it.positions.map { p -> p.from } },
        { it.positions.map { p -> p.to } }, { it.positions.map { p -> p.requirements.flatMap { r -> listOf(r.kind, r.amount) } } })
    all += d.characters.size; each(d.characters, { it.name }, { it.about }, { it.picture }, { it.mask })
    each(d.wishes, { it.text }, { it.mask })
    all += d.needs.size; each(d.needs, { it.name }, { it.atStart }, { it.change }, { it.bit }, { it.low }, { it.whenLow }, { it.whenHigh })
    all += d.moods.size
    each(d.moods, { it.name }, { it.lasts }, { it.blockedBy }, { it.kind }, { it.causes.map { c -> c.of } }, { it.causes.map { c -> c.by } }, { it.effects.map { c -> c.of } },
        { it.effects.map { c -> c.by } }, { it.relief.map { c -> c.of } }, { it.relief.map { c -> c.by } })
    each(d.traits, { it.name }, { it.opposite })
    all += d.relationScales
    each(d.relations, { it.name }, { it.flags }, { it.news }, { it.about }, { it.turns.map { t -> t.to } }, { it.turns.map { t -> t.scale } }, { it.turns.map { t -> t.limit } })
    all += d.people.size
    each(d.people, { it.name }, { it.character }, { it.look.values }, { it.home }, { it.flags }, { it.group }, { it.career }, { it.position }, { it.traits }, { it.favours })
    all += 0; all += "[]"; all += d.talkMoods
    all += d.actions.size
    each(d.actions, { it.name }, { it.label }, { it.flags }, { it.place }, { it.steps }, { it.outcomes.map { o -> o.talkMood } }, { it.outcomes.map { o -> o.trait } },
        { it.outcomes.map { o -> o.relations } }, { it.outcomes.map { o -> o.conditions } }, { it.outcomes.map { o -> o.friendship } }, { it.outcomes.map { o -> o.love } },
        { it.outcomes.map { o -> o.newTalkMood } }, { it.outcomes.map { o -> o.talkMoodBy } }, { it.outcomes.map { o -> o.reply } })
    each(d.events, { it.question }, { it.yesChance }, { it.noChance })
    for (i in 0..3) each(d.events, { it.endings[i].effect }, { it.endings[i].text })
    each(d.favours, { it.request }, { it.thanks }, { it.action }, { it.item }, { it.money }, { it.moods })
    all.mapIndexed { i, v -> expected.getOrElse(i) { "? ?" }.split(' ').take(2).joinToString(" ") + " " + one(v) }
}
