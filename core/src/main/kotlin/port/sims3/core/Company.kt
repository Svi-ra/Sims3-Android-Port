package port.sims3.core

import kotlin.math.abs

/**
 * People among others: what they want when nobody tells them, whom they talk to and how they answer, who comes and who leaves.
 * Belongs to the [Deeds] of a place, which carries out what is decided here.
 */
class Company(private val deeds: Deeds, private val texts: Texts, private val random: Random, private val news: News, private val errands: Errands) {
    private val game = deeds.game; private val scene = deeds.scene; private val data = game.data; private val house = deeds.house
    private val atHouse get() = game.place == Game.Place.HOUSE
    private fun chance() = random.range(0, 99)
    private fun flags(action: Int) = data.actions[action].flags
    private fun ofTwo(action: Int) = flags(action) and Action.OF_TWO != 0
    /** The person that the task is about, if still here. */
    private fun other(who: Walker) = (who.target as? Walker)?.takeIf { !it.gone }
    private fun find(person: Int) = scene.people.firstOrNull { it.id == person }

    /** The thing or person whose menu the player looks at. */
    var asked: SceneObject? = null
    /** The player does something without being told. */
    var ownWill = true
    /** For how long the player was told nothing. */
    private var idle = 0
    fun told() { idle = 0; scene.hero?.wants = 0 }

    // talks

    private fun pair(a: Walker, b: Walker) { for ((x, y) in listOf(a to b, b to a)) { x.partner = y.id; x.rests = -1; x.wants = x.wants or TALK } }
    fun part(who: Walker) {
        for (w in listOf(find(who.partner), who)) if (w != null) { w.wants = w.wants and TALK.inv(); w.partner = -1; w.talked = 0; w.rests = 0 }
    }
    fun passes(who: Walker, ms: Int) {
        if (who.partner != -1) { who.talked += ms; if (who.talked > 20000) part(who) }
        else if (who.rests >= 0) { who.rests += ms; if (who.rests > 20000) who.rests = -1 }
    }
    /** The player begins something with somebody: they are together now. */
    fun begun(who: Walker, action: Int, target: SceneObject?) { val o = (target as? Walker)?.takeIf { !it.gone }; if (who.id == 0 && o != null && ofTwo(action)) pair(who, o) }
    /** The player has turned to something else: those who waited are free. */
    fun leaveOthers(target: SceneObject?) {
        val now = scene.hero?.let(::other)
        for (p in scene.people) if (p !== scene.hero && target != null && target !== p && p.wants and TALK != 0 && (p.partner == 0 || now != null && p.partner == now.id)) part(p)
    }

    /** Waits until the other one can listen. */
    fun waits(who: Walker) {
        val o = other(who) ?: return who.fail()
        if (who.task.action != CALL && abs(o.x - who.x) + abs(o.y - who.y) > 1 shl 19 || who.since > 4000) return who.fail()
        if (deeds.resting(o)) { deeds.begin(o, LISTEN, who); who.next() }
    }
    fun listens(who: Walker) {
        val o = other(who)
        if (o == null || deeds.resting(o)) return who.next()
        if (!o.marked(SceneObject.SMELLS)) return
        if (game.trait(who.id, SLOVEN) != -1) { if (!who.marked(SMELT)) { game.notice(who.id, SLOVEN); who.marks = who.marks or SMELT }; return }
        o.interrupt(); part(who)
        var sign = 0
        if (game.trait(who.id, NEAT) != -1 || chance() > 50) { sign = DISGUST; game.notice(who.id, NEAT); game.changeFeelings(who.id, -1, -1) }
        deeds.begin(who, 14, o, sign)
    }
    /** Two people in one picture. Returns the pose of the first, or null for the usual one. */
    fun together(who: Walker): Int? {
        val o = other(who) ?: return null
        when (who.task.action) {
            KISS, KISS_LONG -> { val yes = accepts(who, o); o.strike(if (yes) 33 else 35); return if (yes) 36 else 34 }
            FIGHT -> o.strike(27)
            PROPOSE_NIGHT -> if (accepts(who, o)) errands.moment(3, o.id, 941)
        }
        return null
    }
    private fun accepts(who: Walker, o: Walker) = who.id != 0 || game.outcome(o.id, who.task.action)?.let { it.conditions and Outcome.REFUSED == 0 } ?: false
    fun frame(who: Walker, frame: Int) {
        val action = who.task.action
        if (action == FIGHT && frame == 2 && (who.id == 0 || other(who)?.id == 0)) { news.shake(300); if (who.id == 0) game.fights++ }
        if (action == KISS_LONG && who.poseNumber == 36 && frame == (if (who.direction < 2) 2 else 3)) { errands.moment(2, who.target!!.let { (it as Walker).id }, 141); game.kisses++ }
    }

