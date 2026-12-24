package port.sims3.core

import kotlin.math.abs

/** Things of the bag. [limit] is how many of them can be carried. */
class Item(val name: Int, val icon: Int, val flags: Int, val price: Int, val resale: Int, val limit: Int) {
    fun has(flag: Int) = flags and flag != 0
    companion object { const val GIFT = 32; const val INGREDIENT = 1024; const val MADE = 0x800; const val FOR_WORK = 0x1000
        /** The first of four flags: what was made, by careers. */ const val OF_CAREER = 0x4000 }
}
/** Something to cook out of [needs]. */
class Recipe(val dish: Int, /** how much hunger it takes away */ val food: Int, val needs: IntArray)

/** What the game tells while it goes on; the screens, the sound and the body of the player listen to it. Texts are ready to be shown. */
interface News {
    /** A window that waits for the player. */
    fun message(text: CharSequence, title: Int, picture: Int = 0) {}
    /** A line that runs over the screen. */
    fun line(text: CharSequence) {}
    /** Explained once in a life. */
    fun lesson(number: Int, title: Int, text: Int) {}
    fun sound(number: Int) {}
    /** The phone vibrates. */
    fun shake(ms: Int) {}
    fun moodCame(mood: Int) {}
    fun moodWent(mood: Int) {}
    /** Falls asleep where he or she stands. */
    fun fellAsleep() {}
    /** Too late for the toilet. */
    fun accident() {}
    /** The end: of hunger, or of shame. */
    fun died(text: CharSequence) {}
    fun married(person: Int) {}
    /** The boss speaks of a better position. */
    fun promotion(career: Int, position: Int, refused: Boolean) {}
    fun leavingJob() {}
    /** Somebody asks for something, or thanks for it, see [Game.doFavour]. */
    fun favour(number: Int, person: Int, done: Boolean) {}
    fun lateForWork() {}
    fun wishCame(wish: Int) {}
    fun wishLeft(wish: Int) {}
    fun wishKept(place: Int) {}
    /** [place] is where it was kept, or -1. */
    fun wishDone(wish: Int, place: Int) {}
}

/**
 * The course of a life: all that is kept in a saved game but the furniture. Needs, skills and feelings are 16.16.
 * Person 0 is the player. A minute of the game is a second.
 */
class Game(val data: GameData, private val types: ObjectTypes, private val items: List<Item>, private val texts: Texts, private val random: Random, private val news: News) {
    enum class Place { HOUSE, BUILDING, TOWN }
    /** Where the player is, and the number of the map of a building. */
    var place = Place.HOUSE; var map = 0
    var playerName: CharSequence = ""

    // time

    /** Minutes since the beginning. The first day is a Sunday and begins at two in the afternoon. */
    var minutes = START; private set
    private var fraction = 0
    val minuteOfDay get() = minutes % DAY
    /** With the part of the minute that has gone. */
    val exactMinute get() = minuteOfDay + fraction / 1000f
    val dayOfWeek get() = minutes / DAY % 7
    val daysPlayed get() = (minutes - START) / DAY
    /** Time stands still for a while after great events; only the clock goes on. */
    var pause = 0; private set
    fun pause() { pause = PAUSE }
    fun goOn() { pause = 0 }

    private fun addTime(ms: Int) {
        fraction += ms
        if (fraction > 1000) {
            val more = fraction / 1000
            fraction -= more * 1000
            val before = minutes
            minutes += more
            checkWork(before, minutes)
        }
    }

    /** The player is busy with something long: the time goes faster. */
    var hurry = false

    // money

    var money = 700; private set
    /** For the summary of a life. */
    var spent = 0; private set
    /** By [Purpose]. */
    val sums = IntArray(4)
    enum class Purpose { GIFTS, FURNITURE, FOOD, SALES }
    fun pay(amount: Int, purpose: Purpose? = null) {
        money += amount
        if (amount < 0) spent -= amount
        if (purpose != null) sums[purpose.ordinal] += if (purpose == Purpose.FOOD || purpose == Purpose.FURNITURE) -amount else amount
    }

    /** Takes back something that was paid for, as if it had never been. */
    fun payBack(amount: Int) { money += amount; spent -= amount }

    // the bag

    val bag = ByteArray(items.size)
    /** Returns how many were really put in; [many] can be negative. */
    fun carry(item: Int, many: Int): Int {
        val n = minOf(many, items[item].limit - bag[item])
        bag[item] = (bag[item] + n).toByte()
        return n
    }
    /** For wishes: money spent on furniture and on things for work, and how many things of every career were sold. Saved with the game. */
    var spentOnFurniture = 0; var spentOnTools = 0
    val sold = IntArray(4)
    /** Things of the own career are cheaper; [shop] is the flag of the shop. */
    fun price(item: Int, shop: Int): Int {
        val career = if (careers[0] == -1) 0 else position(0).flags
        val own = (3 downTo 0).firstOrNull { career and (1 shl it) != 0 }?.let { OWN_SHOPS[it] } ?: 0
        return if (shop and own != 0) items[item].price * 80 / 100 else items[item].price
    }
    /** The player pays [price] for each. */
    fun buy(item: Int, many: Int, price: Int) {
        val i = items[item]
        carry(item, many)
        did(Deed.BUY_ITEM, item)
        if (i.has(Item.GIFT)) wishDone(42)
        if (i.has(Item.INGREDIENT)) wishDone(3)
        if (i.has(Item.FOR_WORK)) {
            spentOnTools += many * price
            if (spentOnTools >= 2000) wishDone(53)
            if (BEST_THINGS.all { bag[it] > 0 }) wishDone(55)
        }
        pay(-many * price)
    }
    fun sell(item: Int, many: Int) {
        val i = items[item]
        carry(item, -many)
        did(Deed.SELL_ITEM, item)
        val made = i.has(Item.MADE)
        if (made) for (c in 0..3) if (i.has(Item.OF_CAREER shl c)) {
            sold[c] += many
            if (sold[c] >= 10) wishDone(TEN_SOLD[c])
            if (item == MASTERPIECES[c]) wishDone(MASTERPIECE_SOLD[c])
        }
        pay(many * i.resale, if (made) Purpose.SALES else null)
    }
    fun boughtFurniture(price: Int, type: Int = -1) { pay(-price); did(Deed.BUY_OBJECT, type); wishDone(43); spentOnFurniture += price; if (spentOnFurniture >= 5000) wishDone(54) }

    fun cook(recipe: Recipe): Boolean {
        if (recipe.needs.any { bag[it] < 1 }) return false
        for (i in recipe.needs) carry(i, -1)
        return true
    }

    // needs and moods

