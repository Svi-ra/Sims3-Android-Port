package port.sims3.importer

import java.io.File
import java.util.Random as Chance
import port.sims3.core.*

/** A life is left, kept, damaged, lost and brought from the original. [original] is the record store of the original after its script save-load. */
internal fun lives(content: Content, original: File, save: (String, Session) -> Unit): Boolean {
    var good = true
    fun check(name: String, ok: Boolean) { println("${if (ok) "PASS" else "FAIL"} lives: $name"); good = good && ok }
    fun Player.fed() { val g = session.play!!.game; for (i in g.needs.indices) g.changeNeed(i, 100 shl 16) }
    fun Player.free() {
        var i = 0
        while (i++ < 300 && session.play!!.let { it.shown != "" || it.hero.task.action !in 0..2 }) {
            fed(); messages()
            if (session.play!!.shown !in listOf("", "message")) tap(Keys.BACK, 200) else wait(200)
        }
    }
    fun field(stored: String, name: String) = stored.lines().first { it.startsWith("$name=") }.substringAfter('=')

    val p = Player(content, 41); p.enter(); p.free()
    p.session.play!!.game.run { pay(4321); takeJob(2, 0); learn(1); carry(5, 1); visitsFrom = 777 }
    p.wait(500)
    val money = p.session.play!!.game.money
    // through the pause menu to the main menu
    p.free(); p.pause(786); val falls = p.session.play != null; p.tap(Keys.OK, 100); check("the curtain falls first", falls && p.session.play != null); p.wait(2000)
    val stored = p.session.store()
    check("left with ${field(stored, "money")} of $money", p.session.play == null && field(stored, "money").toInt() == money && Player(content, 1, stored).session.store() == stored)
    p.enter(); val same = p.session.play!!.game
    check("back: ${same.money}, career ${same.careers[0]}, bag ${same.bag[5]}", same.money == money && same.careers[0] == 2 && same.bag[5].toInt() == 1 && same.visitsFrom == 777)
    val other = Player(content, 2, stored); other.enter(); save("lifeagain", other.session)
    check("after a new start ${other.session.play!!.game.money}, on the screen: ${other.session.play!!.shown}", other.session.play!!.game.money == money && other.session.play!!.shown == "")

    // leaving without saving: back to the last saving, also when the phone has stored the life in between
    val r = Player(content, 7, stored); r.enter(); r.free()
    fun Player.pay(n: Int) = session.play!!.game.pay(n)
    r.pay(1000); r.session.store(); r.pause(782); r.tap(Keys.OK, 300); val on = r.session.play?.shown == ""; val kept1 = r.session.play!!.game.money
    r.pay(5000); r.session.play!!.game.chooseTrait(15); val wishes = r.session.settings.wishesDone; r.session.settings.wishesDone = wishes or (1L shl 50); r.session.store(); r.free(); r.pause(760); r.tap(Keys.OK, 2000)
    val given = field(r.session.store(), "money").toInt(); val left = r.session.play == null; r.enter()
    check("saved and gone on $on, then given up: $given and ${r.session.play!!.game.money} of $kept1", on && left && given == kept1 && r.session.play!!.game.money == kept1 && r.session.settings.wishesDone == wishes)
    r.free(); r.pay(-300); val last = r.session.play!!.game.money; r.pause(760); r.tap(Keys.OK, 2000); check("given up at once: ${field(r.session.store(), "money")}, not $last", field(r.session.store(), "money").toInt() == kept1)
    // a new life that was never saved begins anew
    val fresh = Player(content, 8); fresh.enter(); fresh.free(); fresh.pay(900); fresh.session.store(); fresh.pause(760); fresh.tap(Keys.OK, 2000); val none = !fresh.session.store().contains("#life 0"); fresh.enter()
    check("a new life given up: $none, ${fresh.session.play!!.game.money}", none && fresh.session.play!!.game.money == 700)
    // out of the program
    fresh.free(); fresh.pay(50); fresh.pause(784); fresh.tap(Keys.OK, 0); var w = 0; while (!fresh.session.quit && w++ < 100) fresh.session.step(25)
    check("saved and quit after $w steps: ${field(fresh.session.store(), "money")}", fresh.session.quit && w in 5..99 && field(fresh.session.store(), "money").toInt() == 750)

    // all kinds of damage: the older copy, or a new life for this person
    fun open(text: String) = Player(content, 3, text).run { enter(); session.play!!.game.money }
    val at = stored.indexOf("#life 0"); val safe = stored.indexOf("#safe 0")
    check("both copies are in the file", at in 1 until safe)
    fun spoil(from: String, to: String, both: Boolean = false): String {
        val end = if (both) stored.length else safe
        return (stored.substring(0, at) + stored.substring(at, end).replace(from, to) + stored.substring(end)).also { check(it != stored) { from } }
    }
    val older = Player(content, 3, stored.substring(0, at) + stored.substring(safe)).run { enter(); session.play!!.game.money }
    val damaged = listOf(spoil("money=", "money=x"), spoil("career=2", "career=77"), spoil("home=", "home=9999,"), spoil("money=", "")).map { open(it) }
    check("a damaged life gives the older one: $damaged, $older", older == money && damaged.take(3).all { it == older })
    check("both damaged: a new life", open(spoil("career=2", "career=77", true)) == 700)
    check("an unknown name does no harm", open(spoil("moods=", "news=1,2,3\nmoods=")) == money)

    // starving to death: the life goes on from before
    val q = Player(content, 5, stored); q.enter(); var i = 0; var kept = 0
    // more than a day later, when the older copy could be renewed, the hunger is already deadly
    q.session.play!!.game.run { val from = minutes; while (minutes < from + 2 * Game.DAY) { advance(5000); for (n in needs.indices) changeNeed(n, 100 shl 16) }; changeNeed(0, -(200 shl 16)) }
    while (q.session.play != null && i++ < 4000) {
        q.session.play!!.game.run { for (n in 1 until needs.size) changeNeed(n, 100 shl 16) }
        q.tap(Keys.OK, 1000)
        if (i % 5 == 0) { q.session.store(); kept++ }
    }
    val dead = q.session.play == null
    if (dead) q.enter()
    val g = q.session.play!!.game
    check("dead $dead after $i s, kept $kept times, then hunger ${g.needs[0] shr 16}, money ${g.money}", dead && kept > 0 && g.safe && g.needs[0] > 0)

    // the original
    if (!original.exists()) { check("no record of the original, run its script save-load", false); return false }
    val converter = OriginalSave(content); val file = original.readBytes(); val records = converter.records(file); val found = converter.open(records)
    check("people of the original: ${found.people.map { it.used }}, lost ${found.lost.size}", found.people.map { it.used && it.life != null } == listOf(true, false, false) && found.lost.isEmpty())
    val o = Player(content, 6); o.session.settings.language = 0; o.session.settings.wishesDone = 1L shl 40; o.session.settings.switches[780] = false
    val before = o.session.people(); val taken = o.session.adopt(found.people[0], 0, found.settings); o.wait(500)
    check("taken in: $taken, ${before[0].name}${before[0].used}, wishes ${o.session.settings.wishesDone} ${o.session.settings.wishesGiven} of ${found.settings.wishesDone} ${found.settings.wishesGiven}, ${o.session.settings.switches[780]} ${o.session.settings.language}", taken && before[0].name == "ZED" && o.session.people()[0].name == found.people[0].name && o.session.settings.wishesDone == (1L shl 40 or found.settings.wishesDone) && o.session.settings.wishesGiven == found.settings.wishesGiven && o.session.settings.switches[780] == false && o.session.settings.language == 0)
    check("read again as it was taken in", Player(content, 6, o.session.store()).session.store() == o.session.store())
    transfer(content, converter, records, file, stored, ::check)
    val record = converter.part(records[1])!!; val saved = converter.read(record); o.enter(); val game = o.session.play!!.game; save("lifeoriginal", o.session); o.wait(5000); save("lifeoriginal5", o.session)
    println("  ${game.playerName}, character ${game.character}, money ${game.money}, minutes ${game.minutes}, skills ${game.skills.toList()}, lessons ${saved["lessons"]!!.toList()}, things ${saved["home"]!!.size / 5}")
    check("life of the original", converter.write(saved) contentEquals record && game.money == saved.number("money", -1) &&
        game.minutes - saved.number("minutes", 0) in 0..30 && game.skills contentEquals saved["skills"]!!)
    return good
}