    /** The talk of [who] with [with] has come to its end: the other one answers. */
    fun spoken(who: Walker, with: Walker, action: Int) {
        who.reserve(null); with.reserve(null)
        if (answer(with, action, who)) part(who)
        if (who.id == 0) when (action) { FIGHT -> game.mark(with.id, 4); KISS -> game.mark(with.id, 32); 97 -> game.mark(with.id, 64) }
    }
    /** Returns true if there is nothing more to say. */
    fun answer(who: Walker, action: Int, from: Walker): Boolean {
        val a = game.answer(from.id, who.id, action, who.sleeps)
        if (a.flags and Answer.LOVE != 0) seen(JEALOUS, from, who)
        if (action == 108 || action == 103) { deeds.begin(who, 0); who.wants = who.wants or GO_AWAY }
        else if (a.reply != -1) {
            if (from.id == 0 && a.reply == 13) { if (game.knows(who.id, 17)) game.wishDone(6); game.mark(who.id, 8) }
            deeds.begin(who, a.reply, if (ofTwo(a.reply) || a.reply == Deeds.GO) from else null, a.flags)
            if (a.news != -1) scene.puff(who.x, who.y, a.news, 0)
        }
        return a.flags and Answer.OVER != 0
    }

    // what others see

    /** [who] does [what] with [target] before the eyes of everybody. */
    fun seen(what: Int, who: Walker, target: SceneObject?) {
        val f = flags(what)
        if (what == BROUGHT_IN) game.mark(0, Game.INVITED)
        for (p in scene.people) {
            if (p.id == 0 || p === who || p === target || f and AT_HOME != 0 && game.home(p.id) != house) continue
            if (reacts(p, what, who, target) && f and ONLY_ONE != 0) return
        }
    }
    private fun reacts(who: Walker, what: Int, by: Walker, target: SceneObject?): Boolean {
        if (who.sleeps || what == JEALOUS && data.people[who.id].partner != (target as Walker).id) return false
        val a = game.answer(by.id, who.id, what, false)
        if (a.reply == -1) return false
        who.interrupt()
        deeds.ask(who, a.reply, if (a.flags and Answer.AT_TARGET != 0) target else by)
        who.marks = who.marks or REACTED
        return true
    }

    // what they want