    val needs = IntArray(data.needs.size) { data.needs[it].atStart }
    private val needSpeed = IntArray(needs.size) { ONE }
    /** Added at the next step, by what the player is doing. */
    private val needPush = IntArray(needs.size)
    private var needTime = 0
    fun changeNeed(need: Int, by: Int) { needs[need] = Fixed.clamp(needs[need] + by, 0, FULL) }
    private fun changeNeedUnless(mood: Int, need: Int, by: Int) { if (!hasMood(mood)) changeNeed(need, by) }
    fun pushNeed(need: Int, by: Int) { needPush[need] = by }
    /** Bits of the needs that are low. */
    val lowNeeds: Int get() { var bits = 0; for (i in needs.indices) if (needs[i] < data.needs[i].low) bits = bits or data.needs[i].bit; return bits }

    /** At most six at once, -1 is none. */
    val moods = IntArray(6) { -1 }
    private val moodTime = IntArray(6)
    fun hasMood(mood: Int) = moods.indexOf(mood) != -1
    /** What moods do: hunger for food and the like, for four kinds. */
    private val feelings = IntArray(4) { 25 * ONE }
    /** The strongest feeling: its picture and how strong it is. */
    var feeling = 479; private set
    var feelingStrength = 0; private set

    private fun feel() {
        feelings.fill(0)
        for (m in moods) if (m != -1) for (c in data.moods[m].effects) feelings[c.of] += c.by shl 16
        for (i in 0..1) feelings[i] = Fixed.clamp(feelings[i], -FULL, FULL)
        var best = Int.MIN_VALUE; var worst = Int.MAX_VALUE; var which = -1
        for (i in 0..3) { best = maxOf(best, feelings[i]); if (feelings[i] < worst) { worst = feelings[i]; which = i } }
        feeling = 479; feelingStrength = best
        if (worst < -10 * ONE) {
            feeling = if (worst < -50 * ONE) intArrayOf(477, 484, 482, 480)[which] else intArrayOf(483, 485, 486, 476)[which]
            feelingStrength = worst
        } else if (best > 10 * ONE) feeling = if (best > 75 * ONE) 478 else if (best > 40 * ONE) 487 else 481
    }
    private fun setMood(place: Int, mood: Int) {
        val before = moods[place]
        moods[place] = mood; moodTime[place] = 0
        if (before != -1) news.moodWent(before)
        if (mood != -1) news.moodCame(mood)
        if (before != -1) for (c in data.moods[before].speeds) needSpeed[c.of] += c.by
        if (mood != -1) {
            for (c in data.moods[mood].speeds) needSpeed[c.of] -= c.by
            when (mood) {
                SMELLY -> endMood(8); 8 -> endMood(SMELLY)
                TIRED -> { endMood(RESTED); endMood(7); endMood(VERY_TIRED) }
                VERY_TIRED -> endMood(TIRED)
                RESTED -> { endMood(TIRED); endMood(7) }
                HUNGRY -> endMood(0); 0 -> endMood(HUNGRY)
            }
            when (mood) {
                STARVING -> news.message(texts[816], 156)
                HUNGRY -> news.lesson(11, 150, 922); VERY_TIRED -> news.lesson(12, 153, 933); EXHAUSTED -> news.lesson(13, 149, 913)
                FULL_BLADDER -> news.lesson(14, 152, 930); SMELLY -> news.lesson(15, 154, 934); 11 -> news.lesson(16, 146, 900)
            }
        }
        feel()
    }
    fun endMood(mood: Int) { val i = moods.indexOf(mood); if (i != -1) setMood(i, -1) }
    private fun hasCause(mood: Int): Boolean {
        val m = data.moods[mood]
        if (m.next != -1 && hasMood(m.next)) return false
        return m.causes.isEmpty() || m.causes.any { if (it.by > 0) needs[it.of] > it.by else it.by < 0 && needs[it.of] < -it.by }
    }
    /** Moods go on, end and turn into worse ones. Returns true if something happened that lets no other mood come now. */
    private fun ageMoods(ms: Int): Boolean {
        for (i in moods.indices) {
            val mood = moods[i]
            if (mood == -1) continue
            val m = data.moods[mood]
            if (m.kind and Mood.STAYS == 0 && !hasCause(mood)) { endMood(mood); continue }
            moodTime[i] += ms
            if (moodTime[i] <= m.lasts * 1000) continue
            moodTime[i] = m.lasts * 1000
            if (m.next != -1) { setMood(i, m.next); continue }
            if (!hasCause(mood)) { endMood(mood); continue }
            when (mood) {
                STARVING -> { pause(); news.died(Texts.fill(texts[815], playerName)) }
                EXHAUSTED -> { news.fellAsleep(); pause(); setMood(i, VERY_TIRED) }
                FULL_BLADDER -> { changeNeed(TOILET, 50 * ONE); endMood(mood); if (place == Place.TOWN) changeNeed(HYGIENE, -FULL) else news.accident(); pause() }
                else -> continue
            }
            return true
        }
        return false
    }
    /** [resting]: the player has a cup of coffee, and becomes rested instead of tired. */
    private fun comeMoods(resting: Boolean) {
        for (mood in data.moods.indices) {
            if (data.moods[mood].kind and Mood.ONLY_BY_DEEDS != 0 || !hasCause(mood)) continue
            val m = if (mood == TIRED && (resting || hasMood(RESTED))) RESTED else mood
            val i = moods.indexOf(m)
            if (i == -1) {
                val free = moods.indexOf(-1)
                if (free != -1) setMood(free, m)
                pause()
                return
            }
            if (m == RESTED) moodTime[i] = 0
        }
    }

    // skills

    val skills = IntArray(data.skills.size)
    /** Lessons that the tools of every skill have served. */
    private val worn = Array(skills.size) { IntArray(2) }
    /** The next lesson gives twice as much. */
    var inspired = false
    fun level(skill: Int) = skills[skill] / ONE
    fun learn(skill: Int) {
        val level = level(skill)
        if (level >= 5) return
        val gain = data.skills[skill].gains[level]
        skills[skill] += if (inspired) gain * 200 / 100 else if (place == Place.HOUSE) gain * 50 / 100 else gain
        inspired = false
        skills[skill] = minOf(skills[skill], ONE * (level + 1))
    }
    /** Some furniture is only a place for the best thing of that sort the player has bought; -1: nothing is there yet. */
    fun bought(type: Int): Int {
        val (item, first) = when (type) { 17 -> 0 to 18; 21 -> 14 to 22; 25 -> 7 to 26; 29 -> 21 to 30; else -> return type }
        return (2 downTo 0).firstOrNull { bag[item + it] > 0 }?.let { first + it } ?: -1
    }
    /** Without tools only beginners and masters can work. */
    fun hasTools(skill: Int) = level(skill).let { it <= 1 || it == 5 } || data.skills[skill].tools.all { bag[it.item] > 0 }
    /** At the levels from the second to the fourth things are used up. */
    fun wearTools(skill: Int) {
        val level = level(skill)
        if (level <= 1 || level == 5) return
        val more = if (level == 3) 1 else if (level == 4) 2 else 0
        for ((i, tool) in data.skills[skill].tools.withIndex()) if (++worn[skill][i] >= tool.uses + more) { worn[skill][i] = 0; carry(tool.item, -1) }
    }