/** Lives of the original at other places, instead of somebody, during a life, and damaged in every way. */
private fun transfer(content: Content, converter: OriginalSave, records: List<ByteArray>, file: ByteArray, stored: String, check: (String, Boolean) -> Unit) {
    val found = converter.open(records); val one = found.people[0]; val money = one.money
    fun lines(s: Session, slot: Int) = s.store().split("\n#").filter { it.startsWith("life $slot") || it.startsWith("safe $slot") }
    // beside another life, then instead of it
    val a = Player(content, 9, stored).session; val other = lines(a, 0)
    val beside = a.adopt(one, 2, found.settings); val two = a.people()
    check("beside another: ${two.map { it.name + it.used + it.money }}", beside && lines(a, 0) == other && other.size == 2 && two[0].used && two[1].name == "ANN" && two[2].used && two[0].life != null && two[1].life == null && two[2].life != null && two[2].money == money && two[2].name == one.name)
    val instead = a.adopt(one, 0, found.settings)
    check("instead of another", instead && lines(a, 0).map { it.substringAfter('\n') }.toSet().size == 1 && lines(a, 0)[0].substringAfter('\n') == lines(a, 2)[0].substringAfter('\n') && a.people()[0].money == money)
    // the two copies do not share anything
    val c = Player(content, 9, a.store()); c.enter(); c.session.play!!.game.pay(1000); c.session.store(); check("the copies are apart", c.session.people()[2].money == money && c.session.people()[0].money == c.session.play!!.game.money)
    val playing = c.session.store(); check("not while somebody is played", !c.session.adopt(one, 1, found.settings) && c.session.store() == playing)
    // the file is damaged: either it is said so, or whoever is found can be played
    fun opened(bytes: ByteArray) = try { converter.open(converter.records(bytes)) } catch (_: IllegalArgumentException) { null } catch (_: java.io.IOException) { null }
    check("another file is refused, an empty store too", opened(file.copyOf().also { it[0] = 0 }) == null && opened(byteArrayOf(0x52, 0x4D, 0x53, 0x31, 0, 0, 0, 0)) == null)
    val whole = Player(content, 9).session; val chance = Chance(5); var refused = 0; var left = 0; var fine = 0
    fun attempt(bytes: ByteArray) { val o = opened(bytes); val p = o?.people?.firstOrNull { it.used }; if (o == null) refused++ else if (p?.life == null || !whole.whole(p.life!!)) left++ else fine++ }
    for (n in 0 until file.size step 7) attempt(file.copyOf(n))
    val cut = "$refused refused, $left without the life, $fine whole"; check("cut off anywhere: $cut", fine == 0 && left == 0 && refused > 400)
    repeat(3000) { attempt(file.copyOf().also { b -> repeat(1 + chance.nextInt(3)) { b[chance.nextInt(b.size)] = chance.nextInt(256).toByte() } }) }
    check("bytes changed anywhere: $refused refused, $left without the life, $fine whole", fine > 100)
    val third = converter.open(listOf(records[0].copyOf().also { b -> b[3 + 8 + 4 + 16 + 1 + 2 * 17 - 1 - 17 + 17] = 1 }, records[1], ByteArray(0)))
    check("a person without a life is named, the other is there: ${third.people.map { it.used }}, lost ${third.lost.size}", third.people[0].life != null && third.lost.size == 1 && third.people[1] in third.lost && third.people[1].life == null)
}