    /** Called when the person has done nothing for a while. */
    fun think(who: Walker) {
        val wants = who.wants
        if (wants and (GO_AWAY or TO_WORK) != 0) return deeds.begin(who, Walker.WORK, scene.anyOfType(WAY_OUT))
        val me = who.id == 0
        if (asked != null && (asked === who || me)) return
        if (!me && who.rests == -1 && decide(who) || game.place == Game.Place.TOWN) return
        if (wants and ALL_THINGS != 0) {
            for (bit in THINGS) if (wants and bit != 0) {
                val thing = scene.useful(bit, true) ?: continue
                deeds.begin(who, thing.of.actions.first(), thing)
                who.wants = who.wants and bit.inv()
                return
            }
            return
        }
        if (me && who.rests == -1 && ownWill) { decide(who); who.wants = who.wants or game.wantedThings }
    }
    /** Returns true if the person has found something to do with others. */
    private fun decide(who: Walker): Boolean {
        val me = who.id == 0
        var with = if (who.partner == -1) null else find(who.partner)?.takeIf { canTalk(who, it) }
        if (atHouse) {
            var free = true
            if (game.home(who.id) != house && !game.marked(who.id, Game.INVITED) && (!me || ownWill)) {
                if (who.wants and KNOCKED == 0) {
                    val door = scene.any(ObjectType.KIND_DOOR)
                    if (door != null) { deeds.begin(who, Deeds.KNOCK, door); who.wants = who.wants or KNOCKED; return true }
                    free = false
                } else {
                    // waits at the door, but not for ever
                    if (!me) { if (who.since > 30000) who.wants = who.wants or GO_AWAY } else who.wants = who.wants and KNOCKED.inv()
                    return true
                }
            }
            if (free) who.wants = who.wants and KNOCKED.inv()
        }
        if (with == null) {
            if (chance() < 85) return false
            val all = scene.people; val start = random.range(0, all.size - 1)
            with = all.indices.firstNotNullOfOrNull { i -> all[(start + i) % all.size].takeIf { canTalk(who, it) } }
        }
        if (with == null) return false
        // of others too the feelings of the player decide
        val feeling = game.feelingStrength
        val limits = if (feeling < -50 * ONE) SAD else if (feeling > 75 * ONE) HAPPY else if (feeling > 40 * ONE) GLAD else CALM
        val c = chance()
        val i = limits.indexOfFirst { c <= it }
        if (i != -1) deeds.begin(who, OPENINGS[i], with)
        return true
    }
    private fun canTalk(who: Walker, with: Walker) = with !== who && with !== asked && !(with.id == 0 && (asked != null || deeds.absorbed)) && !with.sleeps &&
        (with.partner == -1 || with.partner == who.id) && !with.marked(REACTED) && (!with.marked(SceneObject.SMELLS) || game.trait(who.id, SLOVEN) != -1)

    // who comes and who leaves

    private val room get() = scene.objects.count { it is Walker } < MOST_PEOPLE
    /** Somebody comes; [at] tells where. */
    private fun put(person: Int, x: Int, y: Int, direction: Int) = scene.putPerson(person, data.people[person].look, 1, x, y, direction).also { it.life = deeds; errands.dress(it) }
    /** Beside a thing, or nobody if there is no place. */
    private fun putBeside(person: Int, thing: SceneObject?): Walker? {
        val (x, y) = thing?.standing(scene.grid) ?: return null
        return put(person, x, y, 0)
    }
    private fun wander(who: Walker): Boolean {
        val to = scene.somewhere() ?: return false
        if (to.nearestSpot(scene.grid, who.x, who.y, true) { x, y -> scene.people.any { Grid.cell(it.x) == x && Grid.cell(it.y) == y } } == -1) return false
        deeds.begin(who, Deeds.GO, to); return true
    }