    // work

    /** Of everybody, -1 is none. */
    val careers = IntArray(data.people.size) { data.people[it].career }.also { it[0] = -1 }
    val positions = IntArray(data.people.size) { data.people[it].position }.also { it[0] = 0 }
    /** The day of getting the job: it is still free. */
    private var firstDay = -1
    /** Days at this position. */
    var daysWorked = 0; private set
    var timesLate = 0; private set
    /** The highest position the player has ever had in a career. */
    private val reached = IntArray(data.careers.size)
    /** Comes back to a career: the time at the position before does not matter. */
    private var experienced = false
    var promotions = 0; private set
    var dismissals = 0; private set
    private fun position(who: Int) = data.careers[careers[who]].positions[positions[who]]

    fun takeJob(career: Int, position: Int) {
        val before = careers[0]; val beforePosition = positions[0]
        careers[0] = career; positions[0] = position
        if (career != -1) reached[career] = position
        daysWorked = 0; timesLate = 0
        if (career == -1) return
        if (before != career) firstDay = dayOfWeek
        val c = data.careers[career]; val p = c.positions[position]
        val higher = before == career && position > beforePosition
        val day = nextWork(0, minutes) / DAY % 7
        val text = Texts.fill(texts[if (before != career) 418 else if (higher) 648 else 266], texts[if ((minutes + DAY) / DAY % 7 == day) 258 else DAY_NAMES[day]], Texts.clock(p.from), texts[types[c.place].nameText])
        if (higher) {
            wishDone(18)
            if (position == c.positions.size - 1 && character == career) wishDone(TOP_WISHES[career])
        }
        news.message(text, p.name, if (before != career) 3 else if (higher) 4 else 0)
    }
    /** The player says yes to a better position or to a new job. */
    fun acceptJob(career: Int, position: Int) {
        takeJob(career, position)
        if (position <= 0) return
        wishDone(18); promotions++
        if (position == data.careers[career].positions.size - 1 && character == career) wishDone(TOP_WISHES[career])
    }
    /** Leaving by oneself; the boss does not like it. */
    fun quitJob(): Int {
        val boss = data.careers[careers[0]].boss
        takeJob(-1, 0)
        turnTalk(boss, 2, 120, false); changeFeelings(boss, -2, 0)
        return boss
    }
    /** The pay of a day. */
    fun finishDay(): Int {
        val pay = position(0).pay
        pay(pay)
        daysWorked++
        if (daysWorked % 3 == 2 && timesLate > 0) timesLate--
        return pay
    }
    private fun late() { timesLate++; if (timesLate >= 3) dismiss() }
    private fun dismiss() { takeJob(-1, 0); dismissals++ }
    /** While the player is at work nobody looks for him or her. */
    var atWork = false
    private fun checkWork(from: Int, to: Int) {
        if (atWork || careers[0] == -1) return
        for (t in from until to) {
            val now = workTime(0, t); val next = workTime(0, t + 1) // both: the first look at another day ends the first day
            if (now and LATE == 0 || next and MISSED == 0) continue
            late()
            news.lateForWork()
            if (careers[0] == -1) { news.sound(16); news.message(texts[345], 344, 2) } else news.message(texts[473], 472, 2)
            return
        }
    }
    /** What time it is for the work of a person: [SOON], [LATE], [MISSED] or [FREE], and [NIGHT] when he or she sleeps. */
    fun workTime(who: Int, at: Int = minutes): Int {
        val day = at / DAY % 7; val time = at % DAY
        var wakes = if (trait(who, EARLY_BIRD) != -1) 420 else 480
        if (trait(who, SLEEPYHEAD) != -1) wakes = 540
        var sleeps = wakes - 600
        var state = FREE
        if (careers[who] != -1) {
            val p = position(who)
            if (who != 0 || day != firstDay) {
                if (who == 0) firstDay = -1
                if (p.flags and (SUNDAY shl day) != 0) state = if (time < p.from - 30) FREE else if (time < p.from) SOON else if (time < p.from + 60) LATE else if (time < p.to) MISSED else FREE
            }
            sleeps = p.from - 660; wakes = p.from - 60
        }
        return if (between(time, sleeps, wakes)) state or NIGHT else state
    }
    /** When the work of a person begins next time. */
    private fun nextWork(who: Int, after: Int): Int {
        val p = position(who); val today = after / DAY % 7
        var day = today
        for (i in 0 until 7) { day = (today + i) % 7; if (p.flags and (SUNDAY shl day) != 0 && !(who == 0 && day == firstDay) && !(day == today && after % DAY >= p.from)) break }
        return minutes / DAY * DAY + p.from + if (day != today) (day - today + 7) % 7 * DAY else 0
    }
    val worksToday get() = careers[0] != -1 && position(0).flags and (SUNDAY shl dayOfWeek) != 0
    /** The player can go to work now, [type] is the building or -1 for any. */
    fun canGoToWork(type: Int = -1) = (type == -1 || careers[0] != -1 && data.careers[careers[0]].place == type) && workTime(0) and (SOON or LATE) != 0
    /** Nobody works now in the building of a career, and so the player may practise there; for one's own career these are the own hours. */
    fun isFree(career: Int) = data.careers[career].positions[if (careers[0] == career) positions[0] else 0].let { between(minuteOfDay, it.to, it.from) }
    /** The position to begin with. */
    fun startingPosition(career: Int): Int { if (career == -1) return 0; if (reached[career] != 0) experienced = true; return maxOf(reached[career] - 1, 0) }
    /** What the player has of what a position wants. */
    fun has(requirement: Int, career: Int): Int = when (requirement) {
        1 -> level(2); 2 -> level(1); 3 -> level(3)
        4 -> friends.count()
        5 -> if (career !in KNOWN_BY_CAREER.indices) 0 else friends.count { knows(it, KNOWN_BY_CAREER[career]) }
        6 -> if (career !in OUTFITS.indices) 0 else (2 downTo 0).firstOrNull { bag[OUTFITS[career] + it] > 0 }?.plus(1) ?: 0
        7 -> daysWorked
        else -> level(0)
    }
    fun fits(career: Int, position: Int): Boolean {
        val c = data.careers[career]
        for ((i, r) in c.positions[position].requirements.withIndex())
            if (r.kind != -1 && !(i == 2 && experienced && r.kind == 7) && has(r.kind, career) < r.amount) return false
        if (position >= 1 && data.relations[relations[c.boss]].flags and Relation.ENEMY != 0) return false
        experienced = false
        return true
    }
    /** The time at work goes by. */
    fun work() {
        var time = position(0).to - minuteOfDay
        if (time < 0) time += DAY
        addTime(time * 1000)
        changeNeed(SLEEP, -40 * ONE); changeNeed(HUNGER, -20 * ONE); changeNeed(HYGIENE, -20 * ONE); changeNeed(FUN, -25 * ONE)
        changeNeed(TOILET, if (needs[TOILET] < 35 * ONE) 50 * ONE else -15 * ONE)
        pause()
    }
    /** After a day of work something may be brought home; [gifts] counts it for the summary of a life. */
    fun bringHome() {
        val career = careers[0]
        if (position(0).flags and BRINGS == 0) return
        val chance = random.range(0, 99)
        val item = if (chance < OFTEN[career].by) OFTEN[career].of else if (chance < OFTEN[career].by + SELDOM[career].by) SELDOM[career].of else return
        if (carry(item, 1) <= 0) return
        news.message(Texts.fill(texts[942], texts[items[item].name]), 943, 7)
        gifts++
    }
    var gifts = 0; private set
    /** A question that is asked at work: only one whose endings are possible at the position. */
    fun workEvent(): Int {
        val last = data.careers[careers[0]].positions.size - 3
        while (true) {
            val n = random.range(0, data.events.size - 1)
            val effects = data.events[n].endings.map { it.effect }
            if (2 in effects && positions[0] == 0) continue
            if (1 !in effects || positions[0] < last) return n
        }
    }
    /** How a question at work ends: the number of the ending. */
    fun workEnding(event: Int, yes: Boolean): Int { val e = data.events[event]; val chance = random.range(0, 99); return if (yes) { if (chance < e.yesChance) 0 else 1 } else if (chance < e.noChance) 2 else 3 }
    fun applyWorkEnding(event: Int, ending: Int) {
        val career = careers[0]
        when (data.events[event].endings[ending].effect) {
            1 -> { takeJob(career, positions[0] + 1); promotions++ }
            2 -> { news.sound(16); takeJob(career, positions[0] - 1) }
            3 -> { news.sound(16); dismiss() }
            4 -> carry(intArrayOf(43, 36, 52, 57)[career], 1)
            5 -> pay(1000, Purpose.GIFTS)
        }
    }