/** What is stored after a random life is read back whole. */
internal fun checkStored(content: Content, session: Session, slot: Int) {
    val text = session.store()
    check(Player(content, 1, text).session.store() == text) { "the file is read in another way" }
    val lines = text.lines(); val from = lines.indexOf("#life $slot"); if (from == -1) return
    val stored = Saved.read(lines.drop(from + 1).takeWhile { !it.startsWith("#") }); val saved = content.names.enter(stored.copy())
    // compared before anything happens: coming home changes some of it at once
    val again = Saved(); Game(content.data, content.types, content.items, content.ui.texts, Random(0), object : News {}).run { load(saved); save(again) }
    again["home"] = FurnitureList(emptyList()).run { load(saved["home"]!!, content.types); save() }
    for (n in saved.names - setOf("look", "lessons", SmallHouse.NAME, Play.TOOLS_AT) - HouseShape.NAMES.toSet()) check(again[n] contentEquals saved[n]) { "$n is ${again[n]?.toList()}, was ${saved[n]?.toList()}" }
    val play = Play(content, Slot(), Settings(), Random(1), stored)
    val kept = play.save()
    for (n in listOf("money", "home", "skills", "lessons", SmallHouse.NAME, Play.TOOLS_AT) + stored.names.filter { "@" in it } + HouseShape.NAMES.filter { stored[it] != null }) check(kept[n] contentEquals stored[n]) { "at home $n is ${kept[n]?.toList()}, was ${stored[n]?.toList()}" }
    repeat(200) { play.step(Keys(0, 0), 25) }
    // what the house itself has made of it
    val shown = play.scene.view!!.shape.changes()
    for (n in HouseShape.NAMES) check(shown[n] contentEquals stored[n]) { "the house has $n ${shown[n]?.toList()}, was ${stored[n]?.toList()}" }
}