    /** Somebody who may come to the player today, or -1. */
    private var visitor = -1
    private var visitChance = 0
    /** The time until the people of the place are looked at. */
    var pause = 0; private set
    private fun chooseVisitor(): Int {
        if (!room) return -1
        val likely = (1 until data.people.size).filter { game.home(it) != 0 }.flatMap { p -> List(WEIGHTS[game.relations[p]] ?: 0) { p } }
        return if (likely.isEmpty()) -1 else likely[random.range(0, likely.size - 1)]
    }
    /** Those who live here are at home when the player comes; [inside]: the player appears in the house. */
    fun fillHouse(inside: Boolean) {
        val rooms = scene.entrances.filter { it.type == INSIDE }; val street = scene.entrances.firstOrNull { it.type == STREET }
        var next = 0
        for (p in 1 until data.people.size) {
            val time = if (game.home(p) == house) game.workTime(p) else 0
            if (time and Game.FREE == 0) continue
            if (!room) break
            // when all the rooms have somebody, one more stays away and the next is in the first room again
            val at = (if (inside) street else rooms.getOrNull(next).also { next = if (it == null) 0 else next + 1 }) ?: continue
            val who = put(p, Grid.middle(at.x), Grid.middle(at.y), at.direction)
            if (time and Game.NIGHT != 0 && chance() < 30) goToBed(who)
        }
        visitor = if (house == 0) chooseVisitor() else -1
        visitChance = 5
        if (house == 0) game.firstVisits()
    }
    fun goToBed(who: Walker) {
        var bed: SceneObject? = null; var sofa: SceneObject? = null
        for (o in scene.arranged()) if (o.of.kind == BED) { if (who.reserve(o)) { bed = o; break } } else if (o.of.kind == SOFA && o.unused) sofa = o
        val at = bed ?: sofa
        if (at != null) { who.lieIn(at); if (who.id == 0) errands.watch(at); deeds.begin(who, NAP, at) } else if (who.id == 0) deeds.begin(who, FALL_ASLEEP)
    }
    /** After the player has fallen asleep: others have left, or stand as they came. */
    fun afterFaint() { for (p in scene.people) if (p.id != 0) { if (atHouse && game.home(p.id) != 0) p.remove() else deeds.begin(p, 0) } }
    /** Those who like the work of the district, and others. */
    fun fillDistrict() {
        val bit = DISTRICTS[if (game.place == Game.Place.BUILDING) game.map else -1] ?: return
        val came = IntArray(3); var many = 0
        fun come(person: Int) {
            if (person in came) return
            val who = putBeside(person, scene.somewhere()) ?: return
            came[many++] = person; wander(who)
        }
        for (p in 1 until data.people.size) { if (!room || many >= 3) break; if (data.people[p].flags and bit != 0) come(p) }
        for (p in 1 until data.people.size) { if (!room || many >= 3) break; come(random.range(1, data.people.size - 1)) }
    }
    /** The street before the house of somebody whom the player has met in the town. */
    fun meetInStreet(person: Int): Walker? { val at = scene.objects.firstOrNull { it.type == STREET } ?: return null; return put(person, at.x, at.y - (1 shl 19), 1) }

    /** The one whom the player has met is still there when the player is back in the town. */
    fun back(person: Int, x: Int, y: Int) { put(person, x, y, 0) }