    // sleep

    /** When a person who goes to bed now gets up. */
    fun wakesAt(who: Int): Int {
        var t = minutes + if (who == 0) Fixed.mul(ONE - Fixed.div(needs[SLEEP], FULL), 600) else 600
        if (careers[who] != -1) { val work = nextWork(who, minutes) - 60; if (work > minutes && work - minutes < DAY) t = minOf(work, t) }
        return t
    }
    fun sleepUntil(minute: Int) {
        addTime((minute - minutes) * 1000)
        changeNeed(SLEEP, FULL); changeNeed(TOILET, -10 * ONE)
        changeNeedUnless(0, HUNGER, -20 * ONE); changeNeedUnless(8, HYGIENE, -15 * ONE)
        pause()
    }

    // wishes

    /** Artist 0, musician 1, fashion 2, sport 3: the numbers are those of careers. -1 before it is chosen. */
    var character = -1
    /** The one that has come and is not accepted yet, or -1. */
    var wish = -1; private set
    val keptWishes = IntArray(4) { -1 }
    private var wishTime = 115000
    /** Bits of the wishes of the character that have come true, in the order of its list. */
    var wishesDone = 0; private set
    var dreamCameTrue = false; private set
    /** The player has gone on after that. */
    var wentOn = false
    /** All characters have reached all: known to the whole phone, not to one life. */
    var allReached = false
    /** Bits that are kept for all lives: shown in the menu, and those that came true. */
    var wishesSeen = 0L
    var wishesEver = 0L
    /** The same for wishes of add-ons, by their names. */
    val addedSeen = HashSet<String>(); val addedEver = HashSet<String>()
    private fun everDone(n: Int) = data.wishes[n].id.let { if (it != null) it in addedEver else wishesEver and (1L shl n) != 0L }
    private fun wishSeen(n: Int) { val id = data.wishes[n].id; if (id != null) addedSeen += id else wishesSeen = wishesSeen or (1L shl n) }
    /** Wishes of add-ons may come true by this. */
    fun did(deed: Deed, what: Int) { for ((n, w) in data.wishes.withIndex()) if (w.goal != null && w.goal.deed == deed && w.goal.what == what) wishDone(n) }
    private val characterMask get() = if (character == -1) 0 else data.characters[character].mask

    /** Numbers of the wishes of the character; [wishesDone] counts them in this order. */
    val ownWishes get() = data.wishes.indices.filter { data.wishes[it].mask and characterMask != 0 }

    fun keepWish() {
        val i = keptWishes.indexOf(-1)
        if (i == -1 || wish == -1) return
        keptWishes[i] = wish; wish = -1; wishTime = 0
        news.wishKept(i)
    }
    fun wishDone(n: Int) {
        val kept = keptWishes.indexOf(n)
        var news = false
        if (kept != -1) { news = true; keptWishes[kept] = -1 } else if (wish == n) { news = true; wish = -1; wishTime = 0 }
        var all = 0; var done = 0
        for (i in data.wishes.indices) {
            if (data.wishes[i].mask and characterMask == 0) continue
            val bit = 1 shl all++
            if (i == n && wishesDone and bit == 0) { wishesDone = wishesDone or bit; news = true }
            if (wishesDone and bit != 0) done++
        }
        if (news) { wishSeen(n); val id = data.wishes[n].id; if (id != null) addedEver += id else wishesEver = wishesEver or (1L shl n); this.news.wishDone(n, kept) }
        if (done == all) {
            dreamCameTrue = true
            if (!rewarded && !allReached && data.wishes.indices.all { data.wishes[it].id != null || data.wishes[it].mask and 2 != 0 || everDone(it) }) { allReached = true; pay(5000) }
        }
        if (news && !allReached && !(dreamCameTrue && !wentOn)) this.news.sound(1)
        if (news && n in PAID_WISHES) pay(600, Purpose.GIFTS)
        data.wishes[n].goal?.let { if (news && it.pay > 0) pay(it.pay, Purpose.GIFTS) }
    }
    /** The reward for everything has been given in this life. */
    var rewarded = false

