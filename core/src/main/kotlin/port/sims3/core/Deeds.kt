package port.sims3.core

import kotlin.math.abs

/** What the steps of actions ask of the screens and of other people. A minigame ends with [Walker.next] of the player. */
interface Errands {
    /** By number: painting, fashion, music, sport. */
    fun minigame(number: Int, at: SceneObject?) {}
    fun shop(type: Int) {}
    fun catalogue() {}
    fun job(career: Int, position: Int) {}
    fun quitJob() {}
    /** A picture of two to remember. */
    fun moment(number: Int, person: Int, text: Int) {}
    /** Gives somebody who has come the clothes. */
    fun dress(who: Walker) {}
    fun poster() {}
    /** One of the scenes to remember, from 1. */
    fun memory(number: Int) {}
    /** A door or another person's house on the map; the map itself. */
    fun goInto(place: SceneObject?) {}
    fun town() {}
    /** The player only waits: the hours can go by at once. */
    fun skipTime() {}
    /** The camera shows what the player is busy with. */
    fun watch(at: SceneObject) {}
    /** The player walks through the town, or has stopped. */
    fun strolls(on: Boolean) {}
    fun gathered(item: Int, many: Int) {}
}

/** Keeps the state of things of a place in the game. */
class KeptThings(private val game: Game, private val house: Int, private val news: News) : Keeper {
    override fun load(type: Int, number: Int): Int {
        val state = game.thing(house, number)
        if (type != DISPLAY || state and 0xFFFFFF == 0 || game.place == Game.Place.TOWN || game.place == Game.Place.HOUSE && house == 0) return state
        // others put it in order again after a day
        val since = game.thingKeptAt(house, number)
        return if (since != -1 && game.minutes - since > Game.DAY) state and 0xFFFFFF.inv() else state
    }
    override fun save(o: SceneObject) = game.keepThing(house, o.number, o.toSave)
    override fun spoilt(o: SceneObject, broken: Boolean) = if (broken) news.lesson(9, 931, 932) else news.lesson(10, 901, 902)
    private companion object { const val DISPLAY = 65 }
}

/**
 * What the actions of people do in a place: needs, money, things. Joins the bodies of a [Scene] with the rules of the [Game].
 * [house] is the number of the house, 0 is that of the player. [list] is what stands in the house of the player, wherever the player is:
 * the original writes puddles and plants of the houses of others there too, and so they appear at home.
 */