    fun advance(ms: Int) {
        pause += ms
        when (game.place) {
            Game.Place.TOWN -> if (pause > 5000) { pause = 0; town() }
            Game.Place.HOUSE -> { if (pause > (if (game.hurry) 1500 else 3000)) { pause = 0; if (!lookAtHouse()) return }; own(ms) }
            Game.Place.BUILDING -> { if (pause > (if (game.hurry) 2500 else 5000)) { pause = 0; lookAtDistrict() }; own(ms) }
        }
    }
    /** The player who was told nothing for long does what is needed. */
    private fun own(ms: Int) {
        val me = scene.hero ?: return
        if (!ownWill) { me.wants = 0; return }
        if (idle <= 20000) { idle += ms; return }
        if (deeds.resting(me)) me.wants = me.wants or game.wantedThings or if (atHouse && house != 0 && !game.marked(0, Game.INVITED)) TALK else 0
    }
    private fun town() {
        val person = random.range(1, data.people.size - 1); val home = game.home(person)
        val who = find(person) ?: if (home != -1) putBeside(person, scene.anyOfType(houseType(home))) else null
        if (who != null && deeds.resting(who)) wander(who)
    }
    /** Returns false if the visitor has turned out to be here already. */
    private fun lookAtHouse(): Boolean {
        if (visitor != -1 && game.minutes - game.visitsFrom >= 49 * 60 && Game.between(game.minuteOfDay, 360, 1260)) {
            if (!room) visitor = -1
            else if (find(visitor) != null) { visitor = chooseVisitor(); return false }
            else if (chance() < visitChance) { putBeside(visitor, scene.anyOfType(WAY_OUT))?.let { it.wants = it.wants or TALK }; visitor = -1 }
            else visitChance += if (game.worksToday) 2 else 10
        }
        for (p in 1 until data.people.size) {
            val time = game.workTime(p); val who = find(p); val here = game.home(p) == house
            if (who != null) {
                if (time and (Game.SOON or Game.LATE or Game.MISSED) != 0) who.wants = who.wants or TO_WORK
                if (time and Game.NIGHT != 0) who.wants = who.wants or if (here) BEDS else GO_AWAY
            } else if (time and Game.FREE != 0 && here && room) putBeside(p, scene.anyOfType(WAY_OUT) ?: scene.anyOfType(STREET) ?: scene.any(SOFA))
        }
        for (who in scene.people.drop(1)) {
            if (!deeds.resting(who) || !who.unused) continue
            var wants = 0
            for ((bit, often) in WISHES) if (chance() < often) wants = wants or bit
            if (game.home(who.id) != house) wants = wants and BEDS.inv()
            who.wants = who.wants or wants
        }
        return true
    }
    private fun lookAtDistrict() {
        WISH_TO_BE[game.map]?.let { game.wishDone(it) }
        val last = data.people.size - 1
        if (game.map == STREETSIDE && scene.people.size <= 2) {
            var tried = false
            repeat(4) {
                val p = random.range(1, last)
                if (game.home(p) == -1) return@repeat
                val who = find(p); val time = game.workTime(p)
                if (who != null) {
                    if (time and (Game.SOON or Game.LATE or Game.MISSED) != 0) who.wants = who.wants or TO_WORK
                    if (time and Game.NIGHT != 0) who.wants = who.wants or GO_AWAY
                } else if (time and Game.FREE != 0 && time and Game.NIGHT == 0 && room && !tried) {
                    tried = true
                    if (chance() < 50) putBeside(p, scene.anyOfType(STREET))?.let { it.wants = it.wants or TALK }
                }
            }
            return
        }
        for (i in 1..last) {
            if (!room) break
            val p = random.range(1, last)
            if (find(p) != null) continue
            wander(putBeside(p, scene.somewhere()) ?: continue)
            break
        }
        for (who in scene.people.drop(1)) {
            if (!deeds.resting(who)) continue
            if (chance() < 10) who.wants = who.wants or TALK else if (chance() < 60) wander(who)
        }
    }

    /** What a house is on the map of the town. */
    var houseType: (Int) -> Int = { -1 }

    // the telephone

    /** People whom the player can call. */
    fun known() = (1 until data.people.size).filter { game.relations[it] != 0 && (game.home(it) != house) }
    fun phone(action: Int, person: Int) {
        val here = find(person) != null
        if (action == INVITE) {
            val text = if (here) 498 else if (room && game.canCome(person)) {
                scene.anyOfType(WAY_OUT)?.let { val who = put(person, it.x, it.y, it.direction); who.wants = who.wants or TALK }
                497
            } else 515
            news.message(texts[text], 31)
            if (text == 497) game.wishDone(17)
        } else if (action == CHAT) {
            if (here) news.message(texts[498], 30)
            else if (data.relations[game.relations[person]].flags and Relation.FRIEND != 0) game.changeNeed(Game.COMPANY, 20 * ONE)
        }
    }

    // the menu