    private fun possible(n: Int): Boolean = when (n) {
        24 -> careers[0] == 0 && skills[0] < 5 * ONE
        29 -> careers[0] == 1 && skills[1] < 5 * ONE
        40 -> careers[0] == 2 && skills[2] < 5 * ONE
        52 -> careers[0] == 3 && skills[3] < 5 * ONE
        18 -> careers[0] != -1 && positions[0] < data.careers[careers[0]].positions.size - 1
        3 -> items.indices.any { items[it].has(Item.INGREDIENT) && bag[it].toInt() == 0 }
        22 -> { talksInRow = 0; true }
        else -> true
    }
    /** For wish 22. */
    var talksInRow = 0
    private fun newWish() {
        fun fresh(n: Int) = !everDone(n) && n !in keptWishes
        var n = FIRST_WISHES.getOrNull(character)?.firstOrNull { fresh(it) } ?: -1
        if (n == -1) for (i in data.wishes.indices) {
            val other = random.range(0, data.wishes.size - 1)
            if (fresh(other) && data.wishes[other].mask and 2 == 0 && possible(other)) { n = other; break }
        }
        if (n != -1) wishSeen(n)
        wish = n; wishTime = 0
        news.wishCame(n)
    }
    private fun ageWishes(ms: Int) {
        wishTime += ms
        if (wish != -1) { if (wishTime > 240000) { news.wishLeft(wish); wish = -1; wishTime = 0 } } else if (wishTime > 120000) newWish()
    }

    // other people

    /** What everybody is to the player: 0 is a stranger. */
    val relations = IntArray(data.people.size)
    /** Friendship and love of everybody. */
    val scales = Array(data.people.size) { IntArray(data.relationScales) }
    /** How the talk goes, a number for every mood of it. */
    private val talk = Array(data.people.size) { IntArray(data.talkMoods.size) }
    private var talkTime = 0
    /** Who was spoken to last, and how long ago. */
    var partner = -1; private set
    private var partnerTime = 0
    val talking get() = partnerTime < 6000
    /** Lives with the player and so on, see the constants. */
    private val marks = IntArray(data.people.size)
    fun mark(person: Int, bits: Int) { marks[person] = marks[person] or bits }
    fun marked(person: Int, bits: Int) = marks[person] and bits != 0
    /** Of the player, five at most. */
    val traits = IntArray(5) { -1 }
    fun trait(person: Int, trait: Int) = (if (person == 0) traits else data.people[person].traits).indexOf(trait)
    /** How well the player knows the traits of others; 3 is known. */
    private val known = Array(data.people.size) { IntArray(data.people[it].traits.size) }
    private val friends get() = (1 until relations.size).filter { data.relations[relations[it]].flags and Relation.FRIEND != 0 }

    /** What the relation to a person may become, and how much of the way there is done (16.16), at most two. */
    fun turnsNear(person: Int) = data.relations[relations[person]].turns.map { it to (scales[person][it.scale] shr 16) }.filter { (t, v) -> t.limit > 0 && v > 0 || t.limit < 0 && v < 0 }
        .take(2).map { (t, v) -> t.to to Fixed.div(v shl 16, t.limit shl 16) }
    fun talkTo(person: Int) { partner = person; partnerTime = 0 }
    /** With some positions comes a car, some people have one, and the player can buy one. */
    fun hasCar(person: Int) = careers[person] != -1 && position(person).flags and COMPANY_CAR != 0 || person == 0 && bag[CAR] > 0 || data.people[person].flags and 1 != 0
    fun home(person: Int) = if (marked(person, AT_PLAYERS)) 0 else data.people[person].home
    /** The player may be in the house without its people. */
    fun welcome(house: Int) = place != Place.HOUSE || house == 0 || (1 until relations.size).any { home(it) == house && data.relations[relations[it]].flags and Relation.CLOSE != 0 }
    fun chooseTrait(trait: Int) {
        if (trait(0, trait) != -1) return
        val opposite = data.traits[trait].opposite
        if (opposite != -1) dropTrait(opposite)
        val i = traits.indexOf(-1)
        if (i != -1) traits[i] = trait
    }
    fun dropTrait(trait: Int) { val i = traits.indexOf(trait); if (i != -1) traits[i] = -1 }
    fun knows(person: Int, trait: Int): Boolean { val i = trait(person, trait); return i != -1 && known[person][i] >= 3 }
    /** Returns true if the player understands only now that a person has the trait. */
    fun notice(person: Int, trait: Int): Boolean {
        val i = trait(person, trait)
        if (person == 0 || i == -1 || known[person][i] >= 3 || ++known[person][i] != 3) return false
        news.line(Texts.fill(texts[267], texts[data.people[person].name], texts[data.traits[trait].name]))
        wishDone(16)
        if (data.relations[relations[person]].flags and Relation.LIKES != 0) checkFriends(person)
        return true
    }
    private fun checkFriends(person: Int) {
        if (knows(person, 17)) wishDone(14)
        if (knows(person, 19)) wishDone(34)
        if (knows(person, 20)) wishDone(46)
        val many = IntArray(4)
        for (i in 1 until relations.size) if (data.relations[relations[i]].flags and Relation.LIKES != 0)
            for ((k, trait) in intArrayOf(17, 19, 18, 20).withIndex()) if (knows(i, trait) && ++many[k] >= 2) wishDone(intArrayOf(23, 39, 28, 51)[k])
    }
    fun setRelation(person: Int, relation: Int) {
        val before = data.relations[relations[person]]; val now = data.relations[relation]
        relations[person] = relation
        scales[person].fill(0)
        if (before.flags and Relation.FRIEND == 0 && now.flags and Relation.FRIEND != 0) { checkFriends(person); did(Deed.BEFRIEND, person) }
        if (before.flags and Relation.LOVER == 0 && now.flags and Relation.LOVER != 0 && place == Place.BUILDING && map == 81) wishDone(5)
        if (relation == MARRIED) news.married(person) else news.message(Texts.fill(texts[now.about], texts[data.people[person].name]), now.name)
    }
    /** The first words with a stranger. */
    fun meet(person: Int): Boolean { if (relations[person] != 0) return false; setRelation(person, if (scales[person][0] < 0) 2 else 1); return true }
    fun changeFeelings(person: Int, friendship: Int, love: Int) {
        val s = scales[person]
        s[0] = Fixed.clamp(s[0] + (friendship shl 16), -30 * ONE, 30 * ONE)
        s[1] = Fixed.clamp(s[1] + (love shl 16), -5 * ONE, 30 * ONE)
    }
    private fun turnRelation(person: Int): Boolean {
        val turn = data.relations[relations[person]].turns.firstOrNull { val v = scales[person][it.scale]; val limit = it.limit shl 16; if (limit < 0) v <= limit else v >= limit } ?: return false
        setRelation(person, if (turn.to == 1 && scales[person][0] < 0) 2 else turn.to)
        return true
    }
    /** The strongest mood of the talk; 3 is the usual one. */
    fun talkMood(person: Int): Int { var best = 3; var most = 0; for (i in talk[person].indices) if (talk[person][i] > most) { most = talk[person][i]; best = i }; return best }
    private fun tellTalkMood(person: Int) = news.line(Texts.fill(texts[data.talkMoods[talkMood(person)]], texts[data.people[person].name]))
    fun turnTalk(person: Int, mood: Int, by: Int, silent: Boolean) {
        val before = talkMood(person); val t = talk[person]
        for (i in t.indices) t[i] = if (i == mood) minOf(t[i] + (by shl 16), 200 * ONE) else maxOf(t[i] - 10 * ONE, 0)
        val now = talkMood(person)
        if (now == before || silent) return
        tellTalkMood(person)
        if (now == 1 || now == 2 || now == 8) mark(person, 16)
    }
    /** [real] is the time without the speeding up of the game. */
    private fun agePeople(ms: Int, real: Int) {
        if (partnerTime < 6000) { partnerTime += real; if (partnerTime >= 6000) partner = -1 }
        talkTime += ms
        if (talkTime > 3000) talkTime = 0
        for (person in 1 until relations.size) {
            turnRelation(person)
            if (talkTime != 0) continue
            val before = talkMood(person)
            for (i in talk[person].indices) talk[person][i] = maxOf(talk[person][i] - 5 * ONE, 0)
            if (partner == person && partnerTime < 6000 && talkMood(person) != before) tellTalkMood(person)
        }
    }

