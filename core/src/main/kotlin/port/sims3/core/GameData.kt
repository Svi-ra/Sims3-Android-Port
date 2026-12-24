package port.sims3.core

/**
 * Rules of the game that do not change while it is played. Names and texts are numbers of phrases, times are minutes of the day,
 * needs and skills are 16.16 numbers. Lists are referred to by the place in them, -1 is none.
 */
class GameData(
    val skills: List<Skill>, val careers: List<Career>, val characters: List<Character>, val wishes: List<Wish>, val needs: List<Need>, val moods: List<Mood>,
    val traits: List<Trait>, val relationScales: Int, val relations: List<Relation>, val people: List<Person>, val talkMoods: IntArray,
    val actions: List<Action>, val events: List<WorkEvent>, val favours: List<Favour>)

/** A tool wears out after [uses] lessons, more of them at the high levels. */
class Tool(val item: Int, val uses: Int)
class Skill(val name: Int, val tools: List<Tool>, /** two signs and a card for the day it is mastered */ val pictures: IntArray, /** gained by a lesson at every level */ val gains: IntArray, val levels: IntArray)

class Requirement(val kind: Int, val amount: Int)
class Position(val name: Int, val pay: Int, /** days of the week and what is wanted at work */ val flags: Int, val from: Int, val to: Int, val requirements: List<Requirement>)
class Career(val name: Int, val icon: Int, val place: Int, val boss: Int, val mishaps: IntArray, val praise: Int, val praiseAtTop: Int, val positions: List<Position>)

/** What the player dreams of: decides which wishes come. */
class Character(val name: Int, val about: Int, val picture: Int, val mask: Int)
class Wish(val text: Int, val mask: Int, /** the name of a wish of an add-on; those of the original are known by their numbers and come true in the code */ val id: String? = null, val goal: Goal? = null)
/** When a wish of an add-on comes true: the player does [deed] with the entry [what]. Brings [pay]. */
class Goal(val deed: Deed, val what: Int, val pay: Int)
enum class Deed { BUY_OBJECT, BUY_ITEM, SELL_ITEM, COOK, BEFRIEND }

class Need(val name: Int, val atStart: Int, /** change in a minute */ val change: Int, val bit: Int, val low: Int, val whenHigh: Int, val whenLow: Int)
/**
 * A state of the player. Comes when a need passes a limit: above a positive one or below a negative one. After [lasts] seconds it turns into [next].
 * [speeds] tells how much slower needs change.
 */
class Mood(val name: Int, val lasts: Int, val next: Int, val kind: Int, val causes: List<Change>, val effects: List<Change>, val speeds: List<Change>) {
    companion object { const val STAYS = 2; const val ONLY_BY_DEEDS = 8 }
}
class Change(val of: Int, val by: Int)
class Trait(val name: Int, val opposite: Int)

/** Turns into another one when the scale passes the limit. */
class Turn(val to: Int, val scale: Int, val limit: Int)
class Relation(val name: Int, val flags: Int, val news: Int, val about: Int, val turns: List<Turn>) {
    companion object { const val LIKES = 1; const val ENEMY = 2; const val LOVER = 8; const val FRIEND = 16; const val CLOSE = 32 }
}
class Person(val name: Int, /** of the small figure in the town, one of four */ val color: Int, val look: Look, val home: Int, val flags: Int, /** lives with, -1 with nobody */ val partner: Int, val career: Int, val position: Int, val traits: IntArray, val favours: IntArray)

/** How the other person takes an action. The last fitting one is used; -1 or 0 in a condition is any. */
class Outcome(val talkMood: Int, val trait: Int, /** bits of relations from the second bit on */ val relations: Int, val conditions: Int,
    val friendship: Int, val love: Int, val newTalkMood: Int, val talkMoodBy: Int, val reply: Int) {
    companion object { /** Something is agreed upon: marriage, a job and so on. */ const val DEED = 8; const val REFUSED = 0x800
        /** The other one may ask for a favour now. */ const val FAVOURS = 0x1000 }
}
class Action(val name: Int, val label: Int, val flags: Int, /** of the body, for steps that have none of their own */ val pose: Int, val outcomes: List<Outcome>, val steps: IntArray,
    /** what an action of an add-on brings; those of the original have it in the code */ val added: AddedAction? = null) {
    companion object { const val OF_TWO = 1; /** Is forgotten, so that people greet each other again. */ const val FAREWELL = 16
        /** The other one goes on with what he or she does. */ const val UNNOTICED = 0x80000; /** Strangers stay strangers. */ const val NO_MEETING = 0x200000
        /** Another action can begin at any time. */ const val CAN_BE_LEFT = 2
        /** Others may mind when it is done before them. */ const val PRIVATE = 0x100000
        /** The steps are those of action 26. */ const val COMMON_STEPS = 0x10000000; const val COMMON = 26 }
}

/**
 * An action described by an add-on: the player stands at the thing for [ms] and then gets [needs] (16.16), [earn] money and a lesson of [skill] (-1 none).
 * [price] is taken at the beginning. [fast]: the time goes faster meanwhile.
 */
class AddedAction(val ms: Int, val needs: List<Change>, val price: Int, val earn: Int, val skill: Int, val fast: Boolean)

class Ending(val effect: Int, val text: Int)
/** A question at work. After "yes" the first or the second ending comes, after "no" the third or the fourth; chances are for the first of each pair. */
class WorkEvent(val question: Int, val yesChance: Int, val noChance: Int, val endings: List<Ending>)
/** Somebody asks to do [action] or to bring [item]. */
class Favour(val request: Int, val thanks: Int, val action: Int, val item: Int, val money: Int, /** comes after one of these actions */ val after: IntArray)

/** Whose house it is. [home] tells where a person lives, person 0 is the player. */
fun GameData.houseName(texts: Texts, house: Int, player: CharSequence, home: (Int) -> Int = { people[it].home }): CharSequence {
    val here = people.indices.filter { home(it) == house }
    fun name(i: Int) = if (i == 0) player else texts[people[i].name]
    return when (here.size) { 0 -> texts[606]; 1 -> Texts.fill(texts[607], name(here[0])); else -> Texts.fill(texts[608], name(here[0]), name(here[1])) }
}