    /** What the player can do with a person now. */
    fun choices(who: Walker): List<Int> {
        val p = who.id
        game.talkTo(p)
        if (game.place == Game.Place.TOWN) return listOf(VISIT)
        val home = game.home(p); val asleep = who.sleeps; val me = scene.hero!!
        val career = game.careers[0]; val relation = game.relations[p]
        return data.actions.indices.filter { a ->
            val f = flags(a); val name = data.actions[a].name
            if (f and Action.OF_TWO == 0 || (f and 4 != 0) != asleep || name == Ui.EMPTY || name == 39 && !atHouse) return@filter false
            val greeted = game.marked(p, Game.INVITED)
            var yes = if (f and 0xF000000 != 0) f and game.characterFlag != 0 else if (f and 8 != 0) !greeted else f and 16 == 0 || greeted
            yes = yes && game.outcome(p, a) != null
            if (f and 0x4000 != 0) yes = yes && career != -1 && data.careers[career].boss == p
            if (f and 0x8000 != 0) yes = yes && career != -1 && game.careers[p] == career
            yes = yes && when (f and 0x30000) { 0x30000 -> game.marked(p, Game.AT_PLAYERS); 0x10000 -> house == 0 && home != 0; 0x20000 -> house != 0 && home == house; else -> true }
            if (f and 0x800000 != 0) yes = yes && game.favourReady(p, a)
            fun skilled(skill: Int) = game.skills[skill] >= 2 * ONE && relation > 0
            yes && when (a) {
                104 -> game.positions[0] < data.careers[career].positions.size - 1
                102 -> (0 until data.people.size).none { game.marked(it, Game.AT_PLAYERS) }
                103 -> relation != Game.MARRIED
                90 -> Game.MARRIED !in game.relations
                CALL -> abs(who.x - me.x) + abs(who.y - me.y) > 4 shl 19
                163 -> skilled(0); 164 -> skilled(2); 165 -> skilled(1); 166 -> skilled(3)
                else -> true
            }
        }
    }

    /** For comparing, as [Game.print]. */
    fun print() = "v$visitor,$pause,$idle,${game.printTalks()}"

    companion object {
        private const val ONE = 65536
        /** Bits of [Walker.wants]; the others are those of [ObjectType.uses]. */
        const val TO_WORK = 1; const val BEDS = 4; const val TALK = 32; const val GO_AWAY = 0x100; const val KNOCKED = 0x200
        private const val ALL_THINGS = 0x5E
        private val THINGS = intArrayOf(2, 8, 16, 4, 64)
        private val WISHES = listOf(2 to 50, 8 to 25, 64 to 50, 16 to 25, TALK to 60, 128 to 40, BEDS to 15)
        /** Actions. */
        const val LISTEN = 2; const val FALL_ASLEEP = 6; const val KISS = 87; const val KISS_LONG = 88; const val PROPOSE_NIGHT = 89; const val FIGHT = 98; const val CALL = 99
        const val NAP = 129; const val CHAT = 143; const val INVITE = 144; const val VISIT = 171
        /** Not begun by anybody but noticed by others. */
        const val BROUGHT_IN = 23; const val JEALOUS = 25
        /** Flags of actions that others see: only for those who live here; only one of them does something. */
        private const val AT_HOME = 0x20000; private const val ONLY_ONE = 0x400000
        private const val SLOVEN = 12; private const val NEAT = 13; private const val DISGUST = 34
        private const val REACTED = 8; private const val SMELT = 0x40000
        /** Greeting, joke and quarrel; the limits are for them. */
        private val OPENINGS = intArrayOf(69, 81, 95)
        private val CALM = intArrayOf(65, 90, 100); private val SAD = intArrayOf(20, 30, 100); private val HAPPY = intArrayOf(10, 99, 100); private val GLAD = intArrayOf(30, 90, 100)
        /** As many as the original has pictures for. */
        const val MOST_PEOPLE = 6
        private const val INSIDE = 2; private const val STREET = 3; private const val WAY_OUT = 4
        private const val BED = 4; private const val SOFA = 8
        /** How often friends come, by relations. */
        private val WEIGHTS = mapOf(5 to 1, 6 to 3, 7 to 5, 8 to 7, 9 to 9, 10 to 11)
        private val DISTRICTS = mapOf(79 to 8, 80 to 16, 81 to 32, 82 to 64)
        const val STREETSIDE = 84
        private val WISH_TO_BE = mapOf(79 to 0, 81 to 1, 80 to 30, 82 to 41)
    }
}

/** What a person does after something was said or done. [flags] are also the number of the sign over the head, [news] is a picture or -1. */
class Answer(val flags: Int, val reply: Int, val news: Int) {
    companion object { /** The talk is over. */ const val OVER = 0x20; const val LOVE = 0x40; /** The answer is for the target of what was done. */ const val AT_TARGET = 0x2000 }
}