    /** What the player has said to others and done with them since they met here, the last ten things. */
    private val said = Array(data.people.size) { IntArray(10) { -1 } }
    var kisses = 0; var fights = 0
    private fun unmark(person: Int, bits: Int) { marks[person] = marks[person] and bits.inv() }
    /** Bits of [ObjectType.uses] for the needs that are low. */
    val wantedThings: Int get() { var bits = 0; for ((i, n) in data.needs.withIndex()) if (needs[i] < n.low) bits = bits or n.bit; return bits }
    /** The bit of actions that only this character can do; the sportsman has none. */
    val characterFlag get() = if (character in 0..2) 0x1000000 shl character else 0
    /** Likes the player, does not sleep or work. */
    fun canCome(person: Int) = data.relations[relations[person]].flags and Relation.LIKES != 0 && workTime(person).let { it and NIGHT == 0 && it and FREE != 0 }
    /** Visitors come two days after this, but the first may come at once. */
    var visitsFrom = 0
    fun firstVisits() { if (visitsFrom == 0) visitsFrom = minutes - 2 * DAY }

    /** How a person takes an action of the player, or null if it is impossible now. */
    fun outcome(person: Int, action: Int): Outcome? {
        val mood = talkMood(person)
        return data.actions[action].outcomes.lastOrNull { o ->
            val c = o.conditions
            (o.talkMood == -1 || o.talkMood == mood) && (o.trait == -1 || trait(person, o.trait) != -1) && (o.relations == 0 || o.relations and (1 shl relations[person] + 1) != 0) &&
                (c and 7 == 0 || repeated(person, action, c)) &&
                (3 downTo 0).firstOrNull { c and (0x10 shl it) != 0 }.let { it == null || skills[SKILLS_OF_BITS[it]] >= if (c and 0x100 != 0) 3 * ONE else ONE } &&
                (c and 0x600 == 0 || hasCause(if (c and 0x400 != 0) 4 else 1)) &&
                !(action == PROMOTION && c and Outcome.DEED != 0 && c and Outcome.REFUSED == 0 && (careers[0] == -1 || atTop || !fits(careers[0], positions[0] + 1)))
        }
    }
    private val atTop get() = careers[0] == -1 || positions[0] >= data.careers[careers[0]].positions.size - 1
    private fun repeated(person: Int, action: Int, conditions: Int): Boolean {
        val (times, last) = if (conditions and 1 != 0) 2 to 4 else if (conditions and 4 != 0) 6 to 10 else 3 to 6
        return (0 until last).count { said[person][it] == action } >= times
    }

    /** [from] has done [action] to [to], one of them can be the player. [asleep]: the other one has not noticed. */
    fun answer(from: Int, to: Int, action: Int, asleep: Boolean): Answer {
        val f = data.actions[action].flags; val quiet = f and Action.UNNOTICED != 0
        if (from != 0 && to != 0) return if (quiet) Answer(0, -1, -1) else answered(from, to, Answer(20, LISTEN_TO, -1))
        if (to == 0) {
            mark(from, INVITED); mark(0, INVITED)
            meet(from)
            return answered(from, to, if (quiet) Answer(0, -1, -1) else if (action == 19) Answer(35, 11, -1) else Answer(19, LISTEN_TO, -1))
        }
        val o = outcome(to, action) ?: return Answer(0, -1, -1)
        val understood = o.trait != -1 && notice(to, o.trait)
        said[to].let { it.copyInto(it, 1, 0, 9); it[0] = action }
        if (f and Action.FAREWELL != 0) unmark(to, INVITED) else { mark(to, INVITED); mark(0, INVITED) }
        var flags = 0; var by = 0
        if (o.reply != -1 || !asleep) {
            changeFeelings(to, o.friendship, o.love)
            by = o.friendship + o.love
            if (o.love > 0) flags = Answer.LOVE
            turnTalk(to, o.newTalkMood, o.talkMoodBy, understood)
        }
        var turned = false
        if (o.conditions and Outcome.DEED != 0) turned = agree(to, action, o.conditions and Outcome.REFUSED != 0)
        else if (action == PROMOTION && !atTop) news.promotion(careers[0], positions[0] + 1, true)
        if (turnRelation(to) || f and Action.NO_MEETING == 0 && meet(to)) turned = true
        val sign = if (turned) data.relations[relations[to]].news else -1
        flags = flags or if (sign != -1) 3 else (by + 3).coerceIn(0, 6)
        flags = flags or if (flags < 3) Answer.OVER else 16
        val a = answered(from, to, Answer(flags, o.reply, sign))
        if (o.conditions and Outcome.FAVOURS != 0) askFavour(to, action, !turned)
        return a
    }
    private fun answered(from: Int, to: Int, a: Answer): Answer {
        val other = maxOf(from, to)
        if (a.reply != -1 && (from == 0 || to == 0)) { changeNeed(COMPANY, 15 * ONE); talkTo(other) }
        return a
    }
    /** Returns true if they are something else to each other now. */
    private fun agree(person: Int, action: Int, refused: Boolean): Boolean {
        val relation = when (action) { 90 -> 11; 91 -> MARRIED; 101 -> 13; 100 -> 14; else -> -1 }
        when (action) {
            102 -> { mark(person, AT_PLAYERS); news.message(texts[508], 524) }
            103 -> { unmark(person, AT_PLAYERS); news.message(texts[509], 420) }
            PROMOTION -> if (refused) news.message(texts[649], data.people[person].name) else if (!atTop) news.promotion(careers[0], positions[0] + 1, false)
            105 -> news.leavingJob()
        }
        if (relation != -1) setRelation(person, relation)
        return relation != -1
    }

    // favours