class Deeds(val game: Game, val scene: Scene, val house: Int, private val list: FurnitureList, private val items: List<Item>, private val recipes: List<Recipe>,
    private val texts: Texts, private val random: Random, private val news: News, private val errands: Errands) : Walker.Life {
    private val data = game.data
    /** Whose house [list] is; the original always writes into that of the player. */
    var listOf = 0
    private val atHouse get() = game.place == Game.Place.HOUSE
    private val hero get() = scene.hero
    /** The kitchen of others, a gym and the like: what the player is busy with, until it is over. */
    private var special: SceneObject? = null
    /** The player cannot be spoken to. */
    val absorbed get() = special != null
    val company = Company(this, texts, random, news, errands)
    /** Whose house the player has come to. */
    var host = -1
    override val now get() = game.minutes

    private fun chance() = random.range(0, 99)

    // to begin and to put off

    fun begin(who: Walker, action: Int, target: SceneObject? = null, p: Int = 0, q: Int = 0) {
        val a = if (action == ON_TOILET && who.figure == Walker.MAN && chance() < 50) AT_TOILET else action
        if (target == null && a == GO) who.reserve(null)
        val of = data.actions[a]
        company.begun(who, a, target)
        who.begin(Task(a, if (of.flags and Action.COMMON_STEPS != 0) data.actions[Action.COMMON].steps else of.steps, of.pose, target, p, q, topicsOf(a)))
    }
    /** Can leave the present task at once. */
    fun free(who: Walker) = resting(who) || who.step == 8 || who.step == Walker.WAIT_FOR_SPOT || who.step == Walker.WALK
    fun resting(who: Walker) = data.actions[who.task.action].flags and Action.CAN_BE_LEFT != 0
    /** The player is told to do something. */
    fun act(action: Int, target: SceneObject?, p: Int = 0, q: Int = 0) { begin(hero!!, action, target, p, q); company.leaveOthers(target) }
    /** Begins now or as soon as the person is free. */
    fun ask(who: Walker, action: Int, target: SceneObject?) { if (free(who)) begin(who, action, target) else who.later = Task(action, NO_STEPS, 0, target) }

    // the moods of the player on the body

    fun moodCame(mood: Int) { when (mood) { 9 -> hero?.smell(true); 6 -> speed(SceneObject.QUICK, true); 4, 5, 7 -> speed(SceneObject.SLOW, true) } }
    fun moodWent(mood: Int) { when (mood) { 9 -> hero?.smell(false); 6 -> speed(SceneObject.QUICK, false); 4, 5, 7 -> speed(SceneObject.SLOW, false) } }
    private fun speed(mark: Int, on: Boolean) { hero?.let { it.marks = if (on) it.marks or mark else it.marks and mark.inv() } }
    fun fellAsleep() { begin(hero!!, 6); errands.skipTime(); game.timesFainted++ }
    fun wishCameTrue() = ask(hero!!, 9, null)
    fun accident() { val who = hero!!; if (!free(who)) who.interrupt(); ask(who, Walker.ACCIDENT, null) }
    /** The player appears in the place. */
    fun enter(who: Walker) { scene.hero = who; for (m in game.moods) if (m != -1) moodCame(m) }

    /** The hours until then go by at once. */
    fun sleepUntil(minute: Int) { game.atWork = hero?.step == LEAVE; game.sleepUntil(minute) }
    /** One tick for things, people and the rules. */
    fun advance(ms: Int, windowOpen: Boolean = false, alive: Boolean = true) {
        things(ms); live(ms, windowOpen); others(ms, alive)
    }
    /** What is in the place moves. */
    fun things(ms: Int) = scene.advance(if (game.hurry) ms * 4 else ms, ms)
    /** The time of the life goes by. */
    fun live(ms: Int, windowOpen: Boolean = false) {
        game.atWork = hero?.step == LEAVE
        game.advance(if (leap != 0) leap * 1000 else if (game.hurry) ms * 16 else ms, ms, hero?.step == DRINK, windowOpen)
        leap = 0
    }
    /** Others come, go and do something, and a minigame has its consequences. */
    fun others(ms: Int, alive: Boolean = true) {
        if (alive) company.advance(ms)
        if (played != -1) { val of = MINIGAMES[played]; played = -1; game.wishDone(of.played); if (wonIt) game.wishDone(of.won) }
    }

    // the steps

    private fun Walker.isHero() = id == 0
    private fun push(who: Walker, need: Int, by: Int) { if (who.isHero()) game.pushNeed(need, by) }
    /** The time goes faster while the player does this. */
    private fun long(who: Walker, yes: Boolean = true) { if (who.isHero()) game.hurry = yes }
    private fun seen(who: Walker, action: Int) { if (who.isHero() && data.actions[action].flags and Action.PRIVATE != 0) company.seen(22, who, who.target) }

    override fun speak(who: Walker, step: Int, task: Task): Int? {
        val a = task.action
        if (a == KNOCK && scene.any(ObjectType.KIND_DOOR)?.marked(SceneObject.ON) == true) return null
        var sign = -1
        if (step == Walker.SAY && who.isHero()) {
            sign = if (who.direction == 3 || who.direction == 0) 749 else 750
            news.sound((if (who.look.male) MAN_SAYS else WOMAN_SAYS)[random.range(0, 2)])
        }
        when (a) { TIDY -> push(who, Game.HYGIENE, -15 * ONE); 15, 16 -> push(who, Game.FUN, 48 * ONE); 17 -> push(who, Game.FUN, 64 * ONE) }
        seen(who, a)
        return sign
    }

    override fun step(who: Walker, step: Int, task: Task) {
        val at = who.target; val me = who.isHero(); val kind = at?.of?.kind ?: -1
        when (step) {
            COOK -> if (me && game.cook(recipes[task.p]) && kind == STOVE) { at!!.change(1); who.beBusy(4, 7500); game.hurry = true } else who.fail()
            CLEAN, REPAIR -> { who.beBusy(4, 7500); game.hurry = true }
            EAT -> {
                if (at!!.marked(SceneObject.BROKEN)) return who.fail()
                push(who, Game.HUNGER, if (me && task.action == DINE) recipes[task.p].food * ONE else if (kind == FRIDGE) 50 * ONE else 100 * ONE)
                long(who)
                if (kind == FRIDGE) at.busy(true)
                who.beBusy(if (who.posture == Walker.SITTING || who.posture == Walker.LYING) 55 else 4, if (kind == FRIDGE) 7000 else 5000)
                seen(who, task.action)
            }
            WASH -> {
                if (at!!.marked(SceneObject.DIRTY)) return who.fail()
                when (kind) {
                    BATH -> { push(who, Game.HYGIENE, 100 * ONE); long(who); if (me) game.timesWashed++; at.change(1); who.hide(15000); seen(who, task.action) }
                    SHOWER -> { at.startSteam(); at.receive(who); long(who); who.beBusy(4, 8000); seen(who, task.action) }
                    SINK -> { long(who); if (!who.marked(SceneObject.SMELLS)) push(who, Game.HYGIENE, 100 * ONE); at.change(1); who.beBusy(4, 8000) }
                }
            }
            RELIEVE -> { push(who, Game.TOILET, 75 * ONE); long(who); who.beBusy(if (task.action == ON_TOILET) 23 else 24, 2000) }
            NAP, SLEEP -> {
                val wakes = game.wakesAt(who.id).let { if (step == NAP) minOf(it, now + 120) else it }
                long(who); push(who, Game.SLEEP, 50 * ONE)
                who.noSign(); who.trail = if (who.direction == 0) 111 else 110
                who.beBusyUntil(15, wakes)
                seen(who, task.action)
            }
            SWITCH_ON -> if (at!!.marked(SceneObject.BROKEN)) who.fail() else { at.switch(true); who.next() }
            SWITCH_OFF -> { at!!.switch(false); who.next() }
            SIT_NEAR -> {
                // a sofa in the same room that is turned another way, from there the television is seen
                val sofa = scene.nearest(8, Grid.cell(at!!.x), Grid.cell(at.y))
                fun room(o: SceneObject) = scene.grid[Grid.cell(o.x), Grid.cell(o.y)] and 15
                if (sofa != null && room(at) == room(sofa) && abs(sofa.direction - at.direction) != 0) begin(who, SIT, sofa) else begin(who, GO, at)
            }
            FIND_SEAT -> {
                fun seat(): SceneObject? { for (i in 0 until 10) scene.useful(SEATS)?.let { return it }; return null }
                val chair = if (COOK in task.steps) (0 until 10).firstNotNullOfOrNull { scene.useful(SEATS)?.takeIf { it.type == CHAIR } } else null
                val found = chair ?: seat() ?: return who.fail()
                who.target = found; who.next()
            }
            READ -> { push(who, Game.FUN, 48 * ONE); long(who); who.beBusy(53, 10000) }
            LEAVE -> if (me) { who.hide(); game.talkTo(-1); errands.skipTime() } else {
                if (scene.people.size == 2 && house == game.home(who.id) && !game.welcome(house)) news.message(texts[507], data.people[who.id].name, 1)
                who.vanish()
            }
            PHONE -> { company.phone(task.action, task.p); who.next() }
            FIND_WORK -> { if (me) { val career = data.careers.indexOfFirst { it.place == at!!.type }; errands.job(career, game.startingPosition(career)) }; who.next() }
            28 -> { if (atHouse && host == game.home(who.id) && house != 0) news.message(texts[503], 420, 1); who.next() }
            PAY -> when {
                task.action == SNACK && kind == FRIDGE && at!!.marked(SceneObject.BROKEN) -> who.fail(true)
                !me -> who.next()
                else -> {
                    val price = priceOf(task.action)
                    if (game.money < price) return who.fail()
                    game.pay(-price, if (task.action == SNACK || task.action == DINE_OUT) Game.Purpose.FOOD else null)
                    scene.showAmount(who.x, who.y, price)
                    who.next()
                }
            }
            LET_IN -> if (me && scene.people.size <= 1 && !game.welcome(house)) who.fail() else who.next()
            BE_IN_MOOD -> if (me && (game.hasMood(12) || game.hasMood(11))) begin(who, if (chance() < 50) 14 else 7, at) else who.next()
            SHOP -> { errands.shop(at!!.type); who.next() }
            CATALOGUE -> { errands.catalogue(); who.next() }
            PLANT -> if (game.bag[task.p] > 0) { game.carry(task.p, -1); at!!.plant(task.p); list.become(at.number, at.type); who.next() } else who.fail()
            WATER -> if (game.bag[CAN] > 0 && game.bag[FERTILIZER] > 0) { game.carry(FERTILIZER, -1); at!!.tend(); who.next() } else who.fail()
            GATHER -> {
                val item = CROPS.getValue(at!!.type); val many = at.gather()
                game.wishDone(44)
                errands.gathered(item, game.carry(item, many))
                list.become(at.number, at.type); who.next()
            }
            UPROOT -> { at!!.uproot(); list.become(at.number, at.type); who.next() }
            BREW -> { at!!.change(1); who.beBusy(0, 60000); seen(who, task.action) }
            DRINK -> { push(who, Game.TOILET, -15 * ONE); push(who, Game.SLEEP, 15 * ONE); long(who); who.beBusy(4, 2000) }
            USE -> use(who, at!!)
            ACT -> act(who, data.actions[task.action].added!!)
            in 51..54 -> minigame(who, step - 51, task.action)
            POSTER -> if (me) { errands.poster(); who.next() }
            MEMORY -> if (at!!.type in 33..36) { errands.memory(at.type - 32); who.finish() }
            10 -> { (at as? Walker)?.takeIf { !it.gone }?.interrupt(); who.next() }
        }
    }

    private fun act(who: Walker, of: AddedAction) {
        if (who.isHero() && of.price > 0) {
            if (game.money < of.price) { news.message(texts[133], 139); return who.fail(true) }
            game.pay(-of.price)
            scene.showAmount(who.x, who.y, of.price)
        }
        long(who, of.fast)
        who.beBusy(-1, of.ms)
    }
    /** What an action of an add-on brings, when it has run to its end. */
    private fun brought(who: Walker, of: AddedAction) {
        if (!who.isHero()) return
        for (n in of.needs) game.changeNeed(n.of, n.by)
        if (of.earn > 0) game.pay(of.earn)
        if (of.skill != -1) learnt(MINIGAMES.first { it.skill == of.skill })
    }

    private fun use(who: Walker, at: SceneObject) {
        if (who.isHero()) special = at
        fun lucky() { if (chance() < 10) game.inspired = true }
        when (at.type) {
            EASEL -> { who.beBusy(12, 3000); lucky(); at.busy(true) }
            136 -> { who.hide(4800); at.busyFor(14000) }
            120 -> { who.beBusy(19, 10700); lucky(); at.busyFor(10700) }
            127 -> { who.beBusy(28, 9600); at.busyFor(9600) }
            151 -> { who.beBusy(-4, 7650); at.busyFor(7650) }
            149 -> { who.beBusy(28, 5200); at.busyFor(5200) }
            163 -> { who.beBusy(14, 10000); lucky(); at.busyFor(10000) }
            164 -> { who.beBusy(13, 12000); at.busyFor(12000) }
        }
        errands.watch(at)
    }
    override fun wasBusy(who: Walker) {
        if (!who.isHero()) return
        val at = special ?: return
        if (!at.timed) at.busy(false)
        fun idea(text: Int) { if (game.inspired) news.message(texts[text], text + 1) }
        when (at.type) {
            EASEL -> { game.pushNeed(Game.FUN, 120 * ONE); idea(370) }
            136 -> game.pushNeed(Game.HYGIENE, -75 * ONE)
            120 -> idea(966)
            151 -> { game.pushNeed(Game.FUN, 120 * ONE); idea(1061) }
            164 -> game.pushNeed(Game.FUN, 120 * ONE)
            163 -> { game.pushNeed(Game.FUN, 120 * ONE); idea(1067) }
        }
        special = null
    }
    /** The person stays at this step until the minigame is over. */
    private fun minigame(who: Walker, number: Int, action: Int) {
        val g = MINIGAMES[number]
        val no = if (!game.hasTools(g.skill)) g.noTools else if (action == g.atWork && game.place == Game.Place.BUILDING && !game.isFree(g.skill)) g.closed else return errands.minigame(number, who.target)
        news.message(texts[no], g.title); who.next()
    }

    /** The skill a minigame is about. */
    fun skillOf(minigame: Int) = MINIGAMES[minigame].skill
    /** Minutes that go by at once, in the next step. */
    var leap = 0
    /** The last minigame: its wishes come true when its hour has gone by. */
    private var played = -1; private var wonIt = false
    /** While a minigame is on only the player, what the player is busy with, and puffs of steam live on. */
    fun advanceBehind(ms: Int, at: SceneObject?) {
        timeStands = true
        hero!!.advance(ms); at?.advance(ms); for (o in scene.arranged()) if (o.type == PUFF) o.advance(ms)
        timeStands = false
    }
    /** During a minigame nobody comes nearer to the end of what he or she is busy with. */
    override var timeStands = false; private set
    /** What a minigame changes. [at] is the thing or the person the player was busy with. */
    fun played(number: Int, at: SceneObject?, result: Minigame.Result) {
        val who = hero!!; val of = MINIGAMES[number]; val friend = at as? Walker
        val won = result == Minigame.Result.WON
        // the original forgets that needs are counted in parts of 65536, so this is next to nothing
        if (result != Minigame.Result.LEFT) {
            if (!won) news.sound(12)
            val need = if (random.range(0, 1) == 0) Game.FUN else Game.SLEEP
            game.changeNeed(need, random.range(20, 40) * if (won) 1 else -1)
        }
        game.wearTools(of.skill)
        if (won && friend == null) learnt(of)
        who.next()
        if (result == Minigame.Result.LEFT) { who.interrupt(); news.message(texts[517], 459) }
        else if (!won && friend == null) news.message(texts[518], 459)
        if (result != Minigame.Result.LEFT) { played = number; wonIt = won }
        game.minigameOver(won)
        if (friend != null && result != Minigame.Result.LEFT) {
            var by = random.range(30, 70); val glad = GLAD[random.range(0, 2)]
            val loves = game.trait(friend.id, of.trait) != -1; val feelings = if (loves) 2 else 1
            if (loves) by *= 2
            friend.beBusy(if (won) 12 else 28, 5000, if (won) { if (loves) 692 else 690 } else if (loves) 689 else 687, true)
            game.changeFeelings(friend.id, if (won) feelings else -feelings, 0)
            game.turnTalk(friend.id, if (won) glad else SORRY[random.range(0, 3)], by, false)
            // the original forgets to put the name in
            news.message(Texts.fill(texts[if (won) 980 else 977], texts[data.people[friend.id].name]), if (won) 979 else 978)
        }
        game.goOn(); leap = 60
        game.endMood(3); game.pushNeed(Game.SLEEP, -25 * ONE)
        if (game.place == Game.Place.BUILDING) PLAYED_AT[game.map]?.let(game::wishDone)
    }
    private fun learnt(of: Kind) {
        val before = game.level(of.skill)
        if (before == 5) return
        game.learn(of.skill)
        val now = game.level(of.skill); val name = data.skills[of.skill].name
        if (now == 5) { game.wishDone(of.master); errands.moment(4, of.skill, 857); return }
        news.sound(10)
        news.message(texts[if (now != before) 520 else 519], name, if (now == 2 && now != before) 6 else 0)
    }

    override fun end(who: Walker, step: Int, task: Task, cut: Boolean) {
        val at = who.target; val kind = at?.of?.kind ?: -1
        fun over(vararg needs: Int) { for (n in needs) push(who, n, 0); long(who, false) }
        when (step) {
            EAT -> { over(Game.HUNGER); if (kind == FRIDGE) { at!!.busy(false); at.wearOut(15) } }
            READ -> over(Game.FUN)
            COOK -> if (!cut && kind == STOVE) { at!!.change(0); game.hurry = false; game.wishDone(15); if (who.isHero()) game.did(Deed.COOK, task.p) }
            CLEAN -> { if (!cut) at!!.clean(); game.hurry = false }
            REPAIR -> { if (!cut) at!!.repair(); game.hurry = false }
            NAP, SLEEP -> {
                over(Game.SLEEP)
                if (who.isHero() && step == NAP && game.place == Game.Place.BUILDING && kind == 8) game.wishDone(2)
                who.trail = -1
                if (who.marked(SceneObject.SMELLS)) who.smell(true)
            }
            WASH -> {
                over(Game.HYGIENE)
                when (kind) { BATH -> { at!!.wearOut(15); at.change(0) }; SINK -> at!!.change(0); SHOWER -> { at!!.endSteam(); at.dismiss(who) } }
            }
            USE -> WISHES_OF_THINGS[at!!.type]?.let { game.wishDone(it) }
            // told once without [cut], when the time has run out
            ACT -> { if (!cut) brought(who, data.actions[task.action].added!!); long(who, false) }
            RELIEVE -> over(Game.TOILET)
            Walker.SAY, Walker.SAY_MORE, Walker.SAY_ONCE -> when (task.action) { TIDY -> push(who, Game.HYGIENE, 0); 15, 16, 17 -> push(who, Game.FUN, 0) }
            BREW -> at?.change(0)
            DRINK -> over(Game.TOILET, Game.SLEEP)
            LEAVE -> if (who.isHero()) { for (o in scene.people) if (o.type != 0) o.remove(); company.fillDistrict() }
        }
    }

    override fun givesUp(who: Walker) = long(who, false)
    override fun refuses(who: Walker, thing: SceneObject) = thing.marked(SceneObject.DIRTY) && (who.task.action == ON_TOILET || who.task.action == AT_TOILET)
    override fun failed(who: Walker, step: Int, task: Task) {
        if (step == COOK) who.target?.change(0)
        if (!who.isHero()) return
        val (text, title) = when (step) {
            Walker.WALK -> 138 to 139
            FIND_SEAT -> (if (task.action == READ_BOOK) 135 else 132) to 139
            COOK -> 512 to items[recipes[task.p].dish].name
            PLANT -> 134 to 139; WATER -> 136 to 139; PAY -> 133 to 139; LET_IN -> 131 to 139
            else -> 137 to 139
        }
        news.message(texts[text], title)
    }

    // while a step goes on

    override fun busy(who: Walker) {
        if (who.isHero() && who.step == SLEEP && who.since > 4000 && who.left - now > 60 && who.unused && scene.wearing) errands.skipTime()
        if (who.step == WASH && who.target!!.of.kind == SHOWER && who.poseNumber != 45 && who.target!!.state == 1) { push(who, Game.HYGIENE, 100 * ONE); who.setPose(45) }
    }
    override fun enough(who: Walker) = who.step == BREW && who.target!!.state == 2
    override fun frame(who: Walker, frame: Int) {
        if (who.task.action == KICK && frame == 2) {
            val at = who.target!!
            if (at.type == DISPLAY) { if (atHouse) company.seen(21, who, at); at.face(who); at.turn(at.direction + 2 and 3); at.change(2) }
            if (at.type == 142) at.busyFor(15200)
        }
        company.frame(who, frame)
        if (who.task.action == Walker.ACCIDENT && frame == 15 && chance() < 5) news.died(Texts.fill(texts[806], game.playerName))
    }
    /** The sleep of the player is helped by anybody who only lies down: so it is in the original. */
    override fun walks(who: Walker, on: Boolean) { if (who.id == 0 && scene.town) errands.strolls(on) }
    override fun moves(who: Walker, posture: Int) { if (posture == 5) game.pushNeed(Game.SLEEP, 25 * ONE) }

    // doors of others

    override fun mayGo(who: Walker, x: Int, y: Int): Boolean {
        if (atHouse && who.isHero() && house != 0 && who.task.action != ENTER && !who.marked(LET_INSIDE) && !game.marked(0, Game.INVITED)) {
            fun inside(x: Int, y: Int) = scene.grid[Grid.cell(x), Grid.cell(y)] and Grid.ROOM != 0
            if (!inside(who.x, who.y) && inside(x, y)) {
                who.later = Task(who.task.action, NO_STEPS, 0, who.target, who.task.p, who.task.q)
                who.marks = who.marks or GOING_IN
                begin(who, ENTER, scene.any(ObjectType.KIND_DOOR))
                return false
            }
        }
        who.marks = who.marks and LET_INSIDE.inv()
        return true
    }
    private fun broughtIn(who: Walker, door: SceneObject) { if (who.isHero() && !game.marked(0, Game.INVITED)) { game.mark(0, Game.INVITED); company.seen(Company.BROUGHT_IN, who, door) } }
    override fun cameIn(who: Walker, door: SceneObject) = broughtIn(who, door)

    // the end of an action

    override fun ended(who: Walker, task: Task, target: SceneObject?, failed: Boolean) {
        val me = who.isHero(); val at = target; val action = task.action
        val other = (at as? Walker)?.takeIf { !it.gone }
        if (other != null && !failed && data.actions[action].flags and Action.OF_TWO != 0) company.spoken(who, other, action)
        else if (!failed) when (action) {
            171, 172, 184 -> errands.goInto(at)
            116 -> errands.town()
            148 -> errands.quitJob()
            Walker.ACCIDENT -> {
                if (me) game.changeNeed(Game.HYGIENE, -100 * ONE)
                if (!scene.somethingAt(who.x, who.y, 1)) {
                    val number = if (atHouse) list.add(Furniture(PUDDLE, Grid.cell(who.x), Grid.cell(who.y), who.direction)) else -1
                    scene.put(PUDDLE, who.x, who.y, who.direction, number = number)
                }
            }
            KNOCK -> if (!me) { who.waitAnew(); news.line("${texts[data.people[who.id].name]} ${texts[421]}") }
            128, 129 -> who.wants = who.wants and Company.BEDS.inv()
            DINE_OUT -> game.changeNeed(Game.HUNGER, ONE)
        }
        if (action == ENTER) {
            who.marks = who.marks and GOING_IN.inv()
            if (failed) who.later = null else who.marks = who.marks or LET_INSIDE
        }
        if (at != null && at !is Walker && !failed) { effect(who, action, at); if (me) game.visit(at.type) }
        val next = who.later
        if (next != null && resting(who)) { who.later = null; begin(who, next.action, next.target, next.p, next.q) }
    }
    /** What is left of an action on the thing. */
    private fun effect(who: Walker, action: Int, at: SceneObject) {
        when {
            at.type == DISPLAY -> if (action == TIDY) at.change(0)
            at.type == PUDDLE -> if (action == WIPE) { if (at.number != -1) { list.remove(at.number); game.forgetThing(listOf, at.number) }; at.remove() }
            at.of.kind == ObjectType.KIND_DOOR -> when (action) {
                155, ENTER -> { at.change(1); broughtIn(who, at) }
                156 -> if (!scene.somethingAt(at.x, at.y, 0)) at.change(0)
                KNOCK -> if (who.isHero()) company.seen(24, who, at)
            }
            at.of.kind == TELEVISION -> if (action == 137 || action == 138) at.chooseMusic(action == 137)
        }
    }

    // when there is nothing to do

    override fun passes(who: Walker, ms: Int) = company.passes(who, ms)
    override fun drives(who: Walker) = game.hasCar(who.id)
    override fun starts(who: Walker, step: Int) { if (who.isHero()) (who.target as? Walker)?.let { game.talkTo(it.id) } }
    /** Whoever was in it is free too. */
    override fun stops(who: Walker) {
        val f = data.actions[who.task.action].flags; val other = who.target as? Walker ?: return
        if (f and Action.OF_TWO != 0 && f and Action.UNNOTICED == 0 && !other.gone && other !== who) other.interrupt()
    }
    override fun waits(who: Walker) = company.waits(who)
    override fun listens(who: Walker) = company.listens(who)
    override fun together(who: Walker) = company.together(who)
    override fun teaches(who: Walker) { LESSONS[who.task.action]?.let { news.lesson(it[0], it[1], it[2]) } }

    override fun idle(who: Walker, ms: Int) {
        who.thought += ms
        if (who.type == 0) {
            if (who.since > 3000 && game.hasMood(Game.FULL_BLADDER)) return begin(who, 3)
            if (who.since > 3500 && who.posture == Walker.STANDING) {
                if (game.feelingStrength > 75 * ONE) return begin(who, 5)
                if (game.feelingStrength < -50 * ONE) return begin(who, 6)
            }
        }
        if (who.posture == Walker.SITTING && who.seat!!.of.kind == 8) {
            val set = scene.any(TELEVISION)
            if (set != null && set.marked(SceneObject.ON) && who.since > 1000) return begin(who, if (set.marked(SceneObject.MUSIC_2)) 15 else 16)
        }
        if (who.posture == Walker.STANDING && who.since > 5000) {
            val music = scene.any(17)
            if (music != null && music.marked(SceneObject.ON) && abs(Grid.cell(who.x) - Grid.cell(music.x)) + abs(Grid.cell(who.y) - Grid.cell(music.y)) < 8) return begin(who, 17)
        }
        if (who.thought > 2500 && who.unused) { who.thought = 0; if (resting(who)) company.think(who) }
    }

    /** [trait] is that of people who love it; wishes: to play it, to win it, to become a master. */
    private class Kind(val skill: Int, val atWork: Int, val closed: Int, val noTools: Int, val title: Int, val trait: Int, val played: Int, val won: Int, val master: Int)
    companion object {
        private const val ONE = 65536
        private val NO_STEPS = IntArray(0)
        /** Steps. */
        const val COOK = 12; const val CLEAN = 13; const val REPAIR = 14; const val EAT = 15; const val WASH = 16; const val RELIEVE = 17; const val NAP = 18; const val SLEEP = 19
        const val SWITCH_ON = 20; const val SWITCH_OFF = 21; const val SIT_NEAR = 22; const val FIND_SEAT = 23; const val READ = 24; const val LEAVE = 25; const val PHONE = 26; const val FIND_WORK = 27
        const val PAY = 38; const val LET_IN = 39; const val BE_IN_MOOD = 40; const val SHOP = 41; const val CATALOGUE = 42; const val PLANT = 43; const val WATER = 44; const val GATHER = 45; const val UPROOT = 46
        const val BREW = 47; const val DRINK = 48; const val USE = 50; const val POSTER = 55; const val MEMORY = 56
        /** The step of actions of add-ons; the original has no such number. */
        const val ACT = 57
        /** Actions. */
        const val GO = 111; const val ON_TOILET = 126; const val AT_TOILET = 127; const val SNACK = 132; const val DINE = 133; const val SIT = 149; const val READ_BOOK = 151; const val KICK = 152
        const val TIDY = 153; const val WIPE = 154; const val KNOCK = 157; const val ENTER = 158; const val DINE_OUT = 174
        /** Kinds and types of things. */
        private const val SINK = 2; private const val SHOWER = 3; private const val FRIDGE = 12; private const val BATH = 16; private const val STOVE = 18; private const val TELEVISION = 21
        private const val CHAIR = 50; private const val DISPLAY = 65; private const val PUDDLE = 7; private const val EASEL = 134; private const val SEATS = 128
        private const val CAN = 28; private const val FERTILIZER = 29
        private const val GOING_IN = 16; private const val LET_INSIDE = 32
        private val CROPS = mapOf(42 to 36, 45 to 37, 43 to 54, 46 to 46, 44 to 35)
        private val WISHES_OF_THINGS = mapOf(120 to 9, 127 to 11, 134 to 4, 136 to 10, 151 to 31, 149 to 33)
        private val MINIGAMES = listOf(Kind(0, 159, 460, 461, 819, 17, 8, 24, 20), Kind(2, 160, 462, 463, 826, 19, 32, 40, 37),
            Kind(1, 161, 464, 465, 833, 18, 7, 29, 26), Kind(3, 162, 470, 471, 840, 20, 45, 52, 49))
        /** Wishes to play in the buildings of the town. */
        private val PLAYED_AT = mapOf(79 to 0, 81 to 1, 80 to 30, 82 to 41)
        private val GLAD = intArrayOf(4, 5, 6); private val SORRY = intArrayOf(0, 8, 1, 7)
        /** What is told when a minigame is played with somebody, by actions. */
        private val LESSONS = mapOf(167 to intArrayOf(21, 819, 920), 163 to intArrayOf(25, 819, 981), 168 to intArrayOf(22, 826, 919), 164 to intArrayOf(26, 826, 982),
            169 to intArrayOf(23, 833, 918), 165 to intArrayOf(27, 833, 983), 170 to intArrayOf(24, 840, 921), 166 to intArrayOf(28, 840, 984))
        private val MAN_SAYS = intArrayOf(8, 18, 20); private val WOMAN_SAYS = intArrayOf(9, 19, 21)
        /** Bits of [Walker.TOPICS]. */
        fun topicsOf(action: Int) = when (action) { 19, 20, 28, in 95..97 -> 16; 65 -> 4; 66 -> 64; 145 -> 256; in 81..83 -> 32; 99 -> 8; else -> 1 }
        fun priceOf(action: Int) = when (action) { SNACK -> 10; DINE_OUT -> 30; 175 -> 2; 177 -> 4; else -> 0 }
    }
}