    /** Who has asked for what, by the numbers of [GameData.favours]; when it was over. */
    val favourBy = IntArray(data.favours.size) { -1 }
    val favourAt = IntArray(data.favours.size) { -1 }
    fun doFavour(n: Int) {
        val f = data.favours[n]
        if (f.money != 0) pay(f.money)
        if (f.item != -1) carry(f.item, -1)
        favourBy[n] = -1; favourAt[n] = minutes
    }

    /** After a talk somebody who has asked for something sees that it is done, or asks for something. */
    private fun askFavour(person: Int, action: Int, mayAsk: Boolean) {
        for (n in data.people[person].favours) {
            val f = data.favours[n]; val since = minutes - favourAt[n]
            val again = favourBy[n] == person
            if (again) { if (f.action == action) return news.favour(n, person, true); if (since < DAY) continue } else if (favourBy[n] != -1) continue
            if (!mayAsk || action !in f.after || !again && (person in favourBy || favourAt[n] != -1 && since < DAY || random.range(0, 99) < 70)) continue
            favourAt[n] = minutes; favourBy[n] = person
            news.favour(n, person, false)
            FAVOURS_WITH[n]?.let { (with, mark) -> unmark(with, mark) }
            return
        }
    }
    /** The person has asked for what is told by [action], and it is done. */
    fun favourReady(person: Int, action: Int): Boolean {
        val n = data.favours.indexOfFirst { it.action == action }
        if (n == -1 || favourBy[n] != person) return false
        val (with, mark) = FAVOURS_WITH[n] ?: return bag[data.favours[n].item] > 0
        return marked(with, mark)
    }

    // what the player has been to

    /** Bits of the types of [ObjectType.VISITED], in their order. */
    private var visits = 0
    private fun visitBit(type: Int): Int { if (!types[type].has(ObjectType.VISITED)) return 0; return 1 shl (0 until type).count { types[it].has(ObjectType.VISITED) } }
    fun visit(type: Int) { visits = visits or visitBit(type) }
    fun hasVisited(type: Int) = visits and visitBit(type) != 0
    /** Minigames won in all, and those won one after another. */
    var gamesWon = 0; private set
    var gamesInRow = 0; private set
    fun minigameOver(won: Boolean) {
        if (!won) { gamesInRow = 0; return }
        gamesWon++
        if (++gamesInRow == 10) { gamesInRow = 0; wishDone(22) }
    }
    /** When the minigames of the last day were played. */
    private val played = IntArray(10) { -1 }
    /** Returns true if it was the tenth in a day: enough for now. */
    fun playMinigame(): Boolean {
        for (i in played.indices) if (minutes - played[i] > DAY) played[i] = -1
        val free = played.indexOf(-1)
        if (free == -1) return true
        played[free] = minutes
        return played.none { it == -1 }
    }

    // things of places

    /** State of things by place and number, see [SceneObject.toSave], and the minute it was saved. The original has room for a hundred. */
    private val kept = LinkedHashMap<Int, IntArray>()
    /** The player's house is 0. In a building its map counts, in town 83. */
    private fun key(house: Int, number: Int) = (when (place) { Place.HOUSE -> house; Place.BUILDING -> map; Place.TOWN -> 83 }) shl 8 or number
    fun keepThing(house: Int, number: Int, state: Int) { val k = key(house, number); if (state != 0 || kept.remove(k) == null) kept[k] = intArrayOf(state, minutes) }
    fun thing(house: Int, number: Int) = kept[key(house, number)]?.get(0) ?: 0
    fun thingKeptAt(house: Int, number: Int) = kept[key(house, number)]?.get(1) ?: -1
    fun forgetThing(house: Int, number: Int) { kept.remove(key(house, number)) }

    /**
     * [real] is the time without the speeding up. [resting]: after coffee. [windowOpen]: no new moods while the player reads.
     */
    fun advance(ms: Int, real: Int = ms, resting: Boolean = false, windowOpen: Boolean = false) {
        addTime(ms)
        if (pause == 0) {
            needTime += ms
            if (needTime > 500) {
                needTime = 0
                for (i in needs.indices) changeNeed(i, Fixed.mul(needSpeed[i], data.needs[i].change) + needPush[i] shr 1)
                needPush.fill(0)
            }
            if (!ageMoods(ms) && !windowOpen) comeMoods(resting)
            agePeople(ms, real)
            ageWishes(ms)
        }
        if (pause != 0) pause = maxOf(pause - ms, 0)
    }
    /** A new place: talks are over. */
    fun arrive() {
        partner = -1; partnerTime = 0; hurry = false
        needPush.fill(0)
        for (i in marks.indices) marks[i] = marks[i] and 1.inv()
        for (t in talk) t.fill(0)
        for (s in said) s.fill(-1)
        pause()
    }
    /** After the character is chosen: its skill is at the first level and there is a tool for it. */
    fun begin() {
        for (i in data.wishes.indices) if (data.wishes[i].mask and characterMask != 0) wishesSeen = wishesSeen or (1L shl i)
        if (character != -1) { skills[character] = ONE; carry(OUTFITS[character], 1) }
        visit(100)
    }

    // the saved game

    /** For the summary of a life: posters read, baths taken, and how often the player fell asleep on the spot. */
    var postersRead = 0; var timesWashed = 0; var timesFainted = 0

    private fun exchange(x: Exchange) {
        val people = data.people.size; val wishes = -1 until data.wishes.size
        x.number("fraction", ::fraction); x.number("minutes", ::minutes, 0..Int.MAX_VALUE); x.number("pause", ::pause)
        x.number("money", ::money); x.number("spent", ::spent); x.list("sums", sums); x.list("bag", bag)
        x.number("spentOnFurniture", ::spentOnFurniture); x.number("spentOnTools", ::spentOnTools); x.list("sold", sold)
        x.list("needs", needs); x.number("needTime", ::needTime); x.list("moods", moods, -1 until data.moods.size); x.list("moodTime", moodTime)
        x.list("skills", skills, 0..5 * ONE); for (i in worn.indices) x.list("worn.$i", worn[i]); x.flag("inspired", ::inspired)
        x.one("career", careers, 0, -1 until data.careers.size); x.one("position", positions, 0, 0..if (careers[0] == -1) 0 else data.careers[careers[0]].positions.size - 1)
        x.number("firstDay", ::firstDay); x.number("daysWorked", ::daysWorked); x.number("timesLate", ::timesLate); x.list("reached", reached); x.flag("experienced", ::experienced)
        x.number("promotions", ::promotions); x.number("dismissals", ::dismissals); x.number("gifts", ::gifts)
        x.number("character", ::character, -1 until data.characters.size); x.list("traits", traits, -1 until data.traits.size)
        x.number("wish", ::wish, wishes); x.list("keptWishes", keptWishes, wishes); x.number("wishTime", ::wishTime); x.number("wishesDone", ::wishesDone)
        x.flag("dreamCameTrue", ::dreamCameTrue); x.flag("wentOn", ::wentOn); x.flag("rewarded", ::rewarded)
        x.list("relations", relations, data.relations.indices); x.list("marks", marks)
        for (i in 1 until people) { x.list("scales.$i", scales[i]); x.list("known.$i", known[i]) }
        x.number("talkTime", ::talkTime); x.number("visitsFrom", ::visitsFrom); x.number("kisses", ::kisses); x.number("fights", ::fights)
        x.list("favourBy", favourBy, -1 until people); x.list("favourAt", favourAt)
        x.number("visits", ::visits); x.number("gamesWon", ::gamesWon); x.number("gamesInRow", ::gamesInRow); x.list("played", played)
        x.number("postersRead", ::postersRead); x.number("timesWashed", ::timesWashed); x.number("timesFainted", ::timesFainted)
    }
    fun save(to: Saved) {
        exchange(Exchange(to, false))
        to["feeling"] = intArrayOf(feeling)
        to["things"] = kept.flatMap { (k, v) -> listOf(k, v[0], v[1]) }.toIntArray()
    }
    /** Instead of [begin]. Throws [IllegalArgumentException] if this cannot be a life. */
    fun load(from: Saved) {
        exchange(Exchange(from, true))
        // the original forgets how the moods change the speed of needs
        needSpeed.fill(ONE)
        for (m in moods) if (m != -1) for (c in data.moods[m].speeds) needSpeed[c.of] -= c.by
        feel()
        kept.clear()
        from["things"]?.let { for (i in 0 until it.size / 3) kept[it[i * 3]] = intArrayOf(it[i * 3 + 1], it[i * 3 + 2]) }
    }
    /** A life that is not about to end soon: there is still time to eat. */
    val safe get() = !hasMood(STARVING) && needs[HUNGER] >= 20 * ONE

    fun printTalks() = "$visitsFrom k$kisses,$fights ${Array(said.size - 1) { k -> ShortArray(10) { said[k + 1][it].toShort() } }.contentDeepHashCode()}"
    /** All that changes in a life, for comparing two of them. */
    fun print(): String {
        val b = StringBuilder()
        fun one(vararg v: Any) { for (x in v) b.append(' ').append(x) }
        fun hash(vararg rows: IntArray) { for (x in rows) b.append(' ').append(x.contentHashCode()) }
        one(minutes, fraction, pause, money, spent, sums[1], sums[2], sums[0], sums[3], promotions, dismissals, gifts, wishTime, wishesDone, visits, feeling, feelingStrength, needTime, talkTime, partner, partnerTime)
        one(firstDay, daysWorked, timesLate, wish, experienced, dreamCameTrue, allReached, inspired, wishesSeen, wishesEver)
        b.append(" n${needs.contentToString()} s${skills.contentToString()} g${moods.contentToString()}${moodTime.contentToString()} u${keptWishes.contentToString()} t${traits.contentToString()} h")
        hash(needSpeed, needPush, feelings, played, favourAt, IntArray(bag.size) { bag[it].toInt() }, reached, relations, favourBy, marks)
        one(careers[0], positions[0])
        for (a in listOf(worn.asList(), scales.drop(1), talk.drop(1), known.drop(1))) one(a.toTypedArray().contentDeepHashCode())
        one(kept.entries.sumOf { (k, v) -> (k * 31L + v[0]) * 31 + v[1] }, random.state)
        return b.toString()
    }

    companion object {
        const val ONE = 65536; const val FULL = 100 * ONE
        private const val PAUSE = 2500
        const val DAY = 1440; private const val START = 840
        const val HUNGER = 0; const val SLEEP = 1; const val TOILET = 2; const val HYGIENE = 3; const val COMPANY = 4; const val FUN = 5
        const val HUNGRY = 1; const val STARVING = 2; const val TIRED = 3; const val VERY_TIRED = 4; const val EXHAUSTED = 5; const val RESTED = 6
        const val SMELLY = 9; const val FULL_BLADDER = 10
        const val SOON = 1; const val LATE = 2; const val MISSED = 4; const val FREE = 8; const val NIGHT = 16
        const val SUNDAY = 64
        private const val SLEEPYHEAD = 10; private const val EARLY_BIRD = 11
        const val MARRIED = 12
        private const val PROMOTION = 104; private const val LISTEN_TO = 10
        private val SKILLS_OF_BITS = intArrayOf(0, 2, 1, 3)
        /** Favours that are done with another person: who it is, and the mark that this one gets then. */
        private val FAVOURS_WITH = mapOf(7 to (4 to 16), 8 to (4 to 4), 10 to (6 to 16), 11 to (6 to 4), 15 to (11 to 16), 16 to (11 to 4), 18 to (12 to 8), 25 to (19 to 32), 26 to (20 to 64),
            27 to (15 to 8), 28 to (20 to 4), 29 to (19 to 16), 30 to (15 to 4), 31 to (21 to 32), 33 to (14 to 32), 34 to (18 to 4), 35 to (18 to 16), 5 to (5 to 4))
        /** Positions with this flag bring things home: what and how often, by careers. */
        private const val BRINGS = 32; private const val COMPANY_CAR = 16; private const val CAR = 59
        private val OFTEN = listOf(Change(5, 25), Change(19, 24), Change(12, 27), Change(26, 28))
        private val SELDOM = listOf(Change(6, 10), Change(20, 11), Change(13, 8), Change(27, 7))
        /** A mark of people. */
        const val AT_PLAYERS = 2
        /** Of the player: may go in and out of the house he or she visits. */
        const val INVITED = 1
        val DAY_NAMES = intArrayOf(254, 259, 260, 257, 253, 255, 256)
        private val TOP_WISHES = intArrayOf(19, 25, 36, 48)
        /** By careers: the flag of the shop, what ten sold things and the best thing sold bring, and the best thing itself. */
        private val OWN_SHOPS = intArrayOf(0x4000, 0x8000, 0x10000, 0x20000)
        private val TEN_SOLD = intArrayOf(21, 38, 27, 50); private val MASTERPIECE_SOLD = intArrayOf(13, 35, 12, 47); private val MASTERPIECES = intArrayOf(5, 12, 19, 26)
        private val BEST_THINGS = intArrayOf(2, 9, 16, 23)
        private val KNOWN_BY_CAREER = intArrayOf(17, 18, 19, 20)
        private val OUTFITS = intArrayOf(0, 14, 7, 21)
        private val FIRST_WISHES = listOf(intArrayOf(8, 0, 14), intArrayOf(7, 1, 2), intArrayOf(32, 30, 31), intArrayOf(45, 41, 46))
        private val PAID_WISHES = intArrayOf(24, 29, 40, 52)
        /** Also over midnight. */
        fun between(time: Int, from: Int, to: Int): Boolean { val a = (from + DAY) % DAY; val b = (to + DAY) % DAY; return if (a < b) time in a..b else time >= a || time <= b }
    }
}
